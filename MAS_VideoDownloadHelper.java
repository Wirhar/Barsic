package com.my.rnbarsic;

import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.webkit.ValueCallback;
import android.webkit.WebView;
import android.widget.Toast;
import java.util.ArrayList;
import androidx.appcompat.app.AppCompatActivity;
import android.webkit.WebViewClient; // ✅ 
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONArray; // ✅ 

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Класс для скачивания видео через длительное нажатие на WebView
 */
public class MAS_VideoDownloadHelper {

  // Константы WebView.HitTestResult для Android
  private static final int HIT_TEST_UNKNOWN = 0;
  private static final int HIT_TEST_ANCHOR = 1;
  private static final int HIT_TEST_PHONE = 2;
  private static final int HIT_TEST_EMAIL = 3;
  private static final int HIT_TEST_GEO = 4;
  private static final int HIT_TEST_IMAGE = 5;
  private static final int HIT_TEST_IMAGE_ANCHOR = 6;
  private static final int HIT_TEST_SRC_ANCHOR = 7;
  private static final int HIT_TEST_SRC_IMAGE = 8;
  private static final int HIT_TEST_EDIT_TEXT = 9;
  // ==================== ДОБАВЛЯЕМ НОВЫЕ ПОЛЯ ====================
  private boolean isTextSelectionMode = false;
  private static final long TEXT_SELECTION_TIMEOUT_MS = 30000; // 30 секунд
  private SpamBlockerManager spamBlockerManager;

  private static final String TAG = "VideoDownloadHelper";
  private static final long XHR_TIMEOUT_MS = 10000;

  // ==================== JavaScript для обнаружения видео ====================
  private static final String JS_DETECT_VIDEO = "javascript:(function() {"
      + "    console.log('[VideoDownload] JS: Starting video detection');" + "    var video = null;"
      + "    var selectors = ['video', 'video source', 'video source[src]', 'video[src]'];"
      + "    for (var i = 0; i < selectors.length; i++) {"
      + "        var el = document.querySelector(selectors[i]);"
      + "        if (el && el.src) { video = el; console.log('[VideoDownload] JS: Found video via selector: ' + selectors[i]); break; }"
      + "    }" + "    if (!video) {"
      + "        var videos = document.getElementsByTagName('video');"
      + "        console.log('[VideoDownload] JS: Found ' + videos.length + ' video elements');"
      + "        for (var i = 0; i < videos.length; i++) {"
      + "            if (videos[i].src) { video = videos[i]; console.log('[VideoDownload] JS: Video has src: ' + videos[i].src.substring(0, 50)); break; }"
      + "        }" + "    }" + "    if (!video) {"
      + "        var sources = document.querySelectorAll('source[src]');"
      + "        console.log('[VideoDownload] JS: Found ' + sources.length + ' source elements');"
      + "        for (var i = 0; i < sources.length; i++) {"
      + "            if (sources[i].src && sources[i].parentElement.tagName === 'VIDEO') {"
      + "                video = sources[i].parentElement;"
      + "                console.log('[VideoDownload] JS: Found video via source element');"
      + "                break;" + "            }" + "        }" + "    }"
      + "    if (video && video.src) {" + "        var data = {" + "            url: video.src,"
      + "            title: document.title || 'video',"
      + "            type: video.currentSrc ? 'video' : 'source'" + "        };"
      + "        console.log('[VideoDownload] JS: Video found! URL: ' + data.url.substring(0, 50) + ', title: ' + data.title);"
      + "        if (window.AndroidVideoDownloader) {"
      + "            console.log('[VideoDownload] JS: Calling AndroidVideoDownloader.onVideoDetected');"
      + "            window.AndroidVideoDownloader.onVideoDetected(JSON.stringify(data));"
      + "        } else {"
      + "            console.log('[VideoDownload] JS: AndroidVideoDownloader NOT found!');"
      + "        }" + "        return JSON.stringify(data);" + "    }"
      + "    console.log('[VideoDownload] JS: No video found on page');"
      + "    if (window.AndroidVideoDownloader) {"
      + "        window.AndroidVideoDownloader.onVideoNotFound();" + "    }" + "    return null;"
      + "})();";

  // ==================== JavaScript для прямого скачивания blob через XHR ====================
  private static final String JS_FETCH_BLOB = "javascript:(function() {"
      + "    console.log('[VideoDownload] JS: Starting blob fetch via XHR');"
      + "    var video = document.querySelector('video');"
      + "    if (video && video.src && video.src.startsWith('blob:')) {"
      + "        var blobUrl = video.src;"
      + "        console.log('[VideoDownload] JS: Found blob URL: ' + blobUrl.substring(0, 50));"
      + "        try {" + "            var xhr = new XMLHttpRequest();"
      + "            xhr.open('GET', blobUrl, true);" + "            xhr.responseType = 'blob';"
      + "            xhr.timeout = 15000;"
      + "            console.log('[VideoDownload] JS: XHR opened, sending request...');"
      + "            xhr.onload = function() {"
      + "                console.log('[VideoDownload] JS: XHR onload, status=' + this.status + ', response=' + (this.response ? 'ok' : 'empty'));"
      + "                if (this.status === 200 && this.response) {"
      + "                    console.log('[VideoDownload] JS: XHR success, response size=' + this.response.size);"
      + "                    var reader = new FileReader();"
      + "                    reader.onloadend = function() {"
      + "                        console.log('[VideoDownload] JS: FileReader onloadend, result length=' + (reader.result ? reader.result.length : 0));"
      + "                        if (window.AndroidVideoDownloader) {"
      + "                            console.log('[VideoDownload] JS: Calling AndroidVideoDownloader.onBlobData');"
      + "                            window.AndroidVideoDownloader.onBlobData(reader.result);"
      + "                        }" + "                    };"
      + "                    reader.onerror = function() {"
      + "                        console.log('[VideoDownload] JS: FileReader error');"
      + "                        if (window.AndroidVideoDownloader) {"
      + "                            window.AndroidVideoDownloader.onBlobError('FileReader error');"
      + "                        }" + "                    };"
      + "                    reader.readAsDataURL(this.response);" + "                } else {"
      + "                    console.log('[VideoDownload] JS: XHR failed, status=' + this.status);"
      + "                    if (window.AndroidVideoDownloader) {"
      + "                        window.AndroidVideoDownloader.onBlobError('XHR status: ' + this.status);"
      + "                    }" + "                }" + "            };"
      + "            xhr.onerror = function() {"
      + "                console.log('[VideoDownload] JS: XHR network error');"
      + "                if (window.AndroidVideoDownloader) {"
      + "                    window.AndroidVideoDownloader.onBlobError('XHR network error');"
      + "                }" + "            };" + "            xhr.ontimeout = function() {"
      + "                console.log('[VideoDownload] JS: XHR timeout');"
      + "                if (window.AndroidVideoDownloader) {"
      + "                    window.AndroidVideoDownloader.onBlobError('XHR timeout');"
      + "                }" + "            };" + "            xhr.send();"
      + "            console.log('[VideoDownload] JS: XHR sent');" + "        } catch(e) {"
      + "            console.log('[VideoDownload] JS: XHR exception: ' + e.message);"
      + "            if (window.AndroidVideoDownloader) {"
      + "                window.AndroidVideoDownloader.onBlobError('XHR exception: ' + e.message);"
      + "            }" + "        }" + "    } else {"
      + "        console.log('[VideoDownload] JS: No video element with blob src found');"
      + "        if (window.AndroidVideoDownloader) {"
      + "            window.AndroidVideoDownloader.onBlobError('No video element with blob src found');"
      + "        }" + "    }" + "})();";

  // ==================== ПОЛЯ КЛАССА ====================

  private final AppCompatActivity activity;
  private final WebView webView;
  private final ParserLogger logger;
  private final Handler mainHandler;
  private final ExecutorService executorService;

  private volatile boolean isProcessingLongPress = false;
  private String pendingVideoUrl = null;
  private String pendingVideoTitle = null;

  private VideoDownloadCallback callback;

  // ==================== ИНТЕРФЕЙС КОЛБЭКА ====================

  public interface VideoDownloadCallback {
    void onVideoDetected(String videoUrl, String videoTitle);

    void onVideoNotFound();

    void onDownloadStarted(String fileName);

    void onDownloadProgress(int percent);

    void onDownloadSuccess(String filePath, long fileSize);

    void onDownloadError(String error);

    void onDownloadCancelled();
  }

  // ==================== КОНСТРУКТОР ====================

  public MAS_VideoDownloadHelper(AppCompatActivity activity, WebView webView) {
    this.activity = activity;
    this.webView = webView;
    this.logger = new ParserLogger(activity, TAG);
    this.mainHandler = new Handler(Looper.getMainLooper());
    this.executorService = Executors.newSingleThreadExecutor();
    this.spamBlockerManager = new SpamBlockerManager(activity); // ← добавить
    logger.log("=== MAS_VideoDownloadHelper INITIALIZED ===");
    logger.log("Activity: " + (activity != null ? activity.getClass().getSimpleName() : "null"));
    logger.log("WebView: " + (webView != null ? "not null" : "null"));
  }

  public void setCallback(VideoDownloadCallback callback) {
    this.callback = callback;
    logger.log("Callback set: " + (callback != null ? "not null" : "null"));
  }

  // ==================== ПУБЛИЧНЫЕ МЕТОДЫ ====================

  /**
   * Обработчик длительного нажатия (вызывается из setupLongPressListener)
   */
  private boolean onLongClick(View view) {
    logger.log("=== LONG CLICK DETECTED on WebView ===");

    // ===== ПРОВЕРКА ПЕРЕКЛЮЧАТЕЛЯ =====
    // Если функция выключена — вообще не перехватываем долгое нажатие,
    // WebView сам обработает его как обычно (системное выделение текста,
    // открытие ссылок, нажатие кнопок и т.д.).
    if (!spamBlockerManager.isLongPressMenuEnabled()) {
      logger.log("Long-press menu disabled → passing event to WebView");
      return false;
    }

    // ===== РЕЖИМ ВЫДЕЛЕНИЯ ТЕКСТА =====
    if (isTextSelectionMode) {
      logger.log("Text selection mode active → passing event to WebView");
      return false;
    }

    // ===== ПРОВЕРЯЕМ ЧЕРЕЗ HIT TEST RESULT =====
    WebView.HitTestResult result = webView.getHitTestResult();
    int hitType = result != null ? result.getType() : -1;
    String hitExtra = result != null ? result.getExtra() : null;

    logger.log("HitTestResult type: " + hitType + ", extra: " + hitExtra);

    boolean isVideoElement = false;
    boolean isImageElement = false;
    boolean isAnchorWithVideo = false;
    boolean isTextElement = false;

    // Проверка через HitTestResult
    if (hitType == 8) { // SRC_VIDEO
      isVideoElement = true;
      logger.log("HitTestResult: video element detected");
    } else if (hitType == 5 || hitType == 6) { // IMAGE types
      String extra = result != null ? result.getExtra() : "";
      if (extra != null
          && (extra.toLowerCase().contains(".mp4") || extra.toLowerCase().contains(".webm")
              || extra.toLowerCase().contains("video") || extra.toLowerCase().contains("blob:"))) {
        isVideoElement = true;
        logger.log("HitTestResult: image with video content detected");
      } else {
        isImageElement = true;
        logger.log("HitTestResult: regular image detected");
      }
    } else if (hitType == 1) { // Anchor link
      String extra = result != null ? result.getExtra() : "";
      if (extra != null && (extra.toLowerCase().contains("blob:")
          || extra.toLowerCase().contains(".mp4") || extra.toLowerCase().contains(".webm")
          || extra.toLowerCase().contains("video") || extra.toLowerCase().contains("/video/")
          || extra.toLowerCase().contains("watch"))) {
        isAnchorWithVideo = true;
        logger.log("HitTestResult: anchor with video link detected");
      } else {
        logger.log("HitTestResult: regular anchor, not processing as video");
      }
    } else if (hitType == 9) { // EDIT_TEXT
      isTextElement = true;
      logger.log("HitTestResult: text field detected");
    } else if (hitType == -1 || hitType == 0) {
      logger.log("HitTestResult: unknown/empty, will try JS detection");
    } else {
      logger.log("HitTestResult: type=" + hitType + ", not a video element");
    }

    // Если это текстовое поле - предлагаем выделение текста
    if (isTextElement) {
      if (isTextSelectionMode) {
        // Режим выделения — никаких диалогов, WebView сам выделит текст
        logger.log("Text element + selection mode → letting WebView handle");
        return false;
      }
      logger.log("Text element detected, showing text options");
      runOnUiThread(() -> {
        showTextSelectionDialog();
      });
      return true;
    }

    // Если это изображение - предлагаем сохранить
    if (isImageElement && !isVideoElement) {
      logger.log("Image detected, showing save options");
      runOnUiThread(() -> {
        showImageSaveDialog(hitExtra);
      });
      return true;
    }

    // Если это видео - запускаем детекцию
    if (isVideoElement || isAnchorWithVideo) {
      logger.log("Video element detected, starting detection");
      startVideoDetection(view);
      return true;
    }

    // Fallback: диалог с выбором действия
    logger.log("HitTestResult inconclusive, showing action dialog");

    runOnUiThread(() -> {
      showMediaActionDialog(hitExtra, view);
    });

    return true;
  }

  /**
   * Настраивает обработку длительного нажатия на WebView
   */
  public void setupLongPressListener() {
    logger.log("=== setupLongPressListener START ===");

    if (webView == null) {
      logger.logError("setupLongPressListener: webView is null", null);
      return;
    }

    logger.log("Adding JavaScript interface 'AndroidVideoDownloader' to WebView");

    webView.addJavascriptInterface(new Object() {
      @android.webkit.JavascriptInterface
      public void onVideoDetected(String jsonData) {
        logger.log("=== JS CALLBACK: onVideoDetected ===");
        logger.log("jsonData: "
            + (jsonData != null ? jsonData.substring(0, Math.min(200, jsonData.length()))
                : "null"));

        if (!isProcessingLongPress) {
          logger.log("State was reset, but onVideoDetected called. Re-enabling...");
          isProcessingLongPress = true;
        }
        handleVideoDetected(jsonData);
      }

      @android.webkit.JavascriptInterface
      public void onVideoNotFound() {
        logger.log("=== JS CALLBACK: onVideoNotFound ===");
        runOnUiThread(() -> {
          showToast("❌ Видео не найдено на странице");
          forceResetState();
          if (callback != null)
            callback.onVideoNotFound();
        });
      }

      @android.webkit.JavascriptInterface
      public void onBlobData(String dataUrl) {
        logger.log("=== JS CALLBACK: onBlobData ===");
        logger.log("dataUrl length: " + (dataUrl != null ? dataUrl.length() : 0));

        if (!isProcessingLongPress) {
          logger.log("onBlobData called but state already reset, ignoring");
          return;
        }
        handleBlobData(dataUrl);
      }

      @android.webkit.JavascriptInterface
      public void onBlobError(String error) {
        logger.logError("=== JS CALLBACK: onBlobError ===", null);
        logger.logError("Error: " + error, null);
        runOnUiThread(() -> {
          forceResetState();
          showToast("❌ Ошибка получения видео: " + error);
          if (callback != null)
            callback.onDownloadError("Ошибка получения blob: " + error);
          showRetryDialog("Ошибка получения blob: " + error);
        });
      }

      @android.webkit.JavascriptInterface
      public void onElementTypeDetected(String type, String data) {
        logger.log("=== JS CALLBACK: onElementTypeDetected ===");
        logger.log("type: " + type + ", data: "
            + (data != null ? data.substring(0, Math.min(100, data.length())) : "null"));

        if (type == null
            || (!type.contains("video") && !type.contains("image") && !type.contains("blob"))) {
          logger.log("Element is not video/image, ignoring");
          return;
        }

        if (isProcessingLongPress) {
          logger.log("Element is video/image, running detection");
          detectVideoOnPage();
        }
      }

      @android.webkit.JavascriptInterface
      public void onTextSelected(String text) {
        logger.log("=== JS CALLBACK: onTextSelected ===");

        // Если переключатель выключен — не показываем диалог
        if (!spamBlockerManager.isLongPressMenuEnabled()) {
          logger.log("Long-press menu disabled → dialog suppressed");
          return;
        }

        if (isTextSelectionMode) {
          logger.log("Text selection mode active → dialog suppressed");
          return;
        }

        if (text != null && !text.isEmpty()) {
          handleTextSelection(text);
        }
      }
    }, "AndroidVideoDownloader");

    logger.log("JavaScript interface added");

    // Используем onLongClick как обработчик
    webView.setOnLongClickListener(this::onLongClick);
    logger.log("Long click listener set");

    webView.setOnLongClickListener(view -> onLongClick(view));

    logger.log("Long click listener set");

    webView.setOnClickListener(v -> {
      if (isProcessingLongPress) {
        logger.log("Click detected, resetting long press state");
        forceResetState();
      }
    });
    logger.log("Click listener set");

    logger.log("=== setupLongPressListener COMPLETED ===");
  }

  /**
   * Включает режим выделения текста (отключает перехват длительного нажатия)
   */
  public void enableTextSelectionMode() {
    logger.log("=== enableTextSelectionMode START ===");
    isTextSelectionMode = true;

    // Убираем перехват долгого нажатия — WebView будет выделять текст штатно
    if (webView != null) {
      webView.setOnLongClickListener(null);
      webView.setLongClickable(true);
      webView.setHapticFeedbackEnabled(true);
      logger.log("Long-click listener removed — system text selection enabled");
    }

    showToast("📝 Режим выделения текста. Выделяйте как обычно, диалоги скрыты.");

    // Автоматически выключаем режим через таймаут
    mainHandler.postDelayed(() -> {
      if (isTextSelectionMode) {
        logger.log("Text selection mode timeout");
        disableTextSelectionMode();
      }
    }, TEXT_SELECTION_TIMEOUT_MS);
  }

  private String followRedirects(String url) {
    try {
      HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
      conn.setInstanceFollowRedirects(false);
      conn.setConnectTimeout(10000);
      conn.setReadTimeout(10000);
      conn.connect();

      int responseCode = conn.getResponseCode();
      if (responseCode == HttpURLConnection.HTTP_MOVED_PERM
          || responseCode == HttpURLConnection.HTTP_MOVED_TEMP || responseCode == 307
          || responseCode == 308) {

        String newUrl = conn.getHeaderField("Location");
        conn.disconnect();

        // Если редирект ведёт на страницу входа — не скачиваем
        if (newUrl != null && (newUrl.contains("login") || newUrl.contains("auth")
            || newUrl.contains("sso") || newUrl.contains("passport"))) {
          return null;
        }
        return newUrl;
      }
      conn.disconnect();
      return url;
    } catch (Exception e) {
      return url;
    }
  }

  private void handleDzenVideo(String url, String title) {
    runOnUiThread(() -> {
      new AlertDialog.Builder(activity).setTitle("📹 Скачивание с Дзен")
          .setMessage("Прямое скачивание с этого сайта ограничено.\n\n"
              + "Сохранить ссылку на видео как HTML-файл?")
          .setPositiveButton("Сохранить ссылку", (dialog, which) -> {
            saveVideoLinkToInternal(url, title);
          }).setNegativeButton("Открыть в браузере", (dialog, which) -> {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            activity.startActivity(intent);
          }).setNeutralButton("Отмена", null).show();
    });
  }

  /**
   * Сохраняет файл во внутреннее хранилище
   * 
   * @param url      URL файла
   * @param fileName имя файла
   * @param mimeType MIME-тип файла
   */
  private void saveFileToInternal(String url, String fileName, String mimeType) {
    logger.log("=== saveFileToInternal START ===");
    logger.log("url: " + url + ", fileName: " + fileName + ", mimeType: " + mimeType);

    if (callback != null) {
      callback.onDownloadStarted(fileName);
    }

    executorService.submit(() -> {
      HttpURLConnection connection = null;
      try {
        // Определяем категорию
        FileTypeHelper.FileCategory category = FileTypeHelper.getCategoryByMimeType(mimeType);
        String categoryDir = FileTypeHelper.getSaveDirectoryName(category);
        if (categoryDir == null || categoryDir.isEmpty()) {
          categoryDir = "Downloads";
        }

        File internalDir = new File(activity.getFilesDir(), categoryDir);
        if (!internalDir.exists()) {
          internalDir.mkdirs();
        }

        String safeFileName = sanitizeFileName(fileName);
        // Добавляем расширение если нужно
        if (!safeFileName.contains(".")) {
          String ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType);
          if (ext != null && !ext.isEmpty()) {
            safeFileName += "." + ext;
          } else {
            safeFileName += ".bin";
          }
        }

        File destFile = new File(internalDir, safeFileName);
        int counter = 1;
        while (destFile.exists()) {
          String name = safeFileName;
          int dotIndex = name.lastIndexOf('.');
          if (dotIndex > 0) {
            String baseName = name.substring(0, dotIndex);
            String extension = name.substring(dotIndex);
            destFile = new File(internalDir, baseName + "_" + counter + extension);
          } else {
            destFile = new File(internalDir, name + "_" + counter);
          }
          counter++;
        }

        // Скачиваем
        URL fileUrl = new URL(url);
        connection = (HttpURLConnection) fileUrl.openConnection();
        connection.setConnectTimeout(30000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("User-Agent",
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36");
        connection.connect();

        int responseCode = connection.getResponseCode();
        if (responseCode != HttpURLConnection.HTTP_OK) {
          final int finalCode = responseCode;
          runOnUiThread(() -> {
            showToast("❌ Ошибка HTTP: " + finalCode);
            forceResetState();
            if (callback != null) {
              callback.onDownloadError("HTTP error: " + finalCode);
            }
          });
          connection.disconnect();
          return;
        }

        try (InputStream input = connection.getInputStream();
            FileOutputStream output = new FileOutputStream(destFile)) {
          byte[] buffer = new byte[8192];
          int bytesRead;
          long totalBytes = 0;
          while ((bytesRead = input.read(buffer)) != -1) {
            output.write(buffer, 0, bytesRead);
            totalBytes += bytesRead;
          }
          output.flush();
        }
        connection.disconnect();

        final String finalFileName = destFile.getName();
        final long fileSize = destFile.length();
        final String displayPath = categoryDir + "/" + finalFileName;

        runOnUiThread(() -> {
          showToast("✅ Файл сохранён:\n" + displayPath + "\n(" + formatFileSize(fileSize) + ")");
          forceResetState();
          if (callback != null) {
            callback.onDownloadSuccess(displayPath, fileSize);
          }
        });

      } catch (Exception e) {
        logger.logException("Error saving file to internal", e);
        runOnUiThread(() -> {
          showToast("❌ Ошибка сохранения: " + e.getMessage());
          forceResetState();
          if (callback != null) {
            callback.onDownloadError(e.getMessage());
          }
        });
      } finally {
        if (connection != null) {
          try {
            connection.disconnect();
          } catch (Exception ignored) {
          }
        }
      }
    });
  }

  /**
   * Показывает диалог с выбором действия для медиа-элемента
   */
  private void showMediaActionDialog(String hitExtra, View view) {
    logger.log("=== showMediaActionDialog START ===");

    String[] options = { "📥 Скачать видео (прямая ссылка)", "🔍 Найти видео через парсинг",
        "📷 Сохранить изображение", "📝 Выделить текст (режим)", "📋 Копировать ссылку" };

    new AlertDialog.Builder(activity).setTitle("📹 Действия с элементом")
        .setItems(options, (dialog, which) -> {
          switch (which) {
            case 0: // Скачать видео (прямая ссылка)
              logger.log("User chose: download video (direct)");
              isProcessingLongPress = true;
              detectVideoOnPage();
              break;
            case 1: // Найти видео через парсинг
              logger.log("User chose: find video via parser");
              isProcessingLongPress = true;
              detectVideoViaParser();
              break;
            case 2: // Сохранить изображение
              logger.log("User chose: save image");
              if (hitExtra != null && !hitExtra.isEmpty()) {
                showImageSaveDialog(hitExtra);
              } else {
                detectImageOnPage();
              }
              break;
            case 3: // Выделить текст (режим)
              logger.log("User chose: text selection mode");
              enableTextSelectionMode(); // <-- ЭТОТ МЕТОД ТЕПЕРЬ СУЩЕСТВУЕТ
              // Разрешаем стандартное выделение текста в WebView
              if (webView != null) {
                // Отключаем наш обработчик и позволяем WebView обработать
                webView.setOnLongClickListener(null);
                // Запускаем выделение текста через JS
                enableTextSelection();
              }
              break;
            case 4: // Копировать ссылку
              logger.log("User chose: copy link");
              if (hitExtra != null && !hitExtra.isEmpty()) {
                copyToClipboard(hitExtra);
              } else {
                String currentUrl = webView != null ? webView.getUrl() : "";
                if (currentUrl != null && !currentUrl.isEmpty()) {
                  copyToClipboard(currentUrl);
                } else {
                  showToast("❌ Нет ссылки для копирования");
                }
              }
              forceResetState();
              break;
          }
        }).setNegativeButton("Отмена", (dialog, which) -> {
          logger.log("User cancelled action dialog");
          forceResetState();
        }).setOnCancelListener(dialog -> {
          forceResetState();
        }).show();
  }

  /**
   * Обрабатывает редиректы и проверяет, не ведёт ли ссылка на страницу входа
   * 
   * @param url исходный URL
   * @return финальный URL или null если редирект на страницу входа
   */
  private String followRedirectsIfNeeded(String url) {
    if (url == null || url.isEmpty() || url.startsWith("blob:") || url.startsWith("data:")) {
      return url;
    }

    try {
      HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
      conn.setInstanceFollowRedirects(false);
      conn.setConnectTimeout(8000);
      conn.setReadTimeout(8000);
      conn.setRequestMethod("HEAD");
      conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36");
      conn.connect();

      int responseCode = conn.getResponseCode();

      // Обрабатываем редиректы
      if (responseCode == HttpURLConnection.HTTP_MOVED_PERM
          || responseCode == HttpURLConnection.HTTP_MOVED_TEMP || responseCode == 307
          || responseCode == 308) {

        String newUrl = conn.getHeaderField("Location");
        conn.disconnect();

        if (newUrl != null) {
          logger.log("Redirect: " + url + " -> " + newUrl);

          // Проверяем, не ведёт ли редирект на страницу входа
          String lowerNewUrl = newUrl.toLowerCase();
          if (lowerNewUrl.contains("login") || lowerNewUrl.contains("auth")
              || lowerNewUrl.contains("sso") || lowerNewUrl.contains("passport")
              || lowerNewUrl.contains("signin") || lowerNewUrl.contains("oauth")
              || lowerNewUrl.contains("authorize")) {
            logger.log("Redirect to login page detected: " + newUrl);
            return null;
          }

          // Рекурсивно обрабатываем редирект
          return followRedirectsIfNeeded(newUrl);
        }
      }

      conn.disconnect();
      return url;

    } catch (Exception e) {
      logger.logError("Error following redirects", e);
      return url;
    }
  }

  /**
   * Выключает режим выделения текста
   */
  public void disableTextSelectionMode() {
    logger.log("=== disableTextSelectionMode START ===");
    isTextSelectionMode = false;

    // Возвращаем перехват долгого нажатия
    if (webView != null) {
      webView.setOnLongClickListener(this::onLongClick);
      webView.setLongClickable(true);
      logger.log("Long-click listener restored");
    }

    showToast("📝 Режим выделения текста выключен");
  }

  /**
   * Проверяет тип файла перед скачиванием Использует FileTypeDetector для определения реального типа В случае невалидного видео предлагает сохранить ссылку
   */
  private void checkFileTypeBeforeDownload(String url, String fileName, String storageType) {
    logger.log("=== checkFileTypeBeforeDownload START ===");
    logger.log("url: " + url + ", fileName: " + fileName + ", storageType: " + storageType);

    if (url == null || url.isEmpty()) {
      runOnUiThread(() -> {
        showToast("❌ URL не может быть пустым");
        forceResetState();
        if (callback != null) {
          callback.onDownloadError("URL не может быть пустым");
        }
      });
      return;
    }

    // Для blob и data URL пропускаем проверку
    if (url.startsWith("blob:") || url.startsWith("data:")) {
      logger.log("Blob/Data URL, skipping type check");
      if (storageType.equals("internal")) {
        saveVideoToInternal(url, fileName, null);
      } else {
        saveVideoToExternal(url, fileName);
      }
      return;
    }

    // Асинхронно проверяем тип файла
    new Thread(() -> {
      try {
        logger.log("Checking file type for: " + url);
        FileTypeDetector.FileTypeInfo typeInfo = FileTypeDetector.detect(url, activity);
        logger
            .log("File type detected: " + typeInfo.mimeType + ", extension: " + typeInfo.extension);

        // Проверяем, является ли это видео или изображение
        boolean isVideo = typeInfo.mimeType != null && typeInfo.mimeType.startsWith("video/");
        boolean isImage = typeInfo.mimeType != null && typeInfo.mimeType.startsWith("image/");
        boolean isAudio = typeInfo.mimeType != null && typeInfo.mimeType.startsWith("audio/");

        // Допустимые MIME-типы для видео
        boolean isAllowedVideo = isVideo
            || (typeInfo.mimeType != null && (typeInfo.mimeType.equals("application/octet-stream")
                || typeInfo.mimeType.equals("application/x-mpegURL")
                || typeInfo.mimeType.equals("application/vnd.apple.mpegURL")));

        if (isAllowedVideo) {
          logger.log("✅ Valid video file: " + typeInfo.mimeType);
          // Продолжаем скачивание
          if (storageType.equals("internal")) {
            saveVideoToInternal(url, fileName, null);
          } else {
            saveVideoToExternal(url, fileName);
          }
          return;
        }

        if (isImage) {
          logger.log("📷 Image detected, saving as image");
          String imageFileName = generateVideoFileName(fileName, url);
          if (storageType.equals("internal")) {
            saveImageDataToInternal(url, imageFileName);
          } else {
            saveImageDataToExternal(url, imageFileName);
          }
          return;
        }

        if (isAudio) {
          logger.log("🎵 Audio detected, saving as audio");
          String audioFileName = generateVideoFileName(fileName, url);
          // ✅ Используем правильный метод с mimeType
          saveAudioFileToInternal(url, audioFileName, typeInfo.mimeType);
          return;
        }

        // ✅ ЕСЛИ НЕ ВИДЕО — ПРЕДЛАГАЕМ СОХРАНИТЬ ССЫЛКУ
        runOnUiThread(() -> {
          logger.log("⚠️ Not a video file: " + typeInfo.mimeType);

          String fileType = "неизвестный";
          if (typeInfo.mimeType != null) {
            if (typeInfo.mimeType.startsWith("text/html")) {
              fileType = "HTML-страница";
            } else if (typeInfo.mimeType.startsWith("text/")) {
              fileType = "текстовый файл";
            } else if (typeInfo.mimeType.startsWith("application/json")) {
              fileType = "JSON-файл";
            } else if (typeInfo.mimeType.startsWith("application/xml")
                || typeInfo.mimeType.startsWith("text/xml")) {
              fileType = "XML-файл";
            } else {
              fileType = typeInfo.mimeType;
            }
          }

          new AlertDialog.Builder(activity).setTitle("⚠️ Неизвестный тип файла")
              .setMessage("Файл \"" + fileName + "\" имеет тип: " + fileType
                  + "\n\nЭто не видеофайл. Возможно, требуется авторизация.\n"
                  + "Сохранить ссылку на страницу вместо видео?")
              .setPositiveButton("✅ Сохранить ссылку", (dialog, which) -> {
                logger.log("User chose to save link");
                saveVideoLinkToInternal(url, fileName);
              }).setNegativeButton("❌ Отмена", (dialog, which) -> {
                logger.log("User cancelled download");
                forceResetState();
                if (callback != null) {
                  callback.onDownloadCancelled();
                }
              }).setNeutralButton("🔄 Повторить", (dialog, which) -> {
                logger.log("User chose to retry");
                // Повторная попытка с обновлёнными заголовками
                if (storageType.equals("internal")) {
                  saveVideoToInternal(url, fileName, null);
                } else {
                  saveVideoToExternal(url, fileName);
                }
              }).show();
        });

      } catch (Exception e) {
        logger.logException("Error checking file type", e);
        // При ошибке — пробуем скачать, но с проверкой в процессе
        runOnUiThread(() -> {
          showToast("⚠️ Не удалось определить тип, пробуем скачать");
          if (storageType.equals("internal")) {
            saveVideoToInternal(url, fileName, null);
          } else {
            saveVideoToExternal(url, fileName);
          }
        });
      }
    }).start();
  }

  /**
   * Сохраняет аудио файл во внутреннее хранилище
   */
  private void saveAudioFileToInternal(String url, String fileName, String mimeType) {
    logger.log("=== saveAudioFileToInternal START ===");
    // Используем существующую логику или вызываем saveFileToInternalWithMime
    saveFileToInternalWithMime(url, fileName, mimeType);
  }

  /**
   * Универсальный метод сохранения файла с MIME-типом Сохраняет файл во внутреннее хранилище в соответствующую категорию папку
   * 
   * @param url      URL файла для скачивания
   * @param fileName предлагаемое имя файла
   * @param mimeType MIME-тип файла (определяет папку назначения)
   */
  private void saveFileToInternalWithMime(String url, String fileName, String mimeType) {
    logger.log("=== saveFileToInternalWithMime START ===");
    logger.log("url: " + url + ", fileName: " + fileName + ", mimeType: " + mimeType);

    if (url == null || url.isEmpty()) {
      runOnUiThread(() -> {
        showToast("❌ URL не может быть пустым");
        forceResetState();
        if (callback != null) {
          callback.onDownloadError("URL не может быть пустым");
        }
      });
      return;
    }

    if (callback != null) {
      callback.onDownloadStarted(fileName);
    }

    executorService.submit(() -> {
      HttpURLConnection connection = null;
      try {
        // ===== ОПРЕДЕЛЯЕМ КАТЕГОРИЮ И ПАПКУ =====
        FileTypeHelper.FileCategory category = FileTypeHelper.getCategoryByMimeType(mimeType);
        String categoryDir = FileTypeHelper.getSaveDirectoryName(category);

        // Если категория не определена — используем "Downloads"
        if (categoryDir == null || categoryDir.isEmpty()) {
          categoryDir = "Downloads";
        }

        // Особые случаи для ссылок
        if (mimeType != null
            && (mimeType.startsWith("text/html") || mimeType.startsWith("text/plain"))) {
          categoryDir = "Ссылки";
        }

        logger.log("Category: " + category + ", dir: " + categoryDir);

        // ===== СОЗДАЁМ ПАПКУ =====
        File internalDir = new File(activity.getFilesDir(), categoryDir);
        if (!internalDir.exists()) {
          boolean created = internalDir.mkdirs();
          logger.log("Internal directory created: " + categoryDir + " = " + created);
          if (!created) {
            internalDir = activity.getFilesDir();
            logger.log("Falling back to app root directory: " + internalDir.getAbsolutePath());
          }
        }

        if (!internalDir.canWrite()) {
          logger.logError("Internal directory not writable: " + internalDir.getAbsolutePath(),
              null);
          runOnUiThread(() -> {
            showToast("❌ Нет прав на запись во внутреннее хранилище");
            forceResetState();
            if (callback != null) {
              callback.onDownloadError("Нет прав на запись");
            }
          });
          return;
        }

        // ===== ГЕНЕРИРУЕМ ИМЯ ФАЙЛА =====
        String safeFileName = sanitizeFileName(fileName);
        if (safeFileName == null || safeFileName.isEmpty()) {
          safeFileName = "file_" + System.currentTimeMillis();
        }

        // Добавляем расширение если его нет
        if (!safeFileName.contains(".")) {
          String extension = getExtensionFromMimeType(mimeType);
          if (extension != null && !extension.isEmpty()) {
            safeFileName += "." + extension;
          } else {
            // Пробуем извлечь расширение из URL
            String urlExtension = getExtensionFromUrl(url);
            if (urlExtension != null && !urlExtension.isEmpty()) {
              safeFileName += "." + urlExtension;
            } else {
              safeFileName += ".bin";
            }
          }
        }

        logger.log("Safe file name: " + safeFileName);

        // ===== ОБРАБОТКА ДУБЛИКАТОВ =====
        File destFile = new File(internalDir, safeFileName);
        int counter = 1;
        while (destFile.exists()) {
          String name = safeFileName;
          int dotIndex = name.lastIndexOf('.');
          if (dotIndex > 0) {
            String baseName = name.substring(0, dotIndex);
            String extension = name.substring(dotIndex);
            destFile = new File(internalDir, baseName + "_" + counter + extension);
          } else {
            destFile = new File(internalDir, name + "_" + counter);
          }
          counter++;
        }
        logger.log("Destination file: " + destFile.getAbsolutePath());

        final String finalFileName = destFile.getName();

        // ===== СКАЧИВАЕМ ФАЙЛ =====
        // Обрабатываем редиректы
        String finalUrl = followRedirectsIfNeeded(url);
        if (finalUrl == null) {
          runOnUiThread(() -> {
            showToast("❌ Не удалось получить доступ к файлу");
            forceResetState();
            if (callback != null) {
              callback.onDownloadError("Доступ запрещён");
            }
          });
          return;
        }

        URL fileUrl = new URL(finalUrl);
        connection = (HttpURLConnection) fileUrl.openConnection();
        connection.setConnectTimeout(30000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("User-Agent",
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36");

        // Добавляем Accept заголовок
        if (mimeType != null && !mimeType.isEmpty()) {
          connection.setRequestProperty("Accept", mimeType + ", */*");
        } else {
          connection.setRequestProperty("Accept", "*/*");
        }

        connection.connect();

        int responseCode = connection.getResponseCode();
        logger.log("Response code: " + responseCode);

        if (responseCode != HttpURLConnection.HTTP_OK) {
          final int finalCode = responseCode;
          runOnUiThread(() -> {
            showToast("❌ Ошибка HTTP: " + finalCode);
            forceResetState();
            if (callback != null) {
              callback.onDownloadError("HTTP error: " + finalCode);
            }
          });
          connection.disconnect();
          return;
        }

        // ===== ПРОВЕРЯЕМ CONTENT-TYPE =====
        String actualContentType = connection.getContentType();
        logger.log("Actual Content-Type: " + actualContentType);

        // Если сервер вернул HTML вместо ожидаемого файла — сохраняем как ссылку
        if (actualContentType != null && (actualContentType.startsWith("text/html")
            || actualContentType.startsWith("text/plain"))) {
          connection.disconnect();
          logger.log("Server returned HTML, saving as link instead");
          runOnUiThread(() -> {
            showToast("⚠️ Это не файл, сохраняем ссылку");
            saveVideoLinkToInternal(url, fileName);
          });
          return;
        }

        long contentLength = connection.getContentLength();
        logger.log("Content length: " + contentLength + " bytes");

        // ===== СОХРАНЯЕМ ФАЙЛ =====
        try (InputStream input = connection.getInputStream();
            FileOutputStream output = new FileOutputStream(destFile)) {

          byte[] buffer = new byte[8192];
          int bytesRead;
          long totalBytes = 0;
          int lastPercent = -1;

          while ((bytesRead = input.read(buffer)) != -1) {
            output.write(buffer, 0, bytesRead);
            totalBytes += bytesRead;

            // Обновляем прогресс
            if (contentLength > 0) {
              int percent = (int) ((totalBytes * 100) / contentLength);
              if (percent != lastPercent && percent % 10 == 0) {
                lastPercent = percent;
                logger.log("Download progress: " + percent + "%");
                if (callback != null) {
                  callback.onDownloadProgress(percent);
                }
              }
            }
          }
          output.flush();
          logger.log("File written, total bytes: " + totalBytes);
        }
        connection.disconnect();

        final long fileSize = destFile.length();
        final String displayPath = categoryDir + "/" + finalFileName;

        // ===== СОХРАНЯЕМ ИНФОРМАЦИЮ О ФАЙЛЕ =====
        saveFileInfoToJSON(finalFileName, destFile.getAbsolutePath(), mimeType, fileSize);

        runOnUiThread(() -> {
          showToast("✅ Файл сохранён:\n" + displayPath + "\n(" + formatFileSize(fileSize) + ")");
          forceResetState();
          if (callback != null) {
            callback.onDownloadSuccess(displayPath, fileSize);
          }
        });

      } catch (SecurityException e) {
        logger.logException("Security error saving file to internal", e);
        runOnUiThread(() -> {
          showToast("❌ Нет разрешения на запись: " + e.getMessage());
          forceResetState();
          if (callback != null) {
            callback.onDownloadError(e.getMessage());
          }
        });
      } catch (Exception e) {
        logger.logException("Error saving file to internal", e);
        runOnUiThread(() -> {
          showToast("❌ Ошибка сохранения: " + e.getMessage());
          forceResetState();
          if (callback != null) {
            callback.onDownloadError(e.getMessage());
          }
        });
      } finally {
        if (connection != null) {
          try {
            connection.disconnect();
          } catch (Exception ignored) {
          }
        }
      }
    });
  }

  /**
   * Сохраняет информацию о файле в JSON файл истории загрузок
   */
  private void saveFileInfoToJSON(String fileName, String filePath, String mimeType,
      long fileSize) {
    logger.log("File saved: " + fileName + " at " + filePath + " (" + fileSize + " bytes)");

    try {
      // Создаём объект с информацией о файле
      JSONObject fileInfo = new JSONObject();
      fileInfo.put("fileName", fileName);
      fileInfo.put("filePath", filePath);
      fileInfo.put("mimeType", mimeType != null ? mimeType : "unknown");
      fileInfo.put("fileSize", fileSize);
      fileInfo.put("timestamp", System.currentTimeMillis());
      fileInfo.put("date",
          new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm:ss", java.util.Locale.getDefault())
              .format(new java.util.Date()));

      // Загружаем существующую историю
      File historyFile = new File(activity.getFilesDir(), "download_history.json");
      JSONArray historyArray = new JSONArray();

      if (historyFile.exists()) {
        try (java.io.FileReader reader = new java.io.FileReader(historyFile)) {
          StringBuilder sb = new StringBuilder();
          char[] buffer = new char[1024];
          int charsRead;
          while ((charsRead = reader.read(buffer)) != -1) {
            sb.append(buffer, 0, charsRead);
          }
          if (sb.length() > 0) {
            historyArray = new JSONArray(sb.toString());
          }
        } catch (Exception e) {
          logger.logError("Failed to read history file", e);
          historyArray = new JSONArray();
        }
      }

      // Добавляем новый файл в начало списка
      JSONArray newHistory = new JSONArray();
      newHistory.put(fileInfo);
      for (int i = 0; i < historyArray.length() && i < 99; i++) { // храним не более 100 записей
        newHistory.put(historyArray.get(i));
      }

      // Сохраняем обратно
      try (java.io.FileWriter writer = new java.io.FileWriter(historyFile)) {
        writer.write(newHistory.toString(2)); // pretty print с отступом 2
        writer.flush();
      }

      logger.log("File info saved to JSON history");

    } catch (Exception e) {
      logger.logError("Failed to save file info to JSON", e);
    }
  }

  /**
   * Получает расширение файла из MIME-типа
   */
  private String getExtensionFromMimeType(String mimeType) {
    if (mimeType == null || mimeType.isEmpty()) {
      return null;
    }

    // Таблица соответствия MIME-типов и расширений
    switch (mimeType.toLowerCase()) {
      case "image/jpeg":
      case "image/jpg":
        return "jpg";
      case "image/png":
        return "png";
      case "image/gif":
        return "gif";
      case "image/webp":
        return "webp";
      case "image/bmp":
        return "bmp";
      case "image/svg+xml":
        return "svg";
      case "video/mp4":
        return "mp4";
      case "video/webm":
        return "webm";
      case "video/mkv":
      case "video/x-matroska":
        return "mkv";
      case "video/avi":
      case "video/x-msvideo":
        return "avi";
      case "video/quicktime":
        return "mov";
      case "video/x-flv":
        return "flv";
      case "video/mpeg":
        return "mpg";
      case "video/3gpp":
        return "3gp";
      case "video/x-ms-wmv":
        return "wmv";
      case "video/mp2t":
        return "ts";
      case "application/x-mpegURL":
      case "application/vnd.apple.mpegURL":
        return "m3u8";
      case "audio/mpeg":
        return "mp3";
      case "audio/wav":
        return "wav";
      case "audio/flac":
        return "flac";
      case "audio/aac":
        return "aac";
      case "audio/ogg":
        return "ogg";
      case "audio/mp4":
        return "m4a";
      case "application/pdf":
        return "pdf";
      case "application/msword":
        return "doc";
      case "application/vnd.openxmlformats-officedocument.wordprocessingml.document":
        return "docx";
      case "application/vnd.ms-excel":
        return "xls";
      case "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet":
        return "xlsx";
      case "application/vnd.ms-powerpoint":
        return "ppt";
      case "application/vnd.openxmlformats-officedocument.presentationml.presentation":
        return "pptx";
      case "text/plain":
        return "txt";
      case "text/html":
        return "html";
      case "application/json":
        return "json";
      case "application/xml":
      case "text/xml":
        return "xml";
      case "application/zip":
        return "zip";
      case "application/x-rar-compressed":
        return "rar";
      case "application/x-7z-compressed":
        return "7z";
      case "application/vnd.android.package-archive":
        return "apk";
      default:
        return null;
    }
  }

  /**
   * Извлекает расширение из URL
   */
  private String getExtensionFromUrl(String url) {
    if (url == null || url.isEmpty()) {
      return null;
    }

    try {
      // Убираем параметры запроса
      String cleanUrl = url;
      int queryIndex = cleanUrl.indexOf('?');
      if (queryIndex > 0) {
        cleanUrl = cleanUrl.substring(0, queryIndex);
      }

      // Убираем якорь
      int fragmentIndex = cleanUrl.indexOf('#');
      if (fragmentIndex > 0) {
        cleanUrl = cleanUrl.substring(0, fragmentIndex);
      }

      // Извлекаем имя файла
      int lastSlash = cleanUrl.lastIndexOf('/');
      if (lastSlash >= 0 && lastSlash < cleanUrl.length() - 1) {
        String fileName = cleanUrl.substring(lastSlash + 1);
        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex > 0 && dotIndex < fileName.length() - 1) {
          String extension = fileName.substring(dotIndex + 1);
          // Ограничиваем длину расширения (макс 5 символов)
          if (extension.length() <= 5) {
            return extension.toLowerCase();
          }
        }
      }
    } catch (Exception e) {
      logger.logError("Error extracting extension from URL", e);
    }
    return null;
  }

  /**
   * Проверяет, является ли URL валидным видео Проверяет Content-Type через HEAD-запрос Также проверяет расширение и наличие признаков видео
   */
  private boolean isValidVideoUrl(String url) {
    if (url == null || url.isEmpty()) {
      return false;
    }

    // 1. Проверяем blob URL
    if (url.startsWith("blob:")) {
      logger.log("Blob URL detected, considered valid");
      return true;
    }

    // 2. Проверяем data URL (изображения)
    if (url.startsWith("data:")) {
      if (url.startsWith("data:video/") || url.startsWith("data:image/")) {
        return true;
      }
      return false;
    }

    // 3. Проверяем расширение
    String lowerUrl = url.toLowerCase();
    String[] videoExtensions = { ".mp4", ".webm", ".mkv", ".avi", ".mov", ".flv", ".m3u8", ".ts",
        ".wmv", ".3gp", ".m4v" };
    for (String ext : videoExtensions) {
      if (lowerUrl.endsWith(ext) || lowerUrl.contains(ext + "?")) {
        logger.log("Valid video extension found: " + ext);
        return true;
      }
    }

    // 4. Проверяем через HEAD-запрос
    HttpURLConnection conn = null;
    try {
      // Обрабатываем редиректы
      String finalUrl = followRedirectsIfNeeded(url);
      if (finalUrl == null) {
        logger.log("Redirect failed, URL invalid");
        return false;
      }

      URL videoUrl = new URL(finalUrl);
      conn = (HttpURLConnection) videoUrl.openConnection();
      conn.setRequestMethod("HEAD");
      conn.setConnectTimeout(8000);
      conn.setReadTimeout(8000);
      conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36");

      // Добавляем заголовки для обхода блокировок
      conn.setRequestProperty("Accept", "video/*, application/octet-stream");
      conn.setRequestProperty("Accept-Language", "ru-RU,ru;q=0.9,en;q=0.8");
      conn.connect();

      int responseCode = conn.getResponseCode();
      logger.log("HEAD response code: " + responseCode);

      // Если редирект на страницу входа — считаем невалидным
      String location = conn.getHeaderField("Location");
      if (location != null
          && (location.contains("login") || location.contains("auth") || location.contains("sso")
              || location.contains("passport") || location.contains("signin"))) {
        logger.log("Redirect to login page detected: " + location);
        return false;
      }

      // Проверяем Content-Type
      String contentType = conn.getContentType();
      logger.log("Content-Type: " + contentType);

      if (contentType != null) {
        // Видео MIME-типы
        if (contentType.startsWith("video/")) {
          return true;
        }
        // Допустимые для видео
        if (contentType.equals("application/octet-stream")
            || contentType.equals("application/x-mpegURL")
            || contentType.equals("application/vnd.apple.mpegURL")) {
          return true;
        }
        // Если это HTML — скорее всего это страница, а не видео
        if (contentType.startsWith("text/html") || contentType.startsWith("text/plain")) {
          logger.log("Content-Type is HTML, not a video file");
          return false;
        }
      }

      // Проверяем Content-Disposition
      String contentDisposition = conn.getHeaderField("Content-Disposition");
      if (contentDisposition != null
          && (contentDisposition.contains(".mp4") || contentDisposition.contains(".webm"))) {
        logger.log("Video file found in Content-Disposition");
        return true;
      }

      // Проверяем размер (если слишком маленький — вероятно не видео)
      long contentLength = conn.getContentLength();
      if (contentLength > 0 && contentLength < 1024) { // меньше 1KB
        logger.log("File too small to be a video: " + contentLength + " bytes");
        return false;
      }

      // Если contentLength больше 100KB — возможно видео
      if (contentLength > 100 * 1024) {
        logger.log("Large file, assuming video: " + contentLength + " bytes");
        return true;
      }

      // Если не удалось определить — проверяем расширение ещё раз
      if (lowerUrl.matches(".*\\.(mp4|webm|mkv|avi|mov|flv|m3u8|ts).*")) {
        logger.log("Valid by extension after HEAD check");
        return true;
      }

      conn.disconnect();
      return false;

    } catch (Exception e) {
      logger.logError("Error checking video URL", e);
      // При ошибке — полагаемся на расширение
      return lowerUrl.matches(".*\\.(mp4|webm|mkv|avi|mov|flv|m3u8|ts).*")
          || lowerUrl.contains("/video/") || lowerUrl.contains("/stream/")
          || lowerUrl.contains("/hls/");
    } finally {
      if (conn != null) {
        try {
          conn.disconnect();
        } catch (Exception ignored) {
        }
      }
    }
  }

  /**
   * Включает выделение текста через JavaScript
   */
  public void enableTextSelection() {
    logger.log("=== enableTextSelection START ===");

    if (webView == null) {
      showToast("❌ WebView не доступен");
      return;
    }

    // Включаем выделение текста через JS
    String jsCode = "javascript:(function() {" + "document.body.style.userSelect = 'text';"
        + "document.body.style.webkitUserSelect = 'text';" + "document.body.style.cursor = 'text';"
        + "var style = document.createElement('style');"
        + "style.textContent = '* { user-select: text !important; -webkit-user-select: text !important; }';"
        + "document.head.appendChild(style);"
        + "console.log('[TextSelection] Text selection enabled');" + "})();";

    runOnUiThread(() -> {
      try {
        webView.evaluateJavascript(jsCode, new ValueCallback<String>() {
          @Override
          public void onReceiveValue(String value) {
            logger.log("Text selection enabled via JS");
            showToast("📝 Теперь выделите текст");
            enableTextCopyOnSelection();
          }
        });
      } catch (Exception e) {
        logger.logException("Error enabling text selection", e);
        showToast("❌ Ошибка включения выделения текста");
      }
    });
  }

  /**
   * Включает копирование текста при выделении
   */
  public void enableTextCopyOnSelection() {
    logger.log("=== enableTextCopyOnSelection START ===");

    if (webView == null)
      return;

    String jsCode = "javascript:(function() {"
        + "document.addEventListener('selectionchange', function() {"
        + "    var selection = window.getSelection();"
        + "    if (selection && selection.toString().length > 0) {"
        + "        var text = selection.toString();"
        + "        console.log('[TextSelection] Selected text length: ' + text.length);"
        + "        if (window.AndroidVideoDownloader && window.AndroidVideoDownloader.onTextSelected) {"
        + "            window.AndroidVideoDownloader.onTextSelected(text);" + "        }" + "    }"
        + "});" + "console.log('[TextSelection] Selection listener added');" + "})();";

    runOnUiThread(() -> {
      try {
        webView.evaluateJavascript(jsCode, null);
        logger.log("Text selection listener added");
      } catch (Exception e) {
        logger.logException("Error adding text selection listener", e);
      }
    });
  }

  /**
   * Пытается найти видео через парсинг (использует MediaUrlRouter)
   */
  private void detectVideoViaParser() {
    logger.log("=== detectVideoViaParser START ===");

    if (webView == null) {
      logger.logError("detectVideoViaParser: webView is null", null);
      forceResetState();
      return;
    }

    String currentUrl = webView.getUrl();
    if (currentUrl == null || currentUrl.isEmpty()) {
      logger.logError("detectVideoViaParser: current URL is null", null);
      showToast("❌ Нет URL для парсинга");
      forceResetState();
      return;
    }

    logger.log("Parsing URL: " + currentUrl);
    showToast("🔍 Поиск видео через парсинг...");

    MediaUrlRouter.resolveWithTypeAsync(currentUrl, activity, result -> {
      logger.log("=== MediaUrlRouter callback received ===");

      if (result == null || result.url == null) {
        logger.log("Parser returned null");
        runOnUiThread(() -> {
          showToast("❌ Видео не найдено через парсинг");
          forceResetState();
          if (callback != null)
            callback.onVideoNotFound();
        });
        return;
      }

      logger.log("Parser result: type=" + result.type + ", url=" + result.url);

      final String videoUrl = result.url;
      final String videoTitle;

      // Определяем тип результата и имя файла
      if (result.isHls()) {
        videoTitle = "hls_video_" + System.currentTimeMillis();
        logger.log("HLS stream found, downloading...");
        runOnUiThread(() -> {
          showToast("🎬 Найден HLS поток, начинаем скачивание...");
          downloadHlsVideo(videoUrl, videoTitle);
        });
      } else if (result.isDirectFile()) {
        String fileName = android.webkit.URLUtil.guessFileName(videoUrl, null, null);
        videoTitle = (fileName != null && !fileName.isEmpty()) ? fileName
            : "video_" + System.currentTimeMillis();
        logger.log("Direct file found: " + videoTitle);

        // Проверяем, не blob ли это
        if (videoUrl.startsWith("blob:")) {
          runOnUiThread(() -> {
            showToast("🔄 Обнаружен blob URL, конвертация...");
            processBlobWithConverter(videoUrl, videoTitle);
          });
        } else {
          // Показываем диалог для скачивания
          runOnUiThread(() -> {
            showVideoDownloadDialog(videoUrl, videoTitle);
          });
        }
      } else {
        // Страница-обёртка - пробуем извлечь видео через WebView
        videoTitle = "video_" + System.currentTimeMillis();
        logger.log("Page wrapper detected, trying WebView extraction");
        runOnUiThread(() -> {
          showToast("🌐 Загрузка страницы для извлечения видео...");
          // Загружаем страницу в WebView и ждём
          startVideoDetection(webView);
        });
      }
    });
  }

  /**
   * Показывает диалог для выделения текста
   */
  private void showTextSelectionDialog() {
    logger.log("=== showTextSelectionDialog START ===");

    new AlertDialog.Builder(activity).setTitle("📝 Выделение текста")
        .setMessage("Выберите действие с текстом на странице:")
        .setPositiveButton("📋 Выделить и скопировать", (dialog, which) -> {
          logger.log("User chose: select and copy text");
          selectAndCopyText();
        }).setNegativeButton("🔍 Поиск по выделенному", (dialog, which) -> {
          logger.log("User chose: search selected text");
          searchSelectedText();
        }).setNeutralButton("Отмена", (dialog, which) -> {
          logger.log("User cancelled text selection");
          forceResetState();
        }).setOnCancelListener(dialog -> {
          forceResetState();
        }).show();
  }

  /**
   * Выделяет и копирует текст на странице
   */
  private void selectAndCopyText() {
    logger.log("=== selectAndCopyText START ===");

    if (webView == null) {
      showToast("❌ WebView не доступен");
      forceResetState();
      return;
    }

    String jsCode = "javascript:(function() {" + "var selection = window.getSelection();"
        + "if (selection && selection.toString().length > 0) {"
        + "    var text = selection.toString();"
        + "    if (window.AndroidVideoDownloader && window.AndroidVideoDownloader.onTextSelected) {"
        + "        window.AndroidVideoDownloader.onTextSelected(text);" + "    }"
        + "    return text;" + "} else {" + "    return '';" + "}" + "})();";

    runOnUiThread(() -> {
      try {
        webView.evaluateJavascript(jsCode, new ValueCallback<String>() {
          @Override
          public void onReceiveValue(String value) {
            logger.log("selectAndCopyText result: " + value);
            if (value != null && !value.isEmpty() && !value.equals("\"\"")) {
              String text = value.replaceAll("^\"|\"$", "");
              copyToClipboard(text);
              showToast("📋 Текст скопирован (" + text.length() + " символов)");
            } else {
              showToast("❌ Нет выделенного текста");
            }
            forceResetState();
          }
        });
      } catch (Exception e) {
        logger.logException("Error selecting text", e);
        showToast("❌ Ошибка выделения текста");
        forceResetState();
      }
    });
  }

  /**
   * Ищет по выделенному тексту
   */
  private void searchSelectedText() {
    logger.log("=== searchSelectedText START ===");

    if (webView == null) {
      showToast("❌ WebView не доступен");
      forceResetState();
      return;
    }

    String jsCode = "javascript:(function() {" + "var selection = window.getSelection();"
        + "if (selection && selection.toString().length > 0) {" + "    return selection.toString();"
        + "} else {" + "    return '';" + "}" + "})();";

    runOnUiThread(() -> {
      try {
        webView.evaluateJavascript(jsCode, new ValueCallback<String>() {
          @Override
          public void onReceiveValue(String value) {
            logger.log("searchSelectedText result: " + value);
            if (value != null && !value.isEmpty() && !value.equals("\"\"")) {
              String text = value.replaceAll("^\"|\"$", "");
              // Открываем поиск в новой вкладке
              String searchUrl = "https://www.google.com/search?q=" + Uri.encode(text);
              Intent intent = new Intent(activity, MAS_www.class);
              intent.putExtra("urlkey", searchUrl);
              intent.putStringArrayListExtra("list", new ArrayList<>());
              activity.startActivity(intent);
              showToast("🔍 Поиск: " + text.substring(0, Math.min(30, text.length())) + "...");
            } else {
              showToast("❌ Нет выделенного текста");
            }
            forceResetState();
          }
        });
      } catch (Exception e) {
        logger.logException("Error searching text", e);
        showToast("❌ Ошибка поиска");
        forceResetState();
      }
    });
  }

  /**
   * Обрабатывает выделенный текст
   */
  private void handleTextSelection(String text) {
    logger.log("=== handleTextSelection START ===");
    logger.log("Selected text length: " + (text != null ? text.length() : 0));

    if (text == null || text.isEmpty()) {
      showToast("❌ Текст не выбран");
      forceResetState();
      return;
    }

    // Сначала выключаем режим выделения
    disableTextSelectionMode();

    final String selectedText = text;

    new AlertDialog.Builder(activity).setTitle("📝 Выделенный текст")
        .setMessage("Выберите действие:").setPositiveButton("📋 Копировать", (dialog, which) -> {
          copyToClipboard(selectedText);
          showToast("📋 Текст скопирован (" + selectedText.length() + " символов)");
          forceResetState();
        }).setNegativeButton("🔍 Поиск", (dialog, which) -> {
          String searchUrl = "https://www.google.com/search?q=" + Uri.encode(selectedText);
          Intent intent = new Intent(activity, MAS_www.class);
          intent.putExtra("urlkey", searchUrl);
          intent.putStringArrayListExtra("list", new ArrayList<>());
          activity.startActivity(intent);
          forceResetState();
        }).setNeutralButton("Перевод", (dialog, which) -> {
          String translateUrl = "https://translate.google.com/?text=" + Uri.encode(selectedText);
          Intent intent = new Intent(activity, MAS_www.class);
          intent.putExtra("urlkey", translateUrl);
          intent.putStringArrayListExtra("list", new ArrayList<>());
          activity.startActivity(intent);
          forceResetState();
        }).setNegativeButton("Отмена", (dialog, which) -> {
          forceResetState();
        }).setOnCancelListener(dialog -> {
          forceResetState();
        }).show();
  }

  /**
   * Проверяет, включен ли режим выделения текста
   */
  public boolean isTextSelectionMode() {
    return isTextSelectionMode;
  }

  /**
   * Показывает диалог сохранения изображения
   */
  private void showImageSaveDialog(String imageUrl) {
    logger.log("=== showImageSaveDialog START ===");
    logger.log("imageUrl: " + imageUrl);

    if (imageUrl == null || imageUrl.isEmpty()) {
      logger.log("Image URL is empty");
      showToast("❌ Не удалось получить URL изображения");
      forceResetState();
      return;
    }

    // Извлекаем имя файла из URL
    String fileName = imageUrl.substring(imageUrl.lastIndexOf('/') + 1);
    // Убираем параметры запроса
    int queryIndex = fileName.indexOf('?');
    if (queryIndex > 0) {
      fileName = fileName.substring(0, queryIndex);
    }
    if (fileName.isEmpty() || !fileName.contains(".")) {
      fileName = "image_" + System.currentTimeMillis() + ".jpg";
    }

    final String finalFileName = fileName;
    final String finalImageUrl = imageUrl;

    runOnUiThread(() -> {
      new AlertDialog.Builder(activity).setTitle("📷 Сохранить изображение")
          .setMessage(
              "Сохранить изображение \"" + finalFileName + "\"?\n\n" + "Выберите место сохранения:")
          .setPositiveButton("📱 Внутреннее", (dialog, which) -> {
            logger.log("User chose internal storage for image: " + finalFileName);
            downloadImage(finalImageUrl, finalFileName, "internal");
          }).setNegativeButton("📁 Внешняя память", (dialog, which) -> {
            logger.log("User chose external storage for image: " + finalFileName);
            downloadImage(finalImageUrl, finalFileName, "external");
          }).setNeutralButton("Отмена", (dialog, which) -> {
            logger.log("User cancelled image download");
            forceResetState();
            if (callback != null)
              callback.onDownloadCancelled();
          }).setOnCancelListener(dialog -> {
            forceResetState();
            if (callback != null)
              callback.onDownloadCancelled();
          }).show();
    });
  }

  /**
   * Скачивает изображение
   */
  private void downloadImage(String imageUrl, String fileName, String storageType) {
    logger.log("=== downloadImage START ===");
    logger.log("imageUrl: " + imageUrl + ", fileName: " + fileName + ", storage: " + storageType);

    if (imageUrl == null || imageUrl.isEmpty()) {
      safeResetOnError("URL изображения пуст");
      return;
    }

    if (imageUrl.startsWith("data:image/")) {
      if (storageType.equals("internal")) {
        saveImageDataToInternal(imageUrl, fileName);
      } else {
        saveImageDataToExternal(imageUrl, fileName);
      }
      return;
    }

    if (storageType.equals("internal")) {
      downloadImageToInternal(imageUrl, fileName);
    } else {
      downloadImageToExternal(imageUrl, fileName);
    }
  }

  /**
   * Скачивает изображение во внутреннее хранилище
   */
  private void downloadImageToInternal(String imageUrl, String fileName) {
    logger.log("=== downloadImageToInternal START ===");
    logger.log("imageUrl: " + imageUrl);

    if (callback != null)
      callback.onDownloadStarted(fileName);

    new Thread(() -> {
      HttpURLConnection connection = null;
      try {
        FileTypeHelper.FileCategory category = FileTypeHelper.FileCategory.IMAGE;
        String categoryDir = FileTypeHelper.getSaveDirectoryName(category);
        if (categoryDir == null || categoryDir.isEmpty()) {
          categoryDir = "Images";
        }

        File internalDir = new File(activity.getFilesDir(), categoryDir);
        if (!internalDir.exists()) {
          boolean created = internalDir.mkdirs();
          logger.log("Internal directory created: " + categoryDir + " = " + created);
          if (!created) {
            internalDir = activity.getFilesDir();
            logger.log("Falling back to app root directory: " + internalDir.getAbsolutePath());
          }
        }

        if (!internalDir.canWrite()) {
          logger.logError("Internal directory not writable: " + internalDir.getAbsolutePath(),
              null);
          runOnUiThread(() -> {
            showToast("❌ Нет прав на запись во внутреннее хранилище");
            forceResetState();
            if (callback != null)
              callback.onDownloadError("Нет прав на запись");
          });
          return;
        }

        String safeFileName = sanitizeFileName(fileName);
        if (!safeFileName.contains(".")) {
          // Определяем расширение из URL
          if (imageUrl.toLowerCase().contains(".png"))
            safeFileName += ".png";
          else if (imageUrl.toLowerCase().contains(".gif"))
            safeFileName += ".gif";
          else if (imageUrl.toLowerCase().contains(".webp"))
            safeFileName += ".webp";
          else
            safeFileName += ".jpg";
        }

        File destFile = new File(internalDir, safeFileName);
        int counter = 1;
        while (destFile.exists()) {
          String name = safeFileName;
          int dotIndex = name.lastIndexOf('.');
          if (dotIndex > 0) {
            String baseName = name.substring(0, dotIndex);
            String extension = name.substring(dotIndex);
            destFile = new File(internalDir, baseName + "_" + counter + extension);
          } else {
            destFile = new File(internalDir, name + "_" + counter);
          }
          counter++;
        }

        URL url = new URL(imageUrl);
        connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(30000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("User-Agent",
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36");
        connection.connect();

        int responseCode = connection.getResponseCode();
        if (responseCode != HttpURLConnection.HTTP_OK) {
          logger.logError("HTTP error: " + responseCode, null);
          final int finalResponseCode = responseCode;
          runOnUiThread(() -> {
            showToast("❌ Ошибка HTTP: " + finalResponseCode);
            forceResetState();
            if (callback != null)
              callback.onDownloadError("HTTP error: " + finalResponseCode);
          });
          connection.disconnect();
          return;
        }

        try (InputStream input = connection.getInputStream();
            FileOutputStream output = new FileOutputStream(destFile)) {
          byte[] buffer = new byte[8192];
          int bytesRead;
          while ((bytesRead = input.read(buffer)) != -1) {
            output.write(buffer, 0, bytesRead);
          }
          output.flush();
        }
        connection.disconnect();

        final long fileSize = destFile.length();
        final String displayPath = categoryDir + "/" + destFile.getName();

        runOnUiThread(() -> {
          showToast(
              "✅ Изображение сохранено:\n" + displayPath + "\n(" + formatFileSize(fileSize) + ")");
          forceResetState();
          if (callback != null)
            callback.onDownloadSuccess(displayPath, fileSize);
        });

      } catch (Exception e) {
        logger.logException("Error downloading image to internal", e);
        safeResetOnError("Ошибка сохранения: " + e.getMessage());
      } finally {
        if (connection != null) {
          try {
            connection.disconnect();
          } catch (Exception ignored) {
          }
        }
      }
    }).start();
  }

  /**
   * Скачивает изображение во внешнее хранилище
   */
  private void downloadImageToExternal(String imageUrl, String fileName) {
    logger.log("=== downloadImageToExternal START ===");
    logger.log("imageUrl: " + imageUrl);

    try {
      String safeFileName = sanitizeFileName(fileName);
      if (!safeFileName.contains(".")) {
        if (imageUrl.toLowerCase().contains(".png"))
          safeFileName += ".png";
        else if (imageUrl.toLowerCase().contains(".gif"))
          safeFileName += ".gif";
        else if (imageUrl.toLowerCase().contains(".webp"))
          safeFileName += ".webp";
        else
          safeFileName += ".jpg";
      }

      File dir = new File(
          Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Images");
      if (!dir.exists()) {
        dir.mkdirs();
      }

      File destFile = new File(dir, safeFileName);
      int counter = 1;
      while (destFile.exists()) {
        String name = safeFileName;
        int dotIndex = name.lastIndexOf('.');
        if (dotIndex > 0) {
          String baseName = name.substring(0, dotIndex);
          String extension = name.substring(dotIndex);
          destFile = new File(dir, baseName + "_" + counter + extension);
        } else {
          destFile = new File(dir, name + "_" + counter);
        }
        counter++;
      }

      // Сохраняем имя файла в final переменную для использования в UI
      final String finalFileName = destFile.getName();
      final String displayPath = "Downloads/Images/" + finalFileName;

      DownloadManager.Request request = new DownloadManager.Request(Uri.parse(imageUrl));
      request.setTitle(finalFileName);
      request.setDescription("Загрузка изображения...");
      request
          .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
      request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,
          "Images/" + finalFileName);
      request.setMimeType("image/jpeg");
      request.addRequestHeader("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36");

      DownloadManager dm = (DownloadManager) activity.getSystemService(Context.DOWNLOAD_SERVICE);
      if (dm != null) {
        dm.enqueue(request);
        runOnUiThread(() -> {
          showToast("📥 Загрузка изображения начата в Downloads/Images/\n" + finalFileName);
          forceResetState();
          if (callback != null)
            callback.onDownloadSuccess(displayPath, 0);
        });
      } else {
        safeResetOnError("DownloadManager недоступен");
      }
    } catch (Exception e) {
      logger.logException("Error downloading image to external", e);
      safeResetOnError("Ошибка: " + e.getMessage());
    }
  }

  /**
   * Сохраняет data:image URL во внешнее хранилище
   */
  private void saveImageDataToExternal(String dataUrl, String fileName) {
    logger.log("=== saveImageDataToExternal START ===");

    if (callback != null)
      callback.onDownloadStarted(fileName);

    executorService.submit(() -> {
      try {
        String extension = ".jpg";
        String lowerData = dataUrl.toLowerCase();
        if (lowerData.contains("jpeg") || lowerData.contains("jpg"))
          extension = ".jpg";
        else if (lowerData.contains("png"))
          extension = ".png";
        else if (lowerData.contains("gif"))
          extension = ".gif";
        else if (lowerData.contains("webp"))
          extension = ".webp";

        String baseName = sanitizeFileName(fileName);
        int dotIndex = baseName.lastIndexOf('.');
        if (dotIndex > 0) {
          baseName = baseName.substring(0, dotIndex);
        }
        String safeFileName = baseName + extension;

        File dir = new File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "Images");
        if (!dir.exists()) {
          dir.mkdirs();
        }

        File destFile = new File(dir, safeFileName);
        int counter = 1;
        while (destFile.exists()) {
          String newName = baseName + "_" + counter + extension;
          destFile = new File(dir, newName);
          counter++;
        }

        // Сохраняем в final переменные
        final String finalFileName = destFile.getName();
        final String displayPath = "Downloads/Images/" + finalFileName;
        final long fileSize = destFile.length();

        String[] parts = dataUrl.split(",");
        if (parts.length != 2) {
          runOnUiThread(() -> {
            showToast("❌ Некорректный формат данных");
            forceResetState();
            if (callback != null)
              callback.onDownloadError("Некорректный формат данных");
          });
          return;
        }

        String base64Data = parts[1];
        byte[] decodedBytes = android.util.Base64.decode(base64Data, android.util.Base64.DEFAULT);

        try (FileOutputStream fos = new FileOutputStream(destFile)) {
          fos.write(decodedBytes);
          fos.flush();
        }

        runOnUiThread(() -> {
          showToast("✅ Изображение сохранено в Downloads/Images/\n" + finalFileName);
          forceResetState();
          if (callback != null)
            callback.onDownloadSuccess(displayPath, fileSize);
        });

      } catch (Exception e) {
        logger.logException("Error saving image data to external", e);
        safeResetOnError("Ошибка сохранения: " + e.getMessage());
      }
    });
  }

  /**
   * Пытается обнаружить изображение на странице через JavaScript
   */
  private void detectImageOnPage() {
    logger.log("=== detectImageOnPage START ===");

    if (webView == null) {
      logger.logError("detectImageOnPage: webView is null", null);
      forceResetState();
      return;
    }

    String jsCode = "javascript:(function() {" + "var img = document.querySelector('img');"
        + "if (img && img.src) {"
        + "    return JSON.stringify({url: img.src, title: document.title || 'image'});" + "}"
        + "var images = document.querySelectorAll('img[src]');"
        + "for (var i = 0; i < images.length; i++) {"
        + "    if (images[i].src && images[i].src.length > 0) {"
        + "        return JSON.stringify({url: images[i].src, title: document.title || 'image'});"
        + "    }" + "}" + "return null;" + "})();";

    runOnUiThread(() -> {
      try {
        webView.evaluateJavascript(jsCode, new ValueCallback<String>() {
          @Override
          public void onReceiveValue(String value) {
            logger.log("detectImageOnPage result: " + value);

            if (value == null || value.equals("null") || value.isEmpty()) {
              showToast("❌ Изображение не найдено");
              forceResetState();
              return;
            }

            try {
              JSONObject json = new JSONObject(value);
              String imageUrl = json.optString("url", null);
              String imageTitle = json.optString("title", "image");

              if (imageUrl != null && !imageUrl.isEmpty()) {
                showImageSaveDialog(imageUrl);
              } else {
                showToast("❌ Не удалось получить URL изображения");
                forceResetState();
              }
            } catch (JSONException e) {
              logger.logException("Error parsing image detection result", e);
              forceResetState();
            }
          }
        });
      } catch (Exception e) {
        logger.logException("Error detecting image via JS", e);
        forceResetState();
      }
    });
  }

  /**
   * Запускает детекцию видео
   */
  private void startVideoDetection(View view) {
    if (isProcessingLongPress) {
      logger.log("Already processing, forcing reset and retry");
      forceResetState();
      mainHandler.postDelayed(() -> {
        logger.log("Retry: Starting new detection");
        if (view != null) {
          view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        }
        isProcessingLongPress = true;
        detectVideoOnPage();
      }, 300);
      return;
    }

    logger.log("First time detection, performing haptic feedback");
    if (view != null) {
      view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
    }
    isProcessingLongPress = true;
    logger.log("isProcessingLongPress set to true");

    detectVideoOnPage();
  }

  /**
   * Проверяет наличие видео на странице через JavaScript (fallback)
   */
  private void checkIfVideoExists(final ValueCallback<Boolean> callback) {
    if (webView == null) {
      callback.onReceiveValue(false);
      return;
    }

    String jsCode = "javascript:(function() {" + "var video = document.querySelector('video');"
        + "if (video && video.src) {" + "    return 'true';" + "}"
        + "var sources = document.querySelectorAll('source[src]');"
        + "for (var i = 0; i < sources.length; i++) {"
        + "    if (sources[i].src && sources[i].parentElement.tagName === 'VIDEO') {"
        + "        return 'true';" + "    }" + "}" + "return 'false';" + "})();";

    runOnUiThread(() -> {
      try {
        webView.evaluateJavascript(jsCode, new ValueCallback<String>() {
          @Override
          public void onReceiveValue(String value) {
            boolean exists = value != null && value.trim().equals("\"true\"");
            logger.log("checkIfVideoExists result: " + exists);
            callback.onReceiveValue(exists);
          }
        });
      } catch (Exception e) {
        logger.logException("Error checking video exists", e);
        callback.onReceiveValue(false);
      }
    });
  }

  /**
   * Сбрасывает состояние обработки
   */
  public void resetState() {
    logger.log("resetState called, was: isProcessing=" + isProcessingLongPress + ", pendingUrl="
        + pendingVideoUrl + ", pendingTitle=" + pendingVideoTitle);
    isProcessingLongPress = false;
    pendingVideoUrl = null;
    pendingVideoTitle = null;
    mainHandler.removeCallbacksAndMessages(null);
    logger.log("resetState completed");
  }

  /**
   * Принудительно сбрасывает состояние (для экстренных случаев)
   */
  public void forceResetState() {
    logger.log("=== forceResetState called ===");
    logger.log("Before: isProcessing=" + isProcessingLongPress + ", pendingUrl=" + pendingVideoUrl
        + ", pendingTitle=" + pendingVideoTitle);

    isProcessingLongPress = false;
    pendingVideoUrl = null;
    pendingVideoTitle = null;
    mainHandler.removeCallbacksAndMessages(null);

    logger.log("After: isProcessing=" + isProcessingLongPress + ", pendingUrl=" + pendingVideoUrl
        + ", pendingTitle=" + pendingVideoTitle);
  }

  /**
   * Проверяет, выполняется ли сейчас обработка
   */
  public boolean isProcessing() {
    return isProcessingLongPress;
  }

  /**
   * Очищает ресурсы
   */
  public void cleanup() {
    logger.log("cleanup called");
    forceResetState();
    if (executorService != null && !executorService.isShutdown()) {
      executorService.shutdownNow();
    }
    logger.close();
  }

  // ==================== ПРИВАТНЫЕ МЕТОДЫ ====================

  /**
   * Запускает детекцию видео на странице через JavaScript
   */
  private void detectVideoOnPage() {
    logger.log("=== detectVideoOnPage START ===");

    if (webView == null) {
      logger.logError("detectVideoOnPage: webView is null", null);
      forceResetState();
      return;
    }

    String currentUrl = webView.getUrl();
    logger.log("Current URL: " + currentUrl);

    if (currentUrl == null || currentUrl.startsWith("about:") || currentUrl.startsWith("chrome://")
        || currentUrl.startsWith("file://") && !currentUrl.endsWith(".html")
            && !currentUrl.endsWith(".htm")) {
      logger.log("Skipping video detection for non-HTML page: " + currentUrl);
      runOnUiThread(() -> {
        showToast("❌ На этой странице нет видео");
        forceResetState();
        if (callback != null)
          callback.onVideoNotFound();
      });
      return;
    }

    logger.log("Executing JS_DETECT_VIDEO on WebView");

    runOnUiThread(() -> {
      try {
        webView.evaluateJavascript(JS_DETECT_VIDEO, new ValueCallback<String>() {
          @Override
          public void onReceiveValue(String value) {
            logger.log("=== JS_DETECT_VIDEO RESULT ===");
            logger.log("Result value: "
                + (value != null ? value.substring(0, Math.min(200, value.length())) : "null"));

            if (value == null || value.equals("null") || value.isEmpty()) {
              logger.log("Video not found via JS, trying parser fallback...");
              tryParserFallback(currentUrl);
            } else {
              logger.log("Video detection JS returned data, waiting for callback");
            }
          }
        });
        logger.log("JS_DETECT_VIDEO executed successfully");
      } catch (Exception e) {
        logger.logException("Error executing video detection JS", e);
        tryParserFallback(currentUrl);
      }
    });
  }

  /**
   * Fallback через парсинг, если JavaScript не нашёл видео
   */
  private void tryParserFallback(String pageUrl) {
    logger.log("=== tryParserFallback START ===");
    logger.log("Page URL: " + pageUrl);

    MediaUrlRouter.resolveWithTypeAsync(pageUrl, activity, result -> {
      logger.log("MediaUrlRouter callback received");

      if (result == null || result.url == null) {
        logger.log("Parser fallback failed: no video found");
        runOnUiThread(() -> {
          showToast("❌ Видео не найдено");
          forceResetState();
          if (callback != null)
            callback.onVideoNotFound();
        });
        return;
      }

      logger.log("Parser fallback found: type=" + result.type + ", url=" + result.url);

      String videoUrl = result.url;
      String videoTitle;

      if (result.isHls()) {
        videoTitle = "hls_video_" + System.currentTimeMillis();
      } else if (result.isDirectFile()) {
        String fileName = android.webkit.URLUtil.guessFileName(videoUrl, null, null);
        videoTitle = (fileName != null && !fileName.isEmpty()) ? fileName
            : "video_" + System.currentTimeMillis();
      } else {
        videoTitle = "video_" + System.currentTimeMillis();
      }

      logger.log("Video from parser: title=" + videoTitle + ", url=" + videoUrl);

      pendingVideoUrl = videoUrl;
      pendingVideoTitle = videoTitle;

      runOnUiThread(() -> {
        showVideoDownloadDialog(videoUrl, videoTitle);
      });
    });
  }

  /**
   * Извлекает домен из URL
   */
  /**
   * Извлекает домен из URL (поддерживает blob URL)
   */
  private String getDomainFromUrl(String url) {
    if (url == null)
      return null;
    try {
      // Для blob URL извлекаем домен из вложенного URL
      String cleanUrl = url;
      if (url.startsWith("blob:")) {
        cleanUrl = url.substring(5); // убираем "blob:"
      }
      Uri uri = Uri.parse(cleanUrl);
      String host = uri.getHost();
      if (host == null)
        return null;
      return host.replaceFirst("^www\\.", "").toLowerCase();
    } catch (Exception e) {
      logger.logException("Error extracting domain from URL: " + url, e);
      return null;
    }
  }

  /**
   * Обрабатывает обнаруженное видео
   */
  private void handleVideoDetected(String jsonData) {
    logger.log("=== handleVideoDetected START ===");
    logger.log("jsonData: "
        + (jsonData != null ? jsonData.substring(0, Math.min(200, jsonData.length())) : "null"));

    try {
      JSONObject json = new JSONObject(jsonData);
      String videoUrl = json.optString("url", null);
      String videoTitle = json.optString("title", "файл");
      String type = json.optString("type", "video");

      logger.log("Parsed data: title=" + videoTitle + ", url=" + videoUrl + ", type=" + type);

      if (videoUrl == null || videoUrl.isEmpty()) {
        logger.log("Video URL is empty");
        runOnUiThread(() -> {
          showToast("❌ Не удалось получить URL");
          forceResetState();
          if (callback != null)
            callback.onVideoNotFound();
        });
        return;
      }

      pendingVideoUrl = videoUrl;
      pendingVideoTitle = videoTitle;
      logger.log("Pending data set: url=" + pendingVideoUrl + ", title=" + pendingVideoTitle);

      if (callback != null) {
        callback.onVideoDetected(videoUrl, videoTitle);
        logger.log("Callback notified: onVideoDetected");
      }

      // ===== ОПРЕДЕЛЯЕМ ТИП ФАЙЛА =====
      String fileType = determineFileType(videoUrl, videoTitle);
      logger.log("Detected file type: " + fileType);

      // ===== ОБРАБОТКА BLOB URL =====
      if (videoUrl.startsWith("blob:")) {
        // Для Дзен и Яндекс используем специальный метод сохранения ссылки
        if (videoUrl.contains("dzen.ru") || videoUrl.contains("yandex.ru")) {
          logger.log("Dzen.ru/Yandex blob detected, saving as link");
          downloadDzenVideo(videoTitle);
          return;
        }

        // Для blob используем конвертер
        logger.log("Blob URL detected, using MAS_BlobUrlConverter");
        processBlobWithConverter(videoUrl, videoTitle);
        return;
      }

      // ===== ОБРАБОТКА DATA URL (изображения) =====
      if (videoUrl.startsWith("data:image/")) {
        logger.log("Data image URL detected, saving as image");
        saveImageDataToInternal(videoUrl, videoTitle);
        return;
      }

      // ===== ОБРАБОТКА DATA URL (другие типы) =====
      if (videoUrl.startsWith("data:")) {
        logger.log("Data URL detected, saving directly");
        saveDataUrlToInternal(videoUrl, videoTitle, fileType);
        return;
      }

      // ===== ОБРАБОТКА HTTP/HTTPS URL =====
      if (videoUrl.startsWith("http://") || videoUrl.startsWith("https://")) {
        // Проверяем, является ли это прямым файлом
        if (isDirectFileUrl(videoUrl)) {
          logger.log("Direct file URL detected");
          checkVideoAvailability(videoUrl, videoTitle);
          return;
        }

        // Иначе используем парсинг
        logger.log("HTTP/HTTPS URL, checking availability...");
        checkVideoAvailability(videoUrl, videoTitle);
        return;
      }

      // Неизвестный тип
      logger.log("Unknown URL scheme: " + videoUrl);
      safeResetOnError("Неизвестный тип URL: " + videoUrl);

    } catch (JSONException e) {
      logger.logException("Failed to parse video detection data", e);
      safeResetOnError("Ошибка обработки данных: " + e.getMessage());
    } catch (Exception e) {
      logger.logException("Error in handleVideoDetected", e);
      safeResetOnError("Ошибка: " + e.getMessage());
    }
  }

  private void downloadDzenVideo(String videoTitle) {
    logger.log("=== downloadDzenVideo START ===");
    logger.log("Video title: " + videoTitle);
    logger.log("Video URL: " + pendingVideoUrl);

    runOnUiThread(() -> {
      new AlertDialog.Builder(activity).setTitle("📹 Сохранение видео с Дзен")
          .setMessage("Прямое скачивание с Дзен недоступно.\n\n"
              + "Сохранить ссылку на видео во внутреннее хранилище?\n"
              + "Ссылка будет сохранена в папку \"Ссылки\".")
          .setPositiveButton("📱 Сохранить ссылку", (dialog, which) -> {
            logger.log("User chose to save link to internal storage");
            saveVideoLinkToInternal(pendingVideoUrl, videoTitle);
          }).setNegativeButton("🌐 Открыть в браузере", (dialog, which) -> {
            logger.log("User chose to open in browser");
            try {
              String pageUrl = webView != null ? webView.getUrl() : pendingVideoUrl;
              Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(pageUrl));
              browserIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
              activity.startActivity(browserIntent);
              logger.log("Browser opened with URL: " + pageUrl);
            } catch (Exception e) {
              logger.logException("Failed to open in browser", e);
              showToast("❌ Не удалось открыть в браузере");
            }
            forceResetState();
            if (callback != null)
              callback.onDownloadCancelled();
          }).setNeutralButton("📋 Копировать ссылку", (dialog, which) -> {
            logger.log("User chose to copy link");
            copyToClipboard(pendingVideoUrl);
          }).setOnCancelListener(dialog -> {
            logger.log("User cancelled dzen download");
            forceResetState();
            if (callback != null)
              callback.onDownloadCancelled();
          }).show();
    });
  }

  /**
   * Проверяет, является ли URL прямым файлом (по расширению)
   */
  private boolean isDirectFileUrl(String url) {
    if (url == null)
      return false;
    String lowerUrl = url.toLowerCase();

    // Изображения
    if (lowerUrl.endsWith(".jpg") || lowerUrl.endsWith(".jpeg") || lowerUrl.endsWith(".png")
        || lowerUrl.endsWith(".gif") || lowerUrl.endsWith(".webp") || lowerUrl.endsWith(".bmp")
        || lowerUrl.endsWith(".svg") || lowerUrl.endsWith(".ico")) {
      return true;
    }

    // Видео
    if (lowerUrl.endsWith(".mp4") || lowerUrl.endsWith(".webm") || lowerUrl.endsWith(".mkv")
        || lowerUrl.endsWith(".avi") || lowerUrl.endsWith(".mov") || lowerUrl.endsWith(".flv")
        || lowerUrl.endsWith(".m3u8") || lowerUrl.endsWith(".ts")) {
      return true;
    }

    // Аудио
    if (lowerUrl.endsWith(".mp3") || lowerUrl.endsWith(".wav") || lowerUrl.endsWith(".flac")
        || lowerUrl.endsWith(".aac") || lowerUrl.endsWith(".ogg") || lowerUrl.endsWith(".m4a")) {
      return true;
    }

    // Документы
    if (lowerUrl.endsWith(".pdf") || lowerUrl.endsWith(".doc") || lowerUrl.endsWith(".docx")
        || lowerUrl.endsWith(".xls") || lowerUrl.endsWith(".xlsx") || lowerUrl.endsWith(".ppt")
        || lowerUrl.endsWith(".pptx") || lowerUrl.endsWith(".txt") || lowerUrl.endsWith(".json")
        || lowerUrl.endsWith(".xml") || lowerUrl.endsWith(".zip") || lowerUrl.endsWith(".rar")
        || lowerUrl.endsWith(".apk")) {
      return true;
    }

    return false;
  }

  /**
   * Сохраняет data URL во внутреннее хранилище (универсальный метод)
   */
  private void saveDataUrlToInternal(String dataUrl, String fileName, String fileType) {
    logger.log("=== saveDataUrlToInternal START ===");
    logger.log("fileType: " + fileType);

    if (fileType != null && fileType.startsWith("image/")) {
      saveImageDataToInternal(dataUrl, fileName);
      return;
    }

    // Для остальных типов используем универсальное сохранение
    String extension = ".bin";
    if (fileType != null) {
      if (fileType.contains("video"))
        extension = ".mp4";
      else if (fileType.contains("audio"))
        extension = ".mp3";
      else if (fileType.contains("pdf"))
        extension = ".pdf";
      else if (fileType.contains("text"))
        extension = ".txt";
    }

    saveDataUrlAsFileToInternal(dataUrl, fileName, extension);
  }

  /**
   * Сохраняет data URL как файл во внутреннее хранилище
   */
  private void saveDataUrlAsFileToInternal(String dataUrl, String fileName, String extension) {
    logger.log("=== saveDataUrlAsFileToInternal START ===");
    logger.log("extension: " + extension);

    if (callback != null)
      callback.onDownloadStarted(fileName);

    executorService.submit(() -> {
      try {
        // Определяем категорию OTHER
        String categoryDir = "Downloads";

        File internalDir = new File(activity.getFilesDir(), categoryDir);
        if (!internalDir.exists()) {
          boolean created = internalDir.mkdirs();
          logger.log("Internal directory created: " + categoryDir + " = " + created);
          if (!created) {
            internalDir = activity.getFilesDir();
            logger.log("Falling back to app root directory: " + internalDir.getAbsolutePath());
          }
        }

        if (!internalDir.canWrite()) {
          logger.logError("Internal directory not writable: " + internalDir.getAbsolutePath(),
              null);
          runOnUiThread(() -> {
            showToast("❌ Нет прав на запись во внутреннее хранилище");
            forceResetState();
            if (callback != null)
              callback.onDownloadError("Нет прав на запись");
          });
          return;
        }

        String baseName = sanitizeFileName(fileName);
        if (baseName.isEmpty())
          baseName = "file_" + System.currentTimeMillis();

        int dotIndex = baseName.lastIndexOf('.');
        if (dotIndex > 0) {
          baseName = baseName.substring(0, dotIndex);
        }

        String safeFileName = baseName + extension;
        logger.log("File name: " + safeFileName);

        File destFile = new File(internalDir, safeFileName);
        int counter = 1;
        while (destFile.exists()) {
          String newName = baseName + "_" + counter + extension;
          destFile = new File(internalDir, newName);
          counter++;
        }

        logger.log("Destination file: " + destFile.getAbsolutePath());

        String[] parts = dataUrl.split(",");
        if (parts.length != 2) {
          logger.logError("Invalid data URL format", null);
          runOnUiThread(() -> {
            showToast("❌ Некорректный формат данных");
            forceResetState();
            if (callback != null)
              callback.onDownloadError("Некорректный формат данных");
          });
          return;
        }

        String base64Data = parts[1];
        byte[] decodedBytes = android.util.Base64.decode(base64Data, android.util.Base64.DEFAULT);
        logger.log("Decoded bytes: " + (decodedBytes != null ? decodedBytes.length : 0));

        if (decodedBytes == null || decodedBytes.length == 0) {
          logger.logError("Decoded bytes is null or empty", null);
          runOnUiThread(() -> {
            showToast("❌ Пустые данные");
            forceResetState();
            if (callback != null)
              callback.onDownloadError("Пустые данные");
          });
          return;
        }

        try (FileOutputStream fos = new FileOutputStream(destFile)) {
          fos.write(decodedBytes);
          fos.flush();
          logger.log("File written successfully, size: " + destFile.length());
        }

        final String finalFileName = destFile.getName();
        final long fileSize = destFile.length();
        final String displayPath = categoryDir + "/" + finalFileName;

        runOnUiThread(() -> {
          showToast("✅ Файл сохранён:\n" + displayPath + "\n(" + formatFileSize(fileSize) + ")");
          forceResetState();
          if (callback != null)
            callback.onDownloadSuccess(displayPath, fileSize);
        });

      } catch (SecurityException e) {
        logger.logException("Security error saving file to internal", e);
        runOnUiThread(() -> {
          showToast("❌ Нет разрешения на запись: " + e.getMessage());
          forceResetState();
          if (callback != null)
            callback.onDownloadError(e.getMessage());
        });
      } catch (Exception e) {
        logger.logException("Error saving file to internal", e);
        runOnUiThread(() -> {
          showToast("❌ Ошибка сохранения: " + e.getMessage());
          forceResetState();
          if (callback != null)
            callback.onDownloadError(e.getMessage());
        });
      }
    });
  }

  /**
   * Сохраняет data:image URL во внутреннее хранилище
   */
  private void saveImageDataToInternal(String dataUrl, String fileName) {
    logger.log("=== saveImageDataToInternal START ===");
    logger.log("dataUrl: " + dataUrl.substring(0, Math.min(100, dataUrl.length())) + "...");

    if (callback != null)
      callback.onDownloadStarted(fileName);

    executorService.submit(() -> {
      try {
        // Определяем категорию IMAGE
        FileTypeHelper.FileCategory category = FileTypeHelper.FileCategory.IMAGE;
        String categoryDir = FileTypeHelper.getSaveDirectoryName(category);
        if (categoryDir == null || categoryDir.isEmpty()) {
          categoryDir = "Images";
        }

        logger.log("Category dir: " + categoryDir);

        // Создаём внутреннюю папку
        File internalDir = new File(activity.getFilesDir(), categoryDir);
        if (!internalDir.exists()) {
          boolean created = internalDir.mkdirs();
          logger.log("Internal directory created: " + categoryDir + " = " + created);
          if (!created) {
            internalDir = activity.getFilesDir();
            logger.log("Falling back to app root directory: " + internalDir.getAbsolutePath());
          }
        }

        if (!internalDir.canWrite()) {
          logger.logError("Internal directory not writable: " + internalDir.getAbsolutePath(),
              null);
          runOnUiThread(() -> {
            showToast("❌ Нет прав на запись во внутреннее хранилище");
            forceResetState();
            if (callback != null)
              callback.onDownloadError("Нет прав на запись");
          });
          return;
        }

        // Определяем расширение из data URL
        String extension = ".png";
        String lowerData = dataUrl.toLowerCase();
        if (lowerData.contains("jpeg") || lowerData.contains("jpg"))
          extension = ".jpg";
        else if (lowerData.contains("gif"))
          extension = ".gif";
        else if (lowerData.contains("webp"))
          extension = ".webp";
        else if (lowerData.contains("svg"))
          extension = ".svg";

        // Генерируем имя файла
        String baseName = sanitizeFileName(fileName);
        if (baseName.isEmpty())
          baseName = "image_" + System.currentTimeMillis();

        int dotIndex = baseName.lastIndexOf('.');
        if (dotIndex > 0) {
          baseName = baseName.substring(0, dotIndex);
        }

        String safeFileName = baseName + extension;
        logger.log("File name: " + safeFileName);

        // Обработка дубликатов
        File destFile = new File(internalDir, safeFileName);
        int counter = 1;
        while (destFile.exists()) {
          String newName = baseName + "_" + counter + extension;
          destFile = new File(internalDir, newName);
          counter++;
        }

        // Сохраняем в final переменные
        final String finalFileName = destFile.getName();
        final String displayPath = categoryDir + "/" + finalFileName;

        // Извлекаем данные из data URL
        String[] parts = dataUrl.split(",");
        if (parts.length != 2) {
          runOnUiThread(() -> {
            showToast("❌ Некорректный формат данных");
            forceResetState();
            if (callback != null)
              callback.onDownloadError("Некорректный формат данных");
          });
          return;
        }

        String base64Data = parts[1];
        byte[] decodedBytes = android.util.Base64.decode(base64Data, android.util.Base64.DEFAULT);
        logger.log("Decoded bytes: " + (decodedBytes != null ? decodedBytes.length : 0));

        if (decodedBytes == null || decodedBytes.length == 0) {
          logger.logError("Decoded bytes is null or empty", null);
          runOnUiThread(() -> {
            showToast("❌ Пустые данные изображения");
            forceResetState();
            if (callback != null)
              callback.onDownloadError("Пустые данные");
          });
          return;
        }

        try (FileOutputStream fos = new FileOutputStream(destFile)) {
          fos.write(decodedBytes);
          fos.flush();
          logger.log("Image written successfully, size: " + destFile.length());
        }

        final long fileSize = destFile.length();

        runOnUiThread(() -> {
          showToast(
              "✅ Изображение сохранено:\n" + displayPath + "\n(" + formatFileSize(fileSize) + ")");
          forceResetState();
          if (callback != null)
            callback.onDownloadSuccess(displayPath, fileSize);
        });

      } catch (SecurityException e) {
        logger.logException("Security error saving image to internal", e);
        runOnUiThread(() -> {
          showToast("❌ Нет разрешения на запись: " + e.getMessage());
          forceResetState();
          if (callback != null)
            callback.onDownloadError(e.getMessage());
        });
      } catch (Exception e) {
        logger.logException("Error saving image to internal", e);
        runOnUiThread(() -> {
          showToast("❌ Ошибка сохранения: " + e.getMessage());
          forceResetState();
          if (callback != null)
            callback.onDownloadError(e.getMessage());
        });
      }
    });
  }

  /**
   * Определяет тип файла по URL и заголовку
   */
  private String determineFileType(String url, String title) {
    logger.log("=== determineFileType START ===");
    logger.log("url: " + url + ", title: " + title);

    if (url == null)
      return "unknown";

    String lowerUrl = url.toLowerCase();
    String lowerTitle = title != null ? title.toLowerCase() : "";

    // Проверяем MIME-тип в data URL
    if (lowerUrl.startsWith("data:")) {
      if (lowerUrl.startsWith("data:image/")) {
        if (lowerUrl.contains("jpeg") || lowerUrl.contains("jpg"))
          return "image/jpeg";
        if (lowerUrl.contains("png"))
          return "image/png";
        if (lowerUrl.contains("gif"))
          return "image/gif";
        if (lowerUrl.contains("webp"))
          return "image/webp";
        if (lowerUrl.contains("svg"))
          return "image/svg+xml";
        return "image/*";
      }
      if (lowerUrl.startsWith("data:video/"))
        return "video/*";
      if (lowerUrl.startsWith("data:audio/"))
        return "audio/*";
      if (lowerUrl.startsWith("data:application/pdf"))
        return "application/pdf";
      if (lowerUrl.startsWith("data:text/plain"))
        return "text/plain";
      return "application/octet-stream";
    }

    // Проверяем расширения в URL
    String[] imageExts = { ".jpg", ".jpeg", ".png", ".gif", ".webp", ".bmp", ".svg", ".ico" };
    for (String ext : imageExts) {
      if (lowerUrl.endsWith(ext) || lowerUrl.contains(ext + "?")) {
        return "image/*";
      }
    }

    String[] videoExts = { ".mp4", ".webm", ".mkv", ".avi", ".mov", ".flv", ".m3u8", ".ts" };
    for (String ext : videoExts) {
      if (lowerUrl.endsWith(ext) || lowerUrl.contains(ext + "?")) {
        return "video/*";
      }
    }

    String[] audioExts = { ".mp3", ".wav", ".flac", ".aac", ".ogg", ".m4a" };
    for (String ext : audioExts) {
      if (lowerUrl.endsWith(ext) || lowerUrl.contains(ext + "?")) {
        return "audio/*";
      }
    }

    String[] docExts = { ".pdf", ".doc", ".docx", ".xls", ".xlsx", ".ppt", ".pptx", ".txt" };
    for (String ext : docExts) {
      if (lowerUrl.endsWith(ext) || lowerUrl.contains(ext + "?")) {
        return "application/*";
      }
    }

    // Проверяем заголовок
    if (lowerTitle.contains("видео") || lowerTitle.contains("video") || lowerTitle.contains("ролик")
        || lowerTitle.contains("клип")) {
      return "video/*";
    }
    if (lowerTitle.contains("фото") || lowerTitle.contains("photo")
        || lowerTitle.contains("изображение") || lowerTitle.contains("image")
        || lowerTitle.contains("картинка") || lowerTitle.contains("pic")) {
      return "image/*";
    }

    // Для blob URL пробуем определить по контексту
    if (url.startsWith("blob:")) {
      // Проверяем, что URL содержит признаки видео
      if (url.contains("video") || url.contains("dzen.ru") && lowerTitle.contains("сек")) {
        return "video/*";
      }
      return "application/octet-stream"; // неизвестный blob
    }

    return "unknown";
  }

  /**
   * Сохраняет ссылку на видео в файл
   */
  private void saveVideoLink(String videoUrl, String videoTitle) {
    logger.log("=== saveVideoLink START ===");
    logger.log("videoUrl: " + videoUrl + ", videoTitle: " + videoTitle);

    try {
      String fileName = generateVideoFileName(videoTitle, videoUrl);
      if (!fileName.endsWith(".html")) {
        fileName = fileName + ".html";
      }

      File dir = new File(
          Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Videos");
      if (!dir.exists()) {
        dir.mkdirs();
      }

      File destFile = new File(dir, fileName);
      int counter = 1;
      while (destFile.exists()) {
        String name = fileName;
        int dotIndex = name.lastIndexOf('.');
        if (dotIndex > 0) {
          String baseName = name.substring(0, dotIndex);
          String extension = name.substring(dotIndex);
          destFile = new File(dir, baseName + "_" + counter + extension);
        } else {
          destFile = new File(dir, name + "_" + counter);
        }
        counter++;
      }

      String htmlContent = generateLinkHtml(videoUrl, videoTitle);

      try (FileOutputStream fos = new FileOutputStream(destFile)) {
        fos.write(htmlContent.getBytes("UTF-8"));
        fos.flush();
      }

      final String finalFileName = destFile.getName();
      final long fileSize = destFile.length();
      final String displayPath = "Downloads/Videos/" + finalFileName;

      runOnUiThread(() -> {
        showToast("✅ Ссылка сохранена в Downloads/Videos/\n" + finalFileName);
        forceResetState();
        if (callback != null)
          callback.onDownloadSuccess(displayPath, fileSize);
      });

    } catch (Exception e) {
      logger.logException("Error saving video link", e);
      runOnUiThread(() -> {
        showToast("❌ Ошибка сохранения ссылки: " + e.getMessage());
        forceResetState();
        if (callback != null)
          callback.onDownloadError(e.getMessage());
      });
    }
  }

  /**
   * Генерирует HTML для ссылки на видео
   */
  private String generateLinkHtml(String videoUrl, String videoTitle) {
    String safeTitle = videoTitle != null ? videoTitle : "Видео";
    String safeUrl = videoUrl != null ? videoUrl : "";
    String cleanTitle = safeTitle.replaceAll("[<>\"\'&]", "").replaceAll("\\s+", " ").trim();
    if (cleanTitle.length() > 50) {
      cleanTitle = cleanTitle.substring(0, 47) + "...";
    }

    return "<!DOCTYPE html>\n" + "<html>\n" + "<head>\n" + "    <meta charset=\"UTF-8\">\n"
        + "    <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n"
        + "    <title>" + cleanTitle + " - ссылка</title>\n" + "    <style>\n"
        + "        body{font-family:sans-serif;padding:20px;text-align:center;background:#1a1a2e;color:#e0e0e0;}\n"
        + "        .container{max-width:600px;margin:0 auto;background:#16213e;padding:30px;border-radius:16px;}\n"
        + "        .icon{font-size:48px;}\n" + "        h2{color:#e0e0e0;word-break:break-word;}\n"
        + "        .url-box{background:#0f3460;padding:15px;border-radius:8px;word-break:break-all;font-size:12px;color:#88ccff;}\n"
        + "        .btn{display:inline-block;padding:12px 24px;background:#4285f4;color:white;text-decoration:none;border-radius:8px;margin:10px;border:none;cursor:pointer;font-size:16px;}\n"
        + "        .btn:hover{background:#5a95f5;}\n"
        + "        .info{color:#888;font-size:12px;margin-top:20px;}\n" + "    </style>\n"
        + "</head>\n" + "<body>\n" + "    <div class=\"container\">\n"
        + "        <div class=\"icon\">📹</div>\n" + "        <h2>" + cleanTitle + "</h2>\n"
        + "        <div class=\"url-box\">" + safeUrl + "</div>\n"
        + "        <button class=\"btn\" onclick=\"openVideo()\">🌐 Открыть видео</button>\n"
        + "        <button class=\"btn\" onclick=\"copyUrl()\" style=\"background:#555;\">📋 Копировать ссылку</button>\n"
        + "        <div class=\"info\">Ссылка сохранена "
        + new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.getDefault())
            .format(new java.util.Date())
        + "</div>\n" + "    </div>\n" + "    <script>\n" + "        var videoUrl = '"
        + safeUrl.replace("'", "\\'") + "';\n"
        + "        function openVideo() { window.location.href = videoUrl; }\n"
        + "        function copyUrl() {\n"
        + "            navigator.clipboard.writeText(videoUrl).then(function() {\n"
        + "                alert('Ссылка скопирована!');\n" + "            }).catch(function() {\n"
        + "                prompt('Скопируйте ссылку:', videoUrl);\n" + "            });\n"
        + "        }\n" + "    </script>\n" + "</body>\n" + "</html>";
  }

  /**
   * Копирует ссылку в буфер обмена
   */
  private void copyToClipboard(String text) {
    logger.log("=== copyToClipboard START ===");
    logger.log("Text: " + text);

    try {
      ClipboardManager clipboard = (ClipboardManager) activity
          .getSystemService(Context.CLIPBOARD_SERVICE);
      if (clipboard != null) {
        ClipData clip = ClipData.newPlainText("video_url", text);
        clipboard.setPrimaryClip(clip);
        showToast("📋 Ссылка скопирована в буфер обмена");
        logger.log("URL copied to clipboard");
      } else {
        showToast("❌ Не удалось скопировать ссылку");
      }
    } catch (Exception e) {
      logger.logException("Error copying to clipboard", e);
      showToast("❌ Ошибка копирования: " + e.getMessage());
    }

    forceResetState();
    if (callback != null)
      callback.onDownloadCancelled();
  }

  /**
   * Обрабатывает blob URL через MAS_BlobUrlConverter
   */
  private void processBlobWithConverter(String blobUrl, String videoTitle) {
    logger.log("=== processBlobWithConverter START ===");
    logger.log("blobUrl: " + blobUrl);
    logger.log("videoTitle: " + videoTitle);

    runOnUiThread(() -> {
      try {
        logger.log("Creating MAS_BlobUrlConverter instance");
        MAS_BlobUrlConverter converter = new MAS_BlobUrlConverter(activity, "Videos");

        logger.log("Setting OnBlobConversionListener");
        converter.setOnBlobConversionListener(new MAS_BlobUrlConverter.OnBlobConversionListener() {
          @Override
          public void onBlobConvertedToDataUrl(String dataUrl, String mimeType) {
            logger.log("=== BLOB CONVERTED SUCCESSFULLY ===");
            logger.log("mimeType: " + mimeType);
            logger.log("dataUrl length: " + (dataUrl != null ? dataUrl.length() : 0));
            String fileName = videoTitle + ".mp4";
            showBlobSaveDialogForVideo(dataUrl, fileName);
          }

          @Override
          public void onConversionError(String errorMessage) {
            logger.logError("=== BLOB CONVERSION ERROR ===", null);
            logger.logError("errorMessage: " + errorMessage, null);

            runOnUiThread(() -> {
              forceResetState();
              showToast("❌ Ошибка конвертации: " + errorMessage);
              if (callback != null)
                callback.onDownloadError(errorMessage);
              // Для ошибки конвертации показываем альтернативные варианты
              showAlternativeOptions(blobUrl, videoTitle);
            });
          }

          @Override
          public void onProgressUpdate(int percent) {
            logger.log("Blob conversion progress: " + percent + "%");
            if (callback != null)
              callback.onDownloadProgress(percent);
          }
        });

        logger.log("Adding JavaScript interface 'AndroidBridge'");
        webView.addJavascriptInterface(converter, "AndroidBridge");

        logger.log("Calling converter.convertBlobToDataUrl()");
        converter.convertBlobToDataUrl(webView, blobUrl);
        logger.log("converter.convertBlobToDataUrl() completed");

      } catch (Exception e) {
        logger.logException("processBlobWithConverter error", e);
        runOnUiThread(() -> {
          forceResetState();
          showToast("❌ Ошибка: " + e.getMessage());
          if (callback != null)
            callback.onDownloadError(e.getMessage());
          showAlternativeOptions(blobUrl, videoTitle);
        });
      }
    });
  }

  /**
   * Пытается получить blob через XHR (альтернативный метод)
   */
  private void fetchBlobViaXHR() {
    logger.log("=== fetchBlobViaXHR START ===");

    if (webView == null) {
      logger.logError("fetchBlobViaXHR: webView is null", null);
      safeResetOnError("WebView не доступен");
      return;
    }

    logger.log("Executing JS_FETCH_BLOB on WebView");

    runOnUiThread(() -> {
      try {
        webView.evaluateJavascript(JS_FETCH_BLOB, new ValueCallback<String>() {
          @Override
          public void onReceiveValue(String value) {
            logger.log("fetchBlobViaXHR result: " + value);
          }
        });
        logger.log("JS_FETCH_BLOB executed");
      } catch (Exception e) {
        logger.logException("fetchBlobViaXHR error", e);
        if (pendingVideoUrl != null) {
          logger.log("Falling back to processBlobWithConverter");
          processBlobWithConverter(pendingVideoUrl,
              pendingVideoTitle != null ? pendingVideoTitle : "video");
        } else {
          safeResetOnError("Ошибка получения blob: " + e.getMessage());
        }
      }
    });

    mainHandler.postDelayed(() -> {
      if (isProcessingLongPress) {
        logger.log("fetchBlobViaXHR timeout, trying converter...");
        if (pendingVideoUrl != null) {
          processBlobWithConverter(pendingVideoUrl,
              pendingVideoTitle != null ? pendingVideoTitle : "video");
        } else {
          safeResetOnError("Таймаут получения видео");
        }
      }
    }, XHR_TIMEOUT_MS);
  }

  /**
   * Обрабатывает данные blob, полученные через XHR
   */
  private void handleBlobData(String dataUrl) {
    logger.log("=== handleBlobData START ===");
    logger.log("dataUrl length: " + (dataUrl != null ? dataUrl.length() : 0));

    if (dataUrl == null || dataUrl.isEmpty()) {
      logger.logError("dataUrl is null or empty", null);
      safeResetOnError("Пустые данные blob");
      return;
    }

    if (pendingVideoTitle == null) {
      pendingVideoTitle = "video";
      logger.log("pendingVideoTitle was null, set to 'video'");
    }

    logger.log("Showing blob save dialog for: " + pendingVideoTitle + ".mp4");
    runOnUiThread(() -> {
      showBlobSaveDialogForVideo(dataUrl, pendingVideoTitle + ".mp4");
    });
  }

  /**
   * Показывает диалог сохранения для blob данных
   */
  private void showBlobSaveDialogForVideo(String dataUrl, String fileName) {
    logger.log("=== showBlobSaveDialogForVideo START ===");
    logger.log("fileName: " + fileName);

    if (Looper.myLooper() != Looper.getMainLooper()) {
      logger.log("Not on UI thread, posting to UI");
      runOnUiThread(() -> showBlobSaveDialogForVideo(dataUrl, fileName));
      return;
    }

    String title = pendingVideoTitle != null ? pendingVideoTitle : "видео";
    logger.log("Dialog title: " + title);

    new AlertDialog.Builder(activity).setTitle("📹 Скачать видео")
        .setMessage("Скачать видео \"" + title + "\"?\n\n" + "Файл: " + fileName)
        .setPositiveButton("📱 Внутреннее хранилище", (dialog, which) -> {
          logger.log("User chose internal storage for blob video: " + fileName);
          saveVideoDataToInternal(dataUrl, fileName);
        }).setNegativeButton("📁 Внешняя память", (dialog, which) -> {
          logger.log("User chose external storage for blob video: " + fileName);
          saveVideoDataToExternal(dataUrl, fileName);
        }).setNeutralButton("Отмена", (dialog, which) -> {
          logger.log("User cancelled blob video download");
          forceResetState();
          if (callback != null)
            callback.onDownloadCancelled();
        }).setOnCancelListener(dialog -> {
          logger.log("Blob video dialog cancelled");
          forceResetState();
          if (callback != null)
            callback.onDownloadCancelled();
        }).show();

    logger.log("Dialog shown");
  }

  /**
   * Сохраняет видео данные во внутреннее хранилище
   */
  private void saveVideoDataToInternal(String dataUrl, String fileName) {
    logger.log("=== saveVideoDataToInternal START ===");
    logger.log("fileName: " + fileName);

    if (callback != null)
      callback.onDownloadStarted(fileName);

    executorService.submit(() -> {
      logger.log("saveVideoDataToInternal thread started");
      try {
        FileTypeHelper.FileCategory category = FileTypeHelper.getCategoryByMimeType("video/mp4");
        if (category == null)
          category = FileTypeHelper.FileCategory.VIDEO;
        String categoryDir = FileTypeHelper.getSaveDirectoryName(category);
        if (categoryDir == null || categoryDir.isEmpty())
          categoryDir = "Videos";
        logger.log("Category: " + category + ", dir: " + categoryDir);

        final String finalCategoryDir = categoryDir;

        File internalDir = new File(activity.getFilesDir(), finalCategoryDir);
        logger.log("Internal dir: " + internalDir.getAbsolutePath());

        if (!internalDir.exists()) {
          boolean created = internalDir.mkdirs();
          logger.log("Internal directory created: " + finalCategoryDir + " = " + created);
          if (!created) {
            internalDir = activity.getFilesDir();
            logger.log("Falling back to app root directory: " + internalDir.getAbsolutePath());
          }
        }

        if (!internalDir.canWrite()) {
          logger.logError("Internal directory not writable: " + internalDir.getAbsolutePath(),
              null);
          runOnUiThread(() -> {
            showToast("❌ Нет прав на запись во внутреннее хранилище");
            forceResetState();
            if (callback != null)
              callback.onDownloadError("Нет прав на запись");
          });
          return;
        }

        String safeFileName = sanitizeFileName(fileName);
        if (!safeFileName.endsWith(".mp4") && !safeFileName.endsWith(".webm")
            && !safeFileName.endsWith(".mkv") && !safeFileName.endsWith(".avi")) {
          safeFileName += ".mp4";
        }
        logger.log("Safe file name: " + safeFileName);

        File destFile = new File(internalDir, safeFileName);
        int counter = 1;
        while (destFile.exists()) {
          String name = safeFileName;
          int dotIndex = name.lastIndexOf('.');
          if (dotIndex > 0) {
            String baseName = name.substring(0, dotIndex);
            String extension = name.substring(dotIndex);
            destFile = new File(internalDir, baseName + "_" + counter + extension);
          } else {
            destFile = new File(internalDir, name + "_" + counter);
          }
          counter++;
        }
        logger.log("Destination file: " + destFile.getAbsolutePath());

        String[] parts = dataUrl.split(",");
        if (parts.length != 2) {
          logger.logError("Invalid data URL format", null);
          runOnUiThread(() -> {
            showToast("❌ Некорректный формат данных");
            forceResetState();
            if (callback != null)
              callback.onDownloadError("Некорректный формат данных");
          });
          return;
        }

        String base64Data = parts[1];
        byte[] decodedBytes = android.util.Base64.decode(base64Data, android.util.Base64.DEFAULT);
        logger.log("Decoded bytes: " + (decodedBytes != null ? decodedBytes.length : 0));

        if (decodedBytes == null || decodedBytes.length == 0) {
          logger.logError("Decoded bytes is null or empty", null);
          runOnUiThread(() -> {
            showToast("❌ Пустые данные видео");
            forceResetState();
            if (callback != null)
              callback.onDownloadError("Пустые данные");
          });
          return;
        }

        try (FileOutputStream fos = new FileOutputStream(destFile)) {
          fos.write(decodedBytes);
          fos.flush();
          logger.log("File written successfully, size: " + destFile.length());
        }

        final String finalFileName = destFile.getName();
        final long fileSize = destFile.length();
        final String displayPath = finalCategoryDir + "/" + finalFileName;

        runOnUiThread(() -> {
          showToast("✅ Видео сохранено:\n" + displayPath + "\n(" + formatFileSize(fileSize) + ")");
          forceResetState();
          if (callback != null)
            callback.onDownloadSuccess(displayPath, fileSize);
        });

      } catch (SecurityException e) {
        logger.logException("Security error saving video to internal", e);
        runOnUiThread(() -> {
          showToast("❌ Нет разрешения на запись: " + e.getMessage());
          forceResetState();
          if (callback != null)
            callback.onDownloadError(e.getMessage());
        });
      } catch (Exception e) {
        logger.logException("Error saving video data to internal", e);
        runOnUiThread(() -> {
          showToast("❌ Ошибка сохранения: " + e.getMessage());
          forceResetState();
          if (callback != null)
            callback.onDownloadError(e.getMessage());
        });
      }
    });
  }

  /**
   * Сохраняет видео данные во внешнее хранилище
   */
  private void saveVideoDataToExternal(String dataUrl, String fileName) {
    logger.log("=== saveVideoDataToExternal START ===");
    logger.log("fileName: " + fileName);

    if (callback != null)
      callback.onDownloadStarted(fileName);

    executorService.submit(() -> {
      logger.log("saveVideoDataToExternal thread started");
      try {
        String safeFileName = sanitizeFileName(fileName);
        if (!safeFileName.endsWith(".mp4") && !safeFileName.endsWith(".webm")
            && !safeFileName.endsWith(".mkv") && !safeFileName.endsWith(".avi")) {
          safeFileName += ".mp4";
        }
        logger.log("Safe file name: " + safeFileName);

        File dir = new File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "Videos");
        if (!dir.exists()) {
          boolean created = dir.mkdirs();
          logger.log("External dir created: " + created + ", path: " + dir.getAbsolutePath());
        }

        File destFile = new File(dir, safeFileName);
        int counter = 1;
        while (destFile.exists()) {
          String name = safeFileName;
          int dotIndex = name.lastIndexOf('.');
          if (dotIndex > 0) {
            String baseName = name.substring(0, dotIndex);
            String extension = name.substring(dotIndex);
            destFile = new File(dir, baseName + "_" + counter + extension);
          } else {
            destFile = new File(dir, name + "_" + counter);
          }
          counter++;
        }
        logger.log("Destination file: " + destFile.getAbsolutePath());

        String[] parts = dataUrl.split(",");
        if (parts.length != 2) {
          logger.logError("Invalid data URL format", null);
          runOnUiThread(() -> {
            showToast("❌ Некорректный формат данных");
            forceResetState();
            if (callback != null)
              callback.onDownloadError("Некорректный формат данных");
          });
          return;
        }

        String base64Data = parts[1];
        byte[] decodedBytes = android.util.Base64.decode(base64Data, android.util.Base64.DEFAULT);
        logger.log("Decoded bytes: " + (decodedBytes != null ? decodedBytes.length : 0));

        if (decodedBytes == null || decodedBytes.length == 0) {
          logger.logError("Decoded bytes is null or empty", null);
          runOnUiThread(() -> {
            showToast("❌ Пустые данные видео");
            forceResetState();
            if (callback != null)
              callback.onDownloadError("Пустые данные");
          });
          return;
        }

        try (FileOutputStream fos = new FileOutputStream(destFile)) {
          fos.write(decodedBytes);
          fos.flush();
          logger.log("File written successfully, size: " + destFile.length());
        }

        final String finalFileName = destFile.getName();
        final long fileSize = destFile.length();
        final String displayPath = "Downloads/Videos/" + finalFileName;

        runOnUiThread(() -> {
          showToast("✅ Видео сохранено в Downloads/Videos/\n" + finalFileName + "\n("
              + formatFileSize(fileSize) + ")");
          forceResetState();
          if (callback != null)
            callback.onDownloadSuccess(displayPath, fileSize);
        });

      } catch (Exception e) {
        logger.logException("Error saving video data to external", e);
        runOnUiThread(() -> {
          showToast("❌ Ошибка сохранения: " + e.getMessage());
          forceResetState();
          if (callback != null)
            callback.onDownloadError(e.getMessage());
        });
      }
    });
  }

  /**
   * Проверяет доступность видео перед скачиванием
   */
  private void checkVideoAvailability(String videoUrl, String videoTitle) {
    logger.log("=== checkVideoAvailability START ===");
    logger.log("videoUrl: " + videoUrl);

    if (videoUrl.startsWith("blob:") || videoUrl.startsWith("data:")) {
      logger.log("Skipping availability check for blob/data URL");
      return;
    }

    executorService.submit(() -> {
      logger.log("checkVideoAvailability thread started");
      try {
        URL url = new URL(videoUrl);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setRequestMethod("HEAD");
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        connection.connect();

        int responseCode = connection.getResponseCode();
        connection.disconnect();

        logger.log("Video availability check: responseCode=" + responseCode);

        if (responseCode >= 200 && responseCode < 300) {
          logger.log("Video is available, showing download dialog");
          runOnUiThread(() -> showVideoDownloadDialog(videoUrl, videoTitle));
        } else if (responseCode == 403) {
          safeResetOnError("Доступ к видео запрещён (403)");
        } else if (responseCode == 404) {
          safeResetOnError("Видео не найдено (404)");
        } else {
          logger.log("Video returned code: " + responseCode + ", but trying to download anyway");
          runOnUiThread(() -> {
            showToast("⚠️ Видео недоступно (код " + responseCode + ")");
            showVideoDownloadDialog(videoUrl, videoTitle);
          });
        }
      } catch (Exception e) {
        logger.logException("Video availability check failed", e);
        runOnUiThread(() -> {
          showToast("⚠️ Проверка недоступна, пробуем скачать");
          showVideoDownloadDialog(videoUrl, videoTitle);
        });
      }
    });
  }

  /**
   * Показывает диалог подтверждения скачивания видео
   */
  private void showVideoDownloadDialog(String videoUrl, String videoTitle) {
    logger.log("=== showVideoDownloadDialog START ===");
    logger.log("videoUrl: " + videoUrl + ", videoTitle: " + videoTitle);

    if (Looper.myLooper() != Looper.getMainLooper()) {
      logger.log("Not on UI thread, posting to UI");
      runOnUiThread(() -> showVideoDownloadDialog(videoUrl, videoTitle));
      return;
    }

    String fileName = generateVideoFileName(videoTitle, videoUrl);
    logger.log("Generated fileName: " + fileName);

    new AlertDialog.Builder(activity).setTitle("📹 Скачать видео")
        .setMessage("Скачать видео \"" + videoTitle + "\"?\n\n" + "Файл: " + fileName)
        .setPositiveButton("📱 Внутреннее хранилище", (dialog, which) -> {
          logger.log("User chose internal storage for video: " + fileName);
          downloadVideo(videoUrl, fileName, "internal");
        }).setNegativeButton("📁 Внешняя память", (dialog, which) -> {
          logger.log("User chose external storage for video: " + fileName);
          downloadVideo(videoUrl, fileName, "external");
        }).setNeutralButton("Отмена", (dialog, which) -> {
          logger.log("User cancelled video download: " + fileName);
          forceResetState();
          if (callback != null)
            callback.onDownloadCancelled();
        }).setOnCancelListener(dialog -> {
          logger.log("Video download dialog cancelled");
          forceResetState();
          if (callback != null)
            callback.onDownloadCancelled();
        }).show();

    logger.log("Dialog shown");
  }

  /**
   * Скачивает видео
   */
  private void downloadVideo(String videoUrl, String fileName, String storageType) {
    logger.log("=== downloadVideo START ===");
    logger.log("videoUrl: " + videoUrl + ", fileName: " + fileName + ", storage: " + storageType);

    if (videoUrl == null || videoUrl.isEmpty()) {
      safeResetOnError("URL видео пуст");
      return;
    }

    final String refererUrl = webView != null ? webView.getUrl() : "";
    logger.log("Referer URL: " + (refererUrl != null ? refererUrl : "null"));

    if (videoUrl.startsWith("data:")) {
      logger.log("Processing data video URL");
      if (storageType.equals("internal")) {
        saveVideoDataToInternal(videoUrl, fileName);
      } else {
        saveVideoDataToExternal(videoUrl, fileName);
      }
      return;
    }

    String lowerUrl = videoUrl.toLowerCase();
    boolean isHls = lowerUrl.endsWith(".m3u8") || lowerUrl.contains(".m3u8");

    if (isHls) {
      logger.log("HLS stream detected: " + videoUrl);
      runOnUiThread(() -> {
        showToast("🎬 Скачивание HLS потока...");
        downloadHlsVideo(videoUrl, fileName);
      });
    } else {
      logger.log("Regular video download");
      if (storageType.equals("internal")) {
        saveVideoToInternal(videoUrl, fileName, refererUrl);
      } else {
        saveVideoToExternal(videoUrl, fileName);
      }
    }
  }

  /**
   * Скачивает HLS видео
   */
  private void downloadHlsVideo(String m3u8Url, String fileName) {
    logger.log("=== downloadHlsVideo START ===");
    logger.log("m3u8Url: " + m3u8Url + ", fileName: " + fileName);

    if (callback != null)
      callback.onDownloadStarted(fileName);

    HlsDownloader hlsDownloader = new HlsDownloader(activity);
    hlsDownloader.setSourceName(fileName != null ? fileName : "video");
    hlsDownloader.setCallback(new HlsDownloader.HlsCallback() {
      @Override
      public void onStart() {
        logger.log("HLS download started");
        runOnUiThread(() -> showToast("⏳ Загрузка HLS начата..."));
      }

      @Override
      public void onProgress(int percent) {
        if (percent % 10 == 0) {
          logger.log("HLS download progress: " + percent + "%");
          if (callback != null)
            callback.onDownloadProgress(percent);
        }
      }

      @Override
      public void onSuccess(File outputFile) {
        logger.log("HLS download completed: " + outputFile.getAbsolutePath());
        runOnUiThread(() -> {
          showToast("✅ Видео сохранено: " + outputFile.getName());
          forceResetState();
          if (callback != null)
            callback.onDownloadSuccess(outputFile.getAbsolutePath(), outputFile.length());
        });
      }

      @Override
      public void onError(String error) {
        logger.logError("HLS download error", new Exception(error));
        safeResetOnError("Ошибка HLS: " + error);
      }
    });

    hlsDownloader.downloadAndConvert(m3u8Url, fileName);
  }

  /**
   * Сохраняет видео во внутреннее хранилище
   * 
   * @param videoUrl   URL видео
   * @param fileName   имя файла
   * @param refererUrl URL страницы-источника (для Referer header)
   */
  private void saveVideoToInternal(String videoUrl, String fileName, final String refererUrl) {
    logger.log("=== saveVideoToInternal START ===");
    logger.log("videoUrl: " + videoUrl + ", fileName: " + fileName);

    // ✅ ДОБАВЛЯЕМ ПРОВЕРКУ ПЕРЕД СКАЧИВАНИЕМ
    if (!isValidVideoUrl(videoUrl)) {
      logger.log("Invalid video URL, saving as link instead");
      runOnUiThread(() -> {
        showToast("⚠️ Это не видеофайл. Сохраняем ссылку.");
        saveVideoLinkToInternal(videoUrl, fileName);
      });
      return;
    }

    runOnUiThread(() -> showToast("⏳ Сохранение видео..."));

    if (callback != null) {
      callback.onDownloadStarted(fileName);
    }

    executorService.submit(() -> {
      logger.log("saveVideoToInternal thread started");
      try {
        // Определяем категорию и папку
        FileTypeHelper.FileCategory category = FileTypeHelper.getCategoryByMimeType("video/mp4");
        if (category == null) {
          category = FileTypeHelper.FileCategory.VIDEO;
        }
        String categoryDir = FileTypeHelper.getSaveDirectoryName(category);
        if (categoryDir == null || categoryDir.isEmpty()) {
          categoryDir = "Videos";
        }
        logger.log("Category: " + category + ", dir: " + categoryDir);

        final String finalCategoryDir = categoryDir;

        File internalDir = new File(activity.getFilesDir(), finalCategoryDir);
        logger.log("Internal dir: " + internalDir.getAbsolutePath());

        if (!internalDir.exists()) {
          boolean created = internalDir.mkdirs();
          logger.log("Internal directory created: " + finalCategoryDir + " = " + created);
          if (!created) {
            internalDir = activity.getFilesDir();
            logger.log("Falling back to app root directory: " + internalDir.getAbsolutePath());
          }
        }

        if (!internalDir.canWrite()) {
          logger.logError("Internal directory not writable: " + internalDir.getAbsolutePath(),
              null);
          runOnUiThread(() -> {
            showToast("❌ Нет прав на запись во внутреннее хранилище");
            forceResetState();
            if (callback != null) {
              callback.onDownloadError("Нет прав на запись");
            }
          });
          return;
        }

        String safeFileName = sanitizeFileName(fileName);
        // Определяем расширение
        if (!safeFileName.endsWith(".mp4") && !safeFileName.endsWith(".webm")
            && !safeFileName.endsWith(".mkv") && !safeFileName.endsWith(".avi")
            && !safeFileName.endsWith(".ts") && !safeFileName.endsWith(".m3u8")) {
          // Пытаемся определить из URL
          if (videoUrl.toLowerCase().contains(".webm")) {
            safeFileName += ".webm";
          } else if (videoUrl.toLowerCase().contains(".ts")
              || videoUrl.toLowerCase().contains(".m3u8")) {
            safeFileName += ".ts";
          } else {
            safeFileName += ".mp4";
          }
        }
        logger.log("Safe file name: " + safeFileName);

        File destFile = new File(internalDir, safeFileName);
        int counter = 1;
        while (destFile.exists()) {
          String name = safeFileName;
          int dotIndex = name.lastIndexOf('.');
          if (dotIndex > 0) {
            String baseName = name.substring(0, dotIndex);
            String extension = name.substring(dotIndex);
            destFile = new File(internalDir, baseName + "_" + counter + extension);
          } else {
            destFile = new File(internalDir, name + "_" + counter);
          }
          counter++;
        }
        logger.log("Destination file: " + destFile.getAbsolutePath());

        final String finalFileName = destFile.getName();

        // Скачиваем с обработкой редиректов
        String finalUrl = followRedirectsIfNeeded(videoUrl);
        if (finalUrl == null) {
          runOnUiThread(() -> {
            showToast("❌ Не удалось получить доступ к видео");
            forceResetState();
            if (callback != null) {
              callback.onDownloadError("Доступ запрещён");
            }
          });
          return;
        }

        URL url = new URL(finalUrl);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(30000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("User-Agent",
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36");

        // Добавляем Referer если есть
        if (refererUrl != null && !refererUrl.isEmpty()) {
          connection.setRequestProperty("Referer", refererUrl);
        }

        // Пробуем разные User-Agent для обхода блокировок
        connection.setRequestProperty("Accept", "video/*, application/octet-stream");
        connection.setRequestProperty("Accept-Language", "ru-RU,ru;q=0.9,en;q=0.8");
        connection.connect();

        int responseCode = connection.getResponseCode();
        logger.log("Response code: " + responseCode);

        if (responseCode != HttpURLConnection.HTTP_OK) {
          logger.logError("HTTP error: " + responseCode, null);
          runOnUiThread(() -> {
            showToast("❌ Ошибка HTTP: " + responseCode);
            forceResetState();
            if (callback != null) {
              callback.onDownloadError("HTTP error: " + responseCode);
            }
          });
          connection.disconnect();
          return;
        }

        // ✅ ПРОВЕРЯЕМ CONTENT-TYPE
        String contentType = connection.getContentType();
        logger.log("Content-Type: " + contentType);
        if (contentType != null && !contentType.startsWith("video/")
            && !contentType.startsWith("application/octet-stream")) {
          logger.log("Warning: Content-Type is not video: " + contentType);
          // Если это HTML или текст — сохраняем как ссылку
          if (contentType.startsWith("text/html") || contentType.startsWith("text/plain")) {
            connection.disconnect();
            runOnUiThread(() -> {
              showToast("⚠️ Это не видео, сохраняем ссылку");
              saveVideoLinkToInternal(videoUrl, fileName);
            });
            return;
          }
        }

        long contentLength = connection.getContentLength();
        logger.log("Content length: " + contentLength + " bytes");

        try (InputStream input = connection.getInputStream();
            FileOutputStream output = new FileOutputStream(destFile)) {
          byte[] buffer = new byte[8192];
          int bytesRead;
          long totalBytes = 0;
          int lastPercent = -1;

          while ((bytesRead = input.read(buffer)) != -1) {
            output.write(buffer, 0, bytesRead);
            totalBytes += bytesRead;

            if (contentLength > 0) {
              int percent = (int) ((totalBytes * 100) / contentLength);
              if (percent != lastPercent && percent % 10 == 0) {
                lastPercent = percent;
                logger.log("Video download progress: " + percent + "%");
                if (callback != null) {
                  callback.onDownloadProgress(percent);
                }
              }
            }
          }
          output.flush();
          logger.log("File written, total bytes: " + totalBytes);
        }
        connection.disconnect();

        final long fileSize = destFile.length();
        final String displayPath = finalCategoryDir + "/" + finalFileName;

        runOnUiThread(() -> {
          showToast("✅ Видео сохранено:\n" + displayPath + "\n(" + formatFileSize(fileSize) + ")");
          forceResetState();
          if (callback != null) {
            callback.onDownloadSuccess(displayPath, fileSize);
          }
        });

      } catch (SecurityException e) {
        logger.logException("Security error saving video to internal", e);
        runOnUiThread(() -> {
          showToast("❌ Нет разрешения на запись: " + e.getMessage());
          forceResetState();
          if (callback != null) {
            callback.onDownloadError(e.getMessage());
          }
        });
      } catch (Exception e) {
        logger.logException("Error saving video to internal", e);
        runOnUiThread(() -> {
          showToast("❌ Ошибка сохранения: " + e.getMessage());
          forceResetState();
          if (callback != null) {
            callback.onDownloadError(e.getMessage());
          }
        });
      }
    });
  }

  /**
   * Сохраняет видео во внешнее хранилище через DownloadManager
   */
  private void saveVideoToExternal(String videoUrl, String fileName) {
    logger.log("=== saveVideoToExternal START ===");
    logger.log("videoUrl: " + videoUrl + ", fileName: " + fileName);

    if (callback != null)
      callback.onDownloadStarted(fileName);

    try {
      String safeFileName = sanitizeFileName(fileName);
      if (!safeFileName.endsWith(".mp4") && !safeFileName.endsWith(".webm")
          && !safeFileName.endsWith(".mkv") && !safeFileName.endsWith(".avi")) {
        safeFileName += ".mp4";
      }
      logger.log("Safe file name: " + safeFileName);

      File dir = new File(
          Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Videos");
      if (!dir.exists()) {
        boolean created = dir.mkdirs();
        logger.log("External dir created: " + created + ", path: " + dir.getAbsolutePath());
      }

      File destFile = new File(dir, safeFileName);
      int counter = 1;
      while (destFile.exists()) {
        String name = safeFileName;
        int dotIndex = name.lastIndexOf('.');
        if (dotIndex > 0) {
          String baseName = name.substring(0, dotIndex);
          String extension = name.substring(dotIndex);
          destFile = new File(dir, baseName + "_" + counter + extension);
        } else {
          destFile = new File(dir, name + "_" + counter);
        }
        counter++;
      }
      logger.log("Destination file: " + destFile.getAbsolutePath());

      final String finalFileName = destFile.getName();
      final long fileSize = destFile.length();
      final String displayPath = "Downloads/Videos/" + finalFileName;

      DownloadManager.Request request = new DownloadManager.Request(Uri.parse(videoUrl));
      request.setTitle(finalFileName);
      request.setDescription("Загрузка видео...");
      request
          .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
      request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,
          "Videos/" + finalFileName);
      request.setAllowedNetworkTypes(
          DownloadManager.Request.NETWORK_WIFI | DownloadManager.Request.NETWORK_MOBILE);
      request.setMimeType("video/mp4");
      request.addRequestHeader("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36");
      logger.log("DownloadManager request created");

      DownloadManager dm = (DownloadManager) activity.getSystemService(Context.DOWNLOAD_SERVICE);
      if (dm != null) {
        dm.enqueue(request);
        logger.log("DownloadManager enqueued");
        runOnUiThread(() -> {
          showToast("📥 Загрузка видео начата в Downloads/Videos/\n" + finalFileName);
          forceResetState();
          if (callback != null)
            callback.onDownloadSuccess(displayPath, fileSize);
        });
      } else {
        safeResetOnError("DownloadManager недоступен");
      }
    } catch (Exception e) {
      logger.logException("Error saving video to external", e);
      safeResetOnError("Ошибка: " + e.getMessage());
    }
  }

  /**
   * Безопасно сбрасывает состояние после ошибки
   */
  private void safeResetOnError(String errorMessage) {
    logger.logError("safeResetOnError: " + errorMessage, null);
    forceResetState();
    runOnUiThread(() -> {
      showToast("❌ " + errorMessage);
      if (callback != null)
        callback.onDownloadError(errorMessage);
    });
  }

  /**
   * Показывает диалог с предложением повторить попытку
   */
  private void showRetryDialog(String errorMessage) {
    logger.log("=== showRetryDialog START ===");
    logger.log("errorMessage: " + errorMessage);

    if (Looper.myLooper() != Looper.getMainLooper()) {
      runOnUiThread(() -> showRetryDialog(errorMessage));
      return;
    }

    new AlertDialog.Builder(activity)
        .setTitle("❌ Ошибка скачивания").setMessage("Не удалось получить видео.\n\n" + "Ошибка: "
            + errorMessage + "\n\n" + "Попробовать снова?")
        .setPositiveButton("🔄 Повторить", (dialog, which) -> {
          logger.log("User chose to retry download");
          forceResetState();
          mainHandler.postDelayed(() -> {
            showToast("🔄 Повторная попытка...");
            detectVideoOnPage();
          }, 500);
        }).setNegativeButton("❌ Отмена", (dialog, which) -> {
          logger.log("User cancelled retry");
          forceResetState();
          if (callback != null)
            callback.onDownloadCancelled();
        }).setCancelable(false).show();
  }

  private void showAlternativeOptions(String blobUrl, String videoTitle) {
    logger.log("=== showAlternativeOptions START ===");
    logger.log("blobUrl: " + blobUrl + ", videoTitle: " + videoTitle);

    if (Looper.myLooper() != Looper.getMainLooper()) {
      runOnUiThread(() -> showAlternativeOptions(blobUrl, videoTitle));
      return;
    }

    new AlertDialog.Builder(activity).setTitle("📹 Не удалось скачать видео")
        .setMessage("Прямое скачивание недоступно.\n\n"
            + "Сохранить ссылку на видео во внутреннее хранилище?\n"
            + "Ссылка будет сохранена в папку \"Ссылки\".")
        .setPositiveButton("📱 Сохранить ссылку", (dialog, which) -> {
          logger.log("User chose to save link from alternative dialog");
          saveVideoLinkToInternal(blobUrl, videoTitle);
        }).setNegativeButton("🌐 Открыть в браузере", (dialog, which) -> {
          logger.log("User chose to open in browser");
          try {
            Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(blobUrl));
            browserIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(browserIntent);
            logger.log("Browser opened with URL: " + blobUrl);
          } catch (Exception e) {
            logger.logException("Failed to open in browser", e);
            showToast("❌ Не удалось открыть в браузере");
          }
          forceResetState();
          if (callback != null)
            callback.onDownloadCancelled();
        }).setNeutralButton("📋 Копировать ссылку", (dialog, which) -> {
          logger.log("User chose to copy link");
          copyToClipboard(blobUrl);
        }).setOnCancelListener(dialog -> {
          forceResetState();
          if (callback != null)
            callback.onDownloadCancelled();
        }).show();
  }

  private String generateVideoWrapperHtml(String videoUrl, String videoTitle) {
    logger.log("=== generateVideoWrapperHtml START ===");

    String safeTitle = videoTitle != null ? videoTitle : "Видео";
    String safeUrl = videoUrl != null ? videoUrl : "";
    String cleanTitle = safeTitle.replaceAll("[<>\"'&]", "").replaceAll("\\s+", " ").trim();
    if (cleanTitle.length() > 80) {
      cleanTitle = cleanTitle.substring(0, 77) + "...";
    }

    // Экранируем URL для JavaScript
    String escapedUrl = safeUrl.replace("\\", "\\\\").replace("'", "\\'").replace("\"", "\\\"")
        .replace("\n", "\\n");

    String timestamp = new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm",
        java.util.Locale.getDefault()).format(new java.util.Date());

    return "<!DOCTYPE html>\n" + "<html>\n" + "<head>\n" + "    <meta charset=\"UTF-8\">\n"
        + "    <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n"
        + "    <title>" + cleanTitle + " - ссылка</title>\n" + "    <style>\n"
        + "        * { margin: 0; padding: 0; box-sizing: border-box; }\n" + "        body {\n"
        + "            font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;\n"
        + "            padding: 20px;\n" + "            text-align: center;\n"
        + "            background: #1a1a2e;\n" + "            color: #e0e0e0;\n"
        + "            min-height: 100vh;\n" + "            display: flex;\n"
        + "            justify-content: center;\n" + "            align-items: center;\n"
        + "        }\n" + "        .container {\n" + "            max-width: 600px;\n"
        + "            width: 100%;\n" + "            background: #16213e;\n"
        + "            padding: 30px;\n" + "            border-radius: 16px;\n"
        + "            box-shadow: 0 8px 32px rgba(0,0,0,0.4);\n" + "        }\n"
        + "        .icon { font-size: 64px; margin-bottom: 20px; }\n" + "        .badge {\n"
        + "            display: inline-block;\n" + "            background: #0f3460;\n"
        + "            padding: 4px 12px;\n" + "            border-radius: 12px;\n"
        + "            font-size: 12px;\n" + "            color: #88ccff;\n"
        + "            margin-bottom: 12px;\n" + "        }\n" + "        h2 {\n"
        + "            color: #e0e0e0;\n" + "            word-break: break-word;\n"
        + "            font-size: 20px;\n" + "            margin-bottom: 16px;\n"
        + "            line-height: 1.4;\n" + "        }\n" + "        .url-box {\n"
        + "            background: #0f3460;\n" + "            padding: 16px;\n"
        + "            border-radius: 10px;\n" + "            word-break: break-all;\n"
        + "            font-size: 13px;\n" + "            color: #88ccff;\n"
        + "            font-family: monospace;\n" + "            margin: 20px 0;\n"
        + "            text-align: left;\n" + "            max-height: 200px;\n"
        + "            overflow-y: auto;\n" + "        }\n" + "        .btn-group {\n"
        + "            display: flex;\n" + "            flex-direction: column;\n"
        + "            gap: 10px;\n" + "            margin: 20px 0;\n" + "        }\n"
        + "        .btn {\n" + "            display: inline-block;\n"
        + "            padding: 14px 24px;\n" + "            background: #4285f4;\n"
        + "            color: white;\n" + "            text-decoration: none;\n"
        + "            border-radius: 10px;\n" + "            border: none;\n"
        + "            cursor: pointer;\n" + "            font-size: 16px;\n"
        + "            font-weight: 600;\n" + "            transition: background 0.3s;\n"
        + "            text-align: center;\n" + "        }\n"
        + "        .btn:hover { background: #5a95f5; }\n"
        + "        .btn.secondary { background: #555; }\n"
        + "        .btn.secondary:hover { background: #666; }\n" + "        .info {\n"
        + "            color: #888;\n" + "            font-size: 12px;\n"
        + "            margin-top: 16px;\n" + "            padding-top: 16px;\n"
        + "            border-top: 1px solid #2a2a4e;\n" + "        }\n" + "        .info .tag {\n"
        + "            display: inline-block;\n" + "            background: #2a2a4e;\n"
        + "            padding: 2px 10px;\n" + "            border-radius: 12px;\n"
        + "            font-size: 11px;\n" + "            color: #88ccff;\n"
        + "            margin: 0 4px;\n" + "        }\n"
        + "        @media (prefers-color-scheme: light) {\n"
        + "            body { background: #f5f5f5; color: #333; }\n"
        + "            .container { background: #ffffff; }\n" + "            h2 { color: #222; }\n"
        + "            .url-box { background: #eef2f7; color: #1a237e; }\n"
        + "            .info { border-top-color: #ddd; }\n" + "        }\n" + "    </style>\n"
        + "</head>\n" + "<body>\n" + "    <div class=\"container\">\n"
        + "        <div class=\"icon\">🔗</div>\n"
        + "        <div class=\"badge\">📁 Ссылка на видео</div>\n" + "        <h2>" + cleanTitle
        + "</h2>\n" + "        <div class=\"url-box\">" + safeUrl + "</div>\n"
        + "        <div class=\"btn-group\">\n"
        + "            <button class=\"btn\" onclick=\"openVideo()\">🌐 Открыть видео</button>\n"
        + "            <button class=\"btn secondary\" onclick=\"copyUrl()\">📋 Копировать ссылку</button>\n"
        + "            <button class=\"btn secondary\" onclick=\"openInBrowser()\">🌍 Открыть в браузере</button>\n"
        + "        </div>\n" + "        <div class=\"info\">\n"
        + "            <span class=\"tag\">📁 Ссылка сохранена</span>\n" + "            "
        + timestamp + "\n" + "            <br><span style=\"font-size:11px;color:#666;\">\n"
        + "                ⚠️ Прямое скачивание с этого сайта недоступно\n"
        + "            </span>\n" + "        </div>\n" + "    </div>\n" + "    <script>\n"
        + "        var videoUrl = '" + escapedUrl + "';\n" + "        function openVideo() {\n"
        + "            window.location.href = videoUrl;\n" + "        }\n"
        + "        function copyUrl() {\n"
        + "            navigator.clipboard.writeText(videoUrl).then(function() {\n"
        + "                var btn = document.querySelector('.btn.secondary:first-of-type');\n"
        + "                var original = btn.textContent;\n"
        + "                btn.textContent = '✅ Скопировано!';\n"
        + "                setTimeout(function() { btn.textContent = original; }, 2000);\n"
        + "            }).catch(function() {\n"
        + "                prompt('Скопируйте ссылку:', videoUrl);\n" + "            });\n"
        + "        }\n" + "        function openInBrowser() {\n"
        + "            var url = videoUrl;\n" + "            if (url.startsWith('blob:')) {\n"
        + "                var pageUrl = window.location.href;\n"
        + "                if (pageUrl && pageUrl.startsWith('file://')) {\n"
        + "                    alert('Откройте страницу с видео в браузере и используйте его встроенный загрузчик.');\n"
        + "                    return;\n" + "                }\n" + "            }\n"
        + "            window.open(url, '_blank');\n" + "        }\n" + "    </script>\n"
        + "</body>\n" + "</html>";
  }

  /**
   * Сохраняет ссылку на видео во внутреннее хранилище в папку "Ссылки"
   */
  private void saveVideoLinkToInternal(String videoUrl, String videoTitle) {
    logger.log("=== saveVideoLinkToInternal START ===");
    logger.log("videoUrl: " + videoUrl + ", videoTitle: " + videoTitle);

    if (callback != null) {
      callback.onDownloadStarted(videoTitle + ".html");
    }

    executorService.submit(() -> {
      try {
        // Используем папку "Ссылки"
        String categoryDir = "Ссылки";

        File internalDir = new File(activity.getFilesDir(), categoryDir);
        if (!internalDir.exists()) {
          internalDir.mkdirs();
        }

        if (!internalDir.canWrite()) {
          runOnUiThread(() -> {
            showToast("❌ Нет прав на запись");
            forceResetState();
            if (callback != null)
              callback.onDownloadError("Нет прав на запись");
          });
          return;
        }

        // Генерируем имя файла
        String baseFileName = generateVideoFileName(videoTitle, videoUrl);
        int dotIndex = baseFileName.lastIndexOf('.');
        String nameWithoutExt = dotIndex > 0 ? baseFileName.substring(0, dotIndex) : baseFileName;
        String fileName = "ссылка_" + nameWithoutExt + ".html";

        if (fileName.length() > 200) {
          fileName = "ссылка_" + System.currentTimeMillis() + ".html";
        }

        File destFile = new File(internalDir, fileName);
        int counter = 1;
        while (destFile.exists()) {
          String newName = "ссылка_" + nameWithoutExt + "_" + counter + ".html";
          destFile = new File(internalDir, newName);
          counter++;
        }

        String htmlContent = generateVideoWrapperHtml(videoUrl, videoTitle);

        try (FileOutputStream fos = new FileOutputStream(destFile)) {
          fos.write(htmlContent.getBytes("UTF-8"));
          fos.flush();
        }

        final String finalFileName = destFile.getName();
        final long fileSize = destFile.length();
        final String displayPath = categoryDir + "/" + finalFileName;

        runOnUiThread(() -> {
          showToast("✅ Ссылка сохранена в папку \"Ссылки\":\n" + finalFileName);
          forceResetState();
          if (callback != null)
            callback.onDownloadSuccess(displayPath, fileSize);
        });

      } catch (Exception e) {
        logger.logException("Error saving video link to internal", e);
        runOnUiThread(() -> {
          showToast("❌ Ошибка сохранения: " + e.getMessage());
          forceResetState();
          if (callback != null)
            callback.onDownloadError(e.getMessage());
        });
      }
    });
  }

  // ==================== ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ ====================

  /**
   * Генерирует имя файла для видео
   */
  private String generateVideoFileName(String title, String url) {
    if (title == null || title.isEmpty()) {
      title = "video";
    }

    String cleanTitle = title.replaceAll("[<>:\"/\\\\|?*]", "_").replaceAll("\\s+", " ").trim();

    if (cleanTitle.length() > 50) {
      cleanTitle = cleanTitle.substring(0, 47) + "...";
    }

    String extension = ".mp4";
    if (url != null) {
      String lowerUrl = url.toLowerCase();
      if (lowerUrl.endsWith(".webm"))
        extension = ".webm";
      else if (lowerUrl.endsWith(".mkv"))
        extension = ".mkv";
      else if (lowerUrl.endsWith(".avi"))
        extension = ".avi";
      else if (lowerUrl.endsWith(".m3u8"))
        extension = ".ts";
      else if (lowerUrl.endsWith(".flv"))
        extension = ".flv";
      else if (lowerUrl.endsWith(".mov"))
        extension = ".mov";
    }

    return cleanTitle + extension;
  }

  /**
   * Очищает имя файла от недопустимых символов
   */
  private String sanitizeFileName(String fileName) {
    if (fileName == null)
      return "video.mp4";
    return fileName.replaceAll("[<>:\"/\\\\|?*]", "_").replaceAll("\\s+", "_").trim();
  }

  /**
   * Форматирует размер файла в читаемый вид
   */
  private String formatFileSize(long size) {
    if (size < 1024) {
      return size + " B";
    } else if (size < 1024 * 1024) {
      return String.format("%.1f KB", size / 1024.0);
    } else if (size < 1024 * 1024 * 1024) {
      return String.format("%.1f MB", size / (1024.0 * 1024.0));
    } else {
      return String.format("%.1f GB", size / (1024.0 * 1024.0 * 1024.0));
    }
  }

  /**
   * Показывает Toast с сообщением
   */
  private void showToast(String message) {
    if (activity != null && !activity.isFinishing()) {
      Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
    }
  }

  /**
   * Выполняет код в UI-потоке
   */
  private void runOnUiThread(Runnable runnable) {
    if (activity != null && !activity.isFinishing()) {
      activity.runOnUiThread(runnable);
    }
  }

  /**
   * Включает или отключает перехват долгого нажатия на WebView. Если выключено — WebView обрабатывает долгое нажатие штатно (системное выделение текста, контекстное меню ссылок, нажатие иконок и т.д.).
   */
  public void setLongPressEnabled(boolean enabled) {
    logger.log("setLongPressEnabled: " + enabled);
    if (webView == null) {
      logger.log("setLongPressEnabled: webView is null, skipping");
      return;
    }

    try {
      if (enabled) {
        webView.setOnLongClickListener(this::onLongClick);
        logger.log("Long-click listener SET");
      } else {
        webView.setOnLongClickListener(null);
        logger.log("Long-click listener REMOVED");
      }
    } catch (Exception e) {
      logger.logException("Failed to set long-click listener", e);
    }
  }

  public boolean isLongPressEnabled() {
    return spamBlockerManager != null && spamBlockerManager.isLongPressMenuEnabled();
  }
}