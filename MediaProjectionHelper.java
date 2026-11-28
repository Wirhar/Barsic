package com.my.rnbarsic;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.ImageReader;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import android.webkit.WebView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Использование MediaProjection API для подмены камеры
 * Требует запроса разрешения у пользователя
 */
public class MediaProjectionHelper {

    private static final String TAG = "MediaProjectionHelper";
    private static final int REQUEST_CODE_MEDIA_PROJECTION = 1001;

    private final Activity activity;
    private final WebView webView;
    private final ParserLogger logger;
    private final Handler mainHandler;

    private MediaProjectionManager projectionManager;
    private MediaProjection mediaProjection;
    private VirtualDisplay virtualDisplay;
    private MediaRecorder mediaRecorder;
    private ImageReader imageReader;

    private boolean isActive = false;
    private String selectedFilePath = null;
    private boolean isVideo = false;

    public interface MediaProjectionCallback {
        void onStarted();
        void onStopped();
        void onError(String error);
    }

    private MediaProjectionCallback callback;

    public MediaProjectionHelper(Activity activity, WebView webView) {
        this.activity = activity;
        this.webView = webView;
        this.logger = new ParserLogger(activity, TAG);
        this.mainHandler = new Handler(Looper.getMainLooper());
        this.projectionManager = (MediaProjectionManager) activity.getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        logger.log("MediaProjectionHelper initialized");
    }

    public void setCallback(MediaProjectionCallback callback) {
        this.callback = callback;
    }

    /**
     * Запускает медиа-проекцию для подмены камеры
     */
    public void startProjection(String filePath, boolean isVideo) {
        logger.log("startProjection: " + filePath + ", isVideo=" + isVideo);

        if (projectionManager == null) {
            if (callback != null) callback.onError("MediaProjection не поддерживается");
            return;
        }

        this.selectedFilePath = filePath;
        this.isVideo = isVideo;

        // Запрашиваем разрешение на запись экрана
        Intent intent = projectionManager.createScreenCaptureIntent();
        activity.startActivityForResult(intent, REQUEST_CODE_MEDIA_PROJECTION);
    }

    /**
     * Обрабатывает результат запроса разрешения
     */
    public boolean handleActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_CODE_MEDIA_PROJECTION) {
            return false;
        }

        if (resultCode != Activity.RESULT_OK) {
            if (callback != null) callback.onError("Разрешение на запись экрана не получено");
            return false;
        }

        logger.log("MediaProjection permission granted");
        startProjectionInternal(data);
        return true;
    }

    /**
     * Запускает проекцию после получения разрешения
     */
    private void startProjectionInternal(Intent data) {
        try {
            // Создаём MediaProjection
            mediaProjection = projectionManager.getMediaProjection(Activity.RESULT_OK, data);

            // Получаем размеры экрана
            WindowManager windowManager = (WindowManager) activity.getSystemService(Context.WINDOW_SERVICE);
            DisplayMetrics metrics = new DisplayMetrics();
            windowManager.getDefaultDisplay().getMetrics(metrics);

            int width = metrics.widthPixels;
            int height = metrics.heightPixels;
            int dpi = metrics.densityDpi;

            logger.log("Screen size: " + width + "x" + height + ", dpi: " + dpi);

            // Создаём ImageReader для захвата кадров
            imageReader = ImageReader.newInstance(width, height, android.graphics.ImageFormat.RGB_565, 2);

            // Создаём VirtualDisplay
            virtualDisplay = mediaProjection.createVirtualDisplay(
                    "CameraReplacement",
                    width, height, dpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    imageReader.getSurface(),
                    null, null
            );

            // Внедряем JavaScript для подмены getUserMedia
            injectMediaProjectionReplacement();

            isActive = true;
            if (callback != null) callback.onStarted();

            Toast.makeText(activity, "📱 MediaProjection активна", Toast.LENGTH_LONG).show();

        } catch (Exception e) {
            logger.logError("Error starting MediaProjection", e);
            if (callback != null) callback.onError(e.getMessage());
        }
    }

    /**
     * Внедряет JavaScript для использования медиа-проекции
     */
    private void injectMediaProjectionReplacement() {
        if (webView == null) {
            logger.log("WebView is null");
            return;
        }

        String jsCode = "javascript:(function() {" +
                "    console.log('[MediaProjection] Injecting replacement');" +
                "    " +
                "    // Сохраняем оригинальный getUserMedia" +
                "    if (navigator.mediaDevices && navigator.mediaDevices.getUserMedia && !window.__originalGetUserMedia) {" +
                "        window.__originalGetUserMedia = navigator.mediaDevices.getUserMedia.bind(navigator.mediaDevices);" +
                "    }" +
                "    " +
                "    window.__mediaProjectionActive = true;" +
                "    " +
                "    // Создаём Canvas для отображения" +
                "    var canvas = document.createElement('canvas');" +
                "    canvas.width = 640;" +
                "    canvas.height = 480;" +
                "    var ctx = canvas.getContext('2d');" +
                "    " +
                "    // Рисуем информацию" +
                "    function drawFrame() {" +
                "        var gradient = ctx.createLinearGradient(0, 0, canvas.width, canvas.height);" +
                "        gradient.addColorStop(0, '#1a237e');" +
                "        gradient.addColorStop(0.5, '#0d47a1');" +
                "        gradient.addColorStop(1, '#000000');" +
                "        ctx.fillStyle = gradient;" +
                "        ctx.fillRect(0, 0, canvas.width, canvas.height);" +
                "        " +
                "        ctx.font = '60px sans-serif';" +
                "        ctx.textAlign = 'center';" +
                "        ctx.textBaseline = 'middle';" +
                "        ctx.fillStyle = 'rgba(255,255,255,0.9)';" +
                "        ctx.fillText('📱', canvas.width/2, canvas.height/2 - 30);" +
                "        " +
                "        ctx.font = 'bold 24px sans-serif';" +
                "        ctx.fillStyle = 'rgba(255,255,255,0.8)';" +
                "        ctx.fillText('MediaProjection', canvas.width/2, canvas.height/2 + 40);" +
                "        " +
                "        ctx.font = '16px sans-serif';" +
                "        ctx.fillStyle = 'rgba(255,255,255,0.4)';" +
                "        ctx.fillText('Камера подменена', canvas.width/2, canvas.height/2 + 80);" +
                "    }" +
                "    " +
                "    function animate() {" +
                "        drawFrame();" +
                "        if (window.__mediaProjectionActive) {" +
                "            requestAnimationFrame(animate);" +
                "        }" +
                "    }" +
                "    animate();" +
                "    " +
                "    // Перехватываем getUserMedia" +
                "    navigator.mediaDevices.getUserMedia = function(constraints) {" +
                "        console.log('[MediaProjection] getUserMedia intercepted');" +
                "        if (constraints.video) {" +
                "            console.log('[MediaProjection] Returning canvas stream');" +
                "            return Promise.resolve(canvas.captureStream(30));" +
                "        }" +
                "        if (window.__originalGetUserMedia) {" +
                "            return window.__originalGetUserMedia(constraints);" +
                "        }" +
                "        return Promise.reject(new Error('getUserMedia not available'));" +
                "    };" +
                "    " +
                "    // Компактный индикатор" +
                "    var indicator = document.createElement('div');" +
                "    indicator.style.cssText = 'position:fixed;top:10px;right:10px;" +
                "        background:rgba(26,35,126,0.85);color:#88ccff;padding:6px 12px;" +
                "        border-radius:20px;z-index:999999;font-family:sans-serif;" +
                "        font-size:11px;border:1px solid rgba(66,133,244,0.3);';" +
                "    indicator.textContent = '📱 Проекция';" +
                "    document.body.appendChild(indicator);" +
                "    " +
                "    console.log('[MediaProjection] Injection complete');" +
                "})();";

        webView.post(() -> {
            try {
                webView.evaluateJavascript(jsCode, null);
                logger.log("MediaProjection replacement injected");
            } catch (Exception e) {
                logger.logError("Error injecting MediaProjection", e);
            }
        });
    }

    /**
     * Останавливает медиа-проекцию
     */
    public void stopProjection() {
        logger.log("stopProjection called");

        if (!isActive) {
            Toast.makeText(activity, "Проекция не активна", Toast.LENGTH_SHORT).show();
            return;
        }

        isActive = false;

        // Останавливаем VirtualDisplay
        if (virtualDisplay != null) {
            virtualDisplay.release();
            virtualDisplay = null;
        }

        // Останавливаем MediaProjection
        if (mediaProjection != null) {
            mediaProjection.stop();
            mediaProjection = null;
        }

        // Освобождаем ImageReader
        if (imageReader != null) {
            imageReader.close();
            imageReader = null;
        }

        // Восстанавливаем getUserMedia через JS
        String jsCode = "javascript:(function() {" +
                "    console.log('[MediaProjection] Stopping');" +
                "    window.__mediaProjectionActive = false;" +
                "    if (window.__originalGetUserMedia) {" +
                "        navigator.mediaDevices.getUserMedia = window.__originalGetUserMedia;" +
                "        delete window.__originalGetUserMedia;" +
                "    }" +
                "    var indicator = document.querySelector('[style*=\"MediaProjection\"]');" +
                "    if (indicator) indicator.remove();" +
                "})();";

        webView.post(() -> {
            try {
                webView.evaluateJavascript(jsCode, null);
                Toast.makeText(activity, "✅ Проекция остановлена", Toast.LENGTH_SHORT).show();
                logger.log("MediaProjection stopped");
                if (callback != null) callback.onStopped();
            } catch (Exception e) {
                logger.logError("Error stopping MediaProjection", e);
            }
        });
    }

    public boolean isActive() {
        return isActive;
    }
}