package com.my.rnbarsic;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.provider.MediaStore;
import android.webkit.WebView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Помощник для подмены камеры на изображение/видео из памяти Поддерживает: изображение, видео, цветной фон, emoji
 */
public class CameraReplacementHelper {

  private static final String TAG = "CameraReplacementHelper";
  private static final int REQUEST_CODE_PICK_MEDIA = 2002;
  private static final int REQUEST_CODE_PICK_VIDEO = 2003;

  private final Activity activity;
  private final WebView webView;
  private final ParserLogger logger;
  private boolean isReplacementActive = false;
  private String selectedMediaPath = null;
  private ReplacementType currentType = ReplacementType.NONE;

  public enum ReplacementType {
    NONE, IMAGE, VIDEO, COLOR, EMOJI
  }

  public interface MediaSelectionCallback {
    void onMediaSelected(String filePath, ReplacementType type);

    void onError(String error);

    void onCancel();
  }

  private MediaSelectionCallback callback;

  public CameraReplacementHelper(Activity activity, WebView webView) {
    this.activity = activity;
    this.webView = webView;
    this.logger = new ParserLogger(activity, TAG);
    logger.log("CameraReplacementHelper initialized");
  }

  public void setCallback(MediaSelectionCallback callback) {
    this.callback = callback;
  }

  /**
   * Запускает выбор изображения из внутреннего файлового менеджера
   */
  public void startImageSelection() {
    logger.log("startImageSelection called");
    openInternalFileExplorer("image/*", "Выберите изображение", REQUEST_CODE_PICK_MEDIA);
  }

  /**
   * Запускает выбор видео из внутреннего файлового менеджера
   */
  public void startVideoSelection() {
    logger.log("startVideoSelection called");
    openInternalFileExplorer("video/*", "Выберите видео", REQUEST_CODE_PICK_VIDEO);
  }

  /**
   * Открывает внутренний файловый менеджер для выбора файла
   */
  private void openInternalFileExplorer(String mimeType, String title, int requestCode) {
    logger.log("openInternalFileExplorer: " + title);

    // Используем MAS_FileExplorer для выбора файла
    Intent intent = new Intent(activity, MAS_FileExplorer.class);
    // Передаём mimeType для фильтрации (необязательно, можно фильтровать в FileExplorer)
    intent.putExtra("file_mime_type", mimeType);
    intent.putExtra("selection_title", title);
    activity.startActivityForResult(intent, requestCode);
  }

  /**
   * Устанавливает подмену на цветной фон
   */
  public void applyColorReplacement(String colorHex) {
    logger.log("applyColorReplacement: " + colorHex);
    currentType = ReplacementType.COLOR;
    isReplacementActive = true;

    injectColorReplacement(colorHex);

    if (callback != null) {
      callback.onMediaSelected(colorHex, ReplacementType.COLOR);
    }

    Toast.makeText(activity, "🎨 Камера подменена на цветной фон", Toast.LENGTH_LONG).show();
  }

  /**
   * Устанавливает подмену на Emoji
   */
  public void applyEmojiReplacement(String emoji) {
    logger.log("applyEmojiReplacement: " + emoji);
    currentType = ReplacementType.EMOJI;
    isReplacementActive = true;

    injectEmojiReplacement(emoji);

    if (callback != null) {
      callback.onMediaSelected(emoji, ReplacementType.EMOJI);
    }

    Toast.makeText(activity, "😊 Камера подменена на Emoji: " + emoji, Toast.LENGTH_LONG).show();
  }

  /**
   * Обработка результата выбора файла из MAS_FileExplorer
   */
  public boolean handleActivityResult(int requestCode, int resultCode, Intent data) {
    logger.log("handleActivityResult: requestCode=" + requestCode + ", resultCode=" + resultCode);

    if (data == null || resultCode != Activity.RESULT_OK) {
      logger.log("No data or cancelled");
      return false;
    }

    // Получаем путь к файлу из MAS_FileExplorer
    String filePath = data.getStringExtra("selected_file_path");
    if (filePath == null || filePath.isEmpty()) {
      logger.log("File path is empty");
      if (callback != null)
        callback.onError("Не удалось получить путь к файлу");
      return false;
    }

    File file = new File(filePath);
    if (!file.exists()) {
      logger.log("File does not exist: " + filePath);
      if (callback != null)
        callback.onError("Файл не существует");
      return false;
    }

    boolean isVideo = requestCode == REQUEST_CODE_PICK_VIDEO;
    logger.log("File selected: " + filePath + ", isVideo=" + isVideo);

    selectedMediaPath = filePath;
    currentType = isVideo ? ReplacementType.VIDEO : ReplacementType.IMAGE;
    isReplacementActive = true;

    if (callback != null) {
      callback.onMediaSelected(filePath, currentType);
    }

    // Внедряем подмену в WebView
    injectCameraReplacement(filePath, isVideo);

    Toast.makeText(activity, "✅ Камера подменена на " + (isVideo ? "видео" : "изображение"),
        Toast.LENGTH_LONG).show();

    return true;
  }

  /**
   * Внедряет подмену цветного фона
   */
  private void injectColorReplacement(String colorHex) {
    if (webView == null) {
      logger.log("WebView is null, cannot inject");
      return;
    }

    logger.log("Injecting color replacement: " + colorHex);

    String jsCode = "javascript:(function() {"
        + "    console.log('[CameraReplacement] Injecting color replacement: " + colorHex + "');"
        + "    "
        + "    var originalGetUserMedia = navigator.mediaDevices.getUserMedia.bind(navigator.mediaDevices);"
        + "    " + "    navigator.mediaDevices.getUserMedia = function(constraints) {"
        + "        console.log('[CameraReplacement] getUserMedia intercepted');"
        + "        if (constraints.video) {"
        + "            console.log('[CameraReplacement] Creating canvas with color');"
        + "            var canvas = document.createElement('canvas');"
        + "            canvas.width = 640;" + "            canvas.height = 480;"
        + "            var ctx = canvas.getContext('2d');" + "            ctx.fillStyle = '"
        + colorHex + "';" + "            ctx.fillRect(0, 0, canvas.width, canvas.height);"
        + "            // Добавляем текст" + "            ctx.fillStyle = '#ffffff';"
        + "            ctx.font = '24px sans-serif';" + "            ctx.textAlign = 'center';"
        + "            ctx.fillText('📷 Камера подменена', canvas.width/2, canvas.height/2 - 20);"
        + "            ctx.font = '16px sans-serif';"
        + "            ctx.fillText('Цветной фон', canvas.width/2, canvas.height/2 + 30);"
        + "            return canvas.captureStream(30);" + "        }"
        + "        return originalGetUserMedia(constraints);" + "    };" + "    "
        + "    console.log('[CameraReplacement] Color replacement injected successfully');"
        + "})();";

    webView.post(() -> {
      try {
        webView.evaluateJavascript(jsCode, null);
        logger.log("Color replacement injected successfully");
      } catch (Exception e) {
        logger.logError("Error injecting color replacement", e);
      }
    });
  }

  /**
   * Внедряет подмену на Emoji
   */
  private void injectEmojiReplacement(String emoji) {
    if (webView == null) {
      logger.log("WebView is null, cannot inject");
      return;
    }

    logger.log("Injecting emoji replacement: " + emoji);

    String jsCode = "javascript:(function() {"
        + "    console.log('[CameraReplacement] Injecting emoji replacement: " + emoji + "');"
        + "    "
        + "    var originalGetUserMedia = navigator.mediaDevices.getUserMedia.bind(navigator.mediaDevices);"
        + "    " + "    navigator.mediaDevices.getUserMedia = function(constraints) {"
        + "        console.log('[CameraReplacement] getUserMedia intercepted');"
        + "        if (constraints.video) {"
        + "            console.log('[CameraReplacement] Creating canvas with emoji');"
        + "            var canvas = document.createElement('canvas');"
        + "            canvas.width = 640;" + "            canvas.height = 480;"
        + "            var ctx = canvas.getContext('2d');" + "            // Градиентный фон"
        + "            var gradient = ctx.createRadialGradient(320, 240, 50, 320, 240, 300);"
        + "            gradient.addColorStop(0, '#1a237e');"
        + "            gradient.addColorStop(0.5, '#0d47a1');"
        + "            gradient.addColorStop(1, '#000000');"
        + "            ctx.fillStyle = gradient;"
        + "            ctx.fillRect(0, 0, canvas.width, canvas.height);"
        + "            // Большой Emoji" + "            ctx.font = '120px sans-serif';"
        + "            ctx.textAlign = 'center';" + "            ctx.textBaseline = 'middle';"
        + "            ctx.fillText('" + emoji + "', canvas.width/2, canvas.height/2);"
        + "            // Текст" + "            ctx.font = '20px sans-serif';"
        + "            ctx.fillStyle = 'rgba(255,255,255,0.7)';"
        + "            ctx.fillText('Камера подменена', canvas.width/2, canvas.height - 40);"
        + "            return canvas.captureStream(30);" + "        }"
        + "        return originalGetUserMedia(constraints);" + "    };" + "    "
        + "    console.log('[CameraReplacement] Emoji replacement injected successfully');"
        + "})();";

    webView.post(() -> {
      try {
        webView.evaluateJavascript(jsCode, null);
        logger.log("Emoji replacement injected successfully");
      } catch (Exception e) {
        logger.logError("Error injecting emoji replacement", e);
      }
    });
  }

  /**
   * Внедряет подмену на изображение/видео из файла
   */
  private void injectCameraReplacement(String filePath, boolean isVideo) {
    if (webView == null) {
      logger.log("WebView is null, cannot inject");
      return;
    }

    logger.log("Injecting camera replacement: " + filePath + ", isVideo=" + isVideo);

    String escapedPath = filePath.replace("\\", "\\\\").replace("'", "\\'").replace("\"", "\\\"");
    String fileName = new File(filePath).getName();

    String jsCode = "javascript:(function() {"
        + "    console.log('[CameraReplacement] Starting injection');" + "    "
        + "    // Сохраняем оригинальный getUserMedia если ещё не сохранён"
        + "    if (navigator.mediaDevices && navigator.mediaDevices.getUserMedia && !window.__originalGetUserMedia) {"
        + "        window.__originalGetUserMedia = navigator.mediaDevices.getUserMedia.bind(navigator.mediaDevices);"
        + "        console.log('[CameraReplacement] Original getUserMedia saved');" + "    }"
        + "    " + "    // Флаг активности" + "    window.__cameraReplacementActive = true;"
        + "    window.__cameraReplacementType = '" + (isVideo ? "video" : "image") + "';" + "    "
        + "    // Создаём элемент для воспроизведения" + "    var mediaElement;" + "    if ('"
        + (isVideo ? "video" : "image") + "' === 'video') {"
        + "        mediaElement = document.createElement('video');"
        + "        mediaElement.src = 'file://" + escapedPath + "';"
        + "        mediaElement.loop = true;" + "        mediaElement.muted = true;"
        + "        mediaElement.autoplay = true;"
        + "        mediaElement.setAttribute('playsinline', '');" + "        mediaElement.load();"
        + "    } else {" + "        mediaElement = new Image();"
        + "        mediaElement.crossOrigin = 'anonymous';" + "        mediaElement.src = 'file://"
        + escapedPath + "';" + "    }" + "    " + "    // Canvas для захвата"
        + "    var canvas = document.createElement('canvas');" + "    canvas.width = 1280;"
        + "    canvas.height = 720;" + "    var ctx = canvas.getContext('2d');" + "    "
        + "    // Функция отрисовки кадра" + "    function drawFrame() {" + "        try {"
        + "            if (mediaElement) {"
        + "                var w = mediaElement.videoWidth || mediaElement.width || canvas.width;"
        + "                var h = mediaElement.videoHeight || mediaElement.height || canvas.height;"
        + "                if (w > 0 && h > 0) {" + "                    canvas.width = w;"
        + "                    canvas.height = h;"
        + "                    ctx.drawImage(mediaElement, 0, 0, canvas.width, canvas.height);"
        + "                } else {" + "                    // Запасной вариант"
        + "                    ctx.fillStyle = '#1a1a2e';"
        + "                    ctx.fillRect(0, 0, canvas.width, canvas.height);"
        + "                    ctx.fillStyle = '#4285f4';"
        + "                    ctx.font = 'bold 40px sans-serif';"
        + "                    ctx.textAlign = 'center';"
        + "                    ctx.textBaseline = 'middle';"
        + "                    ctx.fillText('📷 Камера подменена', canvas.width/2, canvas.height/2 - 20);"
        + "                    ctx.font = '20px sans-serif';"
        + "                    ctx.fillStyle = 'rgba(255,255,255,0.5)';"
        + "                    ctx.fillText('" + fileName
        + "', canvas.width/2, canvas.height/2 + 40);" + "                }" + "            }"
        + "        } catch(e) {" + "            console.log('[CameraReplacement] Draw error:', e);"
        + "        }" + "    }" + "    " + "    // Анимация" + "    function animate() {"
        + "        drawFrame();" + "        if (window.__cameraReplacementActive) {"
        + "            requestAnimationFrame(animate);" + "        }" + "    }" + "    "
        + "    // Запускаем анимацию" + "    function startAnimation() {"
        + "        console.log('[CameraReplacement] Starting animation');" + "        animate();"
        + "        " + "        // Создаём поток один раз и сохраняем"
        + "        if (!window.__cameraReplacementStream) {"
        + "            window.__cameraReplacementStream = canvas.captureStream(30);"
        + "            console.log('[CameraReplacement] Stream created and cached');" + "        }"
        + "    }" + "    " + "    if ('" + (isVideo ? "video" : "image") + "' === 'video') {"
        + "        mediaElement.onloadeddata = function() {"
        + "            console.log('[CameraReplacement] Video loaded, starting animation');"
        + "            mediaElement.play();" + "            startAnimation();" + "        };"
        + "        mediaElement.onerror = function(e) {"
        + "            console.log('[CameraReplacement] Video error:', e);"
        + "            startAnimation();" + "        };" + "    } else {"
        + "        mediaElement.onload = function() {"
        + "            console.log('[CameraReplacement] Image loaded, starting animation');"
        + "            startAnimation();" + "        };"
        + "        mediaElement.onerror = function(e) {"
        + "            console.log('[CameraReplacement] Image error:', e);"
        + "            startAnimation();" + "        };" + "    }" + "    "
        + "    // Перехват getUserMedia - возвращаем кешированный поток"
        + "    navigator.mediaDevices.getUserMedia = function(constraints) {"
        + "        console.log('[CameraReplacement] getUserMedia intercepted');"
        + "        if (constraints.video) {"
        + "            console.log('[CameraReplacement] Returning cached stream');"
        + "            return Promise.resolve(window.__cameraReplacementStream);" + "        }"
        + "        if (window.__originalGetUserMedia) {"
        + "            return window.__originalGetUserMedia(constraints);" + "        }"
        + "        return Promise.reject(new Error('getUserMedia not available'));" + "    };"
        + "    " + "    // Перехват RTCPeerConnection"
        + "    var originalRTCPeerConnection = window.RTCPeerConnection || window.webkitRTCPeerConnection;"
        + "    if (originalRTCPeerConnection) {"
        + "        window.RTCPeerConnection = function(config) {"
        + "            var pc = new originalRTCPeerConnection(config);"
        + "            var originalAddTrack = pc.addTrack.bind(pc);" + "            "
        + "            pc.addTrack = function(track, stream) {"
        + "                console.log('[CameraReplacement] addTrack intercepted');"
        + "                if (track.kind === 'video') {"
        + "                    console.log('[CameraReplacement] Replacing video track');"
        + "                    var newTrack = window.__cameraReplacementStream.getVideoTracks()[0];"
        + "                    if (newTrack) {"
        + "                        return originalAddTrack.call(this, newTrack, window.__cameraReplacementStream);"
        + "                    }" + "                }"
        + "                return originalAddTrack.call(this, track, stream);" + "            };"
        + "            " + "            return pc;" + "        };"
        + "        window.RTCPeerConnection.prototype = originalRTCPeerConnection.prototype;"
        + "        console.log('[CameraReplacement] RTCPeerConnection intercepted');" + "    }"
        + "    " + "    // Компактный индикатор (не мешает)"
        + "    var indicator = document.createElement('div');"
        + "    indicator.id = 'camera-replacement-indicator';"
        + "    indicator.style.cssText = 'position:fixed;top:10px;right:10px;"
        + "        background:rgba(26,35,126,0.85);color:#88ccff;padding:6px 12px;"
        + "        border-radius:20px;z-index:999999;font-family:sans-serif;"
        + "        font-size:11px;border:1px solid rgba(66,133,244,0.3);"
        + "        box-shadow:0 2px 8px rgba(0,0,0,0.3);"
        + "        pointer-events:auto;cursor:pointer;"
        + "        transition:all 0.3s;user-select:none;';"
        + "    indicator.textContent = '📷 Замена';"
        + "    indicator.title = 'Нажмите для скрытия';"
        + "    indicator.onclick = function() { this.style.display = 'none'; };"
        + "    document.body.appendChild(indicator);" + "    "
        + "    console.log('[CameraReplacement] Injection completed');" + "})();";

    webView.post(() -> {
      try {
        webView.evaluateJavascript(jsCode, null);
        logger.log("Camera replacement injected successfully");
      } catch (Exception e) {
        logger.logError("Error injecting camera replacement", e);
      }
    });
  }

  /**
   * Отключает подмену камеры
   */
  /**
   * Отключает подмену камеры
   */
  public void disableReplacement() {
    logger.log("disableReplacement called");

    if (!isReplacementActive) {
      Toast.makeText(activity, "Подмена камеры не активна", Toast.LENGTH_SHORT).show();
      return;
    }

    isReplacementActive = false;
    selectedMediaPath = null;
    currentType = ReplacementType.NONE;

    String jsCode = "javascript:(function() {"
        + "    console.log('[CameraReplacement] Disabling replacement');"
        + "    window.__cameraReplacementActive = false;" + "    "
        + "    // Восстанавливаем оригинальный getUserMedia"
        + "    if (window.__originalGetUserMedia) {"
        + "        navigator.mediaDevices.getUserMedia = window.__originalGetUserMedia;"
        + "        delete window.__originalGetUserMedia;"
        + "        console.log('[CameraReplacement] getUserMedia restored');" + "    }" + "    "
        + "    // Останавливаем все треки в кешированном потоке"
        + "    if (window.__cameraReplacementStream) {"
        + "        window.__cameraReplacementStream.getTracks().forEach(function(track) { track.stop(); });"
        + "        delete window.__cameraReplacementStream;"
        + "        console.log('[CameraReplacement] Stream stopped');" + "    }" + "    "
        + "    // Удаляем индикатор"
        + "    var indicator = document.getElementById('camera-replacement-indicator');"
        + "    if (indicator) {" + "        indicator.remove();"
        + "        console.log('[CameraReplacement] Indicator removed');" + "    }" + "    "
        + "    console.log('[CameraReplacement] Replacement disabled');" + "})();";

    webView.post(() -> {
      try {
        webView.evaluateJavascript(jsCode, null);
        Toast.makeText(activity, "✅ Подмена камеры отключена", Toast.LENGTH_SHORT).show();
        logger.log("Camera replacement disabled");
      } catch (Exception e) {
        logger.logError("Error disabling camera replacement", e);
      }
    });
  }

  public boolean isReplacementActive() {
    return isReplacementActive;
  }

  public String getSelectedMediaPath() {
    return selectedMediaPath;
  }

  public ReplacementType getCurrentType() {
    return currentType;
  }
}