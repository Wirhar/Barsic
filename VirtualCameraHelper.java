package com.my.rnbarsic;

import android.app.Activity;
import android.content.Context;
import android.hardware.camera2.CameraManager;
import android.os.Build;
import android.webkit.WebView;
import android.widget.Toast;

import java.io.File;

/**
 * Вариант 3: Виртуальная камера (эмуляция через JavaScript)
 */
public class VirtualCameraHelper {

  private static final String TAG = "VirtualCameraHelper";
  private final Activity activity;
  private final WebView webView;
  private final ParserLogger logger;

  private boolean isActive = false;
  private String selectedFilePath = null;
  private boolean isVideo = false;

  public interface VirtualCameraCallback {
    void onReplacementStarted(String filePath, boolean isVideo);

    void onReplacementStopped();

    void onError(String error);
  }

  private VirtualCameraCallback callback;

  public VirtualCameraHelper(Activity activity, WebView webView) {
    this.activity = activity;
    this.webView = webView;
    this.logger = new ParserLogger(activity, TAG);
    logger.log("VirtualCameraHelper initialized");
  }

  public void setCallback(VirtualCameraCallback callback) {
    this.callback = callback;
  }

  public void startVirtualCameraWithVideo(String filePath) {
    logger.log("startVirtualCameraWithVideo: " + filePath);

    if (!new File(filePath).exists()) {
      if (callback != null)
        callback.onError("Файл не существует");
      return;
    }

    this.selectedFilePath = filePath;
    this.isVideo = true;

    showSystemRequirementsDialog();
    injectVirtualCamera(filePath, true);

    isActive = true;
    if (callback != null) {
      callback.onReplacementStarted(filePath, true);
    }

    Toast.makeText(activity, "📱 Виртуальная камера активна", Toast.LENGTH_LONG).show();
  }

  public void startVirtualCameraWithImage(String filePath) {
    logger.log("startVirtualCameraWithImage: " + filePath);

    if (!new File(filePath).exists()) {
      if (callback != null)
        callback.onError("Файл не существует");
      return;
    }

    this.selectedFilePath = filePath;
    this.isVideo = false;

    showSystemRequirementsDialog();
    injectVirtualCamera(filePath, false);

    isActive = true;
    if (callback != null) {
      callback.onReplacementStarted(filePath, false);
    }

    Toast.makeText(activity, "📱 Виртуальная камера активна", Toast.LENGTH_LONG).show();
  }

  private void showSystemRequirementsDialog() {
    activity.runOnUiThread(() -> {
      new androidx.appcompat.app.AlertDialog.Builder(activity).setTitle("📱 Виртуальная камера")
          .setMessage("Для полноценной работы виртуальной камеры требуется:\n\n"
              + "1. Android 10+ (API 29)\n" + "2. Права SYSTEM_ALERT_WINDOW\n"
              + "3. Регистрация системного сервиса\n\n"
              + "В текущей версии используется эмуляция через JavaScript.")
          .setPositiveButton("OK", null).show();
    });
  }

  private void injectVirtualCamera(String filePath, boolean isVideo) {
    if (webView == null) {
      logger.log("WebView is null, cannot inject");
      return;
    }

    logger.log("Injecting virtual camera: " + filePath + ", isVideo=" + isVideo);

    String escapedPath = filePath.replace("\\", "\\\\").replace("'", "\\'").replace("\"", "\\\"");
    String fileName = new File(filePath).getName();

    String jsCode = "javascript:(function() {"
        + "    console.log('[VirtualCamera] Injecting virtual camera');" + "    "
        + "    // Сохраняем оригинальный getUserMedia"
        + "    if (navigator.mediaDevices && navigator.mediaDevices.getUserMedia && !window.__originalGetUserMedia) {"
        + "        window.__originalGetUserMedia = navigator.mediaDevices.getUserMedia.bind(navigator.mediaDevices);"
        + "        console.log('[VirtualCamera] Original getUserMedia saved');" + "    }" + "    "
        + "    window.__virtualCameraActive = true;" + "    window.__virtualCameraType = '"
        + (isVideo ? "video" : "image") + "';" + "    " + "    // Canvas для виртуальной камеры"
        + "    var canvas = document.createElement('canvas');" + "    canvas.width = 1280;"
        + "    canvas.height = 720;" + "    var ctx = canvas.getContext('2d');" + "    "
        + "    // Загружаем медиаэлемент" + "    var mediaElement;" + "    if ('"
        + (isVideo ? "video" : "image") + "' === 'video') {"
        + "        mediaElement = document.createElement('video');"
        + "        mediaElement.src = 'file://" + escapedPath + "';"
        + "        mediaElement.loop = true;" + "        mediaElement.muted = true;"
        + "        mediaElement.autoplay = true;"
        + "        mediaElement.setAttribute('playsinline', '');" + "        mediaElement.load();"
        + "    } else {" + "        mediaElement = new Image();"
        + "        mediaElement.crossOrigin = 'anonymous';" + "        mediaElement.src = 'file://"
        + escapedPath + "';" + "    }" + "    " + "    // Функция отрисовки виртуальной камеры"
        + "    function drawVirtualCamera() {" + "        try {" + "            if (mediaElement) {"
        + "                var w = mediaElement.videoWidth || mediaElement.width || canvas.width;"
        + "                var h = mediaElement.videoHeight || mediaElement.height || canvas.height;"
        + "                if (w > 0 && h > 0) {" + "                    canvas.width = w;"
        + "                    canvas.height = h;"
        + "                    ctx.drawImage(mediaElement, 0, 0, canvas.width, canvas.height);"
        + "                } else {" + "                    // Запасной вариант"
        + "                    var gradient = ctx.createRadialGradient("
        + "                        canvas.width/2, canvas.height/2, 50,"
        + "                        canvas.width/2, canvas.height/2, 400" + "                    );"
        + "                    gradient.addColorStop(0, '#1a237e');"
        + "                    gradient.addColorStop(0.5, '#0d47a1');"
        + "                    gradient.addColorStop(1, '#000000');"
        + "                    ctx.fillStyle = gradient;"
        + "                    ctx.fillRect(0, 0, canvas.width, canvas.height);"
        + "                    "
        + "                    ctx.strokeStyle = 'rgba(66, 133, 244, 0.5)';"
        + "                    ctx.lineWidth = 4;" + "                    ctx.beginPath();"
        + "                    ctx.arc(canvas.width/2, canvas.height/2, 250, 0, Math.PI * 2);"
        + "                    ctx.stroke();" + "                    "
        + "                    ctx.font = '80px sans-serif';"
        + "                    ctx.textAlign = 'center';"
        + "                    ctx.textBaseline = 'middle';"
        + "                    ctx.fillStyle = 'rgba(255,255,255,0.9)';"
        + "                    ctx.fillText('📷', canvas.width/2, canvas.height/2 - 40);"
        + "                    " + "                    ctx.font = 'bold 28px sans-serif';"
        + "                    ctx.fillStyle = 'rgba(255,255,255,0.9)';"
        + "                    ctx.fillText('ВИРТУАЛЬНАЯ КАМЕРА', canvas.width/2, canvas.height/2 + 80);"
        + "                    " + "                    ctx.font = '16px sans-serif';"
        + "                    ctx.fillStyle = 'rgba(255,255,255,0.5)';"
        + "                    ctx.fillText('" + fileName
        + "', canvas.width/2, canvas.height/2 + 130);" + "                    "
        + "                    var now = new Date();"
        + "                    ctx.font = '12px monospace';"
        + "                    ctx.fillStyle = 'rgba(255,255,255,0.2)';"
        + "                    ctx.fillText('🕐 ' + now.toLocaleTimeString(), canvas.width/2, canvas.height - 30);"
        + "                }" + "            }" + "        } catch(e) {"
        + "            console.log('[VirtualCamera] Draw error:', e);" + "        }" + "    }"
        + "    " + "    // Анимация" + "    function animateVirtualCamera() {"
        + "        drawVirtualCamera();" + "        if (window.__virtualCameraActive) {"
        + "            requestAnimationFrame(animateVirtualCamera);" + "        }" + "    }"
        + "    " + "    // Запуск анимации" + "    function startVirtualCamera() {"
        + "        console.log('[VirtualCamera] Starting animation');"
        + "        animateVirtualCamera();" + "        "
        + "        if (!window.__virtualCameraStream) {"
        + "            window.__virtualCameraStream = canvas.captureStream(30);"
        + "            console.log('[VirtualCamera] Stream created and cached');" + "        }"
        + "    }" + "    " + "    if ('" + (isVideo ? "video" : "image") + "' === 'video') {"
        + "        mediaElement.onloadeddata = function() {"
        + "            console.log('[VirtualCamera] Video loaded');"
        + "            mediaElement.play();" + "            startVirtualCamera();" + "        };"
        + "        mediaElement.onerror = function(e) {"
        + "            console.log('[VirtualCamera] Video error:', e);"
        + "            startVirtualCamera();" + "        };" + "    } else {"
        + "        mediaElement.onload = function() {"
        + "            console.log('[VirtualCamera] Image loaded');"
        + "            startVirtualCamera();" + "        };"
        + "        mediaElement.onerror = function(e) {"
        + "            console.log('[VirtualCamera] Image error:', e);"
        + "            startVirtualCamera();" + "        };" + "    }" + "    "
        + "    // Перехват getUserMedia"
        + "    navigator.mediaDevices.getUserMedia = function(constraints) {"
        + "        console.log('[VirtualCamera] getUserMedia intercepted');"
        + "        if (constraints.video) {"
        + "            console.log('[VirtualCamera] Returning virtual stream');"
        + "            return Promise.resolve(window.__virtualCameraStream);" + "        }"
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
        + "                console.log('[VirtualCamera] addTrack intercepted');"
        + "                if (track.kind === 'video') {"
        + "                    console.log('[VirtualCamera] Replacing video track');"
        + "                    var newTrack = window.__virtualCameraStream.getVideoTracks()[0];"
        + "                    if (newTrack) {"
        + "                        return originalAddTrack.call(this, newTrack, window.__virtualCameraStream);"
        + "                    }" + "                }"
        + "                return originalAddTrack.call(this, track, stream);" + "            };"
        + "            " + "            return pc;" + "        };"
        + "        window.RTCPeerConnection.prototype = originalRTCPeerConnection.prototype;"
        + "        console.log('[VirtualCamera] RTCPeerConnection intercepted');" + "    }" + "    "
        + "    // ===== КОМПАКТНЫЙ ИНДИКАТОР (НЕ МЕШАЕТ) ===== "
        + "    var indicator = document.createElement('div');"
        + "    indicator.id = 'virtual-camera-indicator';"
        + "    indicator.style.cssText = 'position:fixed;top:10px;right:10px;"
        + "        background:rgba(26,35,126,0.85);color:#88ccff;padding:6px 12px;"
        + "        border-radius:20px;z-index:999999;font-family:sans-serif;"
        + "        font-size:11px;border:1px solid rgba(66,133,244,0.3);"
        + "        box-shadow:0 2px 8px rgba(0,0,0,0.3);"
        + "        pointer-events:auto;cursor:pointer;"
        + "        transition:all 0.3s;user-select:none;';"
        + "    indicator.textContent = '📱 Вирт. камера';"
        + "    indicator.title = 'Нажмите для скрытия';"
        + "    indicator.onclick = function() { this.style.display = 'none'; };"
        + "    document.body.appendChild(indicator);" + "    "
        + "    console.log('[VirtualCamera] Virtual camera fully initialized');" + "})();";

    webView.post(() -> {
      try {
        webView.evaluateJavascript(jsCode, null);
        logger.log("Virtual camera injected successfully");
      } catch (Exception e) {
        logger.logError("Error injecting virtual camera", e);
      }
    });
  }

  /**
   * Отключает виртуальную камеру
   */
  public void disableVirtualCamera() {
    logger.log("disableVirtualCamera called");

    if (!isActive) {
      Toast.makeText(activity, "Виртуальная камера не активна", Toast.LENGTH_SHORT).show();
      return;
    }

    isActive = false;
    selectedFilePath = null;
    isVideo = false;

    String jsCode = "javascript:(function() {"
        + "    console.log('[VirtualCamera] Disabling virtual camera');"
        + "    window.__virtualCameraActive = false;" + "    "
        + "    // Восстанавливаем оригинальный getUserMedia"
        + "    if (window.__originalGetUserMedia) {"
        + "        navigator.mediaDevices.getUserMedia = window.__originalGetUserMedia;"
        + "        delete window.__originalGetUserMedia;"
        + "        console.log('[VirtualCamera] getUserMedia restored');" + "    }" + "    "
        + "    // Останавливаем все треки в кешированном потоке"
        + "    if (window.__virtualCameraStream) {"
        + "        window.__virtualCameraStream.getTracks().forEach(function(track) { track.stop(); });"
        + "        delete window.__virtualCameraStream;"
        + "        console.log('[VirtualCamera] Stream stopped');" + "    }" + "    "
        + "    // Удаляем индикатор"
        + "    var indicator = document.getElementById('virtual-camera-indicator');"
        + "    if (indicator) {" + "        indicator.remove();"
        + "        console.log('[VirtualCamera] Indicator removed');" + "    }" + "    "
        + "    console.log('[VirtualCamera] Virtual camera disabled');" + "})();";

    webView.post(() -> {
      try {
        webView.evaluateJavascript(jsCode, null);
        Toast.makeText(activity, "✅ Виртуальная камера отключена", Toast.LENGTH_SHORT).show();
        logger.log("Virtual camera disabled");
        if (callback != null)
          callback.onReplacementStopped();
      } catch (Exception e) {
        logger.logError("Error disabling virtual camera", e);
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

  public static boolean isVirtualCameraSupported(Context context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      return false;
    }
    CameraManager cameraManager = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
    if (cameraManager == null) {
      return false;
    }
    try {
      String[] cameraIds = cameraManager.getCameraIdList();
      return cameraIds.length > 0;
    } catch (Exception e) {
      return false;
    }
  }
}