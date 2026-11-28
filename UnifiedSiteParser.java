package com.my.rnbarsic;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Универсальный парсер для всех поддерживаемых сайтов.
 * Объединяет функциональность DzenParser, MailCloudParser, VkVideoParser, YandexVideoParser.
 */
public class UnifiedSiteParser implements SiteParser {

    private static final String TAG = "UnifiedSiteParser";
    private static final int JSOUP_TIMEOUT = 10000;
    private static final int WEBVIEW_TIMEOUT = 30000;
    private static final int WEBVIEW_JS_DELAY_MS = 5000;
    private static final int CACHE_TTL_MS = 10 * 60 * 1000;
    private static final int MAX_CONCURRENT_WEBVIEWS = 2;
    private static final int CONNECT_TIMEOUT_SEC = 15;
    private static final int READ_TIMEOUT_SEC = 15;
    private static final int HLS_TIMEOUT_SEC = 60;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final OkHttpClient okHttpClient = new OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SEC, TimeUnit.SECONDS)
            .build();
    private final Semaphore webViewSemaphore = new Semaphore(MAX_CONCURRENT_WEBVIEWS);
    private final ConcurrentHashMap<String, CacheEntry> resultCache = new ConcurrentHashMap<>();
    private final Map<String, SiteConfig> siteConfigs = new HashMap<>();

    private ParserLogger logger;
    private UnifiedJSInterface unifiedJsInterface;
    private HlsDownloader hlsDownloader;
    private volatile String interceptedVideoUrl = null;
    private File logFile;
    private Context appContext;

    // ==================== КОНФИГУРАЦИЯ САЙТОВ ====================

    private static class SiteConfig {
        final String name;
        final String[] trustedDomains;
        final Pattern[] videoIdPatterns;
        final Pattern[] videoUrlPatterns;
        final String apiUrlTemplate;
        final boolean supportsApi;
        final boolean supportsHls;
        final boolean needsWebView;

        SiteConfig(String name, String[] trustedDomains, Pattern[] videoIdPatterns,
                   Pattern[] videoUrlPatterns, String apiUrlTemplate,
                   boolean supportsApi, boolean supportsHls, boolean needsWebView) {
            this.name = name;
            this.trustedDomains = trustedDomains;
            this.videoIdPatterns = videoIdPatterns;
            this.videoUrlPatterns = videoUrlPatterns;
            this.apiUrlTemplate = apiUrlTemplate;
            this.supportsApi = supportsApi;
            this.supportsHls = supportsHls;
            this.needsWebView = needsWebView;
        }
    }

    // ==================== КЭШ ====================

    private static class CacheEntry {
        final String url;
        final long timestamp;
        CacheEntry(String url) {
            this.url = url;
            this.timestamp = System.currentTimeMillis();
        }
        boolean isExpired() {
            return System.currentTimeMillis() - timestamp > CACHE_TTL_MS;
        }
    }

    // ==================== КОНСТРУКТОР ====================

    public UnifiedSiteParser() {
        initSiteConfigs();
    }

    private void initSiteConfigs() {
        // Дзен
        siteConfigs.put("dzen.ru", new SiteConfig(
                "Дзен",
                new String[]{"dzen.ru", "yandex.ru", "vk.com", "mail.ru"},
                new Pattern[]{},
                new Pattern[]{
                        Pattern.compile("https?://[^\\s\"']+\\.(mp4|m3u8|ts)[^\\s\"']*")
                },
                null,
                false,
                true,
                true
        ));

        // Mail.ru Облако
        siteConfigs.put("cloud.mail.ru", new SiteConfig(
                "Mail.ru Облако",
                new String[]{"cloud.mail.ru", "my.mail.ru", "video.mail.ru", "mail.ru"},
                new Pattern[]{
                        Pattern.compile("cloud\\.mail\\.ru/public/([a-zA-Z0-9]+)(?:/([a-zA-Z0-9]+))?")
                },
                new Pattern[]{
                        Pattern.compile("\"url\"\\s*:\\s*\"(https?://[^\"]+)\"")
                },
                "https://cloud.mail.ru/api/v2/file/download?weblink=%s",
                true,
                false,
                false
        ));

        // VK Видео
        siteConfigs.put("vk.com", new SiteConfig(
                "VK Видео",
                new String[]{"vk.com", "m.vk.com", "dzen.ru", "yandex.ru", "mail.ru"},
                new Pattern[]{
                        Pattern.compile("video-?(\\d+)_(\\d+)"),
                        Pattern.compile("[?&]oid=(-?\\d+)[?&]id=(\\d+)"),
                        Pattern.compile("(\\d+)_(\\d+)")
                },
                new Pattern[]{
                        Pattern.compile("https?://[^\\s\"']+\\.mp4[^\\s\"']*")
                },
                "https://api.vk.com/method/video.get?owner_id=%s&videos=%s_%s&access_token=1&v=5.131",
                true,
                true,
                true
        ));

        // Яндекс.Видео
        siteConfigs.put("yandex.ru", new SiteConfig(
                "Яндекс.Видео",
                new String[]{"yandex.ru", "ya.ru"},
                new Pattern[]{
                        Pattern.compile("/preview/(\\d+)")
                },
                new Pattern[]{
                        Pattern.compile("https?://[^\\s\"']+\\.(mp4|m3u8)[^\\s\"']*"),
                        Pattern.compile("\"url\"\\s*:\\s*\"([^\"]+\\.mp4[^\"]*)\"")
                },
                "https://yandex.ru/video/touch/api/v1/content?id=%s",
                true,
                true,
                true
        ));

        // VK (m.vk.com)
        siteConfigs.put("m.vk.com", siteConfigs.get("vk.com"));

        // Mail.ru (общий)
        siteConfigs.put("mail.ru", siteConfigs.get("cloud.mail.ru"));
        siteConfigs.put("my.mail.ru", siteConfigs.get("cloud.mail.ru"));
        siteConfigs.put("video.mail.ru", siteConfigs.get("cloud.mail.ru"));
    }

    // ==================== ИНИЦИАЛИЗАЦИЯ ====================

    private void initLogger(Context context) {
        if (logger == null && context != null) {
            appContext = context.getApplicationContext();
            logger = new ParserLogger(appContext, TAG);
            logger.log("UnifiedSiteParser initialized");
        }
    }

    private void initUnifiedJsInterface(Context context) {
        if (unifiedJsInterface == null && context != null) {
            unifiedJsInterface = new UnifiedJSInterface(null, context);
            unifiedJsInterface.setTrustedDomains(new String[]{
                    "dzen.ru", "yandex.ru", "vk.com", "m.vk.com",
                    "cloud.mail.ru", "my.mail.ru", "video.mail.ru", "mail.ru"
            });
            if (logger != null) logger.log("UnifiedJSInterface initialized");
        }
    }

    private void initLogFile(Context context) {
        if (context == null || logFile != null) return;
        try {
            File dir = new File(context.getFilesDir(), "parser_logs");
            if (!dir.exists()) dir.mkdirs();
            logFile = new File(dir, "unified_parser_log.txt");
            if (!logFile.exists()) logFile.createNewFile();
            try (FileWriter fw = new FileWriter(logFile, false)) {
                fw.write("=== UnifiedSiteParser log ===\n");
            }
            if (logger != null) logger.log("Log file created: " + logFile.getAbsolutePath());
        } catch (IOException e) {
            if (logger != null) logger.logError("Failed to create log file", e);
        }
    }

    private void logUrl(String url) {
        if (logFile != null) {
            try (FileWriter fw = new FileWriter(logFile, true)) {
                fw.write(System.currentTimeMillis() + " | " + url + "\n");
            } catch (IOException ignored) {}
        }
        if (logger != null) logger.log("URL: " + url);
    }

    // ==================== ОСНОВНЫЕ МЕТОДЫ ====================

    @Override
    public void extractMediaUrl(String pageUrl, Context context, MediaUrlCallback callback) {
        if (callback == null) return;
        initLogger(context);
        initUnifiedJsInterface(context);
        this.appContext = context.getApplicationContext();

        CacheEntry cached = resultCache.get(pageUrl);
        if (cached != null && !cached.isExpired()) {
            callback.onResult(cached.url);
            return;
        }

        new Thread(() -> {
            initLogFile(context);
            String result = syncExtractMediaUrl(pageUrl, context);
            if (result != null) {
                resultCache.put(pageUrl, new CacheEntry(result));
            }
            mainHandler.post(() -> callback.onResult(result));
        }).start();
    }

    @Override
    public void extractWithType(String pageUrl, Context context, MediaUrlRouter.ResolutionCallback callback) {
        if (callback == null) return;
        initLogger(context);

        new Thread(() -> {
            try {
                String result = syncExtractMediaUrl(pageUrl, context);
                SiteConfig config = getSiteConfig(pageUrl);

                if (result != null && !result.startsWith("URL_SHORTCUT:")) {
                    if (config != null && config.supportsHls && result.endsWith(".m3u8")) {
                        callback.onResult(MediaUrlRouter.ResolutionResult.hls(result, config.name));
                    } else if (result.endsWith(".mp4") || result.endsWith(".m3u8") ||
                               result.endsWith(".ts") || result.endsWith(".webm") ||
                               result.startsWith("http")) {
                        callback.onResult(MediaUrlRouter.ResolutionResult.direct(result,
                                config != null ? config.name : "Неизвестный источник"));
                    } else {
                        callback.onResult(MediaUrlRouter.ResolutionResult.wrapper(result,
                                config != null ? config.name : "Неизвестный источник"));
                    }
                } else {
                    String cleanUrl = (result != null && result.startsWith("URL_SHORTCUT:"))
                            ? result.substring("URL_SHORTCUT:".length())
                            : pageUrl;
                    callback.onResult(MediaUrlRouter.ResolutionResult.wrapper(cleanUrl,
                            config != null ? config.name : "Неизвестный источник"));
                }
            } catch (Exception e) {
                if (logger != null) logger.logException("extractWithType error", e);
                callback.onResult(MediaUrlRouter.ResolutionResult.wrapper(pageUrl, "Неизвестный источник"));
            }
        }).start();
    }

    // ==================== ОСНОВНАЯ ЛОГИКА ИЗВЛЕЧЕНИЯ ====================

    private String syncExtractMediaUrl(String pageUrl, Context context) {
        if (context == null || pageUrl == null || pageUrl.isEmpty()) {
            if (logger != null) logger.log("Invalid parameters");
            return "URL_SHORTCUT:" + pageUrl;
        }

        if (logger != null) logger.log("Starting extraction for: " + pageUrl);
        showToast(context, "🔍 Поиск медиа на " + getSiteName(pageUrl));

        // 1. Проверяем редиректы на другие источники
        String redirectUrl = checkForRedirect(pageUrl, context);
        if (redirectUrl != null && !redirectUrl.equals(pageUrl)) {
            showToast(context, "🔄 Перенаправление на: " + getSiteName(redirectUrl));
            return "REDIRECT:" + redirectUrl;
        }

        // 2. Получаем конфигурацию сайта
        SiteConfig config = getSiteConfig(pageUrl);
        if (config == null) {
            showToast(context, "⚠️ Неизвестный источник, используем прямой URL");
            return pageUrl;
        }

        // 3. Пробуем API (если поддерживается)
        if (config.supportsApi) {
            String apiUrl = tryApiExtraction(pageUrl, config);
            if (apiUrl != null && isValidMediaUrl(apiUrl)) {
                showToast(context, "✅ Найдено через API!");
                logUrl("API: " + apiUrl);
                return apiUrl;
            }
        }

        // 4. Пробуем Jsoup
        String jsoupUrl = tryJsoupExtraction(pageUrl, config);
        if (jsoupUrl != null && isValidMediaUrl(jsoupUrl)) {
            showToast(context, "✅ Найдено через HTML!");
            logUrl("Jsoup: " + jsoupUrl);
            return jsoupUrl;
        }

        // 5. Пробуем WebView (если нужно)
        if (config.needsWebView) {
            showToast(context, "🌐 Загрузка в WebView...");
            String webViewUrl = extractViaWebView(pageUrl, context);
            if (webViewUrl != null && isValidMediaUrl(webViewUrl)) {
                showToast(context, "🎬 Найдено через WebView!");
                logUrl("WebView: " + webViewUrl);
                return webViewUrl;
            }
        }

        // 6. Пробуем прямой fetch
        String directUrl = tryDirectFetch(pageUrl, config);
        if (directUrl != null && isValidMediaUrl(directUrl)) {
            showToast(context, "📡 Найдено прямым запросом!");
            logUrl("Direct: " + directUrl);
            return directUrl;
        }

        // 7. Не найдено — сохраняем как ссылку
        showToast(context, "⚠️ Медиа не найдено. Сохраняем ссылку.");
        return "URL_SHORTCUT:" + pageUrl;
    }

    // ==================== API ИЗВЛЕЧЕНИЕ ====================

    private String tryApiExtraction(String pageUrl, SiteConfig config) {
        if (config.apiUrlTemplate == null) return null;

        try {
            // Извлекаем ID
            String videoId = extractVideoId(pageUrl, config);
            if (videoId == null) return null;

            // Формируем API URL
            String apiUrl = String.format(config.apiUrlTemplate, videoId, videoId, videoId);
            if (apiUrl.contains("%s_%s")) {
                // Для VK нужны owner_id и video_id отдельно
                String[] ids = extractVideoIds(pageUrl, config);
                if (ids != null && ids.length >= 2) {
                    apiUrl = String.format(config.apiUrlTemplate, ids[0], ids[0], ids[1]);
                } else {
                    return null;
                }
            }

            // Выполняем запрос
            Request request = new Request.Builder()
                    .url(apiUrl)
                    .header("User-Agent", "Mozilla/5.0")
                    .header("Referer", pageUrl)
                    .build();

            try (Response response = okHttpClient.newCall(request).execute()) {
                if (!response.isSuccessful() || response.body() == null) return null;
                String json = response.body().string();

                // Извлекаем URL из JSON
                String extractedUrl = extractUrlFromJson(json, config);
                if (extractedUrl != null) {
                    return extractedUrl;
                }
            }
        } catch (Exception e) {
            if (logger != null) logger.logError("API extraction failed for " + config.name, e);
        }
        return null;
    }

    private String extractVideoId(String url, SiteConfig config) {
        if (config.videoIdPatterns == null) return null;
        for (Pattern pattern : config.videoIdPatterns) {
            Matcher matcher = pattern.matcher(url);
            if (matcher.find()) {
                return matcher.group(1);
            }
        }
        return null;
    }

    private String[] extractVideoIds(String url, SiteConfig config) {
        if (config.videoIdPatterns == null) return null;
        for (Pattern pattern : config.videoIdPatterns) {
            Matcher matcher = pattern.matcher(url);
            if (matcher.find()) {
                String[] ids = new String[matcher.groupCount()];
                for (int i = 1; i <= matcher.groupCount(); i++) {
                    ids[i - 1] = matcher.group(i);
                }
                return ids;
            }
        }
        return null;
    }

    private String extractUrlFromJson(String json, SiteConfig config) {
        if (json == null) return null;

        // Ищем URL в JSON
        for (Pattern pattern : config.videoUrlPatterns) {
            Matcher matcher = pattern.matcher(json);
            if (matcher.find()) {
                String url = matcher.group(1);
                if (url != null && url.startsWith("http")) {
                    url = url.replace("\\u002F", "/");
                    if (url.startsWith("http://")) url = url.replace("http://", "https://");
                    return url;
                }
            }
        }

        // Специфичная для VK обработка
        if (json.contains("mp4_")) {
            String[] qualities = {"1080", "720", "480", "360", "240", "144"};
            for (String quality : qualities) {
                Pattern p = Pattern.compile("\"mp4_" + quality + "\"\\s*:\\s*\"([^\"]+)\"");
                Matcher m = p.matcher(json);
                if (m.find()) {
                    String url = m.group(1).replace("\\u002F", "/");
                    if (url.startsWith("http://")) url = url.replace("http://", "https://");
                    if (url.startsWith("https://")) return url;
                }
            }
        }

        return null;
    }

    // ==================== JSOUP ИЗВЛЕЧЕНИЕ ====================

    private String tryJsoupExtraction(String pageUrl, SiteConfig config) {
        try {
            Document doc = Jsoup.connect(pageUrl)
                    .userAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    .header("Referer", pageUrl)
                    .timeout(JSOUP_TIMEOUT)
                    .get();

            // 1. JSON-LD
            Element jsonLd = doc.selectFirst("script[type=\"application/ld+json\"]");
            if (jsonLd != null) {
                String url = extractUrlFromJson(jsonLd.html(), config);
                if (url != null && url.startsWith("http")) return url;
            }

            // 2. video source
            Element videoSource = doc.selectFirst("video source");
            if (videoSource != null) {
                String src = videoSource.attr("src");
                if (src != null && !src.isEmpty() && src.startsWith("http")) {
                    return src;
                }
            }

            // 3. Регулярные выражения из конфигурации
            String html = doc.html();
            for (Pattern pattern : config.videoUrlPatterns) {
                Matcher matcher = pattern.matcher(html);
                if (matcher.find()) {
                    String found = matcher.group(1);
                    if (found != null && found.startsWith("http")) {
                        return found;
                    }
                    found = matcher.group();
                    if (found != null && found.startsWith("http")) {
                        return found;
                    }
                }
            }

            // 4. Дополнительные теги
            Element video = doc.selectFirst("video");
            if (video != null) {
                String src = video.attr("src");
                if (src != null && !src.isEmpty() && src.startsWith("http")) {
                    return src;
                }
                Element source = video.selectFirst("source");
                if (source != null) {
                    String src2 = source.attr("src");
                    if (src2 != null && !src2.isEmpty() && src2.startsWith("http")) {
                        return src2;
                    }
                }
            }

            // 5. Ссылки на файлы
            Elements links = doc.select("a[href]");
            for (Element link : links) {
                String href = link.attr("href");
                if (href != null && (href.endsWith(".mp4") || href.endsWith(".m3u8") ||
                        href.endsWith(".ts") || href.endsWith(".webm"))) {
                    if (href.startsWith("http")) return href;
                }
            }

        } catch (IOException e) {
            if (logger != null) logger.logError("Jsoup fetch failed for " + pageUrl, e);
        }
        return null;
    }

    // ==================== WEBVIEW ИЗВЛЕЧЕНИЕ ====================

    private String extractViaWebView(String pageUrl, Context context) {
        try {
            webViewSemaphore.acquire();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }

        interceptedVideoUrl = null;

        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<String> resultRef = new AtomicReference<>(null);
        final AtomicBoolean resultSet = new AtomicBoolean(false);
        final Context appContext = context.getApplicationContext();

        mainHandler.post(() -> {
            WebView webView = null;
            try {
                webView = new WebView(appContext);
                webView.getSettings().setJavaScriptEnabled(true);
                webView.getSettings().setDomStorageEnabled(true);

                CookieManager cookieManager = CookieManager.getInstance();
                cookieManager.setAcceptCookie(true);
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
                    cookieManager.setAcceptThirdPartyCookies(webView, true);
                }

                if (unifiedJsInterface != null) {
                    webView.addJavascriptInterface(unifiedJsInterface, "Android");
                }

                webView.setWebViewClient(new WebViewClient() {
                    @Override
                    public boolean shouldOverrideUrlLoading(WebView view, String url) {
                        if (isValidMediaUrl(url) && resultSet.compareAndSet(false, true)) {
                            logUrl("WebView override: " + url);
                            resultRef.set(url);
                            latch.countDown();
                            destroyWebView(view);
                            return true;
                        }
                        return false;
                    }

                    @Override
                    public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                        String url = request.getUrl().toString();
                        if (isValidMediaUrl(url) && resultSet.compareAndSet(false, true)) {
                            logUrl("WebView intercept: " + url);
                            resultRef.set(url);
                            latch.countDown();
                            destroyWebView(view);
                            return new WebResourceResponse("text/plain", "utf-8", null);
                        }
                        return super.shouldInterceptRequest(view, request);
                    }

                    @Override
                    public void onPageFinished(WebView view, String url) {
                        view.postDelayed(() -> {
                            if (resultSet.compareAndSet(false, true)) {
                                if (resultRef.get() == null && interceptedVideoUrl != null) {
                                    resultRef.set(interceptedVideoUrl);
                                }
                                latch.countDown();
                            }
                            destroyWebView(view);
                        }, WEBVIEW_JS_DELAY_MS);
                    }

                    @Override
                    public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                        if (logger != null) logger.logError("WebView error: " + errorCode + " - " + description, null);
                        if (resultSet.compareAndSet(false, true)) {
                            resultRef.set("URL_SHORTCUT:" + pageUrl);
                            latch.countDown();
                        }
                        destroyWebView(view);
                    }
                });

                webView.loadUrl(pageUrl);
                if (logger != null) logger.log("WebView loading: " + pageUrl);

            } catch (Exception e) {
                if (logger != null) logger.logException("WebView init error", e);
                if (webView != null) destroyWebView(webView);
                if (resultSet.compareAndSet(false, true)) {
                    resultRef.set("URL_SHORTCUT:" + pageUrl);
                    latch.countDown();
                }
            }
        });

        try {
            boolean finished = latch.await(WEBVIEW_TIMEOUT, TimeUnit.MILLISECONDS);
            if (logger != null) logger.log("WebView latch finished=" + finished + ", result=" + resultRef.get());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (logger != null) logger.logError("WebView interrupted", e);
        } finally {
            webViewSemaphore.release();
        }

        return resultRef.get();
    }

    private void destroyWebView(WebView webView) {
        if (webView == null) return;
        try {
            webView.stopLoading();
            webView.clearCache(true);
            webView.clearHistory();
            webView.removeAllViews();
            if (webView.getParent() instanceof android.view.ViewGroup) {
                ((android.view.ViewGroup) webView.getParent()).removeView(webView);
            }
            webView.destroy();
            if (logger != null) logger.log("WebView destroyed");
        } catch (Exception e) {
            if (logger != null) logger.logError("Error destroying WebView", e);
        }
    }

    // ==================== ПРЯМОЙ FETCH ====================

    private String tryDirectFetch(String pageUrl, SiteConfig config) {
        try {
            Request.Builder builder = new Request.Builder()
                    .url(pageUrl)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36")
                    .header("Referer", pageUrl);

            Request request = builder.build();
            try (Response response = okHttpClient.newCall(request).execute()) {
                if (!response.isSuccessful()) return null;
                String html = response.body() != null ? response.body().string() : "";

                for (Pattern pattern : config.videoUrlPatterns) {
                    Matcher matcher = pattern.matcher(html);
                    if (matcher.find()) {
                        String found = matcher.group(1);
                        if (found != null && found.startsWith("http")) {
                            return found;
                        }
                        found = matcher.group();
                        if (found != null && found.startsWith("http")) {
                            return found;
                        }
                    }
                }
            }
        } catch (Exception e) {
            if (logger != null) logger.logError("Direct fetch error", e);
        }
        return null;
    }

    // ==================== ПРОВЕРКА РЕДИРЕКТОВ ====================

    private String checkForRedirect(String pageUrl, Context context) {
        try {
            // Проверяем через HEAD запрос
            Request headRequest = new Request.Builder()
                    .url(pageUrl)
                    .head()
                    .build();
            try (Response response = okHttpClient.newCall(headRequest).execute()) {
                String finalUrl = response.request().url().toString();
                if (!finalUrl.equals(pageUrl)) {
                    String targetSource = getSiteName(finalUrl);
                    String currentSource = getSiteName(pageUrl);
                    if (!targetSource.equals(currentSource) && !targetSource.equals("Неизвестный источник")) {
                        showToast(context, "🔄 Редирект на " + targetSource);
                        return finalUrl;
                    }
                }
            }

            // Проверяем через Jsoup (meta refresh, iframe)
            Document doc = Jsoup.connect(pageUrl)
                    .userAgent("Mozilla/5.0")
                    .timeout(8000)
                    .get();

            // Meta refresh
            Element metaRedirect = doc.selectFirst("meta[http-equiv=\"refresh\"]");
            if (metaRedirect != null) {
                String content = metaRedirect.attr("content");
                Pattern p = Pattern.compile("url=(.+)", Pattern.CASE_INSENSITIVE);
                Matcher m = p.matcher(content);
                if (m.find()) {
                    String redirectUrl = normalizeUrl(m.group(1));
                    String targetSource = getSiteName(redirectUrl);
                    String currentSource = getSiteName(pageUrl);
                    if (!targetSource.equals(currentSource) && !targetSource.equals("Неизвестный источник")) {
                        showToast(context, "🔄 Мета-редирект на " + targetSource);
                        return redirectUrl;
                    }
                }
            }

            // Iframe
            Elements iframes = doc.select("iframe[src]");
            for (Element iframe : iframes) {
                String src = iframe.attr("src");
                src = normalizeUrl(src);
                String targetSource = getSiteName(src);
                String currentSource = getSiteName(pageUrl);
                if (!targetSource.equals(currentSource) && !targetSource.equals("Неизвестный источник")) {
                    if (src.contains("/video/") || src.contains("/embed") || src.contains("/watch")) {
                        showToast(context, "🔄 Iframe на " + targetSource);
                        return src;
                    }
                }
            }

        } catch (Exception e) {
            if (logger != null) logger.logError("Redirect check failed", e);
        }
        return null;
    }

    // ==================== ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ ====================

    private SiteConfig getSiteConfig(String url) {
        if (url == null) return null;
        String domain = getDomain(url);
        if (domain == null) return null;

        // Проверяем точное совпадение
        if (siteConfigs.containsKey(domain)) {
            return siteConfigs.get(domain);
        }

        // Проверяем частичное совпадение
        for (Map.Entry<String, SiteConfig> entry : siteConfigs.entrySet()) {
            if (domain.contains(entry.getKey()) || entry.getKey().contains(domain)) {
                return entry.getValue();
            }
        }

        // Для m.vk.com используем конфиг vk.com
        if (domain.contains("vk.com")) {
            return siteConfigs.get("vk.com");
        }

        return null;
    }

    private String getDomain(String url) {
        try {
            android.net.Uri uri = android.net.Uri.parse(url);
            String host = uri.getHost();
            if (host == null) return null;
            return host.replaceFirst("^www\\.", "").toLowerCase();
        } catch (Exception e) {
            return null;
        }
    }

    private String getSiteName(String url) {
        if (url == null) return "Неизвестный источник";
        SiteConfig config = getSiteConfig(url);
        return config != null ? config.name : "Неизвестный источник";
    }

    private String normalizeUrl(String url) {
        if (url == null) return null;
        url = url.trim();
        if (url.startsWith("//")) url = "https:" + url;
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            url = "https://" + url;
        }
        return url;
    }

    private boolean isValidMediaUrl(String url) {
        if (url == null) return false;
        String lower = url.toLowerCase();
        return lower.startsWith("http") &&
                (lower.endsWith(".mp4") || lower.endsWith(".m3u8") ||
                 lower.endsWith(".ts") || lower.endsWith(".webm") ||
                 lower.endsWith(".mkv") || lower.endsWith(".avi") ||
                 lower.contains("/get_video") || lower.contains("/media/") ||
                 lower.contains("/stream/") || lower.contains("/hls/") ||
                 lower.contains("/playlist.m3u8") || lower.contains("/video/"));
    }

    private void showToast(Context context, String message) {
        if (context == null) return;
        mainHandler.post(() -> {
            try {
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                if (logger != null) logger.logError("Failed to show toast", e);
            }
        });
    }

    // ==================== HLS ОБРАБОТКА ====================

    private String handleHls(String m3u8Url, Context context) {
        if (m3u8Url == null || context == null) return null;
        if (hlsDownloader == null) {
            hlsDownloader = new HlsDownloader(context);
        }

        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<String> resultPath = new AtomicReference<>(null);

        hlsDownloader.setCallback(new HlsDownloader.HlsCallback() {
            @Override
            public void onStart() {
                showToast(context, "⏳ Загрузка HLS начата...");
            }

            @Override
            public void onProgress(int percent) {}

            @Override
            public void onSuccess(File outputFile) {
                resultPath.set(outputFile.getAbsolutePath());
                latch.countDown();
                showToast(context, "✅ Видео успешно сохранено!");
            }

            @Override
            public void onError(String error) {
                latch.countDown();
                showToast(context, "❌ Ошибка: " + error);
            }
        });

        hlsDownloader.downloadAndConvert(m3u8Url, "video_" + System.currentTimeMillis());

        try {
            latch.await(HLS_TIMEOUT_SEC, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        return resultPath.get();
    }

    // ==================== ОЧИСТКА ====================

    public void cleanup() {
        if (hlsDownloader != null) {
            hlsDownloader.cancel();
            hlsDownloader = null;
        }
        if (logger != null) {
            logger.close();
            logger = null;
        }
    }
}