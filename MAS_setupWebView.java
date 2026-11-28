package com.my.rnbarsic;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.preference.PreferenceManager;
import android.content.pm.PackageManager;
import android.util.Log;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.os.Build;
import android.webkit.WebViewClient;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import android.webkit.JavascriptInterface;
import android.app.DownloadManager;
import android.net.Uri;
import android.os.Environment;
import java.io.File;
import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MAS_setupWebView {
  private WebView webView;
  private String www;
  private AppCompatActivity activity;
  private MAS_ChromeClient chromeClient;
  private MAS_GoogleAuthManager googleAuthManager;
  private MAS_myClient myClient;
  private ParserLogger setupLogger;
  private UnifiedJSInterface unifiedJsInterface;
  private Boolean cachedSlowNetwork = null;
  private boolean forceNormalMode = false;
  private CustomTabsOAuthManager customTabsOAuthManager;
  private static final String PREF_USER_SLOW_MODE = "user_slow_mode";
  private static final String PREF_USER_OVERRIDE = "user_override";
  private boolean userOverrideMode = false;
  private boolean userWantsSlowMode = false;
  private SmartNetworkOptimizer smartOptimizer;
  private PasswordAutofillHelper autofillHelper;
  private MAS_BlobUrlConverter blobConverter;
  private NetworkLocationManager networkLocationManager;

  private static final String GOOGLE_CLIENT_ID = "604391490012-fjur691l6ggck0nouqp2lvgq30p1lrq9.apps.googleusercontent.com";
  private WebViewInspector webViewInspector;

  private static final String SECURE_PREFS_NAME = "secure_prefs";
  private static final String TOKEN_EXPIRE_TIME = "token_expire";
  private static final long TOKEN_VALIDITY_MS = 24 * 60 * 60 * 1000;
  private static final String TOKEN_GOOGLE = "google";
  private static final String TOKEN_VK = "vk";
  private static final String TOKEN_OAUTH = "oauth";

  private MAS_FileDownloadManager downloadManager;

  public MAS_setupWebView(WebView webView, String www, AppCompatActivity activity) {
    this.webView = webView;
    this.www = www;
    this.activity = activity;
    this.setupLogger = new ParserLogger(activity, "SetupWebView");
    setupLogger.log("MAS_setupWebView created with URL: " + www);
    this.downloadManager = new MAS_FileDownloadManager(activity);
  }

  public void disableSlowNetworkMode() {
    setupLogger.log("disableSlowNetworkMode called - forcing normal mode");
    forceNormalMode = true;
    cachedSlowNetwork = null;
    if (smartOptimizer != null) {
      smartOptimizer.disableSmartMode();
    }
    applyWebSettings(webView.getSettings());
    if (webView != null) {
      webView.reload();
      setupLogger.log("WebView reloaded after disabling slow network mode");
    }
  }

  private void applyWebSettings(WebSettings settings) {
    boolean slowNetwork = isSlowNetwork();
    setupLogger.log("Applying WebSettings, slowNetwork=" + slowNetwork + ", forceNormalMode="
        + forceNormalMode);
    if (slowNetwork) {
      settings.setLoadsImagesAutomatically(false);
      settings.setCacheMode(WebSettings.LOAD_CACHE_ELSE_NETWORK);
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
        settings.setOffscreenPreRaster(false);
      }
      settings.setMediaPlaybackRequiresUserGesture(false);
      settings.setAllowFileAccess(true);
      settings.setAllowContentAccess(true);
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
      }
      settings.setLoadWithOverviewMode(false);
      setupLogger.log("Slow network mode enabled: images off, cache aggressive");
      if (smartOptimizer != null) {
        smartOptimizer.enableSmartMode();
      }
    } else {
      settings.setLoadsImagesAutomatically(true);
      settings.setCacheMode(WebSettings.LOAD_DEFAULT);
      settings.setLoadWithOverviewMode(true);
      if (smartOptimizer != null) {
        smartOptimizer.disableSmartMode();
      }
      setupLogger.log("Normal network mode: images on, default cache");
    }
  }

  private SharedPreferences getEncryptedSharedPreferences() {
    try {
      setupLogger.log("Creating EncryptedSharedPreferences with MasterKey");
      MasterKey masterKey = new MasterKey.Builder(activity)
          .setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build();
      return EncryptedSharedPreferences.create(activity, SECURE_PREFS_NAME, masterKey,
          EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
          EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM);
    } catch (GeneralSecurityException | IOException e) {
      setupLogger.logError("Failed to create encrypted preferences, falling back to normal", e);
      return PreferenceManager.getDefaultSharedPreferences(activity);
    }
  }

  private SharedPreferences getNormalPreferences() {
    return PreferenceManager.getDefaultSharedPreferences(activity);
  }

  private void saveTokenSecurely(String tokenType, String token, String email) {
    if (token == null || token.isEmpty()) {
      setupLogger.log("Cannot save null token for: " + tokenType);
      return;
    }
    try {
      SharedPreferences securePrefs = getEncryptedSharedPreferences();
      String tokenKey = tokenType + "_token";
      String emailKey = tokenType + "_email";
      String expireKey = tokenType + "_" + TOKEN_EXPIRE_TIME;

      SharedPreferences.Editor editor = securePrefs.edit();
      editor.putString(tokenKey, token);
      if (email != null && !email.isEmpty()) {
        editor.putString(emailKey, email);
      }
      editor.putLong(expireKey, System.currentTimeMillis() + TOKEN_VALIDITY_MS);
      editor.apply();

      setupLogger.log(
          "✅ Token saved securely for: " + tokenType + (email != null ? " (" + email + ")" : ""));
      saveTokenToCookies(tokenType, token);
    } catch (Exception e) {
      setupLogger.logError("Failed to save token securely for: " + tokenType, e);
    }
  }

  private void saveTokenToCookies(String tokenType, String token) {
    try {
      CookieManager cookieManager = CookieManager.getInstance();
      String domain;
      switch (tokenType) {
        case TOKEN_GOOGLE:
          domain = ".google.com";
          cookieManager.setCookie("https://accounts.google.com", "g_auth_token=" + token);
          cookieManager.setCookie("https://pinterest.com", "g_auth_token=" + token);
          cookieManager.setCookie("https://www.pinterest.com", "g_auth_token=" + token);
          domain = ".pinterest.com";
          break;
        case TOKEN_VK:
          domain = ".vk.com";
          cookieManager.setCookie("https://vk.com", "vk_token=" + token);
          cookieManager.setCookie("https://m.vk.com", "vk_token=" + token);
          cookieManager.setCookie("https://dzen.ru", "vk_token=" + token);
          domain = ".dzen.ru";
          break;
        case TOKEN_OAUTH:
        default:
          domain = ".yandex.ru";
          break;
      }
      cookieManager.setCookie("https://" + domain.substring(1), tokenType + "_token=" + token);
      cookieManager.flush();
      setupLogger.log("Token saved to cookies for: " + tokenType);
    } catch (Exception e) {
      setupLogger.logError("Failed to save token to cookies", e);
    }
  }

  private String getTokenSecurely(String tokenType) {
    try {
      SharedPreferences securePrefs = getEncryptedSharedPreferences();
      String tokenKey = tokenType + "_token";
      String expireKey = tokenType + "_" + TOKEN_EXPIRE_TIME;

      long expireTime = securePrefs.getLong(expireKey, 0);
      if (System.currentTimeMillis() > expireTime) {
        setupLogger.log("Token expired for: " + tokenType);
        securePrefs.edit().remove(tokenKey).remove(expireKey).apply();
        return null;
      }
      String token = securePrefs.getString(tokenKey, null);
      if (token != null) {
        setupLogger.log("Token retrieved for: " + tokenType + " (length: " + token.length() + ")");
      }
      return token;
    } catch (Exception e) {
      setupLogger.logError("Failed to get token securely for: " + tokenType, e);
      return null;
    }
  }

  private String getEmailSecurely(String tokenType) {
    try {
      SharedPreferences securePrefs = getEncryptedSharedPreferences();
      String emailKey = tokenType + "_email";
      return securePrefs.getString(emailKey, null);
    } catch (Exception e) {
      setupLogger.logError("Failed to get email for: " + tokenType, e);
      return null;
    }
  }

  public void clearAllTokens() {
    try {
      SharedPreferences securePrefs = getEncryptedSharedPreferences();
      SharedPreferences.Editor editor = securePrefs.edit();
      editor.clear();
      editor.apply();
      setupLogger.log("All tokens cleared");
      CookieManager.getInstance().removeAllCookies(null);
      CookieManager.getInstance().flush();
    } catch (Exception e) {
      setupLogger.logError("Failed to clear tokens", e);
    }
  }

  public boolean isUserAuthorized(String tokenType) {
    String token = getTokenSecurely(tokenType);
    boolean hasToken = token != null && !token.isEmpty();
    setupLogger.log("Authorization check for " + tokenType + ": " + hasToken);
    return hasToken;
  }

  public void startOptimalGoogleAuth() {
    setupLogger.log("startOptimalGoogleAuth: использование Custom Tabs без собственного client_id");
  }

  private boolean isTrustedDomainForAuth(String url) {
    if (url == null)
      return false;
    String lowerUrl = url.toLowerCase();
    return lowerUrl.contains("pinterest.com") || lowerUrl.contains("rutube.ru")
        || lowerUrl.contains("dzen.ru") || lowerUrl.contains("vk.com")
        || lowerUrl.contains("mail.ru") || lowerUrl.contains("yandex.ru");
  }

  private void startGoogleSignInFallbackIfAvailable() {
  }

  private void startGoogleSignInFallback() {
  }

  private void injectGoogleTokenToWebView(String idToken, String email, String displayName) {
  }

  public void setupWebView() {
    if (www != null && www.startsWith("file://")) {
      setupSimpleMode();
      return;
    }

    if (setupLogger != null) {
      setupLogger.log("setupWebView started (используем CustomTabsOAuthManager без client_id)");
    }

    if (webView == null) {
      if (setupLogger != null) {
        setupLogger.logError("WebView is null!", null);
      }
      return;
    }

    smartOptimizer = new SmartNetworkOptimizer(webView, activity);

    loadUserPreferences();
    applyWebSettings(webView.getSettings());

    WebSettings settings = webView.getSettings();
    settings.setDisplayZoomControls(false);
    settings.setSupportZoom(true);
    settings.setCacheMode(WebSettings.LOAD_DEFAULT);
    settings.setDomStorageEnabled(true);
    settings.setUseWideViewPort(true);
    settings.setJavaScriptEnabled(true);
    settings.setDatabaseEnabled(true);
    settings.setJavaScriptCanOpenWindowsAutomatically(true);
    settings.setAllowFileAccess(true);
    settings.setMediaPlaybackRequiresUserGesture(false);

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
      WebView.setWebContentsDebuggingEnabled(true);
      setupLogger.log("WebView remote debugging enabled");
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
      settings.setAllowFileAccessFromFileURLs(true);
      settings.setAllowUniversalAccessFromFileURLs(true);
    }
    settings.setAllowContentAccess(true);

    String vkToken = getTokenSecurely(TOKEN_VK);
    if (vkToken != null) {
      CookieManager.getInstance().setCookie("https://dzen.ru", "vk_token=" + vkToken);
      CookieManager.getInstance().setCookie("https://dzen.ru", "auth_provider=vk");
      CookieManager.getInstance().flush();
      if (setupLogger != null) {
        setupLogger.log("VK token loaded from secure storage");
      }
    }

    String chromeUserAgent = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 "
        + "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";
    settings.setUserAgentString(chromeUserAgent);
    if (setupLogger != null) {
      setupLogger.log("User-Agent set to: " + chromeUserAgent);
    }

    CookieManager.getInstance().setAcceptCookie(true);

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
      settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
      CookieManager.getInstance().flush();
      CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);
      if (setupLogger != null) {
        setupLogger.log("Mixed content mode set to ALWAYS_ALLOW");
      }
    }

    // Отключаем сохранение паролей в WebView (не блокирует системное автозаполнение)
    settings.setSavePassword(false);
    settings.setSaveFormData(false);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      settings.setSaveFormData(false);
    }
    setupLogger.log("WebView password saving disabled");

    settings.setDomStorageEnabled(true);
    settings.setDatabaseEnabled(true);
    if (setupLogger != null) {
      setupLogger.log("DOM storage and database enabled");
    }

    settings.setSupportMultipleWindows(true);
    if (setupLogger != null) {
      setupLogger.log("Multiple windows support enabled");
    }

    settings.setCacheMode(WebSettings.LOAD_DEFAULT);

    if (setupLogger != null) {
      setupLogger.log("Cache enabled");
    }

    settings.setBuiltInZoomControls(true);
    settings.setSupportMultipleWindows(false);
    webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);

    googleAuthManager = new MAS_GoogleAuthManager(activity, webView);
    googleAuthManager.addJavaScriptInterface();

    webView.requestFocus(View.FOCUS_DOWN);
    webView.setInitialScale(100);
    webView.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);

    clearAllWebViewData();

    // После инициализации WebView
    webView.post(() -> {
      String polyfill = "javascript:(function() {" + "    if (!navigator.mediaDevices) {"
          + "        navigator.mediaDevices = {};" + "    }"
          + "    if (!navigator.mediaDevices.getUserMedia) {"
          + "        navigator.mediaDevices.getUserMedia = function(constraints) {"
          + "            console.log('[Polyfill] getUserMedia called');"
          + "            return new Promise(function(resolve, reject) {"
          + "                if (navigator.webkitGetUserMedia) {"
          + "                    navigator.webkitGetUserMedia(constraints, resolve, reject);"
          + "                } else if (navigator.mozGetUserMedia) {"
          + "                    navigator.mozGetUserMedia(constraints, resolve, reject);"
          + "                } else {"
          + "                    reject(new Error('getUserMedia not supported'));"
          + "                }" + "            });" + "        };" + "    }"
          + "    console.log('[Polyfill] getUserMedia polyfill installed');" + "})();";
      webView.evaluateJavascript(polyfill, null);
    });

    setupLogger.log("Initializing CustomTabsOAuthManager (без собственного client_id)");
    customTabsOAuthManager = new CustomTabsOAuthManager(activity);
    customTabsOAuthManager.setCallback(new CustomTabsOAuthManager.OAuthCallback() {
      @Override
      public void onSuccess() {
        setupLogger.log("Custom Tabs auth completed (user likely logged in)");
        String returnUrl = customTabsOAuthManager.getPendingReturnUrl();
        if (returnUrl != null && !returnUrl.isEmpty()) {
          webView.post(() -> webView.loadUrl(returnUrl));
          customTabsOAuthManager.clearPendingReturnUrl();
        } else if (webView.getUrl() != null) {
          webView.post(webView::reload);
        }
        activity.runOnUiThread(
            () -> Toast.makeText(activity, "✅ Авторизация завершена", Toast.LENGTH_SHORT).show());
      }

      @Override
      public void onError(String error) {
        setupLogger.logError("Custom Tabs OAuth error: " + error, null);
        activity.runOnUiThread(
            () -> Toast.makeText(activity, "❌ Ошибка: " + error, Toast.LENGTH_LONG).show());
      }

      @Override
      public void onCancel() {
        setupLogger.log("Custom Tabs OAuth cancelled by user");
      }
    });

    myClient = new MAS_myClient(activity);
    myClient.setCustomTabsOAuthManager(customTabsOAuthManager);

    Set<String> initialDomains = new HashSet<>(
        Arrays.asList("seabell.com", "publish.saconsole.com", "ru.pinterest.com", "pinterest.com"));
    myClient.setProblematicDomains(initialDomains);
    setupLogger.log("Initial problematic domains set: " + initialDomains);

    myClient.setWebView(webView);

    if (www != null && !www.startsWith("file://")) {
      webViewInspector = new WebViewInspector(webView, activity);
      webViewInspector.addJavascriptInterface();
      webViewInspector.inject();
    }

    if (!www.startsWith("file://")) {
      unifiedJsInterface = new UnifiedJSInterface(webView, activity, googleAuthManager);
      webView.addJavascriptInterface(unifiedJsInterface, "Android");
    }

    unifiedJsInterface
        .setTrustedDomains(new String[] { "yandex.ru", "google.com", "mail.ru", "dzen.ru", "vk.com",
            "m.vk.com", "cloud.mail.ru", "my.mail.ru", "video.mail.ru", "localhost", "127.0.0.1",
            "publish.saconsole.com", "seabell.com", "rutube.ru", "auth.gid.ru", "oauth.yandex.ru",
            "pinterest.com", "www.pinterest.com", "accounts.google.com", "oauth2.googleapis.com" });

    // ========== JS-ИНТЕРФЕЙС ДЛЯ АВТОЗАПОЛНЕНИЯ (ФОКУС НА ПОЛЕ -> ПЛАВАЮЩАЯ КНОПКА) ==========
    webView.addJavascriptInterface(new Object() {
      @android.webkit.JavascriptInterface
      public void onFieldFocused(String jsonData) {
        setupLogger.log("JS: onFieldFocused called, data: " + jsonData);
        if (myClient != null) {
          PasswordAutofillHelper helper = myClient.getAutofillHelper();
          if (helper != null) {
            helper.onFieldFocused(jsonData);
            setupLogger.log("Field focus passed to PasswordAutofillHelper");
          } else {
            setupLogger.log("ERROR: PasswordAutofillHelper is null");
          }
        } else {
          setupLogger.log("ERROR: myClient is null");
        }
      }

      @android.webkit.JavascriptInterface
      public void onLoginSubmit(String jsonData) {
        setupLogger.log("JS: onLoginSubmit called, data: " + jsonData);
        if (myClient != null) {
          PasswordAutofillHelper helper = myClient.getAutofillHelper();
          if (helper != null) {
            helper.onLoginSubmit(jsonData);
            setupLogger.log("Login submit passed to PasswordAutofillHelper");
          } else {
            setupLogger.log("ERROR: PasswordAutofillHelper is null");
          }
        } else {
          setupLogger.log("ERROR: myClient is null");
        }
      }

      @android.webkit.JavascriptInterface
      public void onLoginDataDetected(String jsonData) {
        setupLogger.log("JS: onLoginDataDetected called, data: " + jsonData);
        if (myClient != null) {
          PasswordAutofillHelper helper = myClient.getAutofillHelper();
          if (helper != null) {
            helper.onLoginDataDetected(jsonData);
            setupLogger.log("Data passed to PasswordAutofillHelper");
          } else {
            setupLogger.log("ERROR: PasswordAutofillHelper is null");
          }
        } else {
          setupLogger.log("ERROR: myClient is null");
        }
      }

      @android.webkit.JavascriptInterface
      public void startGoogleAuth() {
        setupLogger
            .log("JS interface: startGoogleAuth called (no-op, handled by URL interception)");
      }

      @android.webkit.JavascriptInterface
      public void startPinterestAuth() {
        setupLogger.log("JS interface: startPinterestAuth called (no-op)");
      }
    }, "Android");

    webView.addJavascriptInterface(new Object() {
      @JavascriptInterface
      public void startGoogleAuth() {
        setupLogger
            .log("JS interface: startGoogleAuth called (no-op, handled by URL interception)");
      }

      @JavascriptInterface
      public void startPinterestAuth() {
        setupLogger.log("JS interface: startPinterestAuth called (no-op)");
      }
    }, "GoogleTokenReceiver");

    unifiedJsInterface.setOAuthTokenListener(null);

    unifiedJsInterface.setVkAuthListener(new UnifiedJSInterface.VkAuthListener() {
      @Override
      public void onVkTokenReceived(String token) {
        if (setupLogger != null)
          setupLogger.log("VK token received via listener");
        saveTokenSecurely(TOKEN_VK, token, "");
      }

      @Override
      public void onVkAuthError(String error) {
        if (setupLogger != null)
          setupLogger.logError("VK auth error: " + error, null);
      }
    });

    webView.addJavascriptInterface(unifiedJsInterface, "Android");
    unifiedJsInterface.injectUniversalInterceptorEarly();

    // ========== ИНЖЕКЦИЯ ДЕТЕКТОРА ФОРМ ==========
    webView.postDelayed(() -> {
      if (webView != null && !www.startsWith("file://")) {
        String jsFormDetector = "javascript:(function() {"
            + "if (window.__formDetectorInstalled) return;"
            + "window.__formDetectorInstalled = true;"
            + "console.log('[Password] Form detector installed');" + "function detectLoginData() {"
            + "    var loginField = null;" + "    var passField = null;"
            + "    var loginSelectors = ['input[type=\"email\"]', 'input[type=\"text\"]', 'input[name=\"login\"]', "
            + "'input[name=\"email\"]', 'input[name=\"username\"]', 'input[name=\"user\"]']; "
            + "    for (var i = 0; i < loginSelectors.length; i++) {"
            + "        var el = document.querySelector(loginSelectors[i]);"
            + "        if (el && el.value && el.value.length > 0) { loginField = el; break; }"
            + "    }"
            + "    var passSelectors = ['input[type=\"password\"]', 'input[name=\"password\"]'];"
            + "    for (var i = 0; i < passSelectors.length; i++) {"
            + "        var el = document.querySelector(passSelectors[i]);"
            + "        if (el && el.value && el.value.length > 0) { passField = el; break; }"
            + "    }" + "    if (loginField && passField) {"
            + "        var data = { login: loginField.value, password: passField.value };"
            + "        console.log('[Password] Detected login data for: ' + loginField.value);"
            + "        if (window.Android && window.Android.onLoginDataDetected) {"
            + "            window.Android.onLoginDataDetected(JSON.stringify(data));" + "        }"
            + "    }" + "}" + "setInterval(detectLoginData, 3000);" + "})();";
        webView.evaluateJavascript(jsFormDetector, null);
        setupLogger.log("Form detector injected");
      }
    }, 3000);

    if (myClient != null && !myClient.isReady()) {
      myClient.registerLauncher();
    }

    chromeClient = new MAS_ChromeClient(activity);
    chromeClient.setCustomTabsOAuthManager(customTabsOAuthManager);
    chromeClient.setUnifiedJsInterface(unifiedJsInterface);
    chromeClient.setMyClient(myClient);

    // 🆕 Добавляем установку NetworkLocationManager
    if (chromeClient != null && networkLocationManager != null) {
      chromeClient.setNetworkLocationManager(networkLocationManager);
      setupLogger.log("NetworkLocationManager set in ChromeClient");
    }

    webView.setWebChromeClient(chromeClient);
    webView.setWebViewClient(myClient);

    SpamBlockerManager spamManager = new SpamBlockerManager(activity);

    webView.addJavascriptInterface(new Object() {
      @android.webkit.JavascriptInterface
      public void onCameraSwitched(String facingMode) {
        setupLogger.log("Camera switched to: " + facingMode);
      }

      @android.webkit.JavascriptInterface
      public void onCameraList(String info) {
        setupLogger.log("Available cameras: " + info);
      }
    }, "Android");

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
      webView.evaluateJavascript(
          "if (document.documentElement) {"
              + "    document.documentElement.setAttribute('data-color-mode', 'dark');" + "}",
          null);
    }

    setupDownloadListener();

    loadContent();

    webView.postDelayed(() -> {
      if (unifiedJsInterface != null && webView != null) {
        injectPinterestAuthInterceptor();
      }
    }, 1000);

    if (setupLogger != null) {
      setupLogger.log("setupWebView COMPLETED successfully");
    }
  }

  /**
   * Сохраняет файл во внешнее хранилище через DownloadManager
   */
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

      DownloadManager dm = (DownloadManager) activity.getSystemService(Context.DOWNLOAD_SERVICE);
      if (dm != null) {
        dm.enqueue(request);
        Toast.makeText(activity, "📥 Загрузка начата в Downloads/" + categoryDir + "\n" + fileName,
            Toast.LENGTH_LONG).show();
      } else {
        Toast.makeText(activity, "❌ DownloadManager недоступен", Toast.LENGTH_SHORT).show();
      }
    } catch (Exception e) {
      setupLogger.logError("Error saving to external storage", e);
      Toast.makeText(activity, "❌ Ошибка: " + e.getMessage(), Toast.LENGTH_SHORT).show();
    }
  }

  /**
   * Внедряет подмену камеры при загрузке страницы Вызывается из onPageFinished
   */
  public void injectCameraReplacementOnPageLoad(WebView view, String url) {
    if (view == null)
      return;

    String jsCode = "javascript:(function() {"
        + "    console.log('[CameraReplacement] Early injection on page load');" + "    "
        + "    // Проверяем, есть ли уже активная подмена"
        + "    if (window.__cameraReplacementActive) {"
        + "        console.log('[CameraReplacement] Already active');" + "        return;" + "    }"
        + "    " + "    // Сохраняем оригинальный getUserMedia"
        + "    if (navigator.mediaDevices && navigator.mediaDevices.getUserMedia) {"
        + "        window.__originalGetUserMedia = navigator.mediaDevices.getUserMedia.bind(navigator.mediaDevices);"
        + "    }" + "    " + "    // Устанавливаем флаг, что подмена готова"
        + "    window.__cameraReplacementReady = true;" + "    "
        + "    console.log('[CameraReplacement] Early injection complete');" + "})();";

    view.evaluateJavascript(jsCode, null);
  }

  /**
   * Сохраняет файл во внутреннее хранилище приложения
   */
  private void saveFileToInternal(String url, String fileName, String mimeType) {
    new Thread(() -> {
      try {
        FileTypeHelper.FileCategory category = FileTypeHelper.getCategoryByMimeType(mimeType);
        String categoryDir = FileTypeHelper.getSaveDirectoryName(category);

        File internalDir = new File(activity.getFilesDir(), categoryDir);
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

        activity.runOnUiThread(() -> Toast.makeText(activity,
            "✅ Файл сохранён во внутреннее хранилище\n" + categoryDir + "/" + finalFileName,
            Toast.LENGTH_LONG).show());

      } catch (Exception e) {
        setupLogger.logError("Error saving to internal storage", e);
        activity.runOnUiThread(() -> Toast
            .makeText(activity, "❌ Ошибка: " + e.getMessage(), Toast.LENGTH_SHORT).show());
      }
    }).start();
  }

  /**
   * Показывает диалог выбора места сохранения для blob файла
   */
  private void showBlobSaveDialog(String fileName, String dataUrl, String mimeType) {
    activity.runOnUiThread(() -> {
      new AlertDialog.Builder(activity).setTitle("Сохранить файл: " + fileName)
          .setMessage("Выберите место сохранения:")
          .setPositiveButton("📱 Внутреннее", (dialog, which) -> {
            setupLogger.log("User chose internal storage for blob: " + fileName);

            FileTypeHelper.FileCategory category = FileTypeHelper.getCategoryByMimeType(mimeType);
            String categoryDir = FileTypeHelper.getSaveDirectoryName(category);

            File internalDir = new File(activity.getFilesDir(), categoryDir);
            if (!internalDir.exists()) {
              internalDir.mkdirs();
            }

            new Thread(() -> {
              try {
                String[] parts = dataUrl.split(",");
                if (parts.length != 2) {
                  activity.runOnUiThread(() -> Toast
                      .makeText(activity, "❌ Некорректный формат данных", Toast.LENGTH_SHORT)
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
                activity.runOnUiThread(() -> Toast.makeText(activity,
                    "✅ Файл сохранён во внутреннее хранилище\n" + categoryDir + "/" + finalFileName,
                    Toast.LENGTH_LONG).show());
              } catch (Exception e) {
                setupLogger.logError("Error saving blob to internal", e);
                activity.runOnUiThread(() -> Toast
                    .makeText(activity, "❌ Ошибка: " + e.getMessage(), Toast.LENGTH_SHORT).show());
              }
            }).start();
          }).setNegativeButton("📁 Внешняя память", (dialog, which) -> {
            setupLogger.log("User chose external storage for blob: " + fileName);
            boolean success = blobConverter.saveDataUrlToFile(dataUrl, fileName);
            if (success) {
              Toast.makeText(activity, "✅ Файл сохранён в Downloads/Barsic", Toast.LENGTH_LONG)
                  .show();
            } else {
              Toast.makeText(activity, "❌ Ошибка сохранения", Toast.LENGTH_SHORT).show();
            }
          }).setNeutralButton("Отмена", (dialog, which) -> {
            setupLogger.log("User cancelled blob save: " + fileName);
          }).show();
    });
  }

  private void setupDownloadListener() {
    setupLogger.log("Setting up DownloadListener with MAS_BlobUrlConverter");

    // Инициализируем конвертер для blob URL
    blobConverter = new MAS_BlobUrlConverter(activity, "Barsic");
    blobConverter.setOnBlobConversionListener(new MAS_BlobUrlConverter.OnBlobConversionListener() {
      @Override
      public void onBlobConvertedToDataUrl(String dataUrl, String mimeType) {
        String fileName = blobConverter.generateFileName(mimeType);
        setupLogger
            .log("Blob converted successfully, mimeType: " + mimeType + ", fileName: " + fileName);
        showBlobSaveDialog(fileName, dataUrl, mimeType);
      }

      @Override
      public void onConversionError(String errorMessage) {
        setupLogger.logError("Blob conversion error: " + errorMessage, null);
        activity.runOnUiThread(() -> Toast
            .makeText(activity, "❌ Ошибка конвертации: " + errorMessage, Toast.LENGTH_LONG).show());
      }

      @Override
      public void onProgressUpdate(int percent) {
        setupLogger.log("Blob conversion progress: " + percent + "%");
      }
    });

    // Регистрируем JavaScript интерфейс для обратного вызова
    webView.addJavascriptInterface(blobConverter, "AndroidBridge");

    webView.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> {
      if (url == null || url.isEmpty()) {
        setupLogger.log("Download URL is null or empty");
        return;
      }

      setupLogger.log("Download requested: " + redactUrl(url));

      // ===== ПРОПУСКАЕМ OAuth URL =====
      if (url.contains("accounts.google.com") || url.contains("oauth2.googleapis.com")
          || url.contains("googleapis.com/oauth") || url.contains("gsi/transform")) {
        setupLogger.log("Skipping OAuth URL: " + redactUrl(url));
        return;
      }

      // ===== ПРОПУСКАЕМ ЛОКАЛЬНЫЕ ФАЙЛЫ =====
      if (url.startsWith("file://")) {
        setupLogger.log("Skipping local file download");
        return;
      }

      // ===== ОБРАБОТКА BLOB URL =====
      if (url.startsWith("blob:")) {
        setupLogger.log("Blob URL detected: " + redactUrl(url));
        activity.runOnUiThread(
            () -> Toast.makeText(activity, "🔄 Конвертация blob...", Toast.LENGTH_SHORT).show());
        blobConverter.convertBlobToDataUrl(webView, url);
        return;
      }

      // ===== ОБРАБОТКА URL_SHORTCUT =====
      if (url.startsWith("URL_SHORTCUT:")) {
        String originalUrl = url.substring("URL_SHORTCUT:".length());
        if (originalUrl != null && !originalUrl.isEmpty()) {
          String fileName = "link_" + System.currentTimeMillis();
          setupLogger.log("URL shortcut detected, saving as shortcut");
          downloadManager.saveUrlShortcut(originalUrl, fileName,
              MAS_FileDownloadManager.StorageType.EXTERNAL);
        }
        return;
      }

      // ===== ИЗВЛЕКАЕМ ИМЯ ФАЙЛА =====
      String fileName = extractFileName(contentDisposition, url, mimeType);
      setupLogger.log("Extracted file name: " + fileName);

      // ===== ПОКАЗЫВАЕМ ДИАЛОГ ВЫБОРА МЕСТА =====
      activity.runOnUiThread(() -> {
        new AlertDialog.Builder(activity).setTitle("Сохранить файл")
            .setMessage("Сохранить \"" + fileName + "\"?\n\nВыберите место сохранения:")
            .setPositiveButton("📱 Внутреннее", (dialog, which) -> {
              setupLogger.log("User chose internal storage for: " + fileName);
              saveFileToInternal(url, fileName, mimeType);
            }).setNegativeButton("📁 Внешняя память", (dialog, which) -> {
              setupLogger.log("User chose external storage for: " + fileName);
              saveFileToExternal(url, fileName, mimeType, userAgent);
            }).setNeutralButton("Отмена", (dialog, which) -> {
              setupLogger.log("User cancelled download: " + fileName);
            }).show();
      });
    });

    setupLogger.log("DownloadListener set up successfully with blob support");
  }

  /**
   * Извлекает имя файла из Content-Disposition или URL
   */
  private String extractFileName(String contentDisposition, String url, String mimeType) {
    String fileName = null;

    if (contentDisposition != null && !contentDisposition.isEmpty()) {
      // Пробуем filename*= (RFC 5987)
      java.util.regex.Pattern pattern = java.util.regex.Pattern
          .compile("filename\\*=(?:UTF-8'')?([^;]+)", java.util.regex.Pattern.CASE_INSENSITIVE);
      java.util.regex.Matcher matcher = pattern.matcher(contentDisposition);
      if (matcher.find()) {
        try {
          fileName = java.net.URLDecoder.decode(matcher.group(1), "UTF-8");
        } catch (Exception ignored) {
        }
      }
      // Пробуем filename=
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

  /**
   * Экранирует URL для логирования (скрывает чувствительные данные)
   */
  private String redactUrl(String url) {
    if (url == null)
      return null;
    return url.replaceAll("token=[^&]+", "token=***")
        .replaceAll("access_token=[^&]+", "access_token=***")
        .replaceAll("id_token=[^&]+", "id_token=***").replaceAll("code=[^&]+", "code=***");
  }

  private void injectPinterestAuthInterceptor() {
    if (webView == null)
      return;
    setupLogger.log("injectPinterestAuthInterceptor: injecting Pinterest auth interceptor");
    String jsCode = "javascript:(function() {" + "if (window.__pinterestInterceptor) return;"
        + "window.__pinterestInterceptor = true;"
        + "console.log('[Pinterest] Injecting auth interceptor');" + "})();";
    webView.evaluateJavascript(jsCode, null);
    setupLogger.log("injectPinterestAuthInterceptor: JavaScript injected");
  }

  private void setupSimpleMode() {
    WebSettings settings = webView.getSettings();
    settings.setJavaScriptEnabled(true);
    settings.setDomStorageEnabled(true);
    webView.setWebViewClient(new WebViewClient());
    webView.loadUrl(www);
  }

  private void clearAllWebViewData() {
    if (webView == null)
      return;
    webView.clearCache(true);
    webView.clearHistory();
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
      webView.evaluateJavascript("try {" + "    window.localStorage.clear(); "
          + "    window.sessionStorage.clear(); " + "} catch(e) {}", null);
    }
    setupLogger.log("All WebView data cleared");
  }

  private void loadUserPreferences() {
    SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
    userOverrideMode = prefs.getBoolean(PREF_USER_OVERRIDE, false);
    userWantsSlowMode = prefs.getBoolean(PREF_USER_SLOW_MODE, false);
    setupLogger.log(
        "User preferences loaded: override=" + userOverrideMode + ", slow=" + userWantsSlowMode);
  }

  public void setUserMode(boolean slowMode) {
    this.userOverrideMode = true;
    this.userWantsSlowMode = slowMode;
    SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
    prefs.edit().putBoolean(PREF_USER_OVERRIDE, true).putBoolean(PREF_USER_SLOW_MODE, slowMode)
        .apply();
    applyWebSettings(webView.getSettings());
    webView.reload();
    setupLogger.log("User set mode: " + (slowMode ? "SLOW (economy)" : "FAST (normal)"));
  }

  public void resetToAutoMode() {
    userOverrideMode = false;
    SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
    prefs.edit().putBoolean(PREF_USER_OVERRIDE, false).apply();
    applyWebSettings(webView.getSettings());
    webView.reload();
    setupLogger.log("Reset to auto network mode");
  }

  public boolean isSlowModeActive() {
    return isSlowNetwork();
  }

  private boolean isSlowNetwork() {
    if (forceNormalMode) {
      setupLogger.log("isSlowNetwork: forced normal mode, returning false");
      return false;
    }
    if (userOverrideMode) {
      setupLogger.log("isSlowNetwork: user override mode = " + userWantsSlowMode);
      return userWantsSlowMode;
    }
    if (cachedSlowNetwork != null) {
      return cachedSlowNetwork;
    }

    ConnectivityManager cm = (ConnectivityManager) activity
        .getSystemService(Context.CONNECTIVITY_SERVICE);
    if (cm == null) {
      cachedSlowNetwork = false;
      return false;
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      Network network = cm.getActiveNetwork();
      if (network == null) {
        cachedSlowNetwork = false;
        return false;
      }

      NetworkCapabilities capabilities = cm.getNetworkCapabilities(network);
      if (capabilities == null) {
        cachedSlowNetwork = false;
        return false;
      }

      boolean isCellular = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
      boolean isMetered = !capabilities
          .hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);

      cachedSlowNetwork = isCellular || isMetered;
      return cachedSlowNetwork;
    } else {
      @SuppressWarnings("deprecation")
      NetworkInfo activeNetwork = cm.getActiveNetworkInfo();
      if (activeNetwork == null) {
        cachedSlowNetwork = false;
        return false;
      }
      cachedSlowNetwork = activeNetwork.getType() == ConnectivityManager.TYPE_MOBILE;
      return cachedSlowNetwork;
    }
  }

  private void loadContent() {
    if (www != null && !www.isEmpty()) {
      setupLogger.log("Loading URL: " + www);
      if (!www.startsWith("https://") && !www.startsWith("file://")) {
        setupLogger.log("WARNING: URL is not HTTPS! getUserMedia may be blocked.");
      }
      webView.loadUrl(www);
    } else {
      setupLogger.logError("URL is null or empty", null);
    }
  }

  private void showErrorDialog(String message) {
    if (activity != null && !activity.isFinishing()) {
      AlertDialog.Builder builder = new AlertDialog.Builder(activity);
      builder.setMessage(message).setPositiveButton("ОК", (dialog, which) -> dialog.dismiss())
          .setCancelable(true).show();
    }
  }

  public void onDestroy() {
    if (webView != null) {
      webView.stopLoading();
      webView.clearCache(true);
      webView.clearHistory();
      webView.destroy();
    }
    if (unifiedJsInterface != null) {
      unifiedJsInterface.cleanup();
    }
    if (setupLogger != null) {
      setupLogger.close();
    }
    if (customTabsOAuthManager != null) {
      customTabsOAuthManager.destroy();
    }
    if (smartOptimizer != null) {
      smartOptimizer.disableSmartMode();
    }
    if (downloadManager != null) {
      downloadManager.cleanup();
      downloadManager = null;
    }
  }

  public MAS_GoogleAuthManager getGoogleAuthManager() {
    return googleAuthManager;
  }

  public CustomTabsOAuthManager getCustomTabsOAuthManager() {
    return customTabsOAuthManager;
  }

  public void handleGoogleAuthResult(int requestCode, int resultCode, Intent data) {
  }

  public WebView getWebView() {
    return webView;
  }

  public MAS_myClient getWebViewClient() {
    return myClient;
  }

  public void reload() {
    if (webView != null) {
      webView.reload();
      setupLogger.log("WebView reloaded");
    }
  }

  public boolean canGoBack() {
    return webView != null && webView.canGoBack();
  }

  public void goBack() {
    if (webView != null && webView.canGoBack()) {
      webView.goBack();
      setupLogger.log("WebView go back");
    }
  }

  public void onResume() {
    if (webView != null && webView.getUrl() != null && webView.getUrl().contains("signup")) {
      // страница регистрации – можно восстановить данные
    }
    if (webView != null) {
      webView.onResume();
      webView.resumeTimers();
    }
  }

  public void onPause() {
    if (webView != null) {
      webView.onPause();
      webView.pauseTimers();
    }
  }

  public void setNetworkLocationManager(NetworkLocationManager manager) {
    this.networkLocationManager = manager;
    setupLogger.log("NetworkLocationManager set in SetupWebView");
    if (chromeClient != null) {
      chromeClient.setNetworkLocationManager(manager);
      setupLogger.log("NetworkLocationManager also set in ChromeClient");
    }
  }

  public MAS_ChromeClient getChromeClient() {
    return chromeClient;
  }
}