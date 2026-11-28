package com.my.rnbarsic;

import android.app.Activity;
import android.webkit.WebView;
import android.widget.Toast;

import java.io.File;

/**
 * Вариант 2: Подмена камеры через WebRTC (упрощённая версия) Использует JavaScript для эмуляции WebRTC без внешних зависимостей
 */
public class WebRTCReplacementHelper {

  private static final String TAG = "WebRTCReplacement";
  private final Activity activity;
  private final WebView webView;
  private final ParserLogger logger;

  private boolean isActive = false;
  private String selectedFilePath = null;
  private boolean isVideo = false;

  public interface WebRTCReplacementCallback {
    void onReplacementStarted(String filePath, boolean isVideo);

    void onReplacementStopped();

    void onError(String error);
  }

  private WebRTCReplacementCallback callback;

  public WebRTCReplacementHelper(Activity activity, WebView webView) {
    this.activity = activity;
    this.webView = webView;
    this.logger = new ParserLogger(activity, TAG);
    logger.log("WebRTCReplacementHelper initialized (simplified)");
  }

  public void setCallback(WebRTCReplacementCallback callback) {
    this.callback = callback;
  }

  /**
   * Запускает подмену с видеофайлом
   */
  public void startReplacementWithVideo(String filePath) {
    logger.log("startReplacementWithVideo: " + filePath);

    if (!new File(filePath).exists()) {
      if (callback != null)
        callback.onError("Файл не существует");
      return;
    }

    this.selectedFilePath = filePath;
    this.isVideo = true;

    // Внедряем WebRTC эмуляцию
    injectWebRTCReplacement(filePath, true);

    isActive = true;
    if (callback != null) {
      callback.onReplacementStarted(filePath, true);
    }

    activity.runOnUiThread(() -> {
      Toast.makeText(activity, "🔴 WebRTC подмена активна: " + new File(filePath).getName(),
          Toast.LENGTH_LONG).show();
    });
  }

  /**
   * Запускает подмену с изображением
   */
  public void startReplacementWithImage(String filePath) {
    logger.log("startReplacementWithImage: " + filePath);

    if (!new File(filePath).exists()) {
      if (callback != null)
        callback.onError("Файл не существует");
      return;
    }

    this.selectedFilePath = filePath;
    this.isVideo = false;

    // Внедряем WebRTC эмуляцию
    injectWebRTCReplacement(filePath, false);

    isActive = true;
    if (callback != null) {
      callback.onReplacementStarted(filePath, false);
    }

    activity.runOnUiThread(() -> {
      Toast.makeText(activity, "🔴 WebRTC подмена активна: " + new File(filePath).getName(),
          Toast.LENGTH_LONG).show();
    });
  }

  /**
   * Внедряет JavaScript для эмуляции WebRTC
   */
  private void injectWebRTCReplacement(String filePath, boolean isVideo) {
    if (webView == null) {
      logger.log("WebView is null, cannot inject");
      return;
    }

    logger.log("Injecting WebRTC replacement: " + filePath + ", isVideo=" + isVideo);

    String escapedPath = filePath.replace("\\", "\\\\").replace("'", "\\'").replace("\"", "\\\"");
    String fileName = new File(filePath).getName();

    String jsCode = "javascript:(function() {"
        + "    console.log('[WebRTCReplacement] Injecting WebRTC replacement');" + "    "
        + "    // Сохраняем оригинальный getUserMedia"
        + "    var originalGetUserMedia = navigator.mediaDevices.getUserMedia.bind(navigator.mediaDevices);"
        + "    " + "    // Флаг активности" + "    window.__webrtcReplacementActive = true;"
        + "    " + "    navigator.mediaDevices.getUserMedia = function(constraints) {"
        + "        console.log('[WebRTCReplacement] getUserMedia intercepted');"
        + "        if (constraints.video) {"
        + "            console.log('[WebRTCReplacement] Creating WebRTC stream');" + "            "
        + "            // Создаём Canvas для видео"
        + "            var canvas = document.createElement('canvas');"
        + "            canvas.width = 1280;" + "            canvas.height = 720;"
        + "            var ctx = canvas.getContext('2d');" + "            "
        + "            // Функция отрисовки кадра" + "            function drawFrame() {"
        + "                // Градиентный фон"
        + "                var gradient = ctx.createLinearGradient(0, 0, canvas.width, canvas.height);"
        + "                gradient.addColorStop(0, '#1a237e');"
        + "                gradient.addColorStop(0.5, '#0d47a1');"
        + "                gradient.addColorStop(1, '#000000');"
        + "                ctx.fillStyle = gradient;"
        + "                ctx.fillRect(0, 0, canvas.width, canvas.height);" + "                "
        + "                // Иконка WebRTC" + "                ctx.font = '80px sans-serif';"
        + "                ctx.textAlign = 'center';"
        + "                ctx.textBaseline = 'middle';"
        + "                ctx.fillStyle = 'rgba(66, 133, 244, 0.9)';"
        + "                ctx.fillText('🔴', canvas.width/2 - 60, canvas.height/2 - 40);"
        + "                " + "                // Текст"
        + "                ctx.font = 'bold 36px sans-serif';"
        + "                ctx.fillStyle = 'rgba(255,255,255,0.9)';"
        + "                ctx.fillText('WebRTC', canvas.width/2 + 60, canvas.height/2 - 40);"
        + "                " + "                ctx.font = '20px sans-serif';"
        + "                ctx.fillStyle = 'rgba(255,255,255,0.7)';"
        + "                ctx.fillText('Камера подменена', canvas.width/2, canvas.height/2 + 40);"
        + "                " + "                // Информация о файле"
        + "                ctx.font = '14px monospace';"
        + "                ctx.fillStyle = 'rgba(255,255,255,0.4)';"
        + "                ctx.fillText('📁 " + fileName
        + "', canvas.width/2, canvas.height/2 + 90);" + "                "
        + "                // Время" + "                var now = new Date();"
        + "                ctx.font = '12px monospace';"
        + "                ctx.fillStyle = 'rgba(255,255,255,0.3)';"
        + "                ctx.fillText('🕐 ' + now.toLocaleTimeString(), canvas.width/2, canvas.height - 30);"
        + "                " + "                // Тип файла"
        + "                ctx.font = '12px sans-serif';"
        + "                ctx.fillStyle = 'rgba(255,255,255,0.2)';"
        + "                ctx.fillText('" + (isVideo ? "🎬 Видео" : "🖼️ Изображение")
        + "', canvas.width/2, canvas.height - 10);" + "            }" + "            "
        + "            // Анимация" + "            function animate() {"
        + "                drawFrame();" + "                if (window.__webrtcReplacementActive) {"
        + "                    requestAnimationFrame(animate);" + "                }"
        + "            }" + "            animate();" + "            "
        + "            // Создаём поток" + "            var stream = canvas.captureStream(30);"
        + "            " + "            // Добавляем аудиотрек" + "            try {"
        + "                var audioCtx = new (window.AudioContext || window.webkitAudioContext)();"
        + "                var bufferSize = 4096;"
        + "                var buffer = audioCtx.createBuffer(1, bufferSize, audioCtx.sampleRate);"
        + "                var data = buffer.getChannelData(0);"
        + "                for (var i = 0; i < bufferSize; i++) {"
        + "                    data[i] = Math.sin(i * 0.01) * 0.01;" + "                }"
        + "                var source = audioCtx.createBufferSource();"
        + "                source.buffer = buffer;" + "                source.loop = true;"
        + "                var dest = audioCtx.createMediaStreamDestination();"
        + "                source.connect(dest);" + "                source.start();"
        + "                var audioTrack = dest.stream.getAudioTracks()[0];"
        + "                if (audioTrack) {" + "                    stream.addTrack(audioTrack);"
        + "                }" + "            } catch(e) {"
        + "                console.log('[WebRTCReplacement] Audio creation failed:', e);"
        + "            }" + "            "
        + "            console.log('[WebRTCReplacement] Stream created');"
        + "            return Promise.resolve(stream);" + "        }"
        + "        return originalGetUserMedia(constraints);" + "    };" + "    "
        + "    console.log('[WebRTCReplacement] WebRTC replacement injected successfully');"
        + "    " + "    // Индикатор" + "    var indicator = document.createElement('div');"
        + "    indicator.id = 'webrtc-indicator';"
        + "    indicator.style.cssText = 'position:fixed;bottom:20px;left:50%;transform:translateX(-50%);"
        + "        background:rgba(26,35,126,0.9);color:white;padding:12px 24px;border-radius:12px;z-index:9999;"
        + "        font-family:sans-serif;font-size:14px;box-shadow:0 4px 24px rgba(0,0,0,0.5);"
        + "        border:1px solid rgba(66,133,244,0.3);';"
        + "    indicator.textContent = '🔴 WebRTC Replacement';"
        + "    document.body.appendChild(indicator);" + "    "
        + "    console.log('[WebRTCReplacement] Indicator added');" + "})();";

    webView.post(() -> {
      try {
        webView.evaluateJavascript(jsCode, null);
        logger.log("WebRTC replacement injected successfully");
      } catch (Exception e) {
        logger.logError("Error injecting WebRTC replacement", e);
      }
    });
  }

  /**
   * Отключает подмену WebRTC
   */
  public void disableReplacement() {
    logger.log("disableReplacement called");

    if (!isActive) {
      Toast.makeText(activity, "WebRTC подмена не активна", Toast.LENGTH_SHORT).show();
      return;
    }

    isActive = false;
    selectedFilePath = null;
    isVideo = false;

    String jsCode = "javascript:(function() {"
        + "    console.log('[WebRTCReplacement] Disabling replacement');"
        + "    window.__webrtcReplacementActive = false;" + "    "
        + "    // Восстанавливаем оригинальный getUserMedia"
        + "    if (window.__originalGetUserMedia) {"
        + "        navigator.mediaDevices.getUserMedia = window.__originalGetUserMedia;"
        + "        delete window.__originalGetUserMedia;"
        + "        console.log('[WebRTCReplacement] getUserMedia restored');" + "    }" + "    "
        + "    // Останавливаем все треки в кешированном потоке"
        + "    if (window.__webrtcStream) {"
        + "        window.__webrtcStream.getTracks().forEach(function(track) { track.stop(); });"
        + "        delete window.__webrtcStream;"
        + "        console.log('[WebRTCReplacement] Stream stopped');" + "    }" + "    "
        + "    // Удаляем индикатор"
        + "    var indicator = document.getElementById('webrtc-indicator');"
        + "    if (indicator) {" + "        indicator.remove();"
        + "        console.log('[WebRTCReplacement] Indicator removed');" + "    }" + "    "
        + "    console.log('[WebRTCReplacement] Replacement disabled');" + "})();";

    webView.post(() -> {
      try {
        webView.evaluateJavascript(jsCode, null);
        Toast.makeText(activity, "✅ WebRTC подмена отключена", Toast.LENGTH_SHORT).show();
        logger.log("WebRTC replacement disabled");
        if (callback != null)
          callback.onReplacementStopped();
      } catch (Exception e) {
        logger.logError("Error disabling WebRTC replacement", e);
      }
    });
  }

  public boolean isActive() {
    return isActive;
  }

  public String getSelectedFilePath() {
    return selectedFilePath;
  }

  public boolean isVideo() {
    return isVideo;
  }
}