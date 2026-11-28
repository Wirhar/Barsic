package com.my.rnbarsic;

import android.app.DownloadManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.webkit.MimeTypeMap;
import android.webkit.URLUtil;
import android.widget.Toast;
import android.webkit.WebView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import java.util.regex.Matcher;

/**
 * Единый менеджер для скачивания файлов из приложения. Объединяет функциональность MAS_CustomDownloadListener, HlsDownloader, и методы сохранения из MAS_List.
 */
public class MAS_FileDownloadManager {

  private static final String TAG = "FileDownloadManager";
  private static final String INTERNAL_DOWNLOAD_DIR = "downloads";

  private final Context context;
  private final ExecutorService downloadExecutor = Executors.newSingleThreadExecutor();
  private final Handler mainHandler = new Handler(Looper.getMainLooper());
  private final ParserLogger logger;

  private HlsDownloader hlsDownloader;
  private DownloadCallback callback;
  private final AtomicBoolean isDownloading = new AtomicBoolean(false);
  private MAS_BlobUrlConverter blobConverter;

  public interface DownloadCallback {
    void onStart(String fileName);

    void onProgress(int percent);

    void onSuccess(File file);

    void onError(String error);

    void onCancel();
  }

  public enum StorageType {
    EXTERNAL, INTERNAL
  }

  public MAS_FileDownloadManager(Context context) {
    this.context = context.getApplicationContext();
    this.logger = new ParserLogger(context, TAG);
    logger.log("MAS_FileDownloadManager initialized");
    ensureDirectoriesExist();
  }

  public void setCallback(DownloadCallback callback) {
    this.callback = callback;
  }

  // ==================== ОСНОВНЫЕ МЕТОДЫ ЗАГРУЗКИ ====================

  // В методе download() замените использование MediaUrlRouter.resolveWithTypeAsync
  // на работу с UnifiedSiteParser напрямую (или оставьте как есть, т.к. MediaUrlRouter уже использует UnifiedSiteParser)

  // В методе download() остаётся без изменений, т.к. MediaUrlRouter уже переключён на UnifiedSiteParser
  public void download(String url, String fileName, StorageType storageType) {
    if (isDownloading.get()) {
      safeCallbackError("Загрузка уже выполняется");
      return;
    }

    if (url == null || url.isEmpty()) {
      safeCallbackError("URL не может быть пустым");
      return;
    }

    logger.log(
        "download: url=" + redactUrl(url) + ", fileName=" + fileName + ", storage=" + storageType);

    if (MAS_UrlShortcut.isUrlShortcut(url)) {
      String originalUrl = MAS_UrlShortcut.extractOriginalUrl(url);
      if (originalUrl != null) {
        saveUrlShortcut(originalUrl, fileName, storageType);
        return;
      }
    }

    // MediaUrlRouter теперь использует UnifiedSiteParser
    MediaUrlRouter.resolveWithTypeAsync(url, context, result -> {
      if (result == null || result.url == null) {
        safeCallbackError("Не удалось обработать ссылку");
        return;
      }

      switch (result.type) {
        case MediaUrlRouter.ResolutionResult.TYPE_DIRECT_URL:
          downloadDirectFile(result.url, fileName, storageType);
          break;
        case MediaUrlRouter.ResolutionResult.TYPE_HLS_STREAM:
          downloadHlsStream(result.url, fileName);
          break;
        case MediaUrlRouter.ResolutionResult.TYPE_PAGE_WRAPPER:
          savePageWrapper(result.url, fileName, storageType);
          break;
        default:
          downloadDirectFile(result.url, fileName, storageType);
          break;
      }
    });
  }

  public void downloadDirectFile(String fileUrl, String fileName, StorageType storageType) {
    logger.log("downloadDirectFile: " + fileUrl + ", storage=" + storageType);

    if (fileUrl == null || fileUrl.isEmpty()) {
      safeCallbackError("URL пуст");
      return;
    }

    // ========== ОБРАБОТКА data: URL ==========
    if (fileUrl.startsWith("data:")) {
      logger.log("Data URL detected, saving directly to " + storageType);
      if (storageType == StorageType.EXTERNAL) {
        saveDataUrlToExternal(fileUrl, fileName);
      } else {
        saveDataUrlToInternal(fileUrl, fileName);
      }
      return;
    }

    FileTypeDetector.FileTypeInfo typeInfo = FileTypeDetector.detect(fileUrl, context);
    String finalFileName = generateFileName(fileName, fileUrl, typeInfo);

    if (storageType == StorageType.EXTERNAL) {
      downloadWithDownloadManager(fileUrl, finalFileName, typeInfo.mimeType);
    } else {
      downloadToInternalStorage(fileUrl, finalFileName, typeInfo.mimeType);
    }
  }

  public void downloadHlsStream(String m3u8Url, String fileName) {
    logger.log("downloadHlsStream: " + m3u8Url);

    if (hlsDownloader == null) {
      hlsDownloader = new HlsDownloader(context);
    }

    String finalFileName = (fileName != null && !fileName.isEmpty()) ? fileName
        : "video_" + System.currentTimeMillis();

    hlsDownloader.setSourceName("video");
    hlsDownloader.setCallback(new HlsDownloader.HlsCallback() {
      @Override
      public void onStart() {
        safeCallbackStart(finalFileName);
      }

      @Override
      public void onProgress(int percent) {
        safeCallbackProgress(percent);
      }

      @Override
      public void onSuccess(File outputFile) {
        safeCallbackSuccess(outputFile);
      }

      @Override
      public void onError(String error) {
        safeCallbackError("HLS ошибка: " + error);
      }
    });

    hlsDownloader.downloadAndConvert(m3u8Url, finalFileName);
  }

  public void savePageWrapper(String pageUrl, String fileName, StorageType storageType) {
    logger.log("savePageWrapper: " + pageUrl);

    String sanitizedFileName = sanitizeFileName(fileName);
    if (sanitizedFileName.isEmpty()) {
      sanitizedFileName = "page_" + System.currentTimeMillis();
    }
    String finalFileName = sanitizedFileName + "_page.html";

    String htmlContent = generateWrapperHtml(pageUrl, fileName != null ? fileName : "Страница");

    if (storageType == StorageType.EXTERNAL) {
      saveHtmlToExternal(finalFileName, htmlContent);
    } else {
      saveHtmlToInternal(finalFileName, htmlContent);
    }
  }

  // ==================== BLOB URL ====================

  public void downloadBlob(String blobUrl, String fileName) {
    logger.log("downloadBlob: " + blobUrl);

    if (blobUrl == null || !blobUrl.startsWith("blob:")) {
      safeCallbackError("Некорректный Blob URL");
      return;
    }

    String finalFileName = (fileName != null && !fileName.isEmpty()) ? fileName
        : "blob_" + System.currentTimeMillis() + ".bin";

    safeCallbackStart(finalFileName);
    savePageWrapper(blobUrl, finalFileName, StorageType.INTERNAL);
  }

  private void initBlobConverter() {
    if (blobConverter == null) {
      blobConverter = new MAS_BlobUrlConverter(context, "Barsic");
      blobConverter
          .setOnBlobConversionListener(new MAS_BlobUrlConverter.OnBlobConversionListener() {
            @Override
            public void onBlobConvertedToDataUrl(String dataUrl, String mimeType) {
              String fileName = blobConverter.generateFileName(mimeType);
              boolean success = blobConverter.saveDataUrlToFile(dataUrl, fileName);
              if (success) {
                File outputFile = new File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "Barsic/" + fileName);
                safeCallbackSuccess(outputFile);
              } else {
                safeCallbackError("Ошибка сохранения blob файла");
              }
            }

            @Override
            public void onConversionError(String errorMessage) {
              safeCallbackError("Ошибка конвертации blob: " + errorMessage);
            }

            @Override
            public void onProgressUpdate(int percent) {
              safeCallbackProgress(percent);
            }
          });
    }
  }

  // Метод для скачивания blob с использованием конвертера:
  public void downloadBlob(String blobUrl, String fileName, StorageType storageType) {
    logger.log("downloadBlob: " + blobUrl + ", storage=" + storageType);

    if (blobUrl == null || !blobUrl.startsWith("blob:")) {
      safeCallbackError("Некорректный Blob URL");
      return;
    }

    safeCallbackStart(fileName != null ? fileName : "blob_file");
    initBlobConverter();

    // Создаём временный WebView для конвертации (или используем существующий)
    // В простом случае используем конвертер напрямую с переданным WebView
    // Для этого нужно передать WebView в метод или использовать глобальный
    // В текущей архитектуре лучше использовать метод downloadBlob(WebView, String, String)
  }

  // Добавляем перегрузку с WebView:
  public void downloadBlob(WebView webView, String blobUrl, String fileName,
      StorageType storageType) {
    logger.log("downloadBlob with WebView: " + blobUrl);

    if (blobUrl == null || !blobUrl.startsWith("blob:")) {
      safeCallbackError("Некорректный Blob URL");
      return;
    }

    safeCallbackStart(fileName != null ? fileName : "blob_file");
    initBlobConverter();

    blobConverter.convertBlobToDataUrl(webView, blobUrl);
  }

  
  // ==================== СОХРАНЕНИЕ ССЫЛОК ====================

  public void saveUrlShortcut(String url, String fileName, StorageType storageType) {
    logger.log("saveUrlShortcut: " + url);

    String cleanUrl = url;
    if (cleanUrl != null && cleanUrl.startsWith("URL_SHORTCUT:")) {
      cleanUrl = cleanUrl.substring("URL_SHORTCUT:".length());
    }

    if (cleanUrl == null || cleanUrl.isEmpty()) {
      safeCallbackError("Некорректная ссылка");
      return;
    }

    String finalFileName = sanitizeFileName(fileName);
    if (finalFileName.isEmpty()) {
      finalFileName = "link_" + System.currentTimeMillis();
    }

    boolean success = MAS_UrlShortcut.saveUrlShortcut(context, cleanUrl, finalFileName,
        storageType == StorageType.EXTERNAL);

    if (success) {
      File dir = storageType == StorageType.EXTERNAL
          ? Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
          : new File(context.getFilesDir(), INTERNAL_DOWNLOAD_DIR);
      File outputFile = new File(dir, finalFileName + ".html");
      safeCallbackSuccess(outputFile);
    } else {
      safeCallbackError("Не удалось сохранить ссылку");
    }
  }

  // ==================== ВНУТРЕННИЕ МЕТОДЫ ====================

  private void downloadWithDownloadManager(String url, String fileName, String mimeType) {
    safeCallbackStart(fileName);

    try {
      DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
      request.setTitle(fileName);
      request.setDescription("Загрузка файла...");
      request
          .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
      request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);
      request.setAllowedNetworkTypes(
          DownloadManager.Request.NETWORK_WIFI | DownloadManager.Request.NETWORK_MOBILE);

      if (mimeType != null && !mimeType.isEmpty()) {
        request.setMimeType(mimeType);
      }

      request.addRequestHeader("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36");

      DownloadManager dm = (DownloadManager) context.getSystemService(Context.DOWNLOAD_SERVICE);
      if (dm != null) {
        long downloadId = dm.enqueue(request);
        logger.log("Download enqueued with ID: " + downloadId);
        showToast("📥 Загрузка начата в Downloads\n" + fileName);
        File outputFile = new File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            fileName);
        safeCallbackSuccess(outputFile);
      } else {
        safeCallbackError("DownloadManager недоступен");
      }
    } catch (Exception e) {
      logger.logError("DownloadManager error", e);
      safeCallbackError("Ошибка: " + e.getMessage());
    }
  }

  private void downloadToInternalStorage(final String url, final String fileName,
      final String mimeType) {
    safeCallbackStart(fileName);

    downloadExecutor.submit(() -> {
      HttpURLConnection connection = null;
      InputStream inputStream = null;
      FileOutputStream outputStream = null;

      try {
        File internalDir = new File(context.getFilesDir(), INTERNAL_DOWNLOAD_DIR);
        if (!internalDir.exists() && !internalDir.mkdirs()) {
          safeCallbackError("Не удалось создать внутреннюю директорию");
          return;
        }

        File outputFile = getUniqueFile(internalDir, fileName);

        URL fileUrl = new URL(url);
        connection = (HttpURLConnection) fileUrl.openConnection();
        connection.setConnectTimeout(30000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("User-Agent",
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36");

        if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
          safeCallbackError("Ошибка HTTP: " + connection.getResponseCode());
          return;
        }

        long contentLength = connection.getContentLength();
        inputStream = connection.getInputStream();
        outputStream = new FileOutputStream(outputFile);

        byte[] buffer = new byte[8192];
        int bytesRead;
        long totalBytes = 0;

        while ((bytesRead = inputStream.read(buffer)) != -1) {
          outputStream.write(buffer, 0, bytesRead);
          totalBytes += bytesRead;

          if (contentLength > 0) {
            int percent = (int) ((totalBytes * 100) / contentLength);
            safeCallbackProgress(Math.min(percent, 100));
          }
        }

        outputStream.flush();

        saveFileInfoToJSON(outputFile.getName(), outputFile.getAbsolutePath(), mimeType,
            outputFile.length());

        safeCallbackSuccess(outputFile);
        showToast("✅ Файл сохранён: " + outputFile.getName());

      } catch (Exception e) {
        logger.logError("Internal storage download error", e);
        safeCallbackError("Ошибка: " + e.getMessage());
      } finally {
        try {
          if (inputStream != null)
            inputStream.close();
          if (outputStream != null)
            outputStream.close();
          if (connection != null)
            connection.disconnect();
        } catch (IOException ignored) {
        }
      }
    });
  }

  // ========== МЕТОДЫ ДЛЯ СОХРАНЕНИЯ DATA: URL ==========

  /**
   * Сохраняет data: URL во внешнее хранилище
   */
  private void saveDataUrlToExternal(String dataUrl, String fileName) {
    logger.log("saveDataUrlToExternal: " + fileName);

    safeCallbackStart(fileName);

    downloadExecutor.submit(() -> {
      try {
        byte[] decodedBytes = extractBytesFromDataUrl(dataUrl);
        if (decodedBytes == null) {
          safeCallbackError("Не удалось извлечь данные из Data URL");
          return;
        }

        String finalFileName = sanitizeFileName(fileName);
        if (finalFileName.isEmpty()) {
          finalFileName = "file_" + System.currentTimeMillis() + ".bin";
        }

        File outputFile = saveBytesToExternalStorage(finalFileName, decodedBytes);
        if (outputFile != null) {
          saveFileInfoToJSON(outputFile.getName(), outputFile.getAbsolutePath(),
              "application/octet-stream", decodedBytes.length);
          safeCallbackSuccess(outputFile);
          showToast("✅ Файл сохранён во внешней памяти: " + outputFile.getName());
        } else {
          safeCallbackError("Не удалось сохранить файл во внешнее хранилище");
        }

      } catch (Exception e) {
        logger.logError("Data URL save to external error", e);
        safeCallbackError("Ошибка: " + e.getMessage());
      }
    });
  }

  /**
   * Сохраняет data: URL во внутреннее хранилище
   */
  private void saveDataUrlToInternal(String dataUrl, String fileName) {
    logger.log("saveDataUrlToInternal: " + fileName);

    safeCallbackStart(fileName);

    downloadExecutor.submit(() -> {
      try {
        byte[] decodedBytes = extractBytesFromDataUrl(dataUrl);
        if (decodedBytes == null) {
          safeCallbackError("Не удалось извлечь данные из Data URL");
          return;
        }

        File internalDir = new File(context.getFilesDir(), INTERNAL_DOWNLOAD_DIR);
        if (!internalDir.exists() && !internalDir.mkdirs()) {
          safeCallbackError("Не удалось создать внутреннюю директорию");
          return;
        }

        String finalFileName = sanitizeFileName(fileName);
        if (finalFileName.isEmpty()) {
          finalFileName = "file_" + System.currentTimeMillis() + ".bin";
        }

        File outputFile = getUniqueFile(internalDir, finalFileName);

        try (FileOutputStream fos = new FileOutputStream(outputFile)) {
          fos.write(decodedBytes);
        }

        saveFileInfoToJSON(outputFile.getName(), outputFile.getAbsolutePath(),
            "application/octet-stream", decodedBytes.length);

        safeCallbackSuccess(outputFile);
        showToast("✅ Файл сохранён: " + outputFile.getName());

      } catch (Exception e) {
        logger.logError("Data URL save to internal error", e);
        safeCallbackError("Ошибка: " + e.getMessage());
      }
    });
  }

  /**
   * Сохраняет байты во внешнее хранилище с использованием MediaStore (Android 10+) или прямой записи (Android 9-)
   */
  private File saveBytesToExternalStorage(String fileName, byte[] data) {
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        // Android 10+ используем MediaStore
        ContentValues values = new ContentValues();
        values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
        values.put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream");
        values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Barsic");

        Uri collectionUri = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        Uri itemUri = context.getContentResolver().insert(collectionUri, values);

        if (itemUri == null) {
          logger.logError("MediaStore insert failed for " + fileName, null);
          return null;
        }

        try (java.io.OutputStream os = context.getContentResolver().openOutputStream(itemUri)) {
          if (os == null) {
            context.getContentResolver().delete(itemUri, null, null);
            logger.logError("Failed to open output stream for " + fileName, null);
            return null;
          }
          os.write(data);
          os.flush();
          logger.log("Saved via MediaStore: " + fileName + " (" + data.length + " bytes)");

          // Получаем реальный путь к файлу (если возможно)
          String[] projection = { MediaStore.Downloads.DATA };
          try (android.database.Cursor cursor = context.getContentResolver().query(itemUri,
              projection, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
              int dataIndex = cursor.getColumnIndex(MediaStore.Downloads.DATA);
              if (dataIndex >= 0) {
                String filePath = cursor.getString(dataIndex);
                if (filePath != null) {
                  return new File(filePath);
                }
              }
            }
          }
          // Если не удалось получить путь, возвращаем файл по имени в Downloads
          File dir = new File(
              Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
              "Barsic");
          return new File(dir, fileName);
        }
      } else {
        // Android 9- используем прямой доступ
        File dir = new File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "Barsic");
        if (!dir.exists() && !dir.mkdirs()) {
          logger.logError("Failed to create directory: " + dir.getAbsolutePath(), null);
          return null;
        }
        File outputFile = getUniqueFile(dir, fileName);
        try (FileOutputStream fos = new FileOutputStream(outputFile)) {
          fos.write(data);
          fos.flush();
          logger.log("Saved via legacy method: " + outputFile.getName());
          return outputFile;
        }
      }
    } catch (Exception e) {
      logger.logError("Error saving bytes to external storage", e);
      return null;
    }
  }

  private byte[] extractBytesFromDataUrl(String dataUrl) {
    if (dataUrl == null || !dataUrl.startsWith("data:"))
      return null;
    int commaIndex = dataUrl.indexOf(',');
    if (commaIndex == -1 || commaIndex == dataUrl.length() - 1)
      return null;
    return android.util.Base64.decode(dataUrl.substring(commaIndex + 1),
        android.util.Base64.DEFAULT);
  }

  private void saveHtmlToExternal(String fileName, String htmlContent) {
    try {
      File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
      if (!dir.exists() && !dir.mkdirs()) {
        safeCallbackError("Не удалось создать директорию");
        return;
      }

      File outputFile = new File(dir, fileName);
      try (FileOutputStream fos = new FileOutputStream(outputFile)) {
        fos.write(htmlContent.getBytes("UTF-8"));
      }

      safeCallbackSuccess(outputFile);
      showToast("📄 Страница сохранена: " + fileName);

    } catch (Exception e) {
      logger.logError("HTML save to external error", e);
      safeCallbackError("Ошибка: " + e.getMessage());
    }
  }

  private void saveHtmlToInternal(String fileName, String htmlContent) {
    try {
      File internalDir = new File(context.getFilesDir(), INTERNAL_DOWNLOAD_DIR);
      if (!internalDir.exists() && !internalDir.mkdirs()) {
        safeCallbackError("Не удалось создать внутреннюю директорию");
        return;
      }

      File outputFile = new File(internalDir, fileName);
      try (FileOutputStream fos = new FileOutputStream(outputFile)) {
        fos.write(htmlContent.getBytes("UTF-8"));
      }

      saveFileInfoToJSON(outputFile.getName(), outputFile.getAbsolutePath(), "text/html",
          outputFile.length());

      safeCallbackSuccess(outputFile);
      showToast("📄 Страница сохранена: " + fileName);

    } catch (Exception e) {
      logger.logError("HTML save to internal error", e);
      safeCallbackError("Ошибка: " + e.getMessage());
    }
  }

  // ==================== ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ ====================

  private String generateFileName(String suggestedName, String url,
      FileTypeDetector.FileTypeInfo typeInfo) {
    String baseName = suggestedName;

    if (baseName == null || baseName.isEmpty()) {
      String extracted = URLUtil.guessFileName(url, null, null);
      if (extracted != null && !extracted.isEmpty()) {
        baseName = extracted;
      } else {
        baseName = "download_" + System.currentTimeMillis();
      }
    }

    int dotIndex = baseName.lastIndexOf('.');
    if (dotIndex > 0) {
      baseName = baseName.substring(0, dotIndex);
    }

    String extension = typeInfo.extension;
    if (extension == null || extension.isEmpty()) {
      extension = ".bin";
    }

    return sanitizeFileName(baseName) + extension;
  }

  private String sanitizeFileName(String fileName) {
    if (fileName == null || fileName.isEmpty())
      return "";
    fileName = fileName.replaceAll("[<>:\"/\\\\|?*\\p{Cntrl}]", "_");
    fileName = fileName.replaceAll("\\s+", "_");
    if (fileName.length() > 200) {
      int dotIndex = fileName.lastIndexOf('.');
      if (dotIndex > 0) {
        String name = fileName.substring(0, Math.min(dotIndex, 197));
        String ext = fileName.substring(dotIndex);
        fileName = name + ext;
      } else {
        fileName = fileName.substring(0, 197);
      }
    }
    return fileName;
  }

  private File getUniqueFile(File directory, String fileName) {
    File file = new File(directory, fileName);
    if (!file.exists())
      return file;

    String name = fileName;
    String extension = "";
    int dotIndex = fileName.lastIndexOf('.');
    if (dotIndex > 0) {
      name = fileName.substring(0, dotIndex);
      extension = fileName.substring(dotIndex);
    }

    int counter = 1;
    File newFile;
    do {
      String newName = name + "_" + counter + extension;
      newFile = new File(directory, newName);
      counter++;
    } while (newFile.exists());

    return newFile;
  }

  private String generateWrapperHtml(String targetUrl, String sourceName) {
    String safeUrl = targetUrl.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    String safeName = sourceName != null ? sourceName : "Ссылка";

    return "<!DOCTYPE html>\n" + "<html>\n" + "<head>\n" + "    <meta charset=\"UTF-8\">\n"
        + "    <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n"
        + "    <title>" + safeName + " - страница</title>\n" + "    <style>\n"
        + "        body{font-family:sans-serif;padding:20px;text-align:center;background:#1a1a2e;color:#e0e0e0;}\n"
        + "        a{display:inline-block;padding:12px 24px;background:#4285f4;color:white;text-decoration:none;border-radius:8px;margin:20px;}\n"
        + "        a:hover{background:#5a95f5;}\n" + "    </style>\n" + "</head>\n" + "<body>\n"
        + "    <h2>📄 " + safeName + "</h2>\n" + "    <p>Прямая ссылка на файл не найдена</p>\n"
        + "    <a href=\"" + safeUrl + "\" target=\"_blank\">🌐 Открыть страницу в браузере</a>\n"
        + "    <p><small>Исходный URL: " + safeUrl + "</small></p>\n" + "</body>\n" + "</html>";
  }

  private void saveFileInfoToJSON(String fileName, String filePath, String mimeType,
      long fileSize) {
    logger.log("File saved: " + fileName + " at " + filePath + " (" + fileSize + " bytes)");
  }

  private void ensureDirectoriesExist() {
    new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
        "Barsic").mkdirs();
    new File(context.getFilesDir(), INTERNAL_DOWNLOAD_DIR).mkdirs();
  }

  private void showToast(String message) {
    mainHandler.post(() -> {
      try {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show();
      } catch (Exception e) {
        logger.logError("Failed to show toast", e);
      }
    });
  }

  private String redactUrl(String url) {
    if (url == null)
      return null;
    return url.replaceAll("token=[^&]+", "token=***")
        .replaceAll("access_token=[^&]+", "access_token=***")
        .replaceAll("id_token=[^&]+", "id_token=***");
  }

  // ==================== CALLBACK МЕТОДЫ ====================

  private void safeCallbackStart(String fileName) {
    isDownloading.set(true);
    if (callback != null) {
      mainHandler.post(() -> {
        try {
          callback.onStart(fileName);
        } catch (Exception e) {
          logger.logError("Callback onStart error", e);
        }
      });
    }
  }

  private void safeCallbackProgress(int percent) {
    if (callback != null) {
      mainHandler.post(() -> {
        try {
          callback.onProgress(percent);
        } catch (Exception e) {
          logger.logError("Callback onProgress error", e);
        }
      });
    }
  }

  private void safeCallbackSuccess(File file) {
    isDownloading.set(false);
    if (callback != null) {
      mainHandler.post(() -> {
        try {
          callback.onSuccess(file);
        } catch (Exception e) {
          logger.logError("Callback onSuccess error", e);
        }
      });
    }
  }

  private void safeCallbackError(String error) {
    isDownloading.set(false);
    logger.logError(error, null);
    if (callback != null) {
      mainHandler.post(() -> {
        try {
          callback.onError(error);
        } catch (Exception e) {
          logger.logError("Callback onError error", e);
        }
      });
    }
    showToast("❌ " + error);
  }

  private void safeCallbackCancel() {
    isDownloading.set(false);
    if (callback != null) {
      mainHandler.post(() -> {
        try {
          callback.onCancel();
        } catch (Exception e) {
          logger.logError("Callback onCancel error", e);
        }
      });
    }
  }

  // ==================== УПРАВЛЕНИЕ ====================

  public void cancel() {
    if (hlsDownloader != null) {
      hlsDownloader.cancel();
    }
    isDownloading.set(false);
    safeCallbackCancel();
    logger.log("Download cancelled");
  }

  public void cleanup() {
    cancel();
    if (downloadExecutor != null && !downloadExecutor.isShutdown()) {
      downloadExecutor.shutdownNow();
    }
    if (hlsDownloader != null) {
      hlsDownloader = null;
    }
    logger.log("MAS_FileDownloadManager cleaned up");
  }

  // ==================== СТАТИЧЕСКИЕ МЕТОДЫ ====================

  public static void downloadFile(Context context, String url, String fileName,
      StorageType storageType) {
    MAS_FileDownloadManager manager = new MAS_FileDownloadManager(context);
    manager.download(url, fileName, storageType);
  }

  public static void downloadFileWithCallback(Context context, String url, String fileName,
      StorageType storageType, DownloadCallback callback) {
    MAS_FileDownloadManager manager = new MAS_FileDownloadManager(context);
    manager.setCallback(callback);
    manager.download(url, fileName, storageType);
  }

  public static void saveUrlAsShortcut(Context context, String url, String fileName,
      boolean isExternal) {
    MAS_UrlShortcut.saveUrlShortcut(context, url, fileName, isExternal);
  }
}