package com.my.rnbarsic;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebBackForwardList;
import android.webkit.WebHistoryItem;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebViewClient;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.Button;
import android.widget.Switch;
import android.widget.Toast;
import android.view.Menu;
import android.view.MenuItem;
import android.provider.Settings;
import android.webkit.ValueCallback;
import android.view.HapticFeedbackConstants;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import android.app.DownloadManager;
import android.os.Environment;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.Arrays;
import java.io.File;
import androidx.appcompat.app.AlertDialog;
import android.content.Context;
import android.widget.EditText;
import java.util.Set;
import org.json.JSONObject;
import org.json.JSONException;

public class MAS_www extends AppCompatActivity {

  // ==================== СТАТИЧЕСКИЕ ДАННЫЕ ДЛЯ АВТОЗАПОЛНЕНИЯ ====================
  private static String sAutofillLogin = null;
  private static String sAutofillPassword = null;
  private static String sAutofillSite = null;
  private static boolean sPendingAutofill = false;
  // Добавляем константы для кодов запросов
  private static final int REQUEST_CODE_WEBRTC_IMAGE = 3001;
  private static final int REQUEST_CODE_WEBRTC_VIDEO = 3002;
  private static final int REQUEST_CODE_VIRTUAL_IMAGE = 3003;
  private static final int REQUEST_CODE_VIRTUAL_VIDEO = 3004;

  public static void setAutofillData(String login, String password, String site) {
    sAutofillLogin = login;
    sAutofillPassword = password;
    sAutofillSite = site;
    sPendingAutofill = true;
  }

  public static void clearAutofillData() {
    sAutofillLogin = null;
    sAutofillPassword = null;
    sAutofillSite = null;
    sPendingAutofill = false;
  }

  public static boolean hasAutofillData() {
    return sPendingAutofill && sAutofillLogin != null && sAutofillPassword != null;
  }

  // ==================== ПОЛЯ КЛАССА ====================

  private WebView webView;
  private CookieManager cookieManager;
  private String www = "https://www.yandex.ru/";
  private Toolbar mToolbar;
  private Switch switch1;
  private static final int REQUEST_CODE = 75;
  private static final int REQUEST_CODE_STORAGE = 76;
  private static final int AUTH_REQUEST_CODE = 1001;
  private static final int PERMISSION_REQUEST_CAMERA_MIC = 1003;
  private static final int MANUAL_PERMISSION_REQUEST_CODE = 1004;
  private HistoryItem historyItem;
  private ArrayList<String> hi_list;
  private MAS_setupWebView webViewConfig;
  private HistoryManager historyManager;
  private boolean isHistorySaved = false;
  private MAS_ChromeClient chromeClient;
  private ExecutorService executorService;
  private Handler mainHandler;
  private ParserLogger logger;
  private UrlListManager urlListManager;
  private CameraReplacementHelper cameraReplacementHelper;
  // В начале класса, с другими полями
  private NetworkLocationManager networkLocationManager;
  private WebRTCReplacementHelper webRTCReplacementHelper;
  private VirtualCameraHelper virtualCameraHelper;

  // Плавающая кнопка для ручного запуска авторизации
  private Button floatingAuthButton;
  private FrameLayout rootLayout;
  private String currentDomain = "";
  private boolean isFrontCamera = true;

  // Данные для автозаполнения
  private String autofillLogin = null;
  private String autofillPassword = null;
  private String autofillSite = null;
  private boolean pendingAutofill = false;

  // ==================== МЕНЕДЖЕР СОХРАНЁННЫХ СТРАНИЦ ====================
  private SavedPagesManager savedPagesManager;
  private static final String DEFAULT_START_URL = "https://www.yandex.ru/";

  // ==================== ВИДЕО ХЕЛПЕР ====================
  private MAS_VideoDownloadHelper videoDownloadHelper;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    logger = new ParserLogger(this, "MAS_www");
    logger.log("onCreate started");

    executorService = Executors.newSingleThreadExecutor();
    mainHandler = new Handler(Looper.getMainLooper());
    historyManager = HistoryManager.getInstance(this);
    savedPagesManager = new SavedPagesManager(this);
    urlListManager = new UrlListManager(this);

    if (getSupportActionBar() != null)
      getSupportActionBar().hide();
    cookieManager = CookieManager.getInstance();
    cookieManager.setAcceptCookie(true);
    setContentView(R.layout.solution16_www);

    MediaUrlRouter.initLogger(this);
    MAS_UrlShortcut.initLogger(this);

    hi_list = new ArrayList<>();
    historyItem = new HistoryItem();

    mToolbar = findViewById(R.id.toolbar2);
    switch1 = findViewById(R.id.switch1);

    rootLayout = findViewById(android.R.id.content);
    if (rootLayout == null) {
      rootLayout = (FrameLayout) getWindow().getDecorView();
    }

    Bundle extras = getIntent().getExtras();
    if (extras != null) {
      www = extras.getString("urlkey");
      if (www == null || www.isEmpty())
        www = DEFAULT_START_URL;
      ArrayList<String> receivedList = (ArrayList<String>) extras.getSerializable("list");
      if (receivedList != null)
        historyItem.setHilist(receivedList);

      autofillLogin = extras.getString("autofill_login");
      autofillPassword = extras.getString("autofill_password");
      autofillSite = extras.getString("autofill_site");
      if (autofillLogin != null && autofillPassword != null) {
        pendingAutofill = true;
        logger.log("Autofill data received from Intent for: " + autofillSite);
      }
    }

    if (!pendingAutofill && hasAutofillData()) {
      autofillLogin = sAutofillLogin;
      autofillPassword = sAutofillPassword;
      autofillSite = sAutofillSite;
      pendingAutofill = true;
      logger.log("Autofill data loaded from static for: " + autofillSite);
      clearAutofillData();
    }

    switch1.setOnCheckedChangeListener((compoundButton, isChecked) -> mToolbar
        .setVisibility(isChecked ? View.VISIBLE : View.GONE));
    mToolbar.inflateMenu(R.menu.menu_www);
    mToolbar.setOnMenuItemClickListener(item -> {
      int itemID = item.getItemId();

      // ===== НАВИГАЦИЯ =====
      if (itemID == R.id.back) {
        finish();
        return true;
      }
      if (itemID == R.id.action_settings) {
        if (webView != null && webView.canGoForward()) {
          webView.goForward();
        }
        return true;
      }
      if (itemID == R.id.ac_3) {
        if (webView != null) {
          webView.loadUrl(webView.getUrl());
        }
        return true;
      }
      if (itemID == R.id.main) {
        goToStartPage();
        return true;
      }
      if (itemID == R.id.main_menu) {
        goToMainMenu();
        return true;
      }
      if (itemID == R.id.recreate_db) {
        if (webViewConfig != null) {
          boolean currentSlow = webViewConfig.isSlowModeActive();
          webViewConfig.setUserMode(!currentSlow);
          invalidateOptionsMenu();
        }
        return true;
      }

      // ===== СЕТЬ И ЛОКАЦИЯ =====
      if (itemID == R.id.action_toggle_fake_ip) {
        if (networkLocationManager != null) {
          networkLocationManager.toggleFakeIp();
          // Обновляем состояние пункта меню
          item.setChecked(networkLocationManager.isFakeIpEnabled());
          invalidateOptionsMenu();
        }
        return true;
      }

      if (itemID == R.id.action_toggle_fake_location) {
        if (networkLocationManager != null) {
          networkLocationManager.toggleFakeLocation();
          item.setChecked(networkLocationManager.isFakeLocationEnabled());
          invalidateOptionsMenu();
        }
        return true;
      }

      if (itemID == R.id.action_set_location) {
        if (networkLocationManager != null) {
          networkLocationManager.showLocationPickerDialog();
        }
        return true;
      }

      if (itemID == R.id.action_reset_network) {
        if (networkLocationManager != null) {
          // Отключаем всё
          networkLocationManager.cleanup();
          // Перезагружаем страницу
          if (webView != null) {
            webView.reload();
          }
          Toast.makeText(this, "🔄 Сетевые настройки сброшены", Toast.LENGTH_SHORT).show();
        }
        return true;
      }

      // ===== ЗАКЛАДКИ =====
      if (itemID == R.id.ac_2) {
        saveCurrentPage();
        return true;
      }
      if (itemID == R.id.saved_pages_list) {
        showSavedPagesList();
        return true;
      }
      if (itemID == R.id.url_list) {
        showUrlListDialog();
        return true;
      }
      if (itemID == R.id.save_to_url_list) {
        saveCurrentToUrlList();
        return true;
      }

      // ===== ДАННЫЕ =====
      if (itemID == R.id.action_toggle_long_press_menu) {
        SpamBlockerManager manager = new SpamBlockerManager(this);
        boolean newState = !manager.isLongPressMenuEnabled();
        manager.setLongPressMenuEnabled(newState);
        item.setChecked(newState);

        // Уведомляем helper
        if (videoDownloadHelper != null) {
          videoDownloadHelper.setLongPressEnabled(newState);
        }

        Toast.makeText(this, newState ? "📋 Меню действий ВКЛЮЧЕНО" : "📋 Меню действий ВЫКЛЮЧЕНО",
            Toast.LENGTH_SHORT).show();

        logger.log("Long-press menu toggled: " + newState);
        return true;
      }

      if (itemID == R.id.History) {
        startActivity(new Intent(MAS_www.this, MAS_History.class));
        return true;
      }
      if (itemID == R.id.www) {
        startActivity(new Intent(this, MAS_FileExplorer.class));
        return true;
      }
      if (itemID == R.id.action_passwords) {
        Intent intent = new Intent(MAS_www.this, PasswordManagerActivity.class);
        String currentUrl = webView != null ? webView.getUrl() : "";
        String currentTitle = webView != null ? webView.getTitle() : "";
        if (currentUrl != null && !currentUrl.isEmpty()) {
          intent.putExtra("current_url", currentUrl);
          intent.putExtra("current_title", currentTitle != null ? currentTitle : currentUrl);
        }
        startActivity(intent);
        return true;
      }

      // ===== КАМЕРА =====
      if (itemID == R.id.action_enable_camera) {
        enableCameraManually();
        return true;
      }
      if (itemID == R.id.action_switch_camera) {
        switchCamera();
        return true;
      }
      // 🆕 НОВЫЙ ПУНКТ
      if (itemID == R.id.action_reset_camera) {
        resetCamera();
        return true;
      }
      // ===== ПОДМЕНА КАМЕРЫ =====
      if (itemID == R.id.action_replace_camera_image) {
        if (cameraReplacementHelper != null) {
          cameraReplacementHelper.startImageSelection();
        }
        return true;
      }

      if (itemID == R.id.action_replace_camera_video) {
        if (cameraReplacementHelper != null) {
          cameraReplacementHelper.startVideoSelection();
        }
        return true;
      }

      if (itemID == R.id.action_replace_camera_color) {
        if (cameraReplacementHelper != null) {
          showColorPickerDialog();
        }
        return true;
      }

      if (itemID == R.id.action_replace_camera_emoji) {
        if (cameraReplacementHelper != null) {
          showEmojiPickerDialog();
        }
        return true;
      }

      if (itemID == R.id.action_replace_camera_off) {
        if (cameraReplacementHelper != null) {
          cameraReplacementHelper.disableReplacement();
        }
        return true;
      }

      if (itemID == R.id.action_replace_camera_webrtc) {
        if (webRTCReplacementHelper != null) {
          showWebRTCSelectionDialog();
        }
        return true;
      }

      if (itemID == R.id.action_replace_camera_virtual) {
        if (virtualCameraHelper != null) {
          showVirtualCameraSelectionDialog();
        }
        return true;
      }

      // ===== БЛОКИРОВКА СПАМА =====
      if (itemID == R.id.action_spam_blocker) {
        SpamBlockerManager manager = new SpamBlockerManager(this);
        boolean enabled = manager.isSpamBlockerEnabled();
        manager.setSpamBlockerEnabled(!enabled);
        Toast.makeText(this,
            !enabled ? "🛡️ Блокировка спама ВКЛЮЧЕНА" : "🛡️ Блокировка спама ВЫКЛЮЧЕНА",
            Toast.LENGTH_SHORT).show();
        invalidateOptionsMenu();
        return true;
      }

      if (itemID == R.id.action_spam_alert) {
        SpamBlockerManager manager = new SpamBlockerManager(this);
        boolean current = manager.isBlockAlert();
        manager.setBlockAlert(!current);
        item.setChecked(!current);
        Toast.makeText(this, !current ? "⛔ alert() БЛОКИРУЕТСЯ" : "⛔ alert() РАЗРЕШЁН",
            Toast.LENGTH_SHORT).show();
        return true;
      }

      if (itemID == R.id.action_spam_confirm) {
        SpamBlockerManager manager = new SpamBlockerManager(this);
        boolean current = manager.isBlockConfirm();
        manager.setBlockConfirm(!current);
        item.setChecked(!current);
        Toast.makeText(this, !current ? "⛔ confirm() БЛОКИРУЕТСЯ" : "⛔ confirm() РАЗРЕШЁН",
            Toast.LENGTH_SHORT).show();
        return true;
      }

      if (itemID == R.id.action_spam_prompt) {
        SpamBlockerManager manager = new SpamBlockerManager(this);
        boolean current = manager.isBlockPrompt();
        manager.setBlockPrompt(!current);
        item.setChecked(!current);
        Toast.makeText(this, !current ? "⛔ prompt() БЛОКИРУЕТСЯ" : "⛔ prompt() РАЗРЕШЁН",
            Toast.LENGTH_SHORT).show();
        return true;
      }

      if (itemID == R.id.action_spam_popups) {
        SpamBlockerManager manager = new SpamBlockerManager(this);
        boolean current = manager.isBlockPopups();
        manager.setBlockPopups(!current);
        item.setChecked(!current);
        Toast.makeText(this,
            !current ? "⛔ Всплывающие окна БЛОКИРУЮТСЯ" : "⛔ Всплывающие окна РАЗРЕШЕНЫ",
            Toast.LENGTH_SHORT).show();
        return true;
      }

      if (itemID == R.id.action_spam_notifications) {
        SpamBlockerManager manager = new SpamBlockerManager(this);
        boolean current = manager.isBlockNotifications();
        manager.setBlockNotifications(!current);
        item.setChecked(!current);
        Toast.makeText(this, !current ? "⛔ Уведомления БЛОКИРУЮТСЯ" : "⛔ Уведомления РАЗРЕШЕНЫ",
            Toast.LENGTH_SHORT).show();
        return true;
      }

      if (itemID == R.id.action_spam_anti_spam_timer) {
        SpamBlockerManager manager = new SpamBlockerManager(this);
        boolean current = manager.isAntiSpamTimerEnabled();
        manager.setAntiSpamTimerEnabled(!current);
        item.setChecked(!current);
        Toast.makeText(this,
            !current ? "🕐 Анти-спам таймер ВКЛЮЧЁН" : "🕐 Анти-спам таймер ВЫКЛЮЧЁН",
            Toast.LENGTH_SHORT).show();
        return true;
      }
      if (itemID == R.id.action_spam_window_open) {
        SpamBlockerManager m = new SpamBlockerManager(this);
        m.setBlockWindowOpen(!m.isBlockWindowOpen());
        item.setChecked(m.isBlockWindowOpen());
        Toast.makeText(this,
            m.isBlockWindowOpen() ? "⛔ window.open() БЛОКИРУЕТСЯ" : "⛔ window.open() РАЗРЕШЁН",
            Toast.LENGTH_SHORT).show();
        return true;
      }
      if (itemID == R.id.action_spam_redirects) {
        SpamBlockerManager m = new SpamBlockerManager(this);
        m.setBlockRedirects(!m.isBlockRedirects());
        item.setChecked(m.isBlockRedirects());
        return true;
      }
      if (itemID == R.id.action_spam_overlays) {
        SpamBlockerManager m = new SpamBlockerManager(this);
        m.setBlockOverlays(!m.isBlockOverlays());
        item.setChecked(m.isBlockOverlays());
        return true;
      }
      if (itemID == R.id.action_spam_beforeunload) {
        SpamBlockerManager m = new SpamBlockerManager(this);
        m.setBlockBeforeUnload(!m.isBlockBeforeUnload());
        item.setChecked(m.isBlockBeforeUnload());
        return true;
      }
      if (itemID == R.id.action_spam_notification_api) {
        SpamBlockerManager m = new SpamBlockerManager(this);
        m.setBlockNotificationApi(!m.isBlockNotificationApi());
        item.setChecked(m.isBlockNotificationApi());
        return true;
      }
      if (itemID == R.id.action_spam_fullscreen) {
        SpamBlockerManager m = new SpamBlockerManager(this);
        m.setBlockFullscreenHijack(!m.isBlockFullscreenHijack());
        item.setChecked(m.isBlockFullscreenHijack());
        return true;
      }
      if (itemID == R.id.action_spam_fake_video) {
        SpamBlockerManager m = new SpamBlockerManager(this);
        m.setBlockFakeVideo(!m.isBlockFakeVideo());
        item.setChecked(m.isBlockFakeVideo());
        return true;
      }
      if (itemID == R.id.action_spam_push) {
        SpamBlockerManager m = new SpamBlockerManager(this);
        m.setBlockPushSubscribe(!m.isBlockPushSubscribe());
        item.setChecked(m.isBlockPushSubscribe());
        return true;
      }
      if (itemID == R.id.action_spam_whitelist) {
        showWhitelistDialog();
        return true;
      }

      return false;
    });

    mToolbar.setVisibility(View.VISIBLE);

    setProgressBarIndeterminateVisibility(true);
    setProgressBarVisibility(true);
    setProgress(5);
    setProgress(10000);

    webView = findViewById(R.id.web_view);
    if (savedInstanceState != null)
      webView.restoreState(savedInstanceState);
    setupCookieManager();
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP)
      cookieManager.setAcceptThirdPartyCookies(webView, true);
    WebStorage.getInstance().deleteAllData();
    CookieManager.getInstance().flush();
    registerForContextMenu(webView);

    requestStoragePermissions();

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
      if (ContextCompat.checkSelfPermission(this,
          Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
        ActivityCompat.requestPermissions(this,
            new String[] { Manifest.permission.WRITE_EXTERNAL_STORAGE }, REQUEST_CODE);
      }
    }

    cameraReplacementHelper = new CameraReplacementHelper(this, webView);
    cameraReplacementHelper.setCallback(new CameraReplacementHelper.MediaSelectionCallback() {
      @Override
      public void onMediaSelected(String filePath, CameraReplacementHelper.ReplacementType type) {
        logger.log("Media selected: " + filePath + ", type=" + type);
        // Обновляем меню
        invalidateOptionsMenu();
      }

      @Override
      public void onError(String error) {
        Toast.makeText(MAS_www.this, "❌ " + error, Toast.LENGTH_SHORT).show();
      }

      @Override
      public void onCancel() {
        logger.log("Media selection cancelled");
      }
    });

    webRTCReplacementHelper = new WebRTCReplacementHelper(this, webView);
    webRTCReplacementHelper.setCallback(new WebRTCReplacementHelper.WebRTCReplacementCallback() {
      @Override
      public void onReplacementStarted(String filePath, boolean isVideo) {
        logger.log("WebRTC replacement started: " + filePath + ", isVideo=" + isVideo);
        invalidateOptionsMenu();
      }

      @Override
      public void onReplacementStopped() {
        logger.log("WebRTC replacement stopped");
        invalidateOptionsMenu();
      }

      @Override
      public void onError(String error) {
        Toast.makeText(MAS_www.this, "❌ " + error, Toast.LENGTH_SHORT).show();
      }
    });

    virtualCameraHelper = new VirtualCameraHelper(this, webView);
    virtualCameraHelper.setCallback(new VirtualCameraHelper.VirtualCameraCallback() {
      @Override
      public void onReplacementStarted(String filePath, boolean isVideo) {
        logger.log("Virtual camera started: " + filePath + ", isVideo=" + isVideo);
        invalidateOptionsMenu();
      }

      @Override
      public void onReplacementStopped() {
        logger.log("Virtual camera stopped");
        invalidateOptionsMenu();
      }

      @Override
      public void onError(String error) {
        Toast.makeText(MAS_www.this, "❌ " + error, Toast.LENGTH_SHORT).show();
      }
    });

    webViewConfig = new MAS_setupWebView(webView, www, this);
    webViewConfig.setupWebView();
    // После инициализации webViewConfig, но до setupWebView()
    networkLocationManager = new NetworkLocationManager(this, webView);
    networkLocationManager.addJavascriptInterface();
    logger.log("NetworkLocationManager initialized");

    // ===== ДОБАВЛЯЕМ ОБРАБОТЧИК ЗАГРУЗОК С ПОДДЕРЖКОЙ BLOB =====
    setupBlobDownloadListener();

    if (ContextCompat.checkSelfPermission(this,
        Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
        || ContextCompat.checkSelfPermission(this,
            Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
      ActivityCompat.requestPermissions(this,
          new String[] { Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO },
          PERMISSION_REQUEST_CAMERA_MIC);
    }
    createFloatingAuthButton();
    checkAndRequestPermissions();

    chromeClient = webViewConfig.getChromeClient();
    if (chromeClient != null && !chromeClient.isReady())
      chromeClient.registerLauncher();
    logger.log("onCreate completed");

    // ===== ИНИЦИАЛИЗАЦИЯ ВИДЕО ХЕЛПЕРА =====
    setupVideoDownloadHelper();

    if (www != null && www.startsWith("file://")) {
      setupSimpleWebViewForLocalFile();
    }
  }

  private void showWhitelistDialog() {
    SpamBlockerManager manager = new SpamBlockerManager(this);
    Set<String> whitelist = manager.getWhitelistDomains();
    List<String> domainList = new ArrayList<>(whitelist);

    AlertDialog.Builder builder = new AlertDialog.Builder(this);
    builder.setTitle("📋 Белый список доменов");

    if (domainList.isEmpty()) {
      builder.setMessage(
          "Белый список пуст.\n\nНа этих доменах блокировка спама НЕ будет работать.\n\nДобавьте домен через кнопку ниже.");
    } else {
      String[] items = domainList.toArray(new String[0]);
      builder.setItems(items, (dialog, which) -> {
        String domain = domainList.get(which);
        new AlertDialog.Builder(this).setTitle("Удалить из белого списка")
            .setMessage("Удалить домен \"" + domain + "\" из белого списка?")
            .setPositiveButton("Удалить", (d, w) -> {
              whitelist.remove(domain);
              manager.setWhitelistDomains(whitelist);
              Toast.makeText(this, "Домен удалён: " + domain, Toast.LENGTH_SHORT).show();
              showWhitelistDialog();
            }).setNegativeButton("Отмена", null).show();
      });
    }

    builder.setPositiveButton("➕ Добавить домен", (dialog, which) -> {
      EditText input = new EditText(this);
      input.setHint("example.com");
      input.setTextColor(android.graphics.Color.WHITE);
      input.setHintTextColor(android.graphics.Color.GRAY);
      input.setSingleLine(true);

      new AlertDialog.Builder(this).setTitle("Добавить домен в белый список")
          .setMessage("Введите домен (например, google.com)").setView(input)
          .setPositiveButton("Добавить", (d, w) -> {
            String domain = input.getText().toString().trim().toLowerCase();
            if (!domain.isEmpty()) {
              manager.addWhitelistDomain(domain);
              Toast.makeText(this, "Домен добавлен: " + domain, Toast.LENGTH_SHORT).show();
              showWhitelistDialog();
            } else {
              Toast.makeText(this, "Введите домен", Toast.LENGTH_SHORT).show();
            }
          }).setNegativeButton("Отмена", null).show();
    });

    builder.setNegativeButton("Закрыть", null);
    builder.show();
  }

  // Добавляем методы для выбора цвета и emoji
  /**
   * Показывает диалог выбора цвета для подмены камеры
   */
  private void showColorPickerDialog() {
    logger.log("showColorPickerDialog called");

    String[] colors = { "🔵 Синий (#4285F4)", "🔴 Красный (#EA4335)", "🟢 Зелёный (#34A853)",
        "🟡 Жёлтый (#FBBC05)", "🟣 Фиолетовый (#9C27B0)", "⚫ Чёрный (#000000)", "⚪ Белый (#FFFFFF)",
        "🟠 Оранжевый (#FF9800)" };

    final String[] colorValues = { "#4285F4", "#EA4335", "#34A853", "#FBBC05", "#9C27B0", "#000000",
        "#FFFFFF", "#FF9800" };

    new AlertDialog.Builder(this).setTitle("🎨 Выберите цвет фона")
        .setItems(colors, (dialog, which) -> {
          String color = colorValues[which];
          cameraReplacementHelper.applyColorReplacement(color);
        }).setNegativeButton("Отмена", null).show();
  }

  /**
   * Показывает диалог выбора Emoji для подмены камеры
   */
  private void showEmojiPickerDialog() {
    logger.log("showEmojiPickerDialog called");

    String[] emojis = { "😊 Улыбка", "😂 Смех", "😍 Влюблённый", "🤔 Задумчивый", "😎 Крутой",
        "🤖 Робот", "👽 Инопланетянин", "🐱 Кот", "🐶 Собака", "🦄 Единорог", "⭐ Звезда",
        "🌈 Радуга", "🔥 Огонь", "💀 Череп", "👾 Пришелец", "🎮 Игровая" };

    final String[] emojiValues = { "😊", "😂", "😍", "🤔", "😎", "🤖", "👽", "🐱", "🐶", "🦄", "⭐",
        "🌈", "🔥", "💀", "👾", "🎮" };

    new AlertDialog.Builder(this).setTitle("😊 Выберите Emoji")
        .setItems(emojis, (dialog, which) -> {
          String emoji = emojiValues[which];
          cameraReplacementHelper.applyEmojiReplacement(emoji);
        }).setNegativeButton("Отмена", null).show();
  }

  /**
   * Сбрасывает состояние камеры и перезапрашивает разрешения Используется для исправления бага с бесконечным запросом разрешений
   */
  private void resetCamera() {
    logger.log("=== resetCamera called from menu ===");

    // 1. Проверяем наличие ChromeClient
    if (chromeClient == null) {
      Toast.makeText(this, "❌ ChromeClient не инициализирован", Toast.LENGTH_SHORT).show();
      return;
    }

    // 2. Вызываем сброс камеры в ChromeClient (вся логика там)
    chromeClient.resetCamera();

    // 3. Дополнительно очищаем куки и localStorage для сайтов с камерой
    if (webView != null) {
      webView.post(() -> {
        // Очищаем localStorage (могут храниться настройки камеры)
        webView.evaluateJavascript("try { localStorage.removeItem('camera'); } catch(e) {}; "
            + "try { sessionStorage.removeItem('camera'); } catch(e) {}; "
            + "try { localStorage.removeItem('mediaDevices'); } catch(e) {}; "
            + "console.log('[Camera] Storage cleared for camera reset');", null);

        // Очищаем куки для текущего домена
        String currentUrl = webView.getUrl();
        if (currentUrl != null && !currentUrl.isEmpty()) {
          try {
            android.net.Uri uri = android.net.Uri.parse(currentUrl);
            String host = uri.getHost();
            if (host != null) {
              CookieManager.getInstance().setCookie("https://" + host, "camera=; max-age=0");
              CookieManager.getInstance().setCookie("https://" + host, "media=; max-age=0");
              CookieManager.getInstance().flush();
              logger.log("Cookies cleared for: " + host);
            }
          } catch (Exception e) {
            logger.logError("Error clearing cookies", e);
          }
        }
      });
    }

    // 4. Показываем уведомление
    Toast.makeText(this, "🔄 Камера сброшена. Страница будет перезагружена.", Toast.LENGTH_LONG)
        .show();

    logger.log("=== resetCamera completed ===");
  }

  /**
   * Настраивает VideoDownloadHelper для скачивания видео через длительное нажатие
   */
  private void setupVideoDownloadHelper() {
    videoDownloadHelper = new MAS_VideoDownloadHelper(this, webView);
    videoDownloadHelper.setCallback(new MAS_VideoDownloadHelper.VideoDownloadCallback() {
      @Override
      public void onVideoDetected(String videoUrl, String videoTitle) {
        logger.log("Video detected: " + videoTitle + " -> " + videoUrl);
        // Можно добавить дополнительную логику при обнаружении видео
      }

      @Override
      public void onVideoNotFound() {
        logger.log("Video not found on page");
        // Можно добавить дополнительную логику
      }

      @Override
      public void onDownloadStarted(String fileName) {
        logger.log("Download started: " + fileName);
        // Можно показать прогресс-бар
      }

      @Override
      public void onDownloadProgress(int percent) {
        logger.log("Download progress: " + percent + "%");
        // Можно обновить прогресс-бар
      }

      @Override
      public void onDownloadSuccess(String filePath, long fileSize) {
        logger.log("Download success: " + filePath + " (" + fileSize + " bytes)");
        // Можно показать уведомление об успехе
      }

      @Override
      public void onDownloadError(String error) {
        logger.logError("Download error: " + error, null);
        // Можно показать уведомление об ошибке
      }

      @Override
      public void onDownloadCancelled() {
        logger.log("Download cancelled");
        // Можно обработать отмену
      }
    });

    // Настраиваем обработчик длительного нажатия
    videoDownloadHelper.setupLongPressListener();
    logger.log("VideoDownloadHelper initialized");
  }

  @Override
  protected void onDestroy() {
    super.onDestroy();
    if (videoDownloadHelper != null) {
      videoDownloadHelper.cleanup();
    }
    if (networkLocationManager != null) {
      networkLocationManager.cleanup();
    }
  }

  // ==================== ОСТАЛЬНЫЕ МЕТОДЫ (без изменений) ====================

  /**
   * Настраивает DownloadListener с поддержкой blob URL
   */
  private void setupBlobDownloadListener() {
    if (webView == null)
      return;

    logger.log("Setting up blob download listener");

    MAS_BlobUrlConverter blobConverter = new MAS_BlobUrlConverter(this, "Barsic");
    blobConverter.setOnBlobConversionListener(new MAS_BlobUrlConverter.OnBlobConversionListener() {
      @Override
      public void onBlobConvertedToDataUrl(String dataUrl, String mimeType) {
        String fileName = blobConverter.generateFileName(mimeType);
        logger.log("Blob converted: " + fileName + ", mimeType: " + mimeType);
        showBlobSaveDialog(fileName, dataUrl, mimeType, blobConverter);
      }

      @Override
      public void onConversionError(String errorMessage) {
        logger.logError("Blob conversion error: " + errorMessage, null);
        runOnUiThread(
            () -> Toast.makeText(MAS_www.this, "❌ " + errorMessage, Toast.LENGTH_LONG).show());
      }

      @Override
      public void onProgressUpdate(int percent) {
        // Можно обновлять прогресс-бар
      }
    });

    webView.addJavascriptInterface(blobConverter, "AndroidBridge");

    webView.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> {
      if (url == null || url.isEmpty()) {
        logger.log("Download URL is null or empty");
        return;
      }

      logger.log("Download requested: " + url);

      if (url.contains("accounts.google.com") || url.contains("oauth2.googleapis.com")
          || url.contains("googleapis.com/oauth") || url.contains("gsi/transform")) {
        logger.log("Skipping OAuth URL");
        return;
      }

      if (url.startsWith("file://")) {
        logger.log("Skipping local file download");
        return;
      }

      if (url.startsWith("blob:")) {
        logger.log("Blob URL detected, starting conversion...");
        runOnUiThread(() -> Toast
            .makeText(MAS_www.this, "🔄 Конвертация blob...", Toast.LENGTH_SHORT).show());
        blobConverter.convertBlobToDataUrl(webView, url);
        return;
      }

      String fileName = extractFileName(contentDisposition, url, mimeType);
      if (fileName == null || fileName.isEmpty()) {
        fileName = "download_" + System.currentTimeMillis();
        if (mimeType != null && !mimeType.isEmpty()) {
          String ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType);
          if (ext != null && !ext.isEmpty()) {
            fileName += "." + ext;
          }
        }
      }

      final String finalFileName = fileName;

      runOnUiThread(() -> {
        new AlertDialog.Builder(MAS_www.this).setTitle("Сохранить файл")
            .setMessage("Сохранить \"" + finalFileName + "\"?\n\nВыберите место сохранения:")
            .setPositiveButton("📱 Внутреннее", (dialog, which) -> {
              logger.log("User chose internal storage for: " + finalFileName);
              saveFileToInternal(url, finalFileName, mimeType);
            }).setNegativeButton("📁 Внешняя память", (dialog, which) -> {
              logger.log("User chose external storage for: " + finalFileName);
              saveFileToExternal(url, finalFileName, mimeType, userAgent);
            }).setNeutralButton("Отмена", (dialog, which) -> {
              logger.log("User cancelled download: " + finalFileName);
            }).show();
      });
    });

    logger.log("Blob download listener set up successfully");
  }

  private void saveFileToExternal(String url, String fileName, String mimeType, String userAgent) {
    try {
      FileTypeHelper.FileCategory category = FileTypeHelper.getCategoryByMimeType(mimeType);
      String categoryDir = FileTypeHelper.getSaveDirectoryName(category);
      String fullPath = categoryDir + "/" + fileName;

      DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
      request.setTitle(fileName);
      request.setDescription("Загрузка файла...");
      request
          .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
      request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fullPath);
      request.setAllowedNetworkTypes(
          DownloadManager.Request.NETWORK_WIFI | DownloadManager.Request.NETWORK_MOBILE);

      if (mimeType != null && !mimeType.isEmpty()) {
        request.setMimeType(mimeType);
      }

      if (userAgent != null && !userAgent.isEmpty()) {
        request.addRequestHeader("User-Agent", userAgent);
      }

      DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
      if (dm != null) {
        dm.enqueue(request);
        Toast.makeText(this, "📥 Загрузка начата в Downloads/" + categoryDir + "\n" + fileName,
            Toast.LENGTH_LONG).show();
      } else {
        Toast.makeText(this, "❌ DownloadManager недоступен", Toast.LENGTH_SHORT).show();
      }
    } catch (Exception e) {
      logger.logError("Error saving to external storage", e);
      Toast.makeText(this, "❌ Ошибка: " + e.getMessage(), Toast.LENGTH_SHORT).show();
    }
  }

  private void saveFileToInternal(String url, String fileName, String mimeType) {
    new Thread(() -> {
      try {
        FileTypeHelper.FileCategory category = FileTypeHelper.getCategoryByMimeType(mimeType);
        String categoryDir = FileTypeHelper.getSaveDirectoryName(category);

        File internalDir = new File(getFilesDir(), categoryDir);
        if (!internalDir.exists()) {
          internalDir.mkdirs();
        }

        File destFile = new File(internalDir, fileName);

        int counter = 1;
        while (destFile.exists()) {
          String name = fileName;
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

        final String finalFileName = destFile.getName();

        java.net.URL downloadUrl = new java.net.URL(url);
        java.net.HttpURLConnection connection = (java.net.HttpURLConnection) downloadUrl
            .openConnection();
        connection.setConnectTimeout(30000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("User-Agent",
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36");
        connection.connect();

        try (java.io.InputStream input = connection.getInputStream();
            java.io.FileOutputStream output = new java.io.FileOutputStream(destFile)) {
          byte[] buffer = new byte[8192];
          int bytesRead;
          while ((bytesRead = input.read(buffer)) != -1) {
            output.write(buffer, 0, bytesRead);
          }
          output.flush();
        }
        connection.disconnect();

        runOnUiThread(() -> Toast.makeText(this,
            "✅ Файл сохранён во внутреннее хранилище\n" + categoryDir + "/" + finalFileName,
            Toast.LENGTH_LONG).show());

      } catch (Exception e) {
        logger.logError("Error saving to internal storage", e);
        runOnUiThread(
            () -> Toast.makeText(this, "❌ Ошибка: " + e.getMessage(), Toast.LENGTH_SHORT).show());
      }
    }).start();
  }

  private void showBlobSaveDialog(String fileName, String dataUrl, String mimeType,
      MAS_BlobUrlConverter converter) {
    runOnUiThread(() -> {
      new AlertDialog.Builder(MAS_www.this).setTitle("Сохранить файл: " + fileName)
          .setMessage("Выберите место сохранения:")
          .setPositiveButton("📱 Внутреннее", (dialog, which) -> {
            logger.log("User chose internal storage for blob: " + fileName);

            FileTypeHelper.FileCategory category = FileTypeHelper.getCategoryByMimeType(mimeType);
            String categoryDir = FileTypeHelper.getSaveDirectoryName(category);

            File internalDir = new File(getFilesDir(), categoryDir);
            if (!internalDir.exists()) {
              internalDir.mkdirs();
            }

            new Thread(() -> {
              try {
                String[] parts = dataUrl.split(",");
                if (parts.length != 2) {
                  runOnUiThread(() -> Toast
                      .makeText(MAS_www.this, "❌ Некорректный формат данных", Toast.LENGTH_SHORT)
                      .show());
                  return;
                }

                String base64Data = parts[1];
                byte[] decodedBytes = android.util.Base64.decode(base64Data,
                    android.util.Base64.DEFAULT);

                File destFile = new File(internalDir, fileName);
                int counter = 1;
                while (destFile.exists()) {
                  String name = fileName;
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

                try (java.io.FileOutputStream fos = new java.io.FileOutputStream(destFile)) {
                  fos.write(decodedBytes);
                  fos.flush();
                }

                final String finalFileName = destFile.getName();
                runOnUiThread(() -> Toast.makeText(MAS_www.this,
                    "✅ Файл сохранён во внутреннее хранилище\n" + categoryDir + "/" + finalFileName,
                    Toast.LENGTH_LONG).show());
              } catch (Exception e) {
                logger.logError("Error saving blob to internal", e);
                runOnUiThread(() -> Toast
                    .makeText(MAS_www.this, "❌ Ошибка: " + e.getMessage(), Toast.LENGTH_SHORT)
                    .show());
              }
            }).start();
          }).setNegativeButton("📁 Внешняя память", (dialog, which) -> {
            logger.log("User chose external storage for blob: " + fileName);
            boolean success = converter.saveDataUrlToFile(dataUrl, fileName);
            if (success) {
              Toast.makeText(MAS_www.this, "✅ Файл сохранён в Downloads/Barsic", Toast.LENGTH_LONG)
                  .show();
            } else {
              Toast.makeText(MAS_www.this, "❌ Ошибка сохранения", Toast.LENGTH_SHORT).show();
            }
          }).setNeutralButton("Отмена", (dialog, which) -> {
            logger.log("User cancelled blob save: " + fileName);
          }).show();
    });
  }

  private String extractFileName(String contentDisposition, String url, String mimeType) {
    String fileName = null;

    if (contentDisposition != null && !contentDisposition.isEmpty()) {
      java.util.regex.Pattern pattern = java.util.regex.Pattern
          .compile("filename\\*=(?:UTF-8'')?([^;]+)", java.util.regex.Pattern.CASE_INSENSITIVE);
      java.util.regex.Matcher matcher = pattern.matcher(contentDisposition);
      if (matcher.find()) {
        try {
          fileName = java.net.URLDecoder.decode(matcher.group(1), "UTF-8");
        } catch (Exception ignored) {
        }
      }
      if (fileName == null) {
        pattern = java.util.regex.Pattern.compile("filename=\"?([^\"]+)\"?",
            java.util.regex.Pattern.CASE_INSENSITIVE);
        matcher = pattern.matcher(contentDisposition);
        if (matcher.find())
          fileName = matcher.group(1);
      }
    }

    if ((fileName == null || fileName.isEmpty()) && url != null) {
      fileName = android.webkit.URLUtil.guessFileName(url, contentDisposition, mimeType);
    }

    if (fileName == null || fileName.isEmpty()) {
      fileName = "download_" + System.currentTimeMillis();
      if (mimeType != null && !mimeType.isEmpty()) {
        String ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType);
        if (ext != null && !ext.isEmpty()) {
          fileName += "." + ext;
        }
      }
    }

    return fileName;
  }

  private void goToMainMenu() {
    logger.log("Going to main menu");
    Intent intent = new Intent(MAS_www.this, MainActivity.class);
    intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
    startActivity(intent);
    finish();
  }

  private void showUrlListDialog() {
    try {
      List<UrlListManager.UrlEntry> entries = urlListManager.loadEntries();

      if (entries == null || entries.isEmpty()) {
        Toast.makeText(this, "Список URL пуст", Toast.LENGTH_SHORT).show();
        return;
      }

      final String[] items = new String[entries.size()];
      for (int i = 0; i < entries.size(); i++) {
        UrlListManager.UrlEntry entry = entries.get(i);
        String name = entry.name != null ? entry.name : "Сайт";
        String url = entry.url != null ? entry.url : "";

        String display;
        if (url.length() > 40) {
          display = name + " - " + url.substring(0, 37) + "...";
        } else {
          display = name + " - " + url;
        }

        if (display.length() > 80) {
          display = display.substring(0, 77) + "...";
        }

        items[i] = display;
      }

      final boolean[] checkedItems = new boolean[entries.size()];

      AlertDialog.Builder builder = new AlertDialog.Builder(this);
      builder.setTitle("📋 Список URL (" + entries.size() + ")")
          .setMultiChoiceItems(items, checkedItems, (dialog, which, isChecked) -> {
            checkedItems[which] = isChecked;
            int selectedCount = 0;
            for (boolean b : checkedItems) {
              if (b)
                selectedCount++;
            }
            AlertDialog dialogInstance = (AlertDialog) dialog;
            if (selectedCount > 0) {
              dialogInstance.setTitle("📋 Выбрано: " + selectedCount + " из " + entries.size());
            } else {
              dialogInstance.setTitle("📋 Список URL (" + entries.size() + ")");
            }
          }).setPositiveButton("🌐 Открыть выбранное", (dialog, which) -> {
            for (int i = 0; i < checkedItems.length; i++) {
              if (checkedItems[i]) {
                try {
                  UrlListManager.UrlEntry selected = entries.get(i);
                  if (selected.url != null && !selected.url.isEmpty()) {
                    if (webView != null) {
                      webView.loadUrl(selected.url);
                      Toast.makeText(MAS_www.this, "🌐 Загрузка: " + selected.name,
                          Toast.LENGTH_SHORT).show();
                      logger.log("Loading URL list entry: " + selected.url);
                    }
                  }
                } catch (Exception e) {
                  logger.logError("Error opening URL", e);
                  Toast.makeText(MAS_www.this, "❌ Ошибка открытия: " + e.getMessage(),
                      Toast.LENGTH_SHORT).show();
                }
                break;
              }
            }
          }).setNeutralButton("🗑️ Удалить выбранные", (dialog, which) -> {
            List<Integer> selectedIndices = new ArrayList<>();
            for (int i = 0; i < checkedItems.length; i++) {
              if (checkedItems[i]) {
                selectedIndices.add(i);
              }
            }

            if (selectedIndices.isEmpty()) {
              Toast.makeText(MAS_www.this, "Не выбрано ни одной записи", Toast.LENGTH_SHORT).show();
              return;
            }

            new AlertDialog.Builder(MAS_www.this).setTitle("Удаление записей")
                .setMessage("Удалить выбранные " + selectedIndices.size() + " записей?")
                .setPositiveButton("Удалить", (d, w) -> {
                  try {
                    int deleted = 0;
                    for (int i = selectedIndices.size() - 1; i >= 0; i--) {
                      int index = selectedIndices.get(i);
                      if (urlListManager.deleteEntry(index)) {
                        deleted++;
                      }
                    }
                    Toast.makeText(MAS_www.this, "✅ Удалено " + deleted + " записей",
                        Toast.LENGTH_SHORT).show();
                    invalidateOptionsMenu();
                    showUrlListDialog();
                  } catch (Exception e) {
                    logger.logError("Error deleting entries", e);
                    Toast.makeText(MAS_www.this, "❌ Ошибка удаления: " + e.getMessage(),
                        Toast.LENGTH_SHORT).show();
                  }
                }).setNegativeButton("Отмена", null).show();
          }).setNegativeButton("✖ Закрыть", null);

      builder.show();

    } catch (Exception e) {
      logger.logError("Error showing URL list dialog", e);
      Toast.makeText(this, "❌ Ошибка: " + e.getMessage(), Toast.LENGTH_SHORT).show();
    }
  }

  @Deprecated
  private void showDeleteUrlDialog(List<UrlListManager.UrlEntry> entries) {
    showUrlListDialog();
  }

  private void saveCurrentToUrlList() {
    if (webView == null) {
      Toast.makeText(this, "WebView не инициализирован", Toast.LENGTH_SHORT).show();
      return;
    }

    String currentUrl = webView.getUrl();
    if (currentUrl == null || currentUrl.isEmpty()) {
      Toast.makeText(this, "Нет страницы для сохранения", Toast.LENGTH_SHORT).show();
      return;
    }

    if (currentUrl.startsWith("about:") || currentUrl.startsWith("chrome://")
        || currentUrl.startsWith("file://")) {
      Toast.makeText(this, "Нельзя сохранить системную страницу", Toast.LENGTH_SHORT).show();
      return;
    }

    try {
      if (urlListManager.containsUrl(currentUrl)) {
        Toast.makeText(this, "Этот URL уже есть в списке", Toast.LENGTH_SHORT).show();
        return;
      }

      String title = webView.getTitle();
      if (title == null || title.isEmpty() || title.equals(currentUrl)) {
        title = null;
      }

      urlListManager.addEntry(title, currentUrl);
      int count = urlListManager.getCount();
      Toast.makeText(this, "✅ Добавлено в список URL (" + count + ")", Toast.LENGTH_SHORT).show();
      logger.log("Added to URL list: " + currentUrl);
      invalidateOptionsMenu();
    } catch (Exception e) {
      logger.logError("Failed to save to URL list", e);
      Toast.makeText(this, "❌ Ошибка сохранения: " + e.getMessage(), Toast.LENGTH_SHORT).show();
    }
  }

  private void goToStartPage() {
    if (webView == null) {
      Toast.makeText(this, "WebView не инициализирован", Toast.LENGTH_SHORT).show();
      return;
    }
    logger.log("Going to start page: " + DEFAULT_START_URL);
    webView.loadUrl(DEFAULT_START_URL);
    Toast.makeText(this, "🏠 Переход на стартовую страницу", Toast.LENGTH_SHORT).show();
  }

  private void saveCurrentPage() {
    if (webView == null) {
      Toast.makeText(this, "WebView не инициализирован", Toast.LENGTH_SHORT).show();
      return;
    }

    String currentUrl = webView.getUrl();
    if (currentUrl == null || currentUrl.isEmpty()) {
      Toast.makeText(this, "Нет страницы для сохранения", Toast.LENGTH_SHORT).show();
      return;
    }

    if (currentUrl.startsWith("about:") || currentUrl.startsWith("chrome://")) {
      Toast.makeText(this, "Нельзя сохранить системную страницу", Toast.LENGTH_SHORT).show();
      return;
    }

    String title = webView.getTitle();
    if (title == null || title.isEmpty()) {
      title = currentUrl;
    }

    savedPagesManager.savePage(currentUrl, title);
    int count = savedPagesManager.getCount();
    int max = savedPagesManager.getMaxPages();
    Toast.makeText(this, "⭐ Страница сохранена (" + count + "/" + max + ")", Toast.LENGTH_SHORT)
        .show();
    logger.log("Saved page: " + title + " (" + currentUrl + ")");

    invalidateOptionsMenu();
  }

  private void showSavedPagesList() {
    List<SavedPagesManager.SavedPage> pages = savedPagesManager.getSavedPages();

    if (pages.isEmpty()) {
      Toast.makeText(this, "Нет сохранённых страниц", Toast.LENGTH_SHORT).show();
      return;
    }

    String[] items = new String[pages.size()];
    for (int i = 0; i < pages.size(); i++) {
      SavedPagesManager.SavedPage page = pages.get(i);
      String display = page.getDisplayTitle();
      if (page.url != null && page.url.length() > 50) {
        display = display + "\n" + page.getShortUrl();
      }
      items[i] = display;
    }

    new AlertDialog.Builder(this).setTitle(
        "📋 Сохранённые страницы (" + pages.size() + "/" + savedPagesManager.getMaxPages() + ")")
        .setItems(items, (dialog, which) -> {
          SavedPagesManager.SavedPage selected = pages.get(which);
          if (selected.url != null && !selected.url.isEmpty()) {
            webView.loadUrl(selected.url);
            Toast.makeText(this, "🌐 Загрузка: " + selected.getDisplayTitle(), Toast.LENGTH_SHORT)
                .show();
            logger.log("Loading saved page: " + selected.url);
          }
        }).setPositiveButton("Очистить все", (dialog, which) -> {
          new AlertDialog.Builder(this).setTitle("Очистка закладок")
              .setMessage("Удалить все сохранённые страницы?").setPositiveButton("Да", (d, w) -> {
                savedPagesManager.clearAll();
                Toast.makeText(this, "Все закладки удалены", Toast.LENGTH_SHORT).show();
                invalidateOptionsMenu();
              }).setNegativeButton("Нет", null).show();
        }).setNeutralButton("Закрыть", null).show();
  }

  @Override
  protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    logger.log("onNewIntent called");

    if (intent != null) {
      String newLogin = intent.getStringExtra("autofill_login");
      String newPassword = intent.getStringExtra("autofill_password");
      String newSite = intent.getStringExtra("autofill_site");

      if (newLogin != null && newPassword != null) {
        autofillLogin = newLogin;
        autofillPassword = newPassword;
        autofillSite = newSite;
        pendingAutofill = true;
        logger.log("Autofill data received in onNewIntent for: " + newSite);

        if (webView != null && webView.getUrl() != null) {
          mainHandler.postDelayed(() -> performAutofill(), 500);
        }
      }
    }
  }

  @Override
  protected void onPause() {
    super.onPause();
    if (webView != null) {
      webView.pauseTimers();
      webView.onPause();
    }
    logger.log("onPause");
  }

  @Override
  protected void onResume() {
    super.onResume();
    if (webView != null) {
      webView.onResume();
      webView.resumeTimers();
    }
    if (webView != null && webView.getUrl() != null
        && webView.getUrl().contains("publish.saconsole.com"))
      webView.reload();
    if (webView != null && webView.getParent() != null)
      webView.requestFocus();
    logger.log("onResume");
    invalidateOptionsMenu();

    if (pendingAutofill && webView != null && webView.getUrl() != null) {
      mainHandler.postDelayed(() -> performAutofill(), 1500);
    }

    try {
      urlListManager.getCount();
    } catch (Exception e) {
      logger.logError("Error checking URL list on resume", e);
      urlListManager.restoreFromResource();
    }
  }

  private void performAutofill() {
    if (!pendingAutofill || autofillLogin == null || autofillPassword == null) {
      logger.log("No autofill data available");
      return;
    }

    logger
        .log("performAutofill: filling form with login=" + autofillLogin + " for " + autofillSite);

    String escapedLogin = escapeJsString(autofillLogin);
    String escapedPassword = escapeJsString(autofillPassword);

    String jsCode = "javascript:(function() {" + "console.log('[Autofill] Starting autofill');"
        + "var loginField = null;" + "var passField = null;" + "var form = null;" +

        "var loginSelectors = ['input[type=\"email\"]', 'input[type=\"text\"]', 'input[name=\"login\"]', "
        + "'input[name=\"email\"]', 'input[name=\"username\"]', 'input[name=\"user\"]', "
        + "'input[id*=\"login\"]', 'input[id*=\"email\"]', 'input[id*=\"user\"]', "
        + "'input[placeholder*=\"email\"]', 'input[placeholder*=\"логин\"]', "
        + "'input[placeholder*=\"Login\"]', 'input[placeholder*=\"Email\"]'];"
        + "for (var i = 0; i < loginSelectors.length; i++) {"
        + "    var el = document.querySelector(loginSelectors[i]);"
        + "    if (el && el.offsetParent !== null) { loginField = el; break; }" + "}"
        + "if (!loginField) {" + "    var inputs = document.querySelectorAll('input');"
        + "    for (var i = 0; i < inputs.length; i++) {" + "        var inp = inputs[i];"
        + "        if (inp.type !== 'password' && inp.type !== 'hidden' && inp.type !== 'submit' && "
        + "            inp.offsetParent !== null && inp.type !== 'checkbox' && inp.type !== 'radio') {"
        + "            loginField = inp; break;" + "        }" + "    }" + "}" +

        "var passSelectors = ['input[type=\"password\"]', 'input[name=\"password\"]', "
        + "'input[id*=\"password\"]', 'input[placeholder*=\"пароль\"]', 'input[placeholder*=\"Password\"]'];"
        + "for (var i = 0; i < passSelectors.length; i++) {"
        + "    var el = document.querySelector(passSelectors[i]);"
        + "    if (el && el.offsetParent !== null) { passField = el; break; }" + "}" +

        "if (loginField) {" + "    loginField.value = '" + escapedLogin + "';"
        + "    loginField.dispatchEvent(new Event('input', { bubbles: true }));"
        + "    loginField.dispatchEvent(new Event('change', { bubbles: true }));"
        + "    console.log('[Autofill] Login field filled');" + "}" + "if (passField) {"
        + "    passField.value = '" + escapedPassword + "';"
        + "    passField.dispatchEvent(new Event('input', { bubbles: true }));"
        + "    passField.dispatchEvent(new Event('change', { bubbles: true }));"
        + "    console.log('[Autofill] Password field filled');" + "}" +

        "if (loginField && passField) {" + "    var notification = document.createElement('div');"
        + "    notification.style.cssText = 'position:fixed;bottom:20px;left:50%;transform:translateX(-50%);"
        + "background:#4caf50;color:white;padding:12px 24px;border-radius:8px;z-index:9999;"
        + "font-family:sans-serif;font-size:14px;box-shadow:0 4px 12px rgba(0,0,0,0.3);';"
        + "    notification.textContent = '✅ Данные автозаполнены';"
        + "    document.body.appendChild(notification);"
        + "    setTimeout(function() { notification.remove(); }, 3000);" + "}" + "})();";

    webView.evaluateJavascript(jsCode, null);

    Toast.makeText(this, "✅ Данные автозаполнены для " + autofillSite, Toast.LENGTH_SHORT).show();
    pendingAutofill = false;
  }

  private String escapeJsString(String str) {
    if (str == null)
      return "";
    return str.replace("\\", "\\\\").replace("'", "\\'").replace("\"", "\\\"").replace("\n", "\\n")
        .replace("\r", "\\r");
  }

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    getMenuInflater().inflate(R.menu.menu_www, menu);
    return true;
  }

  @Override
  public boolean onPrepareOptionsMenu(Menu menu) {
    // ===== РЕЖИМ СЕТИ =====
    MenuItem toggleItem = menu.findItem(R.id.recreate_db);
    if (toggleItem != null && webViewConfig != null) {
      boolean isSlow = webViewConfig.isSlowModeActive();
      toggleItem.setTitle(isSlow ? "🌐 Полноценный режим" : "⚡ Экономный режим (слабая сеть)");
    }

    // ===== СЕТЬ И ЛОКАЦИЯ =====
    MenuItem fakeIpItem = menu.findItem(R.id.action_toggle_fake_ip);
    if (fakeIpItem != null && networkLocationManager != null) {
      boolean enabled = networkLocationManager.isFakeIpEnabled();
      fakeIpItem.setChecked(enabled);
      fakeIpItem.setTitle(enabled ? "🌐 Fake IP (вкл)" : "🌐 Fake IP (выкл)");
    }

    MenuItem fakeLocationItem = menu.findItem(R.id.action_toggle_fake_location);
    if (fakeLocationItem != null && networkLocationManager != null) {
      boolean enabled = networkLocationManager.isFakeLocationEnabled();
      fakeLocationItem.setChecked(enabled);
      fakeLocationItem.setTitle(enabled ? "📍 Fake Location (вкл)" : "📍 Fake Location (выкл)");
    }

    MenuItem setLocationItem = menu.findItem(R.id.action_set_location);
    if (setLocationItem != null && networkLocationManager != null) {
      String loc = networkLocationManager.getCurrentLocationString();
      setLocationItem.setTitle("📍 Локация: " + loc);
    }

    // ===== ЗАКЛАДКИ =====
    MenuItem saveItem = menu.findItem(R.id.ac_2);
    if (saveItem != null) {
      int count = savedPagesManager.getCount();
      int max = savedPagesManager.getMaxPages();
      saveItem.setTitle("⭐ Сохранить текущую (" + count + "/" + max + ")");
    }

    MenuItem listItem = menu.findItem(R.id.saved_pages_list);
    if (listItem != null) {
      int count = savedPagesManager.getCount();
      listItem.setTitle("📋 Сохранённые страницы (" + count + ")");
    }

    MenuItem longPressItem = menu.findItem(R.id.action_toggle_long_press_menu);
    if (longPressItem != null) {
      SpamBlockerManager m = new SpamBlockerManager(this);
      boolean enabled = m.isLongPressMenuEnabled();
      longPressItem.setChecked(enabled);
      longPressItem.setTitle(
          enabled ? "📋 Меню по долгому нажатию: ВКЛ" : "📋 Меню по долгому нажатию: ВЫКЛ");
    }
    // ===== СПИСОК URL =====
    MenuItem urlListItem = menu.findItem(R.id.url_list);
    if (urlListItem != null) {
      int count = urlListManager.getCount();
      urlListItem.setTitle("📋 Список URL (" + count + ")");
    }

    MenuItem saveToUrlItem = menu.findItem(R.id.save_to_url_list);
    if (saveToUrlItem != null) {
      String currentUrl = webView != null ? webView.getUrl() : "";
      if (currentUrl != null && !currentUrl.isEmpty() && !currentUrl.startsWith("about:")
          && !currentUrl.startsWith("chrome://") && !currentUrl.startsWith("file://")) {
        saveToUrlItem.setEnabled(true);
        saveToUrlItem.setTitle("➕ Сохранить в список URL");
      } else {
        saveToUrlItem.setEnabled(false);
        saveToUrlItem.setTitle("➕ Сохранить в список URL (недоступно)");
      }
    }

    // ===== КАМЕРА =====
    MenuItem cameraItem = menu.findItem(R.id.action_enable_camera);
    if (cameraItem != null) {
      boolean hasCamera = ContextCompat.checkSelfPermission(this,
          Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
      boolean hasMic = ContextCompat.checkSelfPermission(this,
          Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
      if (hasCamera && hasMic) {
        cameraItem.setTitle("✅ Камера активна");
        cameraItem.setEnabled(false);
      } else {
        cameraItem.setTitle("🎥 Включить камеру");
        cameraItem.setEnabled(true);
      }
    }

    MenuItem switchCamItem = menu.findItem(R.id.action_switch_camera);
    if (switchCamItem != null) {
      switchCamItem
          .setTitle(isFrontCamera ? "🔄 Переключить на заднюю" : "🔄 Переключить на фронтальную");
    }

    // 🆕 Пункт сброса камеры - всегда активен
    MenuItem resetCameraItem = menu.findItem(R.id.action_reset_camera);
    if (resetCameraItem != null) {
      resetCameraItem.setTitle("🔄 Сбросить камеру (перезапросить)");
      resetCameraItem.setEnabled(true);
    }

    // ===== БЛОКИРОВКА СПАМА =====
    SpamBlockerManager spamManager = new SpamBlockerManager(this);

    MenuItem spamBlockerItem = menu.findItem(R.id.action_spam_blocker);
    if (spamBlockerItem != null) {
      boolean enabled = spamManager.isSpamBlockerEnabled();
      spamBlockerItem
          .setTitle(enabled ? "🔴 Выключить блокировку спама" : "🟢 Включить блокировку спама");
    }

    MenuItem alertItem = menu.findItem(R.id.action_spam_alert);
    if (alertItem != null) {
      alertItem.setChecked(spamManager.isBlockAlert());
    }

    MenuItem confirmItem = menu.findItem(R.id.action_spam_confirm);
    if (confirmItem != null) {
      confirmItem.setChecked(spamManager.isBlockConfirm());
    }

    MenuItem promptItem = menu.findItem(R.id.action_spam_prompt);
    if (promptItem != null) {
      promptItem.setChecked(spamManager.isBlockPrompt());
    }

    MenuItem popupsItem = menu.findItem(R.id.action_spam_popups);
    if (popupsItem != null) {
      popupsItem.setChecked(spamManager.isBlockPopups());
    }

    MenuItem notificationsItem = menu.findItem(R.id.action_spam_notifications);
    if (notificationsItem != null) {
      notificationsItem.setChecked(spamManager.isBlockNotifications());
    }

    MenuItem timerItem = menu.findItem(R.id.action_spam_anti_spam_timer);
    if (timerItem != null) {
      timerItem.setChecked(spamManager.isAntiSpamTimerEnabled());
    }

    return super.onPrepareOptionsMenu(menu);
  }

  private void switchCamera() {
    logger.log("switchCamera called");
    if (webView == null) {
      Toast.makeText(this, "WebView не инициализирован", Toast.LENGTH_SHORT).show();
      return;
    }

    isFrontCamera = !isFrontCamera;
    String facingMode = isFrontCamera ? "user" : "environment";
    logger.log("Switching to facingMode: " + facingMode);
    invalidateOptionsMenu();

    String jsCode = "javascript:(function() {" + "    console.log('Attempting to switch camera to: "
        + facingMode + "');" + "    if (typeof window.switchCamera === 'function') {"
        + "        window.switchCamera('" + facingMode + "');" + "        return;" + "    }"
        + "    var video = document.querySelector('video');" + "    if (!video) {"
        + "        console.error('No video element found');" + "        return;" + "    }"
        + "    if (video.srcObject) {"
        + "        video.srcObject.getTracks().forEach(track => track.stop());"
        + "        video.srcObject = null;" + "    }"
        + "    navigator.mediaDevices.getUserMedia({ video: { facingMode: '" + facingMode
        + "' }, audio: true })" + "        .then(function(stream) {"
        + "            video.srcObject = stream;" + "            video.play();"
        + "            console.log('Camera switched to: " + facingMode + "');"
        + "            if (window.Android && window.Android.onCameraSwitched) {"
        + "                window.Android.onCameraSwitched('" + facingMode + "');" + "            }"
        + "        })" + "        .catch(function(err) {"
        + "            console.error('Failed to switch camera:', err);"
        + "            navigator.mediaDevices.enumerateDevices()"
        + "                .then(function(devices) {"
        + "                    var videoDevices = devices.filter(d => d.kind === 'videoinput');"
        + "                    if (videoDevices.length < 2) {"
        + "                        console.warn('Only one camera available');"
        + "                        return;" + "                    }"
        + "                    var currentDeviceId = video.srcObject ? video.srcObject.getTracks()[0].getSettings().deviceId : null;"
        + "                    var newDevice = null;" + "                    if (currentDeviceId) {"
        + "                        newDevice = videoDevices.find(d => d.deviceId !== currentDeviceId);"
        + "                    }"
        + "                    if (!newDevice) newDevice = videoDevices[1];"
        + "                    navigator.mediaDevices.getUserMedia({ video: { deviceId: { exact: newDevice.deviceId } }, audio: true })"
        + "                        .then(function(stream) {"
        + "                            video.srcObject = stream;"
        + "                            video.play();"
        + "                            console.log('Switched to device: ' + newDevice.label);"
        + "                        })"
        + "                        .catch(function(e) { console.error('Fallback failed:', e); });"
        + "                });" + "        });" + "})();";

    webView.evaluateJavascript(jsCode, null);
    Toast.makeText(this, "🔄 Переключение камеры...", Toast.LENGTH_SHORT).show();
  }

  private void logAvailableCameras() {
    if (webView == null)
      return;
    String jsCode = "javascript:(function() {" + "    navigator.mediaDevices.enumerateDevices()"
        + "        .then(function(devices) {"
        + "            var videoDevices = devices.filter(d => d.kind === 'videoinput');"
        + "            var info = videoDevices.map(d => d.label + ' (ID: ' + d.deviceId + ')').join(', ');"
        + "            console.log('Available cameras:', info);"
        + "            if (window.Android && window.Android.onCameraList) {"
        + "                window.Android.onCameraList(info);" + "            }" + "        })"
        + "        .catch(function(e) { console.error('enumerateDevices error:', e); });" + "})();";
    webView.evaluateJavascript(jsCode, null);
  }

  private void requestStoragePermissions() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      List<String> permissionsToRequest = new ArrayList<>();
      if (ContextCompat.checkSelfPermission(this,
          Manifest.permission.READ_MEDIA_IMAGES) != PackageManager.PERMISSION_GRANTED) {
        permissionsToRequest.add(Manifest.permission.READ_MEDIA_IMAGES);
      }
      if (ContextCompat.checkSelfPermission(this,
          Manifest.permission.READ_MEDIA_VIDEO) != PackageManager.PERMISSION_GRANTED) {
        permissionsToRequest.add(Manifest.permission.READ_MEDIA_VIDEO);
      }
      if (ContextCompat.checkSelfPermission(this,
          Manifest.permission.READ_MEDIA_AUDIO) != PackageManager.PERMISSION_GRANTED) {
        permissionsToRequest.add(Manifest.permission.READ_MEDIA_AUDIO);
      }
      if (!permissionsToRequest.isEmpty()) {
        ActivityCompat.requestPermissions(this, permissionsToRequest.toArray(new String[0]),
            REQUEST_CODE_STORAGE);
        logger.log("Requesting storage permissions for Android 13+");
      }
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      if (ContextCompat.checkSelfPermission(this,
          Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
        ActivityCompat.requestPermissions(this,
            new String[] { Manifest.permission.READ_EXTERNAL_STORAGE }, REQUEST_CODE_STORAGE);
        logger.log("Requesting READ_EXTERNAL_STORAGE");
      }
    }
  }

  private void enableCameraManually() {
    logger.log("enableCameraManually called");

    boolean hasCamera = ContextCompat.checkSelfPermission(this,
        Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    boolean hasMic = ContextCompat.checkSelfPermission(this,
        Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;

    if (hasCamera && hasMic) {
      Toast.makeText(this, "✅ Разрешения уже предоставлены", Toast.LENGTH_SHORT).show();
      if (webView != null)
        webView.reload();
      return;
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      boolean shouldShowRationale = ActivityCompat.shouldShowRequestPermissionRationale(this,
          Manifest.permission.CAMERA);
      if (!shouldShowRationale && !hasCamera) {
        showSettingsDialog();
        return;
      }
    }

    new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("🎥 Включение камеры")
        .setMessage("Для работы камеры на сайте необходимо предоставить разрешения.\n\n"
            + "Разрешения, которые будут запрошены:\n" + "• 📷 Камера\n" + "• 🎙️ Микрофон\n\n"
            + "После подтверждения страница будет перезагружена.")
        .setPositiveButton("Разрешить", (dialog, which) -> {
          logger.log("User confirmed camera permission request");
          ActivityCompat.requestPermissions(this,
              new String[] { Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO },
              MANUAL_PERMISSION_REQUEST_CODE);
        }).setNegativeButton("Отмена", (dialog, which) -> {
          logger.log("User cancelled camera permission request");
        }).show();
  }

  private void showSettingsDialog() {
    new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("⚠️ Доступ к камере заблокирован")
        .setMessage(
            "Разрешение на камеру было запрещено навсегда. Чтобы включить камеру, перейдите в настройки приложения:\n\n"
                + "1. Нажмите кнопку «Перейти в настройки»\n" + "2. Найдите раздел «Разрешения»\n"
                + "3. Включите разрешение «Камера» и «Микрофон»\n\n"
                + "После включения разрешений вернитесь в приложение и нажмите «Обновить».")
        .setPositiveButton("Перейти в настройки", (dialog, which) -> {
          logger.log("Opening app settings");
          openAppSettings();
        }).setNegativeButton("Отмена", null).setNeutralButton("Обновить", (dialog, which) -> {
          checkPermissionsAndReload();
        }).show();
  }

  private void checkPermissionsAndReload() {
    boolean hasCamera = ContextCompat.checkSelfPermission(this,
        Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    boolean hasMic = ContextCompat.checkSelfPermission(this,
        Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    if (hasCamera && hasMic) {
      Toast.makeText(this, "✅ Разрешения предоставлены! Перезагрузка...", Toast.LENGTH_SHORT)
          .show();
      if (chromeClient != null)
        chromeClient.resetCameraPermissionDenied();
      if (webView != null)
        webView.reload();
    } else {
      Toast.makeText(this, "⚠️ Разрешения всё ещё не предоставлены. Проверьте настройки.",
          Toast.LENGTH_LONG).show();
    }
    invalidateOptionsMenu();
  }

  private void openAppSettings() {
    Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
    intent.setData(Uri.parse("package:" + getPackageName()));
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    try {
      startActivity(intent);
    } catch (Exception e) {
      logger.logError("Failed to open app settings", e);
      Toast.makeText(this, "Не удалось открыть настройки", Toast.LENGTH_SHORT).show();
    }
  }

  @Override
  public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
      @NonNull int[] grantResults) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults);

    // 1. Сначала передаём управление ChromeClient
    if (chromeClient != null) {
      chromeClient.onRequestPermissionsResult(requestCode, permissions, grantResults);
    }

    // 2. НЕ обрабатываем PERMISSION_REQUEST_CAMERA_MIC повторно
    // (вся логика уже есть в ChromeClient)

    // 3. Для других requestCode (например, REQUEST_CODE_STORAGE) — обрабатываем здесь
    if (requestCode == REQUEST_CODE_STORAGE) {
      // ... обработка разрешений для хранилища ...
    }

    // 4. Обновляем меню
    invalidateOptionsMenu();
  }

  private void createFloatingAuthButton() {
    floatingAuthButton = new Button(this);
    floatingAuthButton.setText("🔐 Google Вход");
    floatingAuthButton.setTextColor(Color.WHITE);
    floatingAuthButton.setBackgroundColor(Color.parseColor("#4285F4"));
    floatingAuthButton.setAllCaps(false);
    floatingAuthButton.setPadding(40, 20, 40, 20);

    FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    params.gravity = Gravity.BOTTOM | Gravity.END;
    params.bottomMargin = 100;
    params.rightMargin = 20;
    floatingAuthButton.setLayoutParams(params);

    floatingAuthButton.setOnClickListener(v -> {
      logger.log("Floating auth button clicked, domain: " + currentDomain);
      CustomTabsOAuthManager oauthManager = webViewConfig.getCustomTabsOAuthManager();
      if (oauthManager != null) {
        if (currentDomain.contains("pinterest.com")) {
          oauthManager.startPinterestAuth();
        } else {
          oauthManager.startGoogleAuth();
        }
      } else {
        Toast.makeText(this, "OAuth менеджер не инициализирован", Toast.LENGTH_SHORT).show();
      }
    });

    floatingAuthButton.setVisibility(View.GONE);
    rootLayout.addView(floatingAuthButton);
  }

  private void updateFloatingButtonVisibility(String url) {
    if (url == null) {
      floatingAuthButton.setVisibility(View.GONE);
      return;
    }
    currentDomain = getDomain(url);
    boolean shouldShow = isAuthRequiredDomain(currentDomain);
    floatingAuthButton.setVisibility(shouldShow ? View.VISIBLE : View.GONE);
    if (shouldShow) {
      logger.log("Showing floating auth button for domain: " + currentDomain);
    }
  }

  private String getDomain(String url) {
    try {
      Uri uri = Uri.parse(url);
      String host = uri.getHost();
      if (host == null)
        return "";
      return host.replaceFirst("^www\\.", "").toLowerCase();
    } catch (Exception e) {
      return "";
    }
  }

  private boolean isAuthRequiredDomain(String domain) {
    if (domain == null || domain.isEmpty())
      return false;
    String[] authDomains = { "pinterest.com", "rutube.ru", "dzen.ru", "vk.com", "mail.ru",
        "yandex.ru", "google.com" };
    for (String d : authDomains) {
      if (domain.contains(d))
        return true;
    }
    return false;
  }

  private void setupSimpleWebViewForLocalFile() {
    WebSettings settings = webView.getSettings();
    settings.setJavaScriptEnabled(true);
    settings.setDomStorageEnabled(true);
    webView.setWebViewClient(new WebViewClient());
    webView.loadUrl(www);
  }

  private boolean isAuthRequiredUrl(String url) {
    if (url == null)
      return false;
    String lowerUrl = url.toLowerCase();
    return lowerUrl.contains("pinterest.com") || lowerUrl.contains("rutube.ru")
        || lowerUrl.contains("dzen.ru") || lowerUrl.contains("vk.com")
        || lowerUrl.contains("mail.ru") || lowerUrl.contains("yandex.ru")
        || lowerUrl.contains("accounts.google.com") || lowerUrl.contains("oauth2.googleapis.com")
        || (lowerUrl.contains("google.com")
            && (lowerUrl.contains("/oauth") || lowerUrl.contains("/login")));
  }

  private void setupCookieManager() {
    CookieManager cookieManager = CookieManager.getInstance();
    cookieManager.setAcceptCookie(true);
    CookieManager.getInstance().flush();
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
      CookieManager.getInstance().flush();
      cookieManager.setAcceptThirdPartyCookies(webView, true);
    }
  }

  private void checkAndRequestPermissions() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      List<String> permissionsNeeded = new ArrayList<>();
      if (ContextCompat.checkSelfPermission(this,
          Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
        permissionsNeeded.add(Manifest.permission.CAMERA);
      }
      if (ContextCompat.checkSelfPermission(this,
          Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
        permissionsNeeded.add(Manifest.permission.RECORD_AUDIO);
      }
      if (!permissionsNeeded.isEmpty()) {
        ActivityCompat.requestPermissions(this, permissionsNeeded.toArray(new String[0]),
            PERMISSION_REQUEST_CAMERA_MIC);
      }
    }
  }

  @Override
  public void onBackPressed() {
    if (videoDownloadHelper != null && videoDownloadHelper.isTextSelectionMode()) {
      videoDownloadHelper.disableTextSelectionMode();
      Toast.makeText(this, "Режим выделения текста выключен", Toast.LENGTH_SHORT).show();
      return;
    }

    if (webView != null && webView.canGoBack()) {
      webView.goBack();
    } else {
      super.onBackPressed();
    }
  }

  @Override
  public boolean onKeyDown(int keyCode, KeyEvent event) {
    if ((keyCode == KeyEvent.KEYCODE_BACK) && webView != null && webView.canGoBack()) {
      webView.goBack();
      return true;
    }
    return super.onKeyDown(keyCode, event);
  }

  @Override
  protected void onSaveInstanceState(@NonNull Bundle outState) {
    super.onSaveInstanceState(outState);
    if (webView != null)
      webView.saveState(outState);
  }

  @Override
  protected void onRestoreInstanceState(@NonNull Bundle savedInstanceState) {
    super.onRestoreInstanceState(savedInstanceState);
    if (webView != null && savedInstanceState != null)
      webView.restoreState(savedInstanceState);
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);

    if (requestCode == 9001 && webViewConfig != null) {
      webViewConfig.handleGoogleAuthResult(requestCode, resultCode, data);
    }

    if (requestCode == 2001) {
      if (resultCode == RESULT_OK && data != null) {
        String token = data.getStringExtra("token");
        String authCode = data.getStringExtra("auth_code");
        if (token != null || authCode != null) {
          Toast.makeText(this, "✅ Авторизация выполнена!", Toast.LENGTH_SHORT).show();
          if (webView != null) {
            webView.reload();
          }
          if (webViewConfig != null && webViewConfig.getCustomTabsOAuthManager() != null) {
            webViewConfig.getCustomTabsOAuthManager().handleOAuthResult(resultCode, data);
          }
        }
      } else if (resultCode == RESULT_CANCELED) {
        Toast.makeText(this, "Авторизация отменена", Toast.LENGTH_SHORT).show();
      }
      return;
    }

    if (webViewConfig != null && webViewConfig.getChromeClient() != null) {
      webViewConfig.getChromeClient().handleActivityResult(requestCode, resultCode, data);
    }

    // Обработка выбора медиафайла для подмены камеры
    if (cameraReplacementHelper != null) {
      cameraReplacementHelper.handleActivityResult(requestCode, resultCode, data);
    }

    // Обработка WebRTC
    if (requestCode == REQUEST_CODE_WEBRTC_IMAGE || requestCode == REQUEST_CODE_WEBRTC_VIDEO) {
      if (resultCode == RESULT_OK && data != null) {
        String filePath = data.getStringExtra("selected_file_path");
        if (filePath != null && !filePath.isEmpty()) {
          File file = new File(filePath);
          if (file.exists()) {
            if (requestCode == REQUEST_CODE_WEBRTC_IMAGE) {
              webRTCReplacementHelper.startReplacementWithImage(filePath);
            } else {
              webRTCReplacementHelper.startReplacementWithVideo(filePath);
            }
          } else {
            Toast.makeText(this, "❌ Файл не существует", Toast.LENGTH_SHORT).show();
          }
        }
      }
      return;
    }

    // Обработка виртуальной камеры
    if (requestCode == REQUEST_CODE_VIRTUAL_IMAGE || requestCode == REQUEST_CODE_VIRTUAL_VIDEO) {
      if (resultCode == RESULT_OK && data != null) {
        String filePath = data.getStringExtra("selected_file_path");
        if (filePath != null && !filePath.isEmpty()) {
          File file = new File(filePath);
          if (file.exists()) {
            if (requestCode == REQUEST_CODE_VIRTUAL_IMAGE) {
              virtualCameraHelper.startVirtualCameraWithImage(filePath);
            } else {
              virtualCameraHelper.startVirtualCameraWithVideo(filePath);
            }
          } else {
            Toast.makeText(this, "❌ Файл не существует", Toast.LENGTH_SHORT).show();
          }
        }
      }
      return;
    }
  }

  /**
   * Показывает диалог выбора для WebRTC подмены
   */
  private void showWebRTCSelectionDialog() {
    logger.log("showWebRTCSelectionDialog called");

    String[] options = { "🖼️ Изображение", "🎬 Видео", "❌ Отключить" };

    new AlertDialog.Builder(this).setTitle("🔴 WebRTC подмена")
        .setItems(options, (dialog, which) -> {
          switch (which) {
            case 0:
              Intent imageIntent = new Intent(this, MAS_FileExplorer.class);
              imageIntent.putExtra("selection_title", "Выберите изображение для WebRTC");
              startActivityForResult(imageIntent, REQUEST_CODE_WEBRTC_IMAGE);
              break;
            case 1:
              Intent videoIntent = new Intent(this, MAS_FileExplorer.class);
              videoIntent.putExtra("selection_title", "Выберите видео для WebRTC");
              startActivityForResult(videoIntent, REQUEST_CODE_WEBRTC_VIDEO);
              break;
            case 2:
              if (webRTCReplacementHelper != null) {
                webRTCReplacementHelper.disableReplacement();
              }
              break;
          }
        }).setNegativeButton("Отмена", null).show();
  }

  /**
   * Показывает диалог выбора для виртуальной камеры
   */
  private void showVirtualCameraSelectionDialog() {
    logger.log("showVirtualCameraSelectionDialog called");

    String[] options = { "🖼️ Изображение", "🎬 Видео", "❌ Отключить" };

    new AlertDialog.Builder(this).setTitle("📱 Виртуальная камера")
        .setItems(options, (dialog, which) -> {
          switch (which) {
            case 0:
              Intent imageIntent = new Intent(this, MAS_FileExplorer.class);
              imageIntent.putExtra("selection_title",
                  "Выберите изображение для виртуальной камеры");
              startActivityForResult(imageIntent, REQUEST_CODE_VIRTUAL_IMAGE);
              break;
            case 1:
              Intent videoIntent = new Intent(this, MAS_FileExplorer.class);
              videoIntent.putExtra("selection_title", "Выберите видео для виртуальной камеры");
              startActivityForResult(videoIntent, REQUEST_CODE_VIRTUAL_VIDEO);
              break;
            case 2:
              if (virtualCameraHelper != null) {
                virtualCameraHelper.disableVirtualCamera();
              }
              break;
          }
        }).setNegativeButton("Отмена", null).show();
  }

  public MAS_setupWebView getWebViewConfig() {
    return webViewConfig;
  }

  private void getBackForwardList() {
    if (webView == null)
      return;
    WebBackForwardList currentList = webView.copyBackForwardList();
    if (currentList != null && currentList.getSize() > 0) {
      hi_list.clear();
      if (historyItem != null)
        historyItem.clearHilist();
      for (int i = 0; i < currentList.getSize(); ++i) {
        WebHistoryItem item = currentList.getItemAtIndex(i);
        if (item != null) {
          String url = item.getUrl();
          if (url != null && !url.isEmpty()) {
            hi_list.add(url);
            if (historyItem != null)
              historyItem.setDesc(url);
          }
        }
      }
    }
  }

  private void addRecordToHistory() {
    if (isHistorySaved)
      return;
    isHistorySaved = true;
    if (webView == null || historyManager == null)
      return;
    String currentUrl = webView.getUrl();
    if (currentUrl == null || currentUrl.isEmpty())
      return;
    String normalizedUrl = UrlNormalizer.normalizeUrl(currentUrl);
    if (normalizedUrl == null || !UrlNormalizer.isValidForSaving(normalizedUrl))
      return;
    String title = webView.getTitle();
    if (title == null || title.isEmpty())
      title = normalizedUrl;
    historyManager.checkAndAddHistoryItem(title, normalizedUrl,
        new HistoryManager.HistorySaveCallback() {
          @Override
          public void onHistorySaved(int savedCount, int skippedCount) {
            logger.log("Saved: " + normalizedUrl);
          }

          @Override
          public void onError(String errorMessage) {
            logger.logError("Error: " + errorMessage, null);
          }
        });
  }

  /**
   * Внедряет подмену камеры на каждой загруженной странице
   */
  private void injectCameraReplacementOnPageLoad() {
    if (webView == null)
      return;

    String jsCode = "javascript:(function() {"
        + "    console.log('[CameraReplacement] Page load injection');" + "    "
        + "    // Проверяем, активна ли подмена" + "    if (window.__cameraReplacementType) {"
        + "        console.log('[CameraReplacement] Replacement type: ' + window.__cameraReplacementType);"
        + "    }" + "    " + "    // Сохраняем оригинальный getUserMedia если ещё не сохранён"
        + "    if (navigator.mediaDevices && navigator.mediaDevices.getUserMedia && !window.__originalGetUserMedia) {"
        + "        window.__originalGetUserMedia = navigator.mediaDevices.getUserMedia.bind(navigator.mediaDevices);"
        + "        console.log('[CameraReplacement] Original getUserMedia saved');" + "    }"
        + "    " + "    // Если подмена активна, перехватываем getUserMedia сразу"
        + "    if (window.__cameraReplacementActive && window.__cameraReplacementStream) {"
        + "        console.log('[CameraReplacement] Re-applying replacement');"
        + "        navigator.mediaDevices.getUserMedia = function(constraints) {"
        + "            console.log('[CameraReplacement] getUserMedia intercepted (page load)');"
        + "            if (constraints.video) {"
        + "                return Promise.resolve(window.__cameraReplacementStream);"
        + "            }" + "            return window.__originalGetUserMedia(constraints);"
        + "        };" + "    }" + "    "
        + "    console.log('[CameraReplacement] Page load injection complete');" + "})();";

    webView.evaluateJavascript(jsCode, null);
  }

  private void forceSaveCurrentPage() {
    if (webView != null && historyManager != null) {
      String currentUrl = webView.getUrl();
      if (currentUrl != null && !currentUrl.isEmpty()) {
        String normalizedUrl = UrlNormalizer.normalizeUrl(currentUrl);
        if (normalizedUrl != null && UrlNormalizer.isValidForSaving(normalizedUrl)) {
          String title = webView.getTitle();
          historyManager.checkAndAddHistoryItem(title != null ? title : normalizedUrl,
              normalizedUrl, new HistoryManager.HistorySaveCallback() {
                @Override
                public void onHistorySaved(int savedCount, int skippedCount) {
                  Toast.makeText(MAS_www.this,
                      savedCount > 0 ? "Сохранено в историю" : "Уже есть в истории",
                      Toast.LENGTH_SHORT).show();
                }

                @Override
                public void onError(String errorMessage) {
                  Toast.makeText(MAS_www.this, "Ошибка: " + errorMessage, Toast.LENGTH_SHORT)
                      .show();
                }
              });
        }
      }
    }
  }

  private void resetPasswordAutofillState() {
    if (webViewConfig != null && webViewConfig.getWebViewClient() != null) {
      MAS_myClient client = webViewConfig.getWebViewClient();
      if (client != null && client.getAutofillHelper() != null) {
        client.getAutofillHelper().resetForNewPage();
        logger.log("PasswordAutofill state reset for new page");
      }
    }
  }

  private void log(String p0) {
    throw new UnsupportedOperationException();
  }
}