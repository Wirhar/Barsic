package com.my.rnbarsic;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.webkit.WebView;

import libcore.util.NonNull;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class SmartNetworkOptimizer {

    private static final String TEST_URL = "https://www.google.com/favicon.ico";
    private static final int TEST_TIMEOUT_MS = 5000;
    private static final int GOOD_SPEED_THRESHOLD_KBPS = 500;
    private static final int MAX_INJECT_RETRIES = 3;
    private static final int INITIAL_RETRY_DELAY_MS = 800;

    private final Context context;
    private final WebView webView;
    private final ParserLogger logger;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private ConnectivityManager connectivityManager;
    private NetworkCallback networkCallback;
    private volatile boolean isSlowNetwork = false;
    private volatile int currentSpeedKbps = -1;
    private final AtomicBoolean isSmartModeEnabled = new AtomicBoolean(false);
    private final AtomicBoolean isDestroyed = new AtomicBoolean(false);
    private final AtomicBoolean isWebViewReady = new AtomicBoolean(false);

    public SmartNetworkOptimizer(WebView webView, Context context) {
        this.webView = webView;
        this.context = context.getApplicationContext();
        this.logger = new ParserLogger(context, "SmartNetworkOptimizer");
        this.connectivityManager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        logger.log("SmartNetworkOptimizer initialized");
    }

    public void setWebViewReady(boolean ready) {
        isWebViewReady.set(ready);
    }

    // ==================== АДАПТИВНАЯ ЗАГРУЗКА ====================
    public void startAdaptiveLoading() {
        if (isDestroyed.get()) return;
        measureNetworkSpeed();
        registerNetworkCallbackSafely();
        injectNetworkInfoWithRetry(0);
    }

    private void measureNetworkSpeed() {
        if (isDestroyed.get()) return;
        executor.submit(() -> {
            if (isDestroyed.get()) return;
            long start = System.currentTimeMillis();
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(TEST_URL).openConnection();
                conn.setConnectTimeout(TEST_TIMEOUT_MS);
                conn.setReadTimeout(TEST_TIMEOUT_MS);
                conn.setRequestMethod("GET");
                conn.connect();
                if (conn.getResponseCode() == HttpURLConnection.HTTP_OK) {
                    long contentLength = conn.getContentLength();
                    if (contentLength > 0) {
                        long duration = System.currentTimeMillis() - start;
                        if (duration > 0) {
                            double speedKbps = (contentLength * 8) / (double) duration;
                            currentSpeedKbps = (int) speedKbps;
                            isSlowNetwork = currentSpeedKbps < GOOD_SPEED_THRESHOLD_KBPS;
                            logger.log("Network speed: " + currentSpeedKbps + " kbps, slow=" + isSlowNetwork);
                        }
                    }
                }
                conn.disconnect();
            } catch (IOException e) {
                logger.logError("Speed measurement failed", e);
                isSlowNetwork = true;
            }
            mainHandler.post(() -> injectNetworkInfoWithRetry(0));
        });
    }

    private void registerNetworkCallbackSafely() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP || connectivityManager == null) {
            logger.log("Network callback not supported");
            return;
        }
        try {
            NetworkRequest request = new NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build();
            networkCallback = new NetworkCallback();
            connectivityManager.registerNetworkCallback(request, networkCallback);
            logger.log("Network callback registered");
        } catch (SecurityException | IllegalArgumentException e) {
            logger.logError("Failed to register network callback", e);
        } catch (Exception e) {
            logger.logError("Unexpected error registering network callback", e);
        }
    }

    private class NetworkCallback extends ConnectivityManager.NetworkCallback {
        @Override
        public void onCapabilitiesChanged(@NonNull Network network, @NonNull NetworkCapabilities caps) {
            measureNetworkSpeed();
        }
    }

    // ---------- ИНЪЕКЦИЯ С ПОВТОРАМИ ----------
    private void injectNetworkInfoWithRetry(int attempt) {
        if (isDestroyed.get() || webView == null || !isSmartModeEnabled.get()) {
            return;
        }
        if (attempt >= MAX_INJECT_RETRIES) {
            logger.log("Max retries reached for network info injection");
            return;
        }

        if (!isWebViewReady.get() || !isWebViewAlive()) {
            logger.log("WebView not ready, retry in " + (INITIAL_RETRY_DELAY_MS * (attempt + 1)) + "ms");
            mainHandler.postDelayed(() -> injectNetworkInfoWithRetry(attempt + 1),
                    INITIAL_RETRY_DELAY_MS * (attempt + 1));
            return;
        }

        try {
            final String js = "javascript:(function() {" +
                    "window.isSlowNetwork = " + isSlowNetwork + ";" +
                    "window.networkSpeedKbps = " + currentSpeedKbps + ";" +
                    "if (window.dispatchEvent) {" +
                    "   var event = new CustomEvent('networkQualityChanged', { detail: { isSlow: " + isSlowNetwork + ", speed: " + currentSpeedKbps + " } });" +
                    "   window.dispatchEvent(event);" +
                    "}" +
                    "})();";
            webView.post(() -> {
                if (!isDestroyed.get() && isWebViewAlive()) {
                    webView.evaluateJavascript(js, null);
                    logger.log("Injected network info: slow=" + isSlowNetwork + ", speed=" + currentSpeedKbps);
                }
            });
        } catch (Exception e) {
            logger.logError("Failed to inject network info (attempt " + attempt + ")", e);
            mainHandler.postDelayed(() -> injectNetworkInfoWithRetry(attempt + 1),
                    INITIAL_RETRY_DELAY_MS * (attempt + 1));
        }
    }

    // ==================== УМНАЯ ЗАГРУЗКА ИЗОБРАЖЕНИЙ ====================
    public void injectLazyImageLoader() {
        if (isDestroyed.get() || webView == null || !isSmartModeEnabled.get()) {
            return;
        }
        injectLazyLoaderWithRetry(0);
    }

    private void injectLazyLoaderWithRetry(int attempt) {
        if (isDestroyed.get() || webView == null || !isSmartModeEnabled.get()) {
            return;
        }
        if (attempt >= MAX_INJECT_RETRIES) {
            logger.log("Max retries reached for lazy loader injection");
            return;
        }

        if (!isWebViewReady.get() || !isWebViewAlive()) {
            logger.log("WebView not ready for lazy loader, retry in " + (INITIAL_RETRY_DELAY_MS * (attempt + 1)) + "ms");
            mainHandler.postDelayed(() -> injectLazyLoaderWithRetry(attempt + 1),
                    INITIAL_RETRY_DELAY_MS * (attempt + 1));
            return;
        }

        try {
            final String jsCode = "javascript:(function() {" +
                    "if (window.__lazyImagesInstalled) return;" +
                    "window.__lazyImagesInstalled = true;" +
                    "function isSlowNetwork() { return window.isSlowNetwork === true; }" +
                    "function getThumbnailUrl(originalUrl) {" +
                    "    return originalUrl + '?width=200&quality=30';" +
                    "}" +
                    "var observer = new MutationObserver(function(mutations) {" +
                    "    mutations.forEach(function(mutation) {" +
                    "        mutation.addedNodes.forEach(function(node) {" +
                    "            if (node.nodeType === 1 && node.tagName === 'IMG') {" +
                    "                replaceImage(node);" +
                    "            } else if (node.querySelectorAll) {" +
                    "                node.querySelectorAll('img').forEach(replaceImage);" +
                    "            }" +
                    "        });" +
                    "    });" +
                    "});" +
                    "function replaceImage(img) {" +
                    "    if (img.hasAttribute('data-lazy-processed')) return;" +
                    "    img.setAttribute('data-lazy-processed', 'true');" +
                    "    var originalSrc = img.src;" +
                    "    if (isSlowNetwork() && originalSrc && originalSrc.startsWith('http')) {" +
                    "        img.setAttribute('data-original-src', originalSrc);" +
                    "        img.src = getThumbnailUrl(originalSrc);" +
                    "        img.style.filter = 'blur(4px)';" +
                    "        img.style.transition = 'filter 0.3s';" +
                    "        img.addEventListener('click', function() {" +
                    "            if (img.src !== img.getAttribute('data-original-src')) {" +
                    "                img.src = img.getAttribute('data-original-src');" +
                    "                img.style.filter = 'none';" +
                    "            }" +
                    "        });" +
                    "    }" +
                    "}" +
                    "document.querySelectorAll('img').forEach(replaceImage);" +
                    "observer.observe(document.body, { childList: true, subtree: true });" +
                    "})();";
            webView.post(() -> {
                if (!isDestroyed.get() && isWebViewAlive()) {
                    webView.evaluateJavascript(jsCode, null);
                    logger.log("Lazy image loader injected");
                }
            });
        } catch (Exception e) {
            logger.logError("Failed to inject lazy loader (attempt " + attempt + ")", e);
            mainHandler.postDelayed(() -> injectLazyLoaderWithRetry(attempt + 1),
                    INITIAL_RETRY_DELAY_MS * (attempt + 1));
        }
    }

    // ---------- ПРОВЕРКА ЖИВОСТИ WEBVIEW ----------
    private boolean isWebViewAlive() {
        if (webView == null) return false;
        try {
            Context ctx = webView.getContext();
            if (ctx == null) return false;
            // Проверяем, не уничтожен ли WebView через getUrl() (выбросит исключение, если уничтожен)
            String url = webView.getUrl();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ==================== УПРАВЛЕНИЕ ====================
    public synchronized void enableSmartMode() {
        if (isDestroyed.get()) {
            logger.log("enableSmartMode: already destroyed");
            return;
        }
        
        // Отменяем все старые задачи
        mainHandler.removeCallbacksAndMessages(null);
        
        if (isSmartModeEnabled.getAndSet(true)) {
            logger.log("Smart mode already enabled, restarting");
        } else {
            logger.log("Smart mode enabled");
        }

        // Небольшая задержка перед запуском, чтобы WebView успел загрузиться
        mainHandler.postDelayed(() -> {
            if (!isDestroyed.get() && isSmartModeEnabled.get()) {
                startAdaptiveLoading();
                injectLazyImageLoader();
            }
        }, 300);
    }

    public synchronized void disableSmartMode() {
        // Отменяем все отложенные задачи
        mainHandler.removeCallbacksAndMessages(null);
        
        if (!isSmartModeEnabled.getAndSet(false)) {
            logger.log("Smart mode already disabled");
            return;
        }

        logger.log("Smart mode disabled");

        if (networkCallback != null && connectivityManager != null) {
            try {
                connectivityManager.unregisterNetworkCallback(networkCallback);
                networkCallback = null;
            } catch (Exception e) {
                logger.logError("Failed to unregister network callback", e);
            }
        }

        if (!executor.isShutdown()) {
            executor.shutdownNow();
        }
    }

    public boolean isSlowNetwork() {
        return isSlowNetwork;
    }

    public boolean isSmartModeActive() {
        return isSmartModeEnabled.get();
    }

    /**
     * Вызывать при уничтожении WebView или Activity
     */
    public synchronized void destroy() {
        isDestroyed.set(true);
        isSmartModeEnabled.set(false);
        mainHandler.removeCallbacksAndMessages(null);
        
        if (networkCallback != null && connectivityManager != null) {
            try {
                connectivityManager.unregisterNetworkCallback(networkCallback);
                networkCallback = null;
            } catch (Exception e) {
                // ignore
            }
        }
        
        if (!executor.isShutdown()) {
            executor.shutdownNow();
        }
        
        logger.log("SmartNetworkOptimizer destroyed");
    }
}