package com.my.rnbarsic;

import android.app.Activity;
import android.content.Context;
import android.os.Environment;
import android.util.Base64;
import android.util.Log;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.regex.Pattern;

/**
 * Конвертер blob URL в data URL с использованием JavaScript в WebView. Полная копия рабочей логики из Solution16_BlobUrlConverter.
 */
public class MAS_BlobUrlConverter {
  private static final String LOG_TAG = "MAS_BlobUrlConverter";
  private final Context context;
  private final String downloadDirectory;
  private OnBlobConversionListener listener;
  private boolean isConverting = false;
  private WeakReference<Activity> activityRef;

  private static final long CONVERSION_TIMEOUT_MS = 30_000; // 30 секунд
  private static final long MAX_FILE_SIZE_BYTES = 10 * 1024 * 1024; // 10 МБ
  private static final Pattern SUPPORTED_MIME_TYPES = Pattern.compile(
      "^(image/jpeg|image/png|image/gif|application/pdf|text/plain|video/mp4|audio/mpeg)$");

  public interface OnBlobConversionListener {
    void onBlobConvertedToDataUrl(String dataUrl, String mimeType);

    void onConversionError(String errorMessage);

    void onProgressUpdate(int percent);
  }

  public MAS_BlobUrlConverter(Context context, String downloadDirectory) {
    this.context = context.getApplicationContext();
    this.downloadDirectory = downloadDirectory;

    if (context instanceof Activity) {
      this.activityRef = new WeakReference<>((Activity) context);
    }
  }

  public void setOnBlobConversionListener(OnBlobConversionListener listener) {
    this.listener = listener;
  }

  /**
   * Основной метод конвертации blob в data URL
   */
  public void convertBlobToDataUrl(WebView webView, String blobUrl) {
    // Проверки перед конвертацией
    if (!isStorageAvailable()) {
      if (listener != null) {
        listener.onConversionError("Нет доступа к хранилищу");
      }
      return;
    }

    if (isConverting) {
      if (listener != null) {
        listener.onConversionError("Конвертация уже выполняется");
      }
      return;
    }

    isConverting = true;

    try {
      String escapedUrl = blobUrl.replaceAll("'", "\\\\'");

      // JavaScript код для конвертации (полная копия из рабочей версии)
      String jsCode = String.format("(function() {" + "   const controller = new AbortController();"
          + "   const signal = controller.signal;" + "   setTimeout(() => controller.abort(), %d);"
          + "   fetch('%s', {signal: signal, mode: 'cors'})" + "       .then(response => {"
          + "           if (!response.ok) {"
          + "               throw new Error('Сетевой запрос не выполнен: ' + response.statusText);"
          + "           }"
          + "           const contentLength = response.headers.get('content-length');"
          + "           if (contentLength && parseInt(contentLength) > %d) {"
          + "               AndroidBridge.onBlobConversionError('Файл слишком большой (макс. 10 МБ)');"
          + "               return;" + "           }" + "           return response.blob();"
          + "       })" + "       .then(blob => {" + "           if (blob.size > %d) {"
          + "               AndroidBridge.onBlobConversionError('Файл слишком большой (макс. 10 МБ)');"
          + "               return;" + "           }"
          + "           const reader = new FileReader();"
          + "           reader.onloadend = function() {"
          + "               AndroidBridge.onBlobConverted(reader.result, blob.type);"
          + "           };" + "           reader.readAsDataURL(blob);" + "       })"
          + "       .catch(error => {" + "           if (error.name === 'AbortError') {"
          + "               AndroidBridge.onBlobConversionError('Конвертация отменена (таймаут)');"
          + "           } else if (error.name === 'TypeError') {"
          + "               AndroidBridge.onBlobConversionError('Ошибка типа: ' + error.message);"
          + "           } else if (error.name === 'SecurityError') {"
          + "               AndroidBridge.onBlobConversionError('Ошибка безопасности: ' + error.message);"
          + "           } else {"
          + "               AndroidBridge.onBlobConversionError('Ошибка: ' + error.message);"
          + "           }" + "       });" + "})();", CONVERSION_TIMEOUT_MS, escapedUrl,
          MAX_FILE_SIZE_BYTES, MAX_FILE_SIZE_BYTES);

      webView.evaluateJavascript(jsCode, null);

    } catch (Exception e) {
      Log.e(LOG_TAG, "Ошибка выполнения JavaScript: " + e.getMessage());
      isConverting = false;
      if (listener != null) {
        listener.onConversionError("Ошибка выполнения JavaScript: " + e.getMessage());
      }
    }
  }

  @JavascriptInterface
  public void onBlobConverted(String dataUrl, String mimeType) {
    Log.d(LOG_TAG, String.format("Blob успешно конвертирован в data-URL. MIME: %s, размер: %d байт",
        mimeType, dataUrl != null ? dataUrl.length() : 0));
    isConverting = false;

    try {
      if (!isValidMimeType(mimeType)) {
        onBlobConversionError("Неподдерживаемый тип файла: " + mimeType);
        return;
      }

      if (listener != null) {
        listener.onBlobConvertedToDataUrl(dataUrl, mimeType);
      }
    } catch (Exception e) {
      Log.e(LOG_TAG, "Ошибка при обработке конвертации: " + e.getMessage());
      onBlobConversionError("Внутренняя ошибка: " + e.getMessage());
    }
  }

  @JavascriptInterface
  public void onBlobConversionError(String errorMessage) {
    String detailedError = "Ошибка конвертации blob: " + errorMessage;

    if (errorMessage.contains("Failed to fetch")) {
      detailedError += "\nВозможные причины:";
      detailedError += "\n- Проблемы с CORS";
      detailedError += "\n- Отсутствие прав доступа";
      detailedError += "\n- Некорректный URL";
    }

    Log.e(LOG_TAG, detailedError);
    isConverting = false;

    // ДОБАВИТЬ: Логирование в ParserLogger
    if (listener != null) {
      listener.onConversionError(detailedError);
    } else {
      Log.e(LOG_TAG, "No listener set, error: " + detailedError);
    }
  }

  /**
   * Сохраняет data URL в файл (внешнее хранилище)
   */
  public boolean saveDataUrlToFile(String dataUrl, String fileName) {
    try {
      String[] parts = dataUrl.split(",");
      if (parts.length != 2) {
        throw new IllegalArgumentException("Некорректный формат data-URL");
      }

      String base64Data = parts[1];

      if (base64Data.isEmpty()) {
        throw new IllegalArgumentException("Пустые base64-данные");
      }

      byte[] decodedBytes = Base64.decode(base64Data, Base64.DEFAULT);

      File dir = new File(
          Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
          downloadDirectory);

      // Проверяем и создаем директорию
      if (!dir.exists() && !dir.mkdirs()) {
        Log.e(LOG_TAG, "Не удалось создать директорию для загрузок: " + dir.getPath());
        return false;
      }

      if (!dir.isDirectory() || !dir.canWrite()) {
        Log.e(LOG_TAG, "Директория недоступна для записи: " + dir.getPath());
        return false;
      }

      String safeFileName = sanitizeFileName(fileName);
      File file = new File(dir, safeFileName);
      int counter = 1;
      String baseName = safeFileName.substring(0, safeFileName.lastIndexOf('.'));
      String extension = safeFileName.substring(safeFileName.lastIndexOf('.'));

      while (file.exists()) {
        safeFileName = baseName + "_" + counter + extension;
        file = new File(dir, safeFileName);
        counter++;
      }

      try (FileOutputStream fos = new FileOutputStream(file)) {
        fos.write(decodedBytes);
        showToast("Файл сохранён: " + safeFileName);
        Log.d(LOG_TAG, "Файл успешно сохранён: " + file.getAbsolutePath());
        return true;
      }

    } catch (IllegalArgumentException e) {
      Log.e(LOG_TAG, "Некорректный data-URL: " + e.getMessage());
      return false;
    } catch (IOException e) {
      Log.e(LOG_TAG, "Ошибка записи файла: " + e.getMessage());
      return false;
    } catch (Exception e) {
      Log.e(LOG_TAG, "Неожиданная ошибка при сохранении файла: " + e.getMessage(), e);
      return false;
    }
  }

  /**
   * Генерирует имя файла на основе MIME-типа
   */
  public String generateFileName(String mimeType) {
    if (mimeType == null || mimeType.isEmpty()) {
      return "download_" + System.currentTimeMillis() + ".bin";
    }

    String lowerMime = mimeType.toLowerCase();
    switch (lowerMime) {
      case "image/jpeg":
        return "download_" + System.currentTimeMillis() + ".jpg";
      case "image/png":
        return "download_" + System.currentTimeMillis() + ".png";
      case "image/gif":
        return "download_" + System.currentTimeMillis() + ".gif";
      case "application/pdf":
        return "download_" + System.currentTimeMillis() + ".pdf";
      case "text/plain":
        return "download_" + System.currentTimeMillis() + ".txt";
      case "video/mp4":
        return "download_" + System.currentTimeMillis() + ".mp4";
      case "audio/mpeg":
        return "download_" + System.currentTimeMillis() + ".mp3";
      default:
        return "download_" + System.currentTimeMillis() + ".bin";
    }
  }

  private String sanitizeFileName(String fileName) {
    if (fileName == null)
      return "unknown_file";
    fileName = fileName.trim();
    fileName = fileName.replaceAll("[<>:/\\\\|?*\"]", "_");
    fileName = fileName.replaceAll("[\\s\\t]+", " ");
    fileName = fileName.replaceAll("[\\x00-\\x1F\\x7F]", "");

    if (fileName.length() > 240) {
      int extensionIndex = fileName.lastIndexOf('.');
      if (extensionIndex > 0 && extensionIndex > 230) {
        String extension = fileName.substring(extensionIndex);
        fileName = fileName.substring(0, 230) + extension;
      } else {
        fileName = fileName.substring(0, 240);
      }
    }

    if (fileName.isEmpty() || fileName.equals(".") || fileName.equals("..")) {
      fileName = "unknown_file";
    }

    return fileName;
  }

  private boolean isValidMimeType(String mimeType) {
    if (mimeType == null || mimeType.isEmpty()) {
      return false;
    }
    return SUPPORTED_MIME_TYPES.matcher(mimeType).matches();
  }

  public boolean isStorageAvailable() {
    File dir = new File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
        downloadDirectory);
    if (!dir.exists()) {
      boolean created = dir.mkdirs();
      if (!created) {
        Log.w(LOG_TAG, "Не удалось создать директорию для загрузок: " + dir.getPath());
        return false;
      }
    }
    return dir.isDirectory() && dir.canWrite();
  }

  public boolean isConverting() {
    return isConverting;
  }

  public void cancelConversion() {
    isConverting = false;
    Log.d(LOG_TAG, "Конвертация отменена пользователем");
    if (listener != null) {
      listener.onConversionError("Конвертация отменена пользователем");
    }
  }

  private void showToast(String message) {
    if (activityRef != null) {
      Activity activity = activityRef.get();
      if (activity != null && !activity.isFinishing() && !activity.isDestroyed()) {
        activity.runOnUiThread(() -> Toast.makeText(activity, message, Toast.LENGTH_SHORT).show());
        return;
      }
    }
    Log.d(LOG_TAG, "Toast (Activity not available): " + message);
  }
}