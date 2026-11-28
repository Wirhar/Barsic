package com.my.rnbarsic;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public class MediaUrlRouter {
    private static final int DEFAULT_THREAD_POOL_SIZE = 5;
    private static final int DEFAULT_CACHE_MAX_SIZE = 1000;
    private static final int CACHE_TTL_MS = 3600000;
    private static int threadPoolSize = DEFAULT_THREAD_POOL_SIZE;
    private static int cacheMaxSize = DEFAULT_CACHE_MAX_SIZE;
    private static final Map<String, SiteParser> PARSER_MAP = new ConcurrentHashMap<>();
    private static final Map<String, CachedResult> URL_CACHE = new ConcurrentHashMap<>();

    private static class CachedResult {
        final int type; final String url; final String sourceName; final long timestamp;
        CachedResult(int type, String url, String sourceName) {
            this.type = type;
            this.url = url;
            this.sourceName = sourceName;
            this.timestamp = System.currentTimeMillis();
        }
        boolean isExpired() {
            return System.currentTimeMillis() - timestamp > CACHE_TTL_MS;
        }
        ResolutionResult toResolutionResult() {
            return new ResolutionResult(type, url, sourceName);
        }
    }

    private static volatile ThreadPoolExecutor WORKER_EXECUTOR;
    private static volatile ScheduledExecutorService SCHEDULED_EXECUTOR;
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static ParserLogger staticLogger;

    static {
        initExecutors();
        // Используем универсальный парсер для всех сайтов
        UnifiedSiteParser unifiedParser = new UnifiedSiteParser();
        registerParser("dzen.ru", unifiedParser);
        registerParser("m.dzen.ru", unifiedParser);
        registerParser("cloud.mail.ru", unifiedParser);
        registerParser("my.mail.ru", unifiedParser);
        registerParser("video.mail.ru", unifiedParser);
        registerParser("mail.ru", unifiedParser);
        registerParser("yandex.ru", unifiedParser);
        registerParser("yastatic.net", unifiedParser);
        registerParser("vk.com", unifiedParser);
        registerParser("m.vk.com", unifiedParser);
        registerParser("default", new DirectUrlParser());
    }

    public static void initLogger(Context context) {
        if (staticLogger == null && context != null) {
            staticLogger = new ParserLogger(context, "MediaUrlRouter");
            staticLogger.log("MediaUrlRouter initialized with UnifiedSiteParser");
        }
    }

    private static void log(String message) {
        if (staticLogger != null) staticLogger.log(message);
        else Log.d("MediaUrlRouter", message);
    }

    private static void logError(String message, Throwable e) {
        if (staticLogger != null) staticLogger.logError(message, e);
        else Log.e("MediaUrlRouter", message, e);
    }

    private static void initExecutors() {
        shutdownExecutors();
        WORKER_EXECUTOR = new ThreadPoolExecutor(
                threadPoolSize,
                threadPoolSize,
                60L, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(),
                new ThreadFactory() {
                    private final AtomicInteger count = new AtomicInteger(1);
                    @Override
                    public Thread newThread(Runnable r) {
                        return new Thread(r, "MediaUrlRouter-Worker-" + count.getAndIncrement());
                    }
                }
        );
        SCHEDULED_EXECUTOR = new ScheduledThreadPoolExecutor(1,
                r -> new Thread(r, "MediaUrlRouter-Scheduler"));
    }

    private static void shutdownExecutors() {
        if (WORKER_EXECUTOR != null) WORKER_EXECUTOR.shutdownNow();
        if (SCHEDULED_EXECUTOR != null) SCHEDULED_EXECUTOR.shutdownNow();
    }

    public static void resolveWithTypeAsync(String url, Context context, ResolutionCallback callback) {
        if (isEmpty(url) || callback == null) return;
        if (staticLogger == null && context != null) initLogger(context);
        CachedResult cached = URL_CACHE.get(url);
        if (cached != null && !cached.isExpired()) {
            safeCallbackResolution(callback, cached.toResolutionResult());
            return;
        }
        WORKER_EXECUTOR.execute(() -> {
            ResolutionResult result = processWithRetryImproved(url, context, 0);
            if (result != null) {
                URL_CACHE.put(url, new CachedResult(result.type, result.url, result.sourceName));
            }
            safeCallbackResolution(callback, result);
        });
    }

    private static void cleanCacheIfNeeded() {
        if (URL_CACHE.size() > cacheMaxSize) {
            URL_CACHE.entrySet().removeIf(entry -> entry.getValue().isExpired());
        }
    }

    public static void resolveMediaUrlAsync(String url, Context context, MediaUrlCallback callback) {
        if (isEmpty(url) || callback == null) return;
        if (staticLogger == null && context != null) initLogger(context);
        CachedResult cached = URL_CACHE.get(url);
        if (cached != null && !cached.isExpired()) {
            safeCallbackResult(callback, cached.url);
            return;
        }
        WORKER_EXECUTOR.execute(() -> {
            ResolutionResult result = processWithRetryImproved(url, context, 0);
            String urlResult = result != null ? result.url : null;
            if (urlResult != null) {
                URL_CACHE.put(url, new CachedResult(result.type, urlResult, result.sourceName));
            }
            safeCallbackResult(callback, urlResult);
        });
    }

    private static ResolutionResult processWithRetryImproved(String url, Context context, int attempt) {
        if (attempt > 3) return ResolutionResult.wrapper(url, "unknown");
        if (url != null && url.startsWith("REDIRECT:")) {
            String newUrl = url.substring("REDIRECT:".length());
            return processWithRetryImproved(newUrl, context, attempt + 1);
        }
        try {
            String domain = getDomain(url);
            if (domain == null) return ResolutionResult.wrapper(url, "unknown");
            SiteParser parser = PARSER_MAP.get(domain);
            if (parser == null) parser = PARSER_MAP.get("default");
            if (parser == null) return ResolutionResult.wrapper(url, "unknown");

            final CountDownLatch latch = new CountDownLatch(1);
            final AtomicReference<ResolutionResult> resultRef = new AtomicReference<>();
            final SiteParser finalParser = parser;

            parser.extractWithType(url, context, result -> {
                if (result != null && result.url != null && result.url.startsWith("REDIRECT:")) {
                    String redirectUrl = result.url.substring("REDIRECT:".length());
                    ResolutionResult redirectResult = processWithRetryImproved(redirectUrl, context, attempt + 1);
                    resultRef.set(redirectResult);
                } else {
                    resultRef.set(result);
                }
                latch.countDown();
            });

            if (latch.await(25000, TimeUnit.MILLISECONDS)) {
                ResolutionResult result = resultRef.get();
                if (result != null) return result;
            }

            if (attempt < 2) {
                Thread.sleep(1000);
                return processWithRetryImproved(url, context, attempt + 1);
            }
            return ResolutionResult.wrapper(url, "unknown");
        } catch (Exception e) {
            logError("processWithRetryImproved unexpected error", e);
            return ResolutionResult.wrapper(url, "unknown");
        }
    }

    private static String getDomain(String url) {
        try {
            android.net.Uri uri = android.net.Uri.parse(url);
            String scheme = uri.getScheme();
            if (scheme == null || (!scheme.equals("http") && !scheme.equals("https"))) {
                return "default";
            }
            String host = uri.getHost();
            if (host == null) return "default";
            return host.replaceFirst("^www\\.", "").toLowerCase();
        } catch (Exception e) {
            return "default";
        }
    }

    private static void safeCallbackResult(MediaUrlCallback callback, String result) {
        MAIN_HANDLER.post(() -> {
            try {
                callback.onResult(result);
            } catch (Exception e) {
                logError("Callback error", e);
            }
        });
    }

    private static void safeCallbackResolution(ResolutionCallback callback, ResolutionResult result) {
        MAIN_HANDLER.post(() -> {
            try {
                callback.onResult(result);
            } catch (Exception e) {
                logError("ResolutionCallback error", e);
            }
        });
    }

    public static void registerParser(String domain, SiteParser parser) {
        if (domain != null && parser != null) {
            PARSER_MAP.put(domain.toLowerCase(), parser);
        }
    }

    public static void setThreadPoolSize(int size) {
        if (size > 0) {
            threadPoolSize = size;
            initExecutors();
        }
    }

    public static void setCacheMaxSize(int size) {
        if (size > 0) cacheMaxSize = size;
    }

    public static void clearCache() {
        URL_CACHE.clear();
    }

    public static void shutdown() {
        shutdownExecutors();
        if (staticLogger != null) {
            staticLogger.close();
            staticLogger = null;
        }
        // Очищаем универсальный парсер
        for (SiteParser parser : PARSER_MAP.values()) {
            if (parser instanceof UnifiedSiteParser) {
                ((UnifiedSiteParser) parser).cleanup();
            }
        }
        PARSER_MAP.clear();
    }

    private static boolean isEmpty(String s) {
        return s == null || s.isEmpty();
    }

    // ==================== ВНУТРЕННИЕ КЛАССЫ ====================

    public static class ResolutionResult {
        public static final int TYPE_DIRECT_URL = 1;
        public static final int TYPE_PAGE_WRAPPER = 2;
        public static final int TYPE_HLS_STREAM = 3;
        public static final int TYPE_UNKNOWN = 0;

        public final int type;
        public final String url;
        public final String sourceName;

        private ResolutionResult(int type, String url, String sourceName) {
            this.type = type;
            this.url = url;
            this.sourceName = sourceName;
        }

        public static ResolutionResult direct(String url, String sourceName) {
            return new ResolutionResult(TYPE_DIRECT_URL, url, sourceName);
        }

        public static ResolutionResult wrapper(String url, String sourceName) {
            return new ResolutionResult(TYPE_PAGE_WRAPPER, url, sourceName);
        }

        public static ResolutionResult hls(String url, String sourceName) {
            return new ResolutionResult(TYPE_HLS_STREAM, url, sourceName);
        }

        public boolean isDirectFile() {
            return type == TYPE_DIRECT_URL;
        }

        public boolean isPageWrapper() {
            return type == TYPE_PAGE_WRAPPER;
        }

        public boolean isHls() {
            return type == TYPE_HLS_STREAM;
        }
    }

    public interface ResolutionCallback {
        void onResult(ResolutionResult result);
    }
}