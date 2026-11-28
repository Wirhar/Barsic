package com.my.rnbarsic;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.graphics.Bitmap;
import android.util.Log;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import android.webkit.JavascriptInterface;

import java.io.File;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public class MAS_myClient extends WebViewClient {

  private static final String LOG_TAG = "MAS_myClient";
  private final AppCompatActivity activity;
  private ParserLogger logger;

  private ValueCallback<Uri[]> filePathCallback;
  private String cameraPhotoPath;
  private ActivityResultLauncher<Intent> fileChooserLauncher;
  private boolean isLauncherRegistered = false;
  private View mCustomView;
  private WebView mWebView;
  private boolean isLoadingNewUrl = false;
  private String currentLoadingUrl = null;
  private CustomTabsOAuthManager customTabsOAuthManager;
  private String lastSavedUrl = null;
  private long lastSaveTime = 0;
  private static final long SAVE_DEBOUNCE_MS = 1000;

  // ========== ПОЛЕ АВТОЗАПОЛНЕНИЯ ==========
  public PasswordAutofillHelper autofillHelper;

  // ========== ПОЛЯ ДЛЯ СОХРАНЕНИЯ ПАРОЛЕЙ ==========
  private String pendingLoginUrl = null;
  private String pendingLoginData = null;
  private boolean isProcessingLoginSuccess = false;
  private static final Set<String> LOGIN_SUCCESS_URLS = new HashSet<>(
      Arrays.asList("/account", "/profile", "/dashboard", "/home", "/feed", "/cabinet", "/lk",
          "/user", "/me", "/login/success", "/auth/success"));

  private static final Set<String> SENSITIVE_PARAMS = new HashSet<>(
      Arrays.asList("token", "auth", "session", "api_key", "access_token", "id_token",
          "refresh_token", "password", "secret", "credential", "oauth_token"));

  private Set<String> problematicDomains = new HashSet<>();
  private Set<String> switchedDomains = new HashSet<>();

  public MAS_myClient(AppCompatActivity activity) {
    this.activity = activity;
    initLogger();
    logger.log("MAS_myClient initialized (перехват OAuth URL -> Custom Tabs)");

    this.autofillHelper = new PasswordAutofillHelper(activity, null);
    logger.log("PasswordAutofillHelper initialized in myClient");
  }

  public PasswordAutofillHelper getAutofillHelper() {
    return autofillHelper;
  }

  public void setWebView(WebView webView) {
    this.mWebView = webView;
    if (autofillHelper != null) {
      autofillHelper.setWebView(webView);
      if (webView != null) {
        autofillHelper.setCurrentPageUrl(webView.getUrl());
      }
    }
  }

  public void setCustomTabsOAuthManager(CustomTabsOAuthManager manager) {
    this.customTabsOAuthManager = manager;
    logger.log("CustomTabsOAuthManager set in myClient");
  }

  public void setProblematicDomains(Set<String> domains) {
    if (domains != null) {
      this.problematicDomains = domains;
      logger.log("Initial problematic domains set: " + problematicDomains);
    }
  }

  public void addProblematicDomain(String domain) {
    if (domain != null && !domain.isEmpty() && !problematicDomains.contains(domain)) {
      problematicDomains.add(domain);
      logger.log("Dynamically added problematic domain: " + domain);
    }
  }

  public Set<String> getProblematicDomains() {
    return problematicDomains;
  }

  private void initLogger() {
    try {
      logger = new ParserLogger(activity, LOG_TAG);
      logger.log("WebViewClient logger initialized");
    } catch (Exception e) {
      Log.e(LOG_TAG, "Failed to init logger", e);
    }
  }

  private void log(String message) {
    if (logger != null)
      logger.log(message);
    else
      Log.d(LOG_TAG, message);
  }

  private void logError(String message, Throwable e) {
    if (logger != null)
      logger.logError(message, e);
    else
      Log.e(LOG_TAG, message, e);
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

  public boolean isReady() {
    return isLauncherRegistered && fileChooserLauncher != null;
  }

  private void handleFileChooserResult(ActivityResult result) {
    log("handleFileChooserResult: filePathCallback=" + (filePathCallback != null));
    if (filePathCallback == null)
      return;
    if (result.getResultCode() == Activity.RESULT_OK) {
      Intent data = result.getData();
      Uri[] results = null;
      if (data != null) {
        String dataString = data.getDataString();
        ClipData clipData = data.getClipData();
        if (clipData != null) {
          results = new Uri[clipData.getItemCount()];
          for (int i = 0; i < clipData.getItemCount(); i++)
            results[i] = clipData.getItemAt(i).getUri();
        } else if (dataString != null) {
          results = new Uri[] { Uri.parse(dataString) };
        }
      }
      if ((results == null || results.length == 0) && cameraPhotoPath != null) {
        File cameraFile = new File(cameraPhotoPath);
        if (cameraFile.exists()) {
          results = new Uri[] {
              FileProvider.getUriForFile(activity, "com.my.rnbarsic.fileprovider", cameraFile) };
        }
      }
      filePathCallback.onReceiveValue(results);
    } else {
      filePathCallback.onReceiveValue(null);
    }
    filePathCallback = null;
    cameraPhotoPath = null;
  }

  @Override
  public boolean shouldOverrideUrlLoading(WebView view, String url) {
    log("shouldOverrideUrlLoading: " + redactUrl(url));

    // ===== BLOB URL =====
    if (url != null && url.startsWith("blob:")) {
      log("Blob URL detected in shouldOverrideUrlLoading: " + url);
      // Пытаемся обработать blob через downloadManager
      // или через специальный обработчик
      return false; // Разрешаем WebView обработать
    }

    if (isLoginSuccessUrl(url)) {
      log("Login success URL detected: " + url);
      pendingLoginUrl = url;
      if (autofillHelper != null) {
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
          if (mWebView != null) {
            autofillHelper.checkForLoginForm(mWebView.getUrl());
          }
        }, 1500);
      }
      return false;
    }

    if (isGoogleOAuthRequest(url)) {
      String currentDomain = getDomain(view.getUrl());
      if (url.contains("gsi") || url.contains("fedcm") || url.contains("client.js")
          || url.contains("/gsi/")) {
        addProblematicDomain(currentDomain);
        log("GIS detected for domain " + currentDomain + ", added to problematic list");
      }

      if (problematicDomains.contains(currentDomain)) {
        if (switchedDomains.contains(currentDomain)) {
          log("Domain " + currentDomain + " already switched, letting WebView load");
          return false;
        }
        log("Google OAuth on problematic domain (" + currentDomain + "), launching Custom Tabs");
        if (customTabsOAuthManager != null && !customTabsOAuthManager.isAuthInProgress()) {
          switchedDomains.add(currentDomain);
          customTabsOAuthManager.startAuth(url, view.getUrl());
          return true;
        } else {
          log("CustomTabsOAuthManager not available or auth in progress, loading in WebView");
          return false;
        }
      } else {
        log("Google OAuth on non-problematic domain, loading in WebView");
        return false;
      }
    }

    return super.shouldOverrideUrlLoading(view, url);
  }

  private boolean isLoginSuccessUrl(String url) {
    if (url == null)
      return false;
    String lower = url.toLowerCase();
    for (String pattern : LOGIN_SUCCESS_URLS) {
      if (lower.contains(pattern)) {
        return true;
      }
    }
    if (lower.contains("session") || lower.contains("token")
        || lower.contains("auth") && lower.contains("success")) {
      return true;
    }
    return false;
  }

  private boolean isGoogleOAuthRequest(String url) {
    if (url == null)
      return false;
    String lowerUrl = url.toLowerCase();
    if (!lowerUrl.contains("accounts.google.com"))
      return false;
    return lowerUrl.contains("oauth") || lowerUrl.contains("/gsi/")
        || lowerUrl.contains("client_id") || lowerUrl.contains("redirect_uri")
        || lowerUrl.contains("id_token") || lowerUrl.contains("access_token")
        || lowerUrl.contains("fedcm") || lowerUrl.contains("client.js");
  }

  private String getDomain(String url) {
    if (url == null)
      return "";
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

  @Override
  public void onPageStarted(WebView view, String url, Bitmap favicon) {
    if (view == null) {
      log("WARNING: view is null in onPageStarted!");
      return;
    }
    this.mWebView = view;
    if (autofillHelper != null) {
      autofillHelper.setWebView(view);
      autofillHelper.setCurrentPageUrl(url);
    }
    if (!url.equals(currentLoadingUrl)) {
      isLoadingNewUrl = true;
      currentLoadingUrl = url;
      log("Page started: " + redactUrl(url));
    }
    super.onPageStarted(view, url, favicon);
  }

  @Override
  public void onPageFinished(WebView view, String url) {
    super.onPageFinished(view, url);
    log("onPageFinished: " + redactUrl(url));

    // ===== АНТИСПАМ-ИНЪЕКЦИЯ =====
    // Запускаем через короткую задержку, чтобы DOM успел построиться.
    if (view != null && url != null && !url.startsWith("about:") && !url.startsWith("chrome://")
        && !url.startsWith("file://")) {
      view.postDelayed(() -> {
        try {
          // Получаем ChromeClient текущего WebView и просим инжектнуть
          if (view.getWebChromeClient() instanceof MAS_ChromeClient) {
            ((MAS_ChromeClient) view.getWebChromeClient()).injectAntiSpamOnPage(view, url);
          }
        } catch (Exception e) {
          logError("Failed to trigger anti-spam injection", e);
        }
      }, 300);
    }

    // ========== ПРОВЕРКА НА ФОРМУ ВХОДА ==========
    if (url != null && !url.startsWith("file://") && !url.contains("accounts.google.com")
        && !url.contains("oauth2.googleapis.com") && !url.contains("gsi/transform")
        && !url.contains(".js") && !url.contains(".css") && !url.contains(".png")
        && !url.contains(".jpg") && !url.contains(".svg")) {

      boolean isLoginPage = isLoginFormPage(url);

      if (isLoginPage && autofillHelper != null) {
        log("Login form page detected, loading passwords into cache: " + url);
        autofillHelper.setWebView(view);
        autofillHelper.setCurrentPageUrl(url);
        autofillHelper.checkForLoginForm(url);
      } else {
        log("Not a login page, skipping autofill check: " + url);
      }
    } else {
      log("Skipping autofill check for URL (OAuth or resource): " + url);
    }

    // ========== ПРОВЕРКА НА СТРАНИЦУ УСПЕШНОГО ВХОДА ==========
    if (url != null && !url.startsWith("file://") && isLoginSuccessUrl(url)) {
      log("Login success page detected: " + url);
      if (pendingLoginData != null && pendingLoginUrl != null) {
        log("Saving password for " + pendingLoginUrl);
        if (autofillHelper != null) {
          autofillHelper.onLoginDataDetected(pendingLoginData);
          pendingLoginData = null;
          pendingLoginUrl = null;
        }
      }
    }

    // ========== СОХРАНЕНИЕ В ИСТОРИЮ ==========
    if (url != null && !url.equals(lastSavedUrl)
        && System.currentTimeMillis() - lastSaveTime > SAVE_DEBOUNCE_MS) {
      String title = view.getTitle();
      if (title == null || title.isEmpty())
        title = url;
      HistoryManager.getInstance(activity).addHistoryItem(title, url, null);
      lastSavedUrl = url;
      lastSaveTime = System.currentTimeMillis();
      if (logger != null)
        logger.log("Saved to history: " + url);
    }

    // ========== ОБРАБОТКА GIS ==========
    if (url != null && url.contains("gsi/transform")) {
      String extractJs = "javascript:(function() {" + "function tryGetToken() {"
          + "    var token = null;" + "    var hash = window.location.hash;"
          + "    if (hash && hash.indexOf('id_token') !== -1) {"
          + "        var match = hash.match(/id_token=([^&]+)/);"
          + "        if (match) token = decodeURIComponent(match[1]);" + "    }"
          + "    if (!token) token = localStorage.getItem('id_token') || sessionStorage.getItem('id_token');"
          + "    if (token) {" + "        console.log('Token found, sending to Android');"
          + "        if (window.Android && window.Android.onTokenReceived) {"
          + "            window.Android.onTokenReceived(token, '', '');" + "        }"
          + "        setTimeout(function() { window.close(); }, 100);" + "    } else {"
          + "        setTimeout(tryGetToken, 500);" + "    }" + "}" + "tryGetToken();" + "})();";
      view.evaluateJavascript(extractJs, null);
    }

    isProcessingLoginSuccess = false;
  }

  private boolean isLoginFormPage(String url) {
    if (url == null)
      return false;
    String lower = url.toLowerCase();
    return lower.contains("/login") || lower.contains("/signin") || lower.contains("/sign-in")
        || lower.contains("/auth") || lower.contains("/oauth") || lower.contains("/register")
        || lower.contains("/sign-up") || lower.contains("/signup") || lower.contains("/account")
        || lower.contains("/profile") || lower.contains("/cabinet") || lower.contains("/lk");
  }

  @Override
  public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      String url = request.getUrl().toString();
      int errorCode = error.getErrorCode();
      logError("WebView error: " + errorCode + " - " + error.getDescription(), null);
    } else {
      super.onReceivedError(view, request, error);
    }
  }

  private String redactUrl(String url) {
    if (url == null)
      return null;
    String result = url;
    for (String param : SENSITIVE_PARAMS) {
      result = result.replaceAll("(?i)" + param + "=[^&]*", param + "=***");
    }
    return result;
  }

  public void cancelCurrentLoading() {
    isLoadingNewUrl = false;
    currentLoadingUrl = null;
  }

  @JavascriptInterface
  public void logDebug(String message) {
    if (logger != null) {
      logger.log(message);
    } else {
      Log.d(LOG_TAG, message);
    }
  }
}