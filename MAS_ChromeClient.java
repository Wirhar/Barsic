package com.my.rnbarsic;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Message;
import android.provider.MediaStore;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.ConsoleMessage;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.JsPromptResult;
import android.webkit.JsResult;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MAS_ChromeClient extends WebChromeClient {
  private static final String TAG = "MAS_ChromeClient";
  private static final int PERMISSION_REQUEST_CODE = 100;
  private static final int INPUT_FILE_REQUEST_CODE = 17;
  private static final int REQUEST_CODE_APP_FILES = 18;
  private static final int PERMISSION_REQUEST_CAMERA_MIC = 1003;

  private SpamBlockerManager spamBlockerManager;
  private long lastDialogTime = 0;
  private static final long MIN_DIALOG_INTERVAL_MS = 3000; // 3 секунды между диалогами
  private static final Set<String> WHITELIST_DOMAINS = new HashSet<>(
      Arrays.asList("google.com", "yandex.ru", "mail.ru", "vk.com", "dzen.ru"));

  // Доверенные домены для OAuth-popup (разрешаем window.open)
  private static final Set<String> TRUSTED_POPUP_DOMAINS = new HashSet<>(Arrays.asList(
      "accounts.google.com",
      "oauth2.googleapis.com",
      "gstatic.com",
      "googleusercontent.com",
      "login.vk.com",
      "oauth.vk.com",
      "vk.com",
      "yandex.ru",
      "oauth.yandex.ru",
      "passport.yandex.ru",
      "mail.ru",
      "oauth.mail.ru",
      "connect.mail.ru",
      "dzen.ru"
  ));

  // Домены-шортлинки, для которых блокируем редиректы
  private static final Set<String> SUSPICIOUS_REDIRECT_HINTS = new HashSet<>(Arrays.asList(
      "bit.ly", "tinyurl", "goo.gl", "t.co", "ow.ly", "is.gd", "buff.ly",
      "adf.ly", "shorte.st", "bc.vc", "linkbucks", "clk.sh"
  ));

  // Паттерны спам-URL в query/path
  private static final String[] SPAM_URL_PATTERNS = {
      "click?", "?click", "&click", "/click?", "redirect?", "?redirect",
      "goto?", "?goto", "exit?", "?exit", "out?", "?out=",
      "popup", "popunder", "ad_", "_ad.", "/ads/", "advert",
      "/banner", "banner?", "?promo", "&promo",
      "click.php", "click.html", "go.php", "go.html",
      "redirect.php", "redirect.html"
  };

  private PermissionRequest pendingPermissionRequest;
  private final AppCompatActivity activity;
  private ParserLogger logger;
  private ValueCallback<Uri[]> filePathCallback;
  private String cameraPhotoPath;
  private ActivityResultLauncher<Intent> fileChooserLauncher;
  private boolean isLauncherRegistered = false;
  private View mCustomView;
  private CustomViewCallback mCustomViewCallback;
  private WebView mWebView;
  private CustomTabsOAuthManager customTabsOAuthManager;
  private UnifiedJSInterface unifiedJsInterface;
  private MAS_myClient myClient;
  private NetworkLocationManager networkLocationManager;

  private boolean cameraPermissionDenied = false;
  private boolean storagePermissionGranted = false;

  private final Set<WebView> popupWebViews = new HashSet<>();

  // Антиспам: трекинг редиректов и инъекций
  private long lastRedirectTime = 0;
  private static final long MIN_REDIRECT_INTERVAL_MS = 2000;
  private String lastRedirectUrl = null;
  private final Set<String> injectedPages = new HashSet<>();

  public MAS_ChromeClient(AppCompatActivity activity) {
    this.activity = activity;
    initLogger();
    log("MAS_ChromeClient created");
    registerLauncher();
    // В конструкторе
    spamBlockerManager = new SpamBlockerManager(activity);
  }

  public void setCustomTabsOAuthManager(CustomTabsOAuthManager manager) {
    this.customTabsOAuthManager = manager;
    log("CustomTabsOAuthManager set in ChromeClient");
  }

  public void setNetworkLocationManager(NetworkLocationManager manager) {
    this.networkLocationManager = manager;
    log("NetworkLocationManager set in ChromeClient");
  }

  public void setUnifiedJsInterface(UnifiedJSInterface unifiedJsInterface) {
    this.unifiedJsInterface = unifiedJsInterface;
    log("UnifiedJSInterface set in ChromeClient");
  }

  public void setMyClient(MAS_myClient myClient) {
    this.myClient = myClient;
    log("MAS_myClient set in ChromeClient");
  }

  public void resetCameraPermissionDenied() {
    this.cameraPermissionDenied = false;
    log("Camera permission denied flag reset");
    reloadWebView();
  }

  private void reloadWebView() {
    if (mWebView != null) {
      mWebView.post(() -> {
        log("Reloading WebView after permission grant");
        mWebView.reload();
      });
    }
  }

  private void initLogger() {
    try {
      logger = new ParserLogger(activity, TAG);
    } catch (Exception e) {
      android.util.Log.e(TAG, "Failed to init logger", e);
    }
  }

  private void log(String message) {
    if (logger != null)
      logger.log(message);
    else
      android.util.Log.d(TAG, message);
  }

  private void logError(String message, Throwable e) {
    if (logger != null)
      logger.logError(message, e);
    else
      android.util.Log.e(TAG, message, e);
  }

  public void registerLauncher() {
    log("registerLauncher called, isLauncherRegistered=" + isLauncherRegistered);
    if (isLauncherRegistered || activity == null)
      return;
    try {
      fileChooserLauncher = activity.registerForActivityResult(
          new ActivityResultContracts.StartActivityForResult(), result -> {
            log("ActivityResult received, resultCode=" + result.getResultCode());
            handleFileChooserResult(result);
          });
      isLauncherRegistered = true;
      log("File chooser launcher registered successfully");
    } catch (Exception e) {
      logError("Failed to register launcher", e);
    }
  }

  private void handleFileChooserResult(ActivityResult result) {
    log("handleFileChooserResult: filePathCallback=" + (filePathCallback != null));
    if (filePathCallback == null)
      return;

    try {
      if (result.getResultCode() == Activity.RESULT_OK) {
        Intent data = result.getData();
        Uri[] results = null;

        if (data != null) {
          String dataString = data.getDataString();
          ClipData clipData = data.getClipData();

          if (clipData != null) {
            results = new Uri[clipData.getItemCount()];
            for (int i = 0; i < clipData.getItemCount(); i++) {
              results[i] = clipData.getItemAt(i).getUri();
              log("File from clipData: " + results[i]);
            }
          } else if (dataString != null) {
            results = new Uri[] { Uri.parse(dataString) };
            log("File from dataString: " + results[0]);
          }
        }

        // Если результат пришёл от камеры
        if ((results == null || results.length == 0) && cameraPhotoPath != null) {
          File cameraFile = new File(cameraPhotoPath);
          if (cameraFile.exists()) {
            results = new Uri[] {
                FileProvider.getUriForFile(activity, "com.my.rnbarsic.fileprovider", cameraFile) };
            log("File from camera: " + results[0]);
          } else {
            log("Camera file does not exist: " + cameraPhotoPath);
          }
        }

        filePathCallback.onReceiveValue(results);
      } else if (result.getResultCode() == Activity.RESULT_CANCELED) {
        log("User cancelled file selection");
        filePathCallback.onReceiveValue(null);
      } else {
        log("Unknown result code: " + result.getResultCode());
        filePathCallback.onReceiveValue(null);
      }
    } catch (Exception e) {
      logError("Error handling file chooser result", e);
      if (filePathCallback != null) {
        filePathCallback.onReceiveValue(null);
      }
    } finally {
      filePathCallback = null;
      cameraPhotoPath = null;
    }
  }

  public void handleActivityResult(int requestCode, int resultCode, Intent data) {
    if (filePathCallback == null)
      return;

    if (requestCode == REQUEST_CODE_APP_FILES && resultCode == Activity.RESULT_OK && data != null) {
      String filePath = data.getStringExtra("selected_file_path");
      if (filePath != null) {
        File file = new File(filePath);
        if (file.exists()) {
          Uri fileUri = FileProvider.getUriForFile(activity, "com.my.rnbarsic.fileprovider", file);
          filePathCallback.onReceiveValue(new Uri[] { fileUri });
        } else {
          filePathCallback.onReceiveValue(null);
        }
      } else {
        filePathCallback.onReceiveValue(null);
      }
      filePathCallback = null;
      return;
    }

    if (requestCode != INPUT_FILE_REQUEST_CODE)
      return;

    try {
      if (resultCode == Activity.RESULT_OK) {
        Uri[] results = null;
        if (data != null) {
          String dataString = data.getDataString();
          ClipData clipData = data.getClipData();
          if (clipData != null) {
            results = new Uri[clipData.getItemCount()];
            for (int i = 0; i < clipData.getItemCount(); i++) {
              results[i] = clipData.getItemAt(i).getUri();
            }
          } else if (dataString != null) {
            results = new Uri[] { Uri.parse(dataString) };
          }
        }
        if ((results == null || results.length == 0) && cameraPhotoPath != null) {
          File cameraFile = new File(cameraPhotoPath);
          if (cameraFile.exists()) {
            results = new Uri[] { Uri.fromFile(cameraFile) };
          }
        }
        filePathCallback.onReceiveValue(results);
      } else {
        filePathCallback.onReceiveValue(null);
      }
    } catch (Exception e) {
      logError("Error in handleActivityResult", e);
      filePathCallback.onReceiveValue(null);
    } finally {
      filePathCallback = null;
      cameraPhotoPath = null;
    }
  }

  private void showWhitelistDialog() {
    Set<String> whitelist = spamBlockerManager.getWhitelistDomains();
    List<String> domainList = new ArrayList<>(whitelist);

    AlertDialog.Builder builder = new AlertDialog.Builder(activity);
    builder.setTitle("📋 Белый список доменов");
    builder.setMessage("На этих доменах блокировка спама НЕ будет работать");

    // Если список пуст
    if (domainList.isEmpty()) {
      builder.setMessage("Белый список пуст.\n\nДобавьте домен через кнопку ниже.");
    } else {
      String[] items = domainList.toArray(new String[0]);
      builder.setItems(items, (dialog, which) -> {
        // При клике на домен - удаляем его
        String domain = domainList.get(which);
        new AlertDialog.Builder(activity).setTitle("Удалить из белого списка")
            .setMessage("Удалить домен \"" + domain + "\" из белого списка?")
            .setPositiveButton("Удалить", (d, w) -> {
              whitelist.remove(domain);
              spamBlockerManager.setWhitelistDomains(whitelist);
              Toast.makeText(activity, "Домен удалён: " + domain, Toast.LENGTH_SHORT).show();
              showWhitelistDialog(); // Обновляем диалог
            }).setNegativeButton("Отмена", null).show();
      });
    }

    builder.setPositiveButton("➕ Добавить домен", (dialog, which) -> {
      EditText input = new EditText(activity);
      input.setHint("example.com");
      input.setTextColor(android.graphics.Color.WHITE);
      input.setHintTextColor(android.graphics.Color.GRAY);

      new AlertDialog.Builder(activity).setTitle("Добавить домен в белый список")
          .setMessage("Введите домен (например, google.com)").setView(input)
          .setPositiveButton("Добавить", (d, w) -> {
            String domain = input.getText().toString().trim().toLowerCase();
            if (!domain.isEmpty()) {
              spamBlockerManager.addWhitelistDomain(domain);
              Toast.makeText(activity, "Домен добавлен: " + domain, Toast.LENGTH_SHORT).show();
              showWhitelistDialog();
            } else {
              Toast.makeText(activity, "Введите домен", Toast.LENGTH_SHORT).show();
            }
          }).setNegativeButton("Отмена", null).show();
    });

    builder.setNegativeButton("Закрыть", null);
    builder.show();
  }

  @Override
  public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> filePathCallback,
      FileChooserParams fileChooserParams) {
    this.mWebView = webView;

    log("onShowFileChooser called");

    if (!isLauncherRegistered || fileChooserLauncher == null) {
      registerLauncher();
      if (!isLauncherRegistered || fileChooserLauncher == null) {
        filePathCallback.onReceiveValue(null);
        return false;
      }
    }

    // Проверяем разрешения
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      // Для Android 13+ используем новые разрешения
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        List<String> permissionsToRequest = new ArrayList<>();
        if (ContextCompat.checkSelfPermission(activity,
            Manifest.permission.READ_MEDIA_IMAGES) != PackageManager.PERMISSION_GRANTED) {
          permissionsToRequest.add(Manifest.permission.READ_MEDIA_IMAGES);
        }
        if (ContextCompat.checkSelfPermission(activity,
            Manifest.permission.READ_MEDIA_VIDEO) != PackageManager.PERMISSION_GRANTED) {
          permissionsToRequest.add(Manifest.permission.READ_MEDIA_VIDEO);
        }
        if (!permissionsToRequest.isEmpty()) {
          log("Requesting media permissions for Android 13+");
          ActivityCompat.requestPermissions(activity, permissionsToRequest.toArray(new String[0]),
              PERMISSION_REQUEST_CODE);
          this.filePathCallback = filePathCallback;
          return true;
        }
      } else {
        // Для Android 6-12
        if (ContextCompat.checkSelfPermission(activity,
            Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
          log("Requesting READ_EXTERNAL_STORAGE permission");
          this.filePathCallback = filePathCallback;
          ActivityCompat.requestPermissions(activity,
              new String[] { Manifest.permission.READ_EXTERNAL_STORAGE }, PERMISSION_REQUEST_CODE);
          return true;
        }
      }
    }

    // Если разрешения уже есть, показываем диалог
    this.filePathCallback = filePathCallback;
    showFileChooserDialog();
    return true;
  }

  /**
   * Показывает диалог выбора источника файла
   */
  private void showFileChooserDialog() {
    // Создаём интенты для разных источников
    Intent contentIntent = new Intent(Intent.ACTION_GET_CONTENT);
    contentIntent.addCategory(Intent.CATEGORY_OPENABLE);
    contentIntent.setType("*/*");
    contentIntent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);

    // Intent для камеры
    Intent cameraIntent = null;
    try {
      Intent tempCameraIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
      if (tempCameraIntent.resolveActivity(activity.getPackageManager()) != null) {
        File photoFile = createImageFile();
        if (photoFile != null) {
          cameraPhotoPath = photoFile.getAbsolutePath();
          Uri photoUri = FileProvider.getUriForFile(activity, "com.my.rnbarsic.fileprovider",
              photoFile);
          tempCameraIntent.putExtra(MediaStore.EXTRA_OUTPUT, photoUri);
          tempCameraIntent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
          log("Camera intent created, photo path: " + cameraPhotoPath);
          cameraIntent = tempCameraIntent;
        }
      }
    } catch (Exception e) {
      logError("Failed to create camera intent", e);
      cameraIntent = null;
    }

    final Intent finalCameraIntent = cameraIntent;
    final Intent finalContentIntent = contentIntent;

    // Intent для галереи
    Intent galleryIntent = new Intent(Intent.ACTION_PICK,
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
    galleryIntent.setType("image/* video/*");
    final Intent finalGalleryIntent = galleryIntent;

    // Intent для документов
    Intent documentsIntent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
    documentsIntent.addCategory(Intent.CATEGORY_OPENABLE);
    documentsIntent.setType("*/*");
    documentsIntent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
    documentsIntent.putExtra(Intent.EXTRA_LOCAL_ONLY, false);
    final Intent finalDocumentsIntent = documentsIntent;

    // Показываем диалог выбора источника
    List<String> options = new ArrayList<>();
    options.add("📁 Файлы телефона");
    if (finalCameraIntent != null) {
      options.add("📸 Камера");
    }
    options.add("🖼️ Галерея");
    options.add("☁️ Облачные хранилища");
    options.add("📱 Файлы приложения (загрузки)");

    new AlertDialog.Builder(activity).setTitle("Выберите источник")
        .setItems(options.toArray(new String[0]), (dialog, which) -> {
          String selected = options.get(which);
          log("User selected: " + selected);

          try {
            switch (selected) {
              case "📁 Файлы телефона":
                activity.startActivityForResult(finalContentIntent, INPUT_FILE_REQUEST_CODE);
                break;
              case "📸 Камера":
                if (finalCameraIntent != null) {
                  // Проверяем разрешение на камеру
                  if (ContextCompat.checkSelfPermission(activity,
                      Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                    ActivityCompat.requestPermissions(activity,
                        new String[] { Manifest.permission.CAMERA }, PERMISSION_REQUEST_CAMERA_MIC);
                    if (MAS_ChromeClient.this.filePathCallback != null) {
                      MAS_ChromeClient.this.filePathCallback.onReceiveValue(null);
                      MAS_ChromeClient.this.filePathCallback = null;
                    }
                    return;
                  }
                  activity.startActivityForResult(finalCameraIntent, INPUT_FILE_REQUEST_CODE);
                } else {
                  Toast.makeText(activity, "Камера недоступна", Toast.LENGTH_SHORT).show();
                  if (MAS_ChromeClient.this.filePathCallback != null) {
                    MAS_ChromeClient.this.filePathCallback.onReceiveValue(null);
                    MAS_ChromeClient.this.filePathCallback = null;
                  }
                }
                break;
              case "🖼️ Галерея":
                activity.startActivityForResult(finalGalleryIntent, INPUT_FILE_REQUEST_CODE);
                break;
              case "☁️ Облачные хранилища":
                activity.startActivityForResult(finalDocumentsIntent, INPUT_FILE_REQUEST_CODE);
                break;
              case "📱 Файлы приложения (загрузки)":
                launchAppFileChooser();
                break;
            }
          } catch (Exception e) {
            logError("Error launching intent for: " + selected, e);
            Toast.makeText(activity, "Ошибка: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            if (MAS_ChromeClient.this.filePathCallback != null) {
              MAS_ChromeClient.this.filePathCallback.onReceiveValue(null);
              MAS_ChromeClient.this.filePathCallback = null;
            }
          }
        }).setNegativeButton("Отмена", (dialog, which) -> {
          log("User cancelled file chooser");
          if (MAS_ChromeClient.this.filePathCallback != null) {
            MAS_ChromeClient.this.filePathCallback.onReceiveValue(null);
            MAS_ChromeClient.this.filePathCallback = null;
          }
        }).setOnCancelListener(dialog -> {
          if (MAS_ChromeClient.this.filePathCallback != null) {
            MAS_ChromeClient.this.filePathCallback.onReceiveValue(null);
            MAS_ChromeClient.this.filePathCallback = null;
          }
        }).show();
  }

  private void showSettingsDialog() {
    log("Showing settings dialog");
    try {
      new AlertDialog.Builder(activity).setTitle("⚠️ Доступ к камере заблокирован").setMessage(
          "Разрешение на камеру было запрещено навсегда. Чтобы включить камеру, перейдите в настройки приложения:\n\n"
              + "1. Нажмите кнопку «Перейти в настройки»\n" + "2. Найдите раздел «Разрешения»\n"
              + "3. Включите разрешение «Камера» и «Микрофон»\n\n"
              + "После включения разрешений вернитесь в приложение и нажмите «Обновить».")
          .setPositiveButton("Перейти в настройки", (dialog, which) -> {
            try {
              Intent intent = new Intent(
                  android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
              intent.setData(Uri.parse("package:" + activity.getPackageName()));
              intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
              activity.startActivity(intent);
            } catch (Exception e) {
              logError("Failed to open app settings", e);
            }
          }).setNegativeButton("Отмена", null).setNeutralButton("Обновить", (dialog, which) -> {
            // Пробуем снова запросить разрешения
            ActivityCompat.requestPermissions(activity,
                new String[] { Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO },
                PERMISSION_REQUEST_CAMERA_MIC);
          }).show();
    } catch (Exception e) {
      logError("Failed to show settings dialog", e);
    }
  }

  // Добавляем JavaScript интерфейс
  @JavascriptInterface
  public void onCameraReplacement(String type, String path) {
    log("Camera replacement active: type=" + type + ", path=" + path);
  }

  /**
   * Обрабатывает результат запроса разрешений Вызывается из MAS_www.onRequestPermissionsResult
   */

  public void onRequestPermissionsResult(int requestCode, String[] permissions,
      int[] grantResults) {
    log("onRequestPermissionsResult: requestCode=" + requestCode + ", permissions="
        + Arrays.toString(permissions) + ", grantResults=" + Arrays.toString(grantResults));

    // Обработка разрешений для файлов
    if (requestCode == PERMISSION_REQUEST_CODE) {
      boolean allGranted = true;
      for (int result : grantResults) {
        if (result != PackageManager.PERMISSION_GRANTED) {
          allGranted = false;
          break;
        }
      }

      if (allGranted) {
        log("Storage permissions granted, showing file chooser");
        storagePermissionGranted = true;
        showFileChooserDialog();
      } else {
        log("Storage permissions denied");
        Toast.makeText(activity, "Для выбора файлов необходимо разрешение на чтение хранилища",
            Toast.LENGTH_LONG).show();
        if (filePathCallback != null) {
          filePathCallback.onReceiveValue(null);
          filePathCallback = null;
        }
      }
      return;
    }

    // Обработка разрешений для камеры/микрофона (WebRTC)
    if (requestCode == PERMISSION_REQUEST_CAMERA_MIC && pendingPermissionRequest != null) {
      boolean cameraRequested = false;
      int cameraIndex = -1;
      for (int i = 0; i < permissions.length; i++) {
        if (Manifest.permission.CAMERA.equals(permissions[i])) {
          cameraRequested = true;
          cameraIndex = i;
          break;
        }
      }

      // ✅ ФИКС 1: При отказе камеры НЕ устанавливаем флаг cameraPermissionDenied
      // Показываем объяснение и отправляем в настройки при повторном запросе
      if (cameraRequested && (cameraIndex == -1
          || grantResults[cameraIndex] != PackageManager.PERMISSION_GRANTED)) {
        log("Camera permission denied by user");

        // Показываем объяснение, если пользователь отказывает повторно
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
          boolean shouldShowRationale = ActivityCompat
              .shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA);
          if (!shouldShowRationale) {
            // Пользователь выбрал "Больше не спрашивать" → отправляем в настройки
            showSettingsDialog();
          } else {
            Toast.makeText(activity, "Для работы камеры необходимо разрешение", Toast.LENGTH_LONG)
                .show();
          }
        }

        pendingPermissionRequest.deny();
        pendingPermissionRequest = null;
        return;
      }

      if (cameraRequested && grantResults[cameraIndex] == PackageManager.PERMISSION_GRANTED) {
        cameraPermissionDenied = false;
        log("Camera permission granted, flag reset");
      }

      String[] resources = pendingPermissionRequest.getResources();
      List<String> grantedResources = new ArrayList<>();

      for (int i = 0; i < permissions.length; i++) {
        String permission = permissions[i];
        boolean granted = (grantResults.length > i
            && grantResults[i] == PackageManager.PERMISSION_GRANTED);
        log("Permission " + permission + " granted=" + granted);

        if (granted) {
          if (Manifest.permission.CAMERA.equals(permission)) {
            for (String res : resources) {
              if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(res)
                  && !grantedResources.contains(res)) {
                grantedResources.add(res);
                log("Granting resource: " + res);
              }
            }
          } else if (Manifest.permission.RECORD_AUDIO.equals(permission)) {
            for (String res : resources) {
              if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(res)
                  && !grantedResources.contains(res)) {
                grantedResources.add(res);
                log("Granting resource: " + res);
              }
            }
          }
        }
      }

      if (!grantedResources.isEmpty()) {
        String[] grantArray = grantedResources.toArray(new String[0]);
        log("Granting resources: " + Arrays.toString(grantArray));
        pendingPermissionRequest.grant(grantArray);

        // ✅ ФИКС 2: ОБЯЗАТЕЛЬНО перезагружаем WebView после grant()
        reloadWebView();
      } else {
        log("No resources granted, denying request");
        pendingPermissionRequest.deny();
      }
      pendingPermissionRequest = null;
    } else {
      log("No pending permission request or different requestCode");
    }
  }

  private void launchAppFileChooser() {
    Intent intent = new Intent(activity, MAS_FileExplorer.class);
    activity.startActivityForResult(intent, REQUEST_CODE_APP_FILES);
  }

  private File createImageFile() throws IOException {
    String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
        .format(new Date());
    String imageFileName = "JPEG_" + timeStamp + "_";
    File storageDir = activity.getExternalFilesDir(Environment.DIRECTORY_PICTURES);
    if (storageDir == null || !storageDir.exists()) {
      storageDir = activity.getFilesDir();
    }
    if (storageDir != null && !storageDir.exists()) {
      storageDir.mkdirs();
    }
    return File.createTempFile(imageFileName, ".jpg", storageDir);
  }

  @Override
  public void onShowCustomView(View view, CustomViewCallback callback) {
    if (mCustomView != null) {
      callback.onCustomViewHidden();
      return;
    }
    mCustomView = view;
    mCustomViewCallback = callback;
    ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
    decor.addView(mCustomView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT));
    if (mWebView != null)
      mWebView.setVisibility(View.GONE);
  }

  @Override
  public void onHideCustomView() {
    if (mCustomView == null)
      return;
    mCustomView.setVisibility(View.GONE);
    ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
    decor.removeView(mCustomView);
    if (mWebView != null)
      mWebView.setVisibility(View.VISIBLE);
    mCustomView = null;
    if (mCustomViewCallback != null)
      mCustomViewCallback.onCustomViewHidden();
  }

  // ==================== JS-ДИАЛОГИ С АНТИСПАМОМ ====================

  @Override
  public boolean onJsAlert(WebView view, String url, String message, JsResult result) {
    log("onJsAlert: " + redactUrl(url) + ", message: "
        + (message != null ? message.substring(0, Math.min(50, message.length())) : ""));

    // Если блокировка спама выключена или домен в белом списке – показываем диалог как обычно
    if (!spamBlockerManager.shouldBlockForUrl(url)) {
      new AlertDialog.Builder(activity).setTitle("Alert").setMessage(message)
          .setPositiveButton(android.R.string.ok, (dialog, which) -> result.confirm())
          .setOnDismissListener(dialog -> result.confirm()).show();
      return true;
    }

    // Блокировка alert()
    if (spamBlockerManager.isBlockAlert()) {
      log("Alert blocked for: " + redactUrl(url));
      result.confirm(); // Просто закрываем диалог без показа
      return true;
    }

    // Анти-спам таймер – не более 1 диалога за MIN_DIALOG_INTERVAL_MS
    if (spamBlockerManager.isAntiSpamTimerEnabled()) {
      long now = System.currentTimeMillis();
      if (now - lastDialogTime < MIN_DIALOG_INTERVAL_MS) {
        log("Alert blocked by anti-spam timer (too frequent)");
        result.confirm();
        return true;
      }
      lastDialogTime = now;
    }

    // Если ни одно условие не сработало – показываем диалог (штатный режим)
    new AlertDialog.Builder(activity).setTitle("Alert").setMessage(message)
        .setPositiveButton(android.R.string.ok, (dialog, which) -> result.confirm())
        .setOnDismissListener(dialog -> result.confirm()).show();

    return true;
  }

  @Override
  public boolean onJsConfirm(WebView view, String url, String message, JsResult result) {
    // Антиспам: если включена блокировка confirm() и домен не в белом списке — блокируем
    if (spamBlockerManager.shouldBlockForUrl(url) && spamBlockerManager.isBlockConfirm()) {
      log("Confirm blocked for: " + redactUrl(url));
      result.cancel();
      return true;
    }
    new AlertDialog.Builder(activity).setTitle("Подтверждение").setMessage(message)
        .setPositiveButton(android.R.string.ok, (dialog, which) -> result.confirm())
        .setNegativeButton(android.R.string.cancel, (dialog, which) -> result.cancel()).show();
    return true;
  }

  @Override
  public boolean onJsPrompt(WebView view, String url, String message, String defaultValue,
      JsPromptResult result) {
    // Антиспам: если включена блокировка prompt() и домен не в белом списке — блокируем
    if (spamBlockerManager.shouldBlockForUrl(url) && spamBlockerManager.isBlockPrompt()) {
      log("Prompt blocked for: " + redactUrl(url));
      result.cancel();
      return true;
    }
    final EditText input = new EditText(activity);
    input.setText(defaultValue);
    new AlertDialog.Builder(activity).setTitle("Ввод данных").setMessage(message).setView(input)
        .setPositiveButton(android.R.string.ok,
            (dialog, which) -> result.confirm(input.getText().toString()))
        .setNegativeButton(android.R.string.cancel, (dialog, which) -> result.cancel()).show();
    return true;
  }

  /**
   * Антиспам: блокировка диалога "уйти или остаться?" (beforeunload).
   * WebView показывает системный диалог, если страница регистрирует beforeunload.
   * Мы просто разрешаем уход без диалога.
   */
  @Override
  public boolean onJsBeforeUnload(WebView view, String url, String message, JsResult result) {
    if (spamBlockerManager.isSpamBlockerEnabled()
        && spamBlockerManager.isBlockBeforeUnload()
        && spamBlockerManager.shouldBlockForUrl(url)) {
      log("onJsBeforeUnload blocked for: " + redactUrl(url));
      result.confirm(); // разрешаем уход без диалога
      return true;
    }
    return super.onJsBeforeUnload(view, url, message, result);
  }

  @Override
  public void onReceivedTitle(WebView view, String title) {
    super.onReceivedTitle(view, title);
    if (activity != null && activity.getSupportActionBar() != null && title != null)
      activity.getSupportActionBar().setTitle(title);
  }

  // ==================== АНТИ-СПАМ: БЛОКИРОВКА POPUP-ОКОН ====================

  @Override
  public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture,
      Message resultMsg) {
    log("onCreateWindow called, isDialog=" + isDialog + ", isUserGesture=" + isUserGesture);

    String currentUrl = view != null ? view.getUrl() : null;
    if (currentUrl != null && currentUrl.startsWith("file://")) {
      log("Skipping popup creation for local file: " + currentUrl);
      return false;
    }

    // ===== АНТИ-СПАМ: БЛОКИРОВКА POPUP =====
    if (spamBlockerManager.isSpamBlockerEnabled()
        && spamBlockerManager.isBlockPopups()
        && !spamBlockerManager.isDomainWhitelisted(currentUrl)) {

      // Разрешаем только если popup идёт с доверенного домена (OAuth и т.п.)
      if (!isTrustedPopupUrl(currentUrl)) {
        // Не блокируем, если сейчас идёт OAuth через Custom Tabs
        boolean authInProgress = customTabsOAuthManager != null
            && customTabsOAuthManager.isAuthInProgress();
        if (authInProgress) {
          log("Popup allowed during OAuth flow: " + redactUrl(currentUrl));
        } else {
          log("Popup blocked for: " + redactUrl(currentUrl));
          if (resultMsg != null) {
            try {
              WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
              transport.setWebView(null);
              resultMsg.sendToTarget();
            } catch (Exception ignored) {
            }
          }
          return true;
        }
      }
    }

    // ===== СОЗДАНИЕ POPUP (оригинальная логика) =====
    WebView newWebView = new WebView(view.getContext());
    android.webkit.WebSettings settings = newWebView.getSettings();
    settings.setJavaScriptEnabled(true);
    settings.setDomStorageEnabled(true);
    settings.setAllowFileAccess(true);
    settings.setAllowContentAccess(true);
    settings.setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
    settings.setUserAgentString(view.getSettings().getUserAgentString());
    settings.setLoadWithOverviewMode(true);
    settings.setUseWideViewPort(true);

    MAS_myClient popupClient;
    if (myClient != null) {
      popupClient = new MAS_myClient(activity);
      popupClient.setCustomTabsOAuthManager(customTabsOAuthManager);
      popupClient.setProblematicDomains(myClient.getProblematicDomains());
    } else {
      popupClient = new MAS_myClient(activity);
      popupClient.setCustomTabsOAuthManager(customTabsOAuthManager);
    }
    newWebView.setWebViewClient(popupClient);
    popupClient.registerLauncher();

    UnifiedJSInterface popupJsInterface = new UnifiedJSInterface(newWebView, activity, null);

    popupJsInterface.setTrustedDomains(new String[] { "accounts.google.com", "google.com",
        "oauth2.googleapis.com", "gstatic.com" });
    popupJsInterface.setOAuthTokenListener(new UnifiedJSInterface.OAuthTokenListener() {
      @Override
      public void onTokenReceived(String token, String email, String displayName) {
        log("Popup received token, but we don't use tokens; closing popup");
        closePopupWebView(newWebView);
      }

      @Override
      public void onTokenError(String error) {
        log("Popup token error: " + error);
        closePopupWebView(newWebView);
      }
    });
    newWebView.addJavascriptInterface(popupJsInterface, "Android");

    WebViewInspector inspector = new WebViewInspector(newWebView, activity);
    inspector.addJavascriptInterface();
    inspector.inject();

    popupWebViews.add(newWebView);

    newWebView.setWebChromeClient(this);

    android.webkit.CookieManager cookieManager = android.webkit.CookieManager.getInstance();
    cookieManager.setAcceptCookie(true);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
      cookieManager.setAcceptThirdPartyCookies(newWebView, true);
    }

    WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
    transport.setWebView(newWebView);
    resultMsg.sendToTarget();
    return true;
  }

  public void closePopupWebView(WebView popup) {
    if (popup == null)
      return;
    log("Closing popup WebView: " + popup.getUrl());
    String url = popup.getUrl();
    if (url != null && url.startsWith("file://")) {
      return;
    }
    if (popupWebViews.contains(popup)) {
      popupWebViews.remove(popup);
    }
    try {
      ViewGroup parent = (ViewGroup) popup.getParent();
      if (parent != null)
        parent.removeView(popup);
      popup.stopLoading();
      popup.clearCache(true);
      popup.clearHistory();
      popup.destroy();
      log("Popup WebView destroyed");
    } catch (Exception e) {
      logError("Error destroying popup WebView", e);
    }
  }

  @Override
  public void onPermissionRequest(PermissionRequest request) {
    log("=== onPermissionRequest CALLED ===");

    // Всегда выдаём разрешения для камеры и микрофона
    // (пользователь уже дал разрешение приложению)
    String[] resources = request.getResources();
    log("Requested resources: " + Arrays.toString(resources));

    // Проверяем, есть ли среди запрашиваемых ресурсов камера или микрофон
    boolean hasCamera = false;
    boolean hasMic = false;
    for (String resource : resources) {
      if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)) {
        hasCamera = true;
      }
      if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) {
        hasMic = true;
      }
    }

    // Если это камера или микрофон - выдаём разрешение
    if (hasCamera || hasMic) {
      log("Granting camera/mic permissions to WebView");
      request.grant(resources);
    } else {
      // Для остальных - отказываем (защита от MIDI/защищённого контента)
      log("Denying non-media permission request");
      request.deny();
    }
  }

  private String redactUrl(String url) {
    if (url == null)
      return null;
    return url.replaceAll("code=[^&]+", "code=***")
        .replaceAll("access_token=[^&]+", "access_token=***")
        .replaceAll("id_token=[^&]+", "id_token=***");
  }

  /**
   * Сбрасывает состояние камеры и перезапрашивает разрешения Используется для исправления бага с бесконечным запросом разрешений
   */
  public void resetCamera() {
    log("=== resetCamera CALLED ===");

    // 1. Сбрасываем флаг запрета камеры
    cameraPermissionDenied = false;
    log("Camera permission denied flag reset to false");

    // 2. Очищаем pending запросы
    if (pendingPermissionRequest != null) {
      log("Denying pending permission request");
      pendingPermissionRequest.deny();
      pendingPermissionRequest = null;
    }

    // 3. Перезагружаем WebView с очисткой кэша
    if (mWebView != null) {
      mWebView.post(() -> {
        log("Reloading WebView with cache cleared");
        mWebView.clearCache(true);
        mWebView.reload();
      });
    }

    // 4. Показываем уведомление пользователю
    if (activity != null) {
      activity.runOnUiThread(() -> {
        Toast.makeText(activity, "🔄 Камера сброшена. Разрешения будут запрошены заново.",
            Toast.LENGTH_LONG).show();
      });
    }

    log("=== resetCamera COMPLETED ===");
  }

  @Override
  public void onGeolocationPermissionsShowPrompt(String origin,
      GeolocationPermissions.Callback callback) {
    log("onGeolocationPermissionsShowPrompt: " + origin);

    if (networkLocationManager != null && networkLocationManager.isFakeLocationEnabled()) {
      // Используем подменённые координаты
      networkLocationManager.handleGeolocationRequest(origin,
          new NetworkLocationManager.GeolocationCallbackHandler() {
            @Override
            public void allow(String origin) {
              callback.invoke(origin, true, false);
              log("Geolocation allowed with fake coordinates");
            }

            @Override
            public void deny() {
              callback.invoke(origin, false, false);
              log("Geolocation denied");
            }

            @Override
            public void setCoordinates(double latitude, double longitude, float accuracy) {
              // Координаты уже установлены в NetworkLocationManager
            }
          });
    } else {
      // Запрашиваем разрешение у пользователя
      new AlertDialog.Builder(activity).setTitle("Разрешить доступ к геолокации")
          .setMessage("Сайт " + origin + " запрашивает доступ к вашему местоположению. Разрешить?")
          .setPositiveButton("Разрешить", (dialog, which) -> {
            callback.invoke(origin, true, false);
            log("Geolocation allowed by user");
          }).setNegativeButton("Запретить", (dialog, which) -> {
            callback.invoke(origin, false, false);
            log("Geolocation denied by user");
          }).show();
    }
  }

  @Override
  public boolean onConsoleMessage(ConsoleMessage consoleMessage) {
    String msg = consoleMessage.message();
    // Логируем только сообщения антиспама, чтобы не забивать лог
    if (msg != null && msg.contains("[AntiSpam]")) {
      log("WebView Console: " + msg + " (line " + consoleMessage.lineNumber() + ")");
    }
    return super.onConsoleMessage(consoleMessage);
  }

  public boolean isReady() {
    return isLauncherRegistered && fileChooserLauncher != null;
  }

  public void closeLogger() {
    if (logger != null) {
      logger.close();
      logger = null;
    }
  }

  // ==================== АНТИ-СПАМ: JS-ИНЪЕКЦИЯ ====================

  /**
   * Генерирует JavaScript-код для блокировки спама на странице.
   * Вызывается при onPageStarted для каждого URL.
   */
  private String buildAntiSpamJs(String url) {
    if (!spamBlockerManager.shouldBlockForUrl(url))
      return "";

    boolean blockWindowOpen = spamBlockerManager.isBlockWindowOpen();
    boolean blockBeforeUnload = spamBlockerManager.isBlockBeforeUnload();
    boolean blockOverlays = spamBlockerManager.isBlockOverlays();
    boolean blockNotificationApi = spamBlockerManager.isBlockNotificationApi();
    boolean blockFullscreenHijack = spamBlockerManager.isBlockFullscreenHijack();
    boolean blockFakeVideo = spamBlockerManager.isBlockFakeVideo();
    boolean blockPushSubscribe = spamBlockerManager.isBlockPushSubscribe();
    boolean blockRedirects = spamBlockerManager.isBlockRedirects();

    StringBuilder js = new StringBuilder();
    js.append("javascript:(function(){");
    js.append("if (window.__antiSpamInstalled) return; window.__antiSpamInstalled = true;");
    js.append("try {");
    js.append("console.log('[AntiSpam] Installing anti-spam for ' + window.location.href);");

    // 1. window.open
    if (blockWindowOpen) {
      js.append("var __origWindowOpen = window.open;");
      js.append("window.open = function(url, name, features){");
      js.append("  try {");
      js.append("    if (!url) { console.log('[AntiSpam] window.open(null) blocked'); return null; }");
      js.append("    var trusted = ['accounts.google.com','oauth2.googleapis.com','gstatic.com',");
      js.append("        'login.vk.com','oauth.vk.com','oauth.yandex.ru','passport.yandex.ru',");
      js.append("        'oauth.mail.ru','connect.mail.ru'];");
      js.append("    var isTrusted = trusted.some(function(d){ return url.indexOf(d) !== -1; });");
      js.append("    if (!isTrusted) {");
      js.append("      console.log('[AntiSpam] window.open blocked: ' + url);");
      js.append("      return null;");
      js.append("    }");
      js.append("  } catch(e) {}");
      js.append("  return __origWindowOpen.apply(window, arguments);");
      js.append("};");
    }

    // 2. beforeunload
    if (blockBeforeUnload) {
      js.append("var __origAddEventListener = window.addEventListener;");
      js.append("window.addEventListener = function(type, listener, options){");
      js.append("  if (type === 'beforeunload') {");
      js.append("    console.log('[AntiSpam] beforeunload listener blocked');");
      js.append("    return;");
      js.append("  }");
      js.append("  return __origAddEventListener.apply(window, arguments);");
      js.append("};");
      js.append("window.onbeforeunload = null;");
      js.append("try {");
      js.append("  Object.defineProperty(window, 'onbeforeunload', {");
      js.append("    get: function(){ return null; },");
      js.append("    set: function(){ console.log('[AntiSpam] onbeforeunload blocked'); }");
      js.append("  });");
      js.append("} catch(e){}");
    }

    // 3. Notification API
    if (blockNotificationApi) {
      js.append("if (window.Notification) {");
      js.append("  try {");
      js.append("    window.Notification.requestPermission = function(){");
      js.append("      console.log('[AntiSpam] Notification.requestPermission blocked');");
      js.append("      return Promise.resolve('denied');");
      js.append("    };");
      js.append("  } catch(e){}");
      js.append("}");
    }

    // 4. Push / ServiceWorker
    if (blockPushSubscribe) {
      js.append("if (navigator.serviceWorker && navigator.serviceWorker.register) {");
      js.append("  try {");
      js.append("    navigator.serviceWorker.register = function(){");
      js.append("      console.log('[AntiSpam] serviceWorker.register blocked');");
      js.append("      return Promise.reject(new Error('Blocked by AntiSpam'));");
      js.append("    };");
      js.append("  } catch(e){}");
      js.append("}");
      js.append("if (window.PushManager && PushManager.prototype) {");
      js.append("  try {");
      js.append("    PushManager.prototype.subscribe = function(){");
      js.append("      console.log('[AntiSpam] PushManager.subscribe blocked');");
      js.append("      return Promise.reject(new Error('Blocked by AntiSpam'));");
      js.append("    };");
      js.append("  } catch(e){}");
      js.append("}");
    }

    // 5. requestFullscreen (только для video)
    if (blockFullscreenHijack) {
      js.append("if (Element.prototype.requestFullscreen) {");
      js.append("  var __origRequestFS = Element.prototype.requestFullscreen;");
      js.append("  Element.prototype.requestFullscreen = function(){");
      js.append("    try {");
      js.append("      var tag = this.tagName ? this.tagName.toLowerCase() : '';");
      js.append("      if (tag !== 'video' && this.closest && !this.closest('video')) {");
      js.append("        console.log('[AntiSpam] requestFullscreen blocked for <' + tag + '>');");
      js.append("        return Promise.reject(new Error('Blocked by AntiSpam'));");
      js.append("      }");
      js.append("    } catch(e){}");
      js.append("    return __origRequestFS.apply(this, arguments);");
      js.append("  };");
      js.append("}");
    }

    // 6. Редиректы (location.assign / replace)
    if (blockRedirects) {
      js.append("(function(){");
      js.append("  var spamHints = ['bit.ly','tinyurl.com','goo.gl','t.co','ow.ly','is.gd',");
      js.append("    'adf.ly','shorte.st','bc.vc','linkbucks','clk.sh',");
      js.append("    'click.php','click.html','go.php','go.html','redirect.php','redirect.html',");
      js.append("    '/click?','?click=','&click=','/redirect?','?redirect='];");
      js.append("  function isSpamUrl(u){");
      js.append("    if (!u) return false;");
      js.append("    var s = String(u).toLowerCase();");
      js.append("    for (var i=0;i<spamHints.length;i++){ if (s.indexOf(spamHints[i])!==-1) return true; }");
      js.append("    return false;");
      js.append("  }");
      js.append("  var __origAssign = window.location.assign;");
      js.append("  var __origReplace = window.location.replace;");
      js.append("  try {");
      js.append("    window.location.assign = function(u){");
      js.append("      if (isSpamUrl(u)) { console.log('[AntiSpam] location.assign blocked: '+u); return; }");
      js.append("      return __origAssign.call(window.location, u);");
      js.append("    };");
      js.append("  } catch(e){}");
      js.append("  try {");
      js.append("    window.location.replace = function(u){");
      js.append("      if (isSpamUrl(u)) { console.log('[AntiSpam] location.replace blocked: '+u); return; }");
      js.append("      return __origReplace.call(window.location, u);");
      js.append("    };");
      js.append("  } catch(e){}");
      js.append("})();");
    }

    // 7. Overlay-реклама
    if (blockOverlays) {
      js.append("(function(){");
      js.append("  function isSuspicious(el){");
      js.append("    try {");
      js.append("      var style = window.getComputedStyle(el);");
      js.append("      if (style.position !== 'fixed' && style.position !== 'absolute') return false;");
      js.append("      var z = parseInt(style.zIndex) || 0;");
      js.append("      if (z < 9999) return false;");
      js.append("      var rect = el.getBoundingClientRect();");
      js.append("      var vw = window.innerWidth, vh = window.innerHeight;");
      js.append("      if (rect.width < vw * 0.85 || rect.height < vh * 0.85) return false;");
      js.append("      if (el.querySelector && el.querySelector('video, input[type=password]')) return false;");
      js.append("      var cls = ((el.className||'')+' '+(el.id||'')).toLowerCase();");
      js.append("      var adHints = ['ad','ads','advert','popup','popunder','banner','overlay','promo'];");
      js.append("      for (var i=0;i<adHints.length;i++){ if (cls.indexOf(adHints[i])!==-1) return true; }");
      js.append("      return false;");
      js.append("    } catch(e){ return false; }");
      js.append("  }");
      js.append("  function scan(){");
      js.append("    var all = document.querySelectorAll('div, section, iframe, aside');");
      js.append("    for (var i=0;i<all.length;i++){");
      js.append("      var el = all[i];");
      js.append("      if (el.__spamChecked) continue;");
      js.append("      if (isSuspicious(el)) {");
      js.append("        console.log('[AntiSpam] Removing overlay');");
      js.append("        try { el.remove(); } catch(e){}");
      js.append("      }");
      js.append("      el.__spamChecked = true;");
      js.append("    }");
      js.append("  }");
      js.append("  setInterval(scan, 1500);");
      js.append("  setTimeout(scan, 500);");
      js.append("  if (window.MutationObserver) {");
      js.append("    var mo = new MutationObserver(function(muts){");
      js.append("      for (var i=0;i<muts.length;i++){");
      js.append("        var nodes = muts[i].addedNodes;");
      js.append("        for (var j=0;j<nodes.length;j++){");
      js.append("          var n = nodes[j];");
      js.append("          if (n.nodeType === 1 && isSuspicious(n)) {");
      js.append("            console.log('[AntiSpam] Removing new overlay');");
      js.append("            try { n.remove(); } catch(e){}");
      js.append("          }");
      js.append("        }");
      js.append("      }");
      js.append("    });");
      js.append("    mo.observe(document.documentElement || document.body, {childList:true, subtree:true});");
      js.append("  }");
      js.append("})();");
    }

    // 8. Фейковые видео-плееры
    if (blockFakeVideo) {
      js.append("(function(){");
      js.append("  function looksFake(el){");
      js.append("    try {");
      js.append("      if (!el.querySelector) return false;");
      js.append("      if (el.querySelector('video')) return false;");
      js.append("      var rect = el.getBoundingClientRect();");
      js.append("      if (rect.width < 200 || rect.height < 120) return false;");
      js.append("      var txt = (el.innerText || '').toLowerCase();");
      js.append("      if (txt.indexOf('play') === -1 && txt.indexOf('смотреть') === -1 &&");
      js.append("          txt.indexOf('▶') === -1 && txt.indexOf('►') === -1) return false;");
      js.append("      var links = el.querySelectorAll('a[href]');");
      js.append("      for (var i=0;i<links.length;i++){");
      js.append("        var h = links[i].href.toLowerCase();");
      js.append("        if (h.indexOf('bit.ly') !== -1 || h.indexOf('goo.gl') !== -1 ||");
      js.append("            h.indexOf('adf.ly') !== -1) return true;");
      js.append("      }");
      js.append("      return false;");
      js.append("    } catch(e){ return false; }");
      js.append("  }");
      js.append("  setInterval(function(){");
      js.append("    var blocks = document.querySelectorAll('div, section');");
      js.append("    for (var i=0;i<blocks.length;i++){");
      js.append("      var el = blocks[i];");
      js.append("      if (el.__fakeVideoChecked) continue;");
      js.append("      el.__fakeVideoChecked = true;");
      js.append("      if (looksFake(el)) {");
      js.append("        console.log('[AntiSpam] Removing fake video');");
      js.append("        try { el.remove(); } catch(e){}");
      js.append("      }");
      js.append("    }");
      js.append("  }, 2000);");
      js.append("})();");
    }

    js.append("} catch(e) { console.log('[AntiSpam] install error: ' + e); }");
    js.append("})();");
    return js.toString();
  }

  /**
   * Проверяет, является ли URL спам-редиректом по паттернам.
   */
  private boolean isSuspiciousRedirect(String url) {
    if (url == null || url.isEmpty())
      return false;
    String lower = url.toLowerCase();

    // Проверяем известные шортлинки
    try {
      Uri uri = Uri.parse(url);
      String host = uri.getHost();
      if (host != null) {
        host = host.replaceFirst("^www\\.", "").toLowerCase();
        if (SUSPICIOUS_REDIRECT_HINTS.contains(host))
          return true;
      }
    } catch (Exception ignored) {
    }

    // Проверяем паттерны в URL
    for (String pat : SPAM_URL_PATTERNS) {
      if (lower.contains(pat))
        return true;
    }

    return false;
  }

  /**
   * Проверяет, разрешён ли popup для данного URL.
   */
  private boolean isTrustedPopupUrl(String url) {
    if (url == null || url.isEmpty())
      return false;
    try {
      Uri uri = Uri.parse(url);
      String host = uri.getHost();
      if (host == null)
        return false;
      host = host.replaceFirst("^www\\.", "").toLowerCase();
      for (String trusted : TRUSTED_POPUP_DOMAINS) {
        if (host.equals(trusted) || host.endsWith("." + trusted))
          return true;
      }
    } catch (Exception e) {
      return false;
    }
    return false;
  }

  /**
   * Публичный метод: инжектирует антиспам-JS на страницу.
   * Вызывается из MAS_myClient.onPageFinished.
   */
  public void injectAntiSpamOnPage(WebView view, String url) {
    if (view == null || url == null)
      return;
    if (url.startsWith("about:") || url.startsWith("chrome://") || url.startsWith("file://"))
      return;
    if (!spamBlockerManager.shouldBlockForUrl(url)) {
      log("Anti-spam skipped (whitelisted): " + redactUrl(url));
      return;
    }

    // Один раз на страницу
    if (injectedPages.contains(url))
      return;
    injectedPages.add(url);

    String js = buildAntiSpamJs(url);
    if (js.isEmpty())
      return;

    view.post(() -> {
      try {
        view.evaluateJavascript(js, null);
        log("Anti-spam JS injected for: " + redactUrl(url));
      } catch (Exception e) {
        logError("Failed to inject anti-spam JS", e);
      }
    });
  }
}