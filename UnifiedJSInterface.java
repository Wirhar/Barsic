package com.my.rnbarsic;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Looper;
import android.os.Handler;
import android.util.Log;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.Toast;

import libcore.util.NonNull;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class UnifiedJSInterface {
  private static final String TAG = "UnifiedJSInterface";
  private final WebView webView;
  private final Context context;
  private final MAS_GoogleAuthManager googleAuthManager;
  private OAuthTokenListener oAuthTokenListener;
  private VkAuthListener vkAuthListener;
  private String[] trustedDomains = { "yandex.ru", "google.com", "mail.ru", "dzen.ru", "vk.com",
      "m.vk.com", "cloud.mail.ru", "my.mail.ru", "video.mail.ru", "localhost", "127.0.0.1",
      "publish.saconsole.com", "seabell.com", "accounts.google.com", "oauth2.googleapis.com",
      "gstatic.com" };
  private ParserLogger logger;

  // Ссылка на попап-окно (если этот интерфейс добавлен в попап)
  private WebView popupWebView;
  private MAS_ChromeClient chromeClient;

  // ========== ВОССТАНОВЛЕННЫЕ ПОЛЯ ==========
  private CustomTabsOAuthManager customTabsOAuthManager;
  private BlobConversionListener blobConversionListener;

  public interface OAuthTokenListener {
    void onTokenReceived(String token, String email, String displayName);

    void onTokenError(String error);
  }

  public interface VkAuthListener {
    void onVkTokenReceived(String token);

    void onVkAuthError(String error);
  }

  // ========== ВОССТАНОВЛЕННЫЙ ИНТЕРФЕЙС ==========
  public interface BlobConversionListener {
    void onBlobConverted(String dataUrl, String mimeType);

    void onBlobError(String error);

    void onProgressUpdate(int percent);
  }

  public UnifiedJSInterface(WebView webView, Context context) {
    this.webView = webView;
    this.context = context.getApplicationContext();
    this.googleAuthManager = null;
    this.logger = new ParserLogger(context, TAG);
    logger.log("UnifiedJSInterface created");
  }

  public UnifiedJSInterface(WebView webView, Context context, MAS_GoogleAuthManager authManager) {
    this.webView = webView;
    this.context = context.getApplicationContext();
    this.googleAuthManager = authManager;
    this.logger = new ParserLogger(context, TAG);
    logger.log("UnifiedJSInterface created with GoogleAuthManager");
  }

  public void setTrustedDomains(String[] domains) {
    if (domains != null && domains.length > 0) {
      this.trustedDomains = domains;
      logger.log("Trusted domains updated: " + String.join(", ", domains));
    }
  }

  public void setOAuthTokenListener(OAuthTokenListener listener) {
    this.oAuthTokenListener = listener;
  }

  public void setVkAuthListener(VkAuthListener listener) {
    this.vkAuthListener = listener;
  }

  // ========== ВОССТАНОВЛЕННЫЕ МЕТОДЫ ==========
  public void setCustomTabsOAuthManager(CustomTabsOAuthManager manager) {
    this.customTabsOAuthManager = manager;
    logger.log("CustomTabsOAuthManager set in UnifiedJSInterface");
  }

  public void setBlobConversionListener(BlobConversionListener listener) {
    this.blobConversionListener = listener;
    logger.log("BlobConversionListener set in UnifiedJSInterface");
  }

  /**
   * Устанавливает ссылку на попап-окно для последующего закрытия при получении токена.
   */
  public void setPopupWebView(WebView popup, MAS_ChromeClient client) {
    this.popupWebView = popup;
    this.chromeClient = client;
    logger.log("Popup WebView registered");
  }

  private boolean isOriginAllowed() {
    String currentUrl = webView.getUrl();
    if (currentUrl == null || currentUrl.isEmpty())
      return false;
    if (currentUrl.startsWith("file://") || currentUrl.equals("about:blank"))
      return true;
    try {
      Uri uri = Uri.parse(currentUrl);
      String host = uri.getHost();
      if (host == null)
        return false;
      for (String domain : trustedDomains)
        if (host.equals(domain) || host.endsWith("." + domain))
          return true;
      return "https".equals(uri.getScheme());
    } catch (Exception e) {
      return false;
    }
  }

  private String escapeJsString(String str) {
    if (str == null)
      return "";
    return str.replace("\\", "\\\\").replace("'", "\\'").replace("\"", "\\\"").replace("\n", "\\n")
        .replace("\r", "\\r");
  }

  @JavascriptInterface
  public void signInWithGoogle() {
    if (!isOriginAllowed()) {
      if (oAuthTokenListener != null)
        oAuthTokenListener.onTokenError("Access denied");
      return;
    }
    if (googleAuthManager == null) {
      if (oAuthTokenListener != null)
        oAuthTokenListener.onTokenError("Google Auth not configured");
      return;
    }
    googleAuthManager.startGoogleSignIn();
  }

  @JavascriptInterface
  public void signOutFromGoogle() {
    if (isOriginAllowed() && googleAuthManager != null)
      googleAuthManager.signOutFromGoogle();
  }

  @JavascriptInterface
  public String getCurrentEmail() {
    return (isOriginAllowed() && googleAuthManager != null && googleAuthManager.isSignedIn())
        ? googleAuthManager.getCurrentUserEmail()
        : "";
  }

  @JavascriptInterface
  public boolean isGoogleSignedIn() {
    return isOriginAllowed() && googleAuthManager != null && googleAuthManager.isSignedIn();
  }

  @JavascriptInterface
  public void onTokenReceived(String token, String email, String displayName) {
    if (!isOriginAllowed())
      return;

    String url = webView.getUrl();
    if (url != null && url.startsWith("file://")) {
      logger.log("Skipping token injection for local file");
      return;
    }

    if (token == null || token.isEmpty()) {
      if (oAuthTokenListener != null)
        oAuthTokenListener.onTokenError("Empty token");
      return;
    }

    showToast("✅ Авторизация выполнена");

    // Если этот интерфейс принадлежит попапу – закрываем попап и передаём токен в основной WebView
    if (popupWebView != null && chromeClient != null) {
      logger.log("Token received in popup, closing popup and injecting into main WebView");
      if (googleAuthManager != null) {
        googleAuthManager.injectAuthResultToWebView(token, email, displayName);
      } else if (webView != null) {
        injectTokenToWebView(token, email, displayName);
      }
      chromeClient.closePopupWebView(popupWebView);
      popupWebView = null;
      chromeClient = null;
    } else {
      injectTokenToWebView(token, email, displayName);
      if (oAuthTokenListener != null)
        oAuthTokenListener.onTokenReceived(token, email, displayName);
    }
  }

  @JavascriptInterface
  public void onTokenReceivedRaw(String responseText) {
    if (!isOriginAllowed())
      return;
    if (responseText == null || responseText.isEmpty()) {
      if (oAuthTokenListener != null)
        oAuthTokenListener.onTokenError("Empty response");
      return;
    }
    String token = extractTokenFromJson(responseText);
    if (token != null)
      onTokenReceived(token, extractEmailFromJson(responseText),
          extractDisplayNameFromJson(responseText));
    else if (oAuthTokenListener != null)
      oAuthTokenListener.onTokenError("No token found");
  }

  @JavascriptInterface
  public void onOAuthError(String error) {
    if (isOriginAllowed()) {
      showToast("❌ Ошибка авторизации: " + error);
      if (oAuthTokenListener != null)
        oAuthTokenListener.onTokenError(error);
    }
  }

  private void injectTokenToWebView(String token, String email, String displayName) {
    String escapedToken = escapeJsString(token);
    String jsCode = "javascript:(function() { " + "localStorage.setItem('id_token', '"
        + escapedToken + "'); " + "localStorage.setItem('email', '" + escapeJsString(email) + "'); "
        + "document.cookie = 'id_token=" + escapedToken + "; path=/'; "
        + "var event = new CustomEvent('googleAuthSuccess', { detail: { idToken: '" + escapedToken
        + "', email: '" + escapeJsString(email) + "' } }); " + "window.dispatchEvent(event); "
        + "})();";
    webView.evaluateJavascript(jsCode, null);
  }

  private String extractTokenFromJson(String json) {
    try {
      JSONObject obj = new JSONObject(json);
      String token = obj.optString("id_token", null);
      if (token == null)
        token = obj.optString("access_token", null);
      if (token != null)
        return token;
    } catch (JSONException e) {
      Pattern pattern = Pattern.compile("\"id_token\"\\s*:\\s*\"([^\"]+)\"");
      Matcher matcher = pattern.matcher(json);
      if (matcher.find())
        return matcher.group(1);
      Pattern accessPattern = Pattern.compile("\"access_token\"\\s*:\\s*\"([^\"]+)\"");
      Matcher accessMatcher = accessPattern.matcher(json);
      if (accessMatcher.find())
        return accessMatcher.group(1);
    }
    return null;
  }

  private String extractEmailFromJson(String json) {
    try {
      return new JSONObject(json).optString("email", null);
    } catch (JSONException e) {
      Pattern pattern = Pattern.compile("\"email\"\\s*:\\s*\"([^\"]+)\"");
      Matcher matcher = pattern.matcher(json);
      return matcher.find() ? matcher.group(1) : null;
    }
  }

  private String extractDisplayNameFromJson(String json) {
    try {
      JSONObject obj = new JSONObject(json);
      String name = obj.optString("displayName", null);
      if (name == null)
        name = obj.optString("name", null);
      return name;
    } catch (JSONException e) {
      Pattern pattern = Pattern.compile("\"displayName\"\\s*:\\s*\"([^\"]+)\"");
      Matcher matcher = pattern.matcher(json);
      if (matcher.find())
        return matcher.group(1);
      Pattern namePattern = Pattern.compile("\"name\"\\s*:\\s*\"([^\"]+)\"");
      Matcher nameMatcher = namePattern.matcher(json);
      return nameMatcher.find() ? nameMatcher.group(1) : null;
    }
  }

  @JavascriptInterface
  public void onVkTokenReceived(String token) {
    if (isOriginAllowed() && token != null && !token.isEmpty()) {
      injectVkTokenToWebView(token);
      if (vkAuthListener != null)
        vkAuthListener.onVkTokenReceived(token);
      showToast("✅ VK авторизация выполнена");
    }
  }

  private void injectVkTokenToWebView(String token) {
    String escapedToken = escapeJsString(token);
    String jsCode = "javascript:(function() { " + "localStorage.setItem('vk_token', '"
        + escapedToken + "'); " + "document.cookie = 'vk_token=" + escapedToken
        + "; path=/; domain=.dzen.ru'; "
        + "var event = new CustomEvent('vkAuthSuccess', { detail: { token: '" + escapedToken
        + "' } }); " + "window.dispatchEvent(event); " + "})();";
    webView.evaluateJavascript(jsCode, null);
  }

  // ========== BLOB URL - ВОССТАНОВЛЕННАЯ ФУНКЦИОНАЛЬНОСТЬ ==========

  @JavascriptInterface
  public void convertBlobToDataUrl(String blobUrl) {
    if (!isOriginAllowed()) {
      if (blobConversionListener != null)
        blobConversionListener.onBlobError("Access denied");
      return;
    }
    if (blobUrl == null || !blobUrl.startsWith("blob:")) {
      if (blobConversionListener != null)
        blobConversionListener.onBlobError("Invalid blob URL");
      return;
    }

    logger.log("convertBlobToDataUrl called: " + blobUrl);

    if (webView != null) {
      String escapedUrl = blobUrl.replace("'", "\\'").replace("\"", "\\\"");
      String jsCode = "(function() {" + "   const controller = new AbortController();"
          + "   const signal = controller.signal;"
          + "   setTimeout(() => controller.abort(), 30000);" + "   fetch('" + escapedUrl
          + "', {signal: signal, mode: 'cors'})" + "       .then(response => {"
          + "           if (!response.ok) {"
          + "               throw new Error('Сетевой запрос не выполнен: ' + response.statusText);"
          + "           }" + "           return response.blob();" + "       })"
          + "       .then(blob => {" + "           if (blob.size > 10 * 1024 * 1024) {"
          + "               if (window.Android && window.Android.onBlobConversionError) {"
          + "                   window.Android.onBlobConversionError('Файл слишком большой (макс. 10 МБ)');"
          + "               }" + "               return;" + "           }"
          + "           const reader = new FileReader();"
          + "           reader.onloadend = function() {"
          + "               if (window.Android && window.Android.onBlobConverted) {"
          + "                   window.Android.onBlobConverted(reader.result, blob.type);"
          + "               }" + "           };" + "           reader.readAsDataURL(blob);"
          + "       })" + "       .catch(error => {"
          + "           if (window.Android && window.Android.onBlobConversionError) {"
          + "               window.Android.onBlobConversionError(error.message);" + "           }"
          + "       });" + "})();";
      webView.evaluateJavascript(jsCode, null);
    } else if (blobConversionListener != null) {
      blobConversionListener.onBlobError("WebView не доступен для конвертации Blob");
    }
  }

  @JavascriptInterface
  public void downloadBlob(String blobUrl) {
    convertBlobToDataUrl(blobUrl);
  }

  @JavascriptInterface
  public void onBlobConverted(String dataUrl, String mimeType) {
    if (isOriginAllowed() && blobConversionListener != null) {
      logger.log("Blob converted, mimeType=" + mimeType + ", data length="
          + (dataUrl != null ? dataUrl.length() : 0));
      blobConversionListener.onBlobConverted(dataUrl, mimeType);
    }
  }

  @JavascriptInterface
  public void onBlobError(String error) {
    if (isOriginAllowed() && blobConversionListener != null) {
      logger.logError("Blob error: " + error, null);
      blobConversionListener.onBlobError(error);
    }
  }

  @JavascriptInterface
  public void onXhrComplete(String url, String responseText) {
    if (!isOriginAllowed())
      return;

    if (responseText != null
        && (responseText.contains("id_token") || responseText.contains("access_token"))) {
      String token = extractTokenFromJson(responseText);
      if (token != null)
        onTokenReceived(token, null, null);
    }

    if (responseText != null && responseText.contains("\"token\"")) {
      Pattern pattern = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");
      Matcher matcher = pattern.matcher(responseText);
      if (matcher.find())
        onVkTokenReceived(matcher.group(1));
    }

    if (url != null && url.startsWith("blob:"))
      convertBlobToDataUrl(url);
  }

  // ========== ВСПОМОГАТЕЛЬНЫЕ JS-МЕТОДЫ ==========

  @JavascriptInterface
  public void showToast(String message) {
    if (isOriginAllowed() && message != null && !message.isEmpty()) {
      new Handler(Looper.getMainLooper())
          .post(() -> Toast.makeText(context, message, Toast.LENGTH_SHORT).show());
    }
  }

  @JavascriptInterface
  public void shareUrl(String url) {
    if (!isOriginAllowed())
      return;
    if (url == null || url.isEmpty()) {
      showToast("Нет URL для отправки");
      return;
    }
    Intent shareIntent = new Intent(Intent.ACTION_SEND);
    shareIntent.setType("text/plain");
    shareIntent.putExtra(Intent.EXTRA_TEXT, url);
    try {
      context.startActivity(Intent.createChooser(shareIntent, "Поделиться через..."));
    } catch (Exception e) {
      showToast("Ошибка: " + e.getMessage());
    }
  }

  @JavascriptInterface
  public void copyToClipboard(String text) {
    if (!isOriginAllowed())
      return;
    if (text == null || text.isEmpty()) {
      showToast("Нет текста для копирования");
      return;
    }
    ClipboardManager clipboard = (ClipboardManager) context
        .getSystemService(Context.CLIPBOARD_SERVICE);
    if (clipboard != null) {
      clipboard.setPrimaryClip(ClipData.newPlainText("Copied Text", text));
      showToast("Скопировано в буфер обмена");
    } else {
      showToast("Ошибка: Clipboard service недоступен");
    }
  }

  @JavascriptInterface
  public String getCurrentUrl() {
    return isOriginAllowed() ? (webView.getUrl() != null ? webView.getUrl() : "") : "";
  }

  @JavascriptInterface
  public void refreshPage() {
    if (isOriginAllowed())
      webView.post(webView::reload);
  }

  @JavascriptInterface
  public void openInBrowser(String url) {
    if (!isOriginAllowed())
      return;
    if (url == null || url.isEmpty())
      return;
    try {
      Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
      browserIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      context.startActivity(browserIntent);
    } catch (Exception e) {
      showToast("Ошибка: " + e.getMessage());
    }
  }

  @JavascriptInterface
  public void logDebug(String message) {
    if (isOriginAllowed())
      Log.d(TAG, "[JS] " + message);
  }

  @JavascriptInterface
  public void closeActivity() {
    if (isOriginAllowed()) {
      /* закрыть активность, если нужно */ }
  }

  @JavascriptInterface
  public String getVersion() {
    return "2.1.0";
  }

  // ========== ИНЪЕКЦИЯ JS ==========

  public void injectUniversalInterceptorEarly() {
    String jsCode = "javascript:(function() { "
        + "if (window.__unifiedInterceptorInstalled) return; "
        + "window.__unifiedInterceptorInstalled = true; " +

        "var originalFetch = window.fetch; " + "window.fetch = function() { "
        + "    var args = arguments; "
        + "    return originalFetch.apply(this, arguments).then(function(response) { "
        + "        var cloned = response.clone(); " + "        cloned.text().then(function(text) { "
        + "            if (window.Android && window.Android.onXhrComplete) "
        + "                window.Android.onXhrComplete(args[0], text); " + "        }); "
        + "        return response; " + "    }); " + "}; " +

        "var XHR = XMLHttpRequest.prototype; " + "var originalOpen = XHR.open; "
        + "var originalSend = XHR.send; " + "XHR.open = function(method, url) { "
        + "    this._url = url; " + "    return originalOpen.apply(this, arguments); " + "}; "
        + "XHR.send = function(data) { " + "    this.addEventListener('load', function() { "
        + "        if (window.Android && window.Android.onXhrComplete) "
        + "            window.Android.onXhrComplete(this._url, this.responseText); " + "    }); "
        + "    return originalSend.apply(this, arguments); " + "}; " +

        "document.body.addEventListener('click', function(e) { " + "    var target = e.target; "
        + "    while (target && target !== document.body) { "
        + "        if (target.tagName === 'A' && target.href && target.href.startsWith('blob:')) { "
        + "            e.preventDefault(); "
        + "            if (window.Android && window.Android.convertBlobToDataUrl) "
        + "                window.Android.convertBlobToDataUrl(target.href); "
        + "            return false; " + "        } " + "        target = target.parentElement; "
        + "    } " + "}, true); " + "})();";
    webView.evaluateJavascript(jsCode, null);
  }

  public void addGoogleSignInButton() {
    String jsCode = "javascript:(function() { "
        + "if (document.getElementById('unified-google-btn')) return; "
        + "var forms = document.querySelectorAll('form'); " + "for (var i=0;i<forms.length;i++) { "
        + "    var f=forms[i]; " + "    if (f.querySelector('input[type=password]')) { "
        + "        var btn=document.createElement('div'); "
        + "        btn.id='unified-google-btn'; "
        + "        btn.innerHTML='<button style=\"width:100%;padding:12px;background:#4285f4;color:white;border:none;border-radius:4px;margin:10px 0;cursor:pointer;font-size:16px;\"><span style=\"margin-right:8px;\">G</span> Войти через Google</button>'; "
        + "        btn.onclick=function(){ if(window.Android) window.Android.signInWithGoogle(); }; "
        + "        var sep=document.createElement('div'); " + "        sep.textContent='или'; "
        + "        sep.style.cssText='text-align:center;margin:10px;color:#999;'; "
        + "        f.parentNode.insertBefore(sep, f); "
        + "        f.parentNode.insertBefore(btn, f); " + "        break; " + "    } " + "} "
        + "})();";
    webView.evaluateJavascript(jsCode, null);
  }

  // ========== ОЧИСТКА ==========

  public void cleanup() {
    if (logger != null) {
      logger.close();
    }
  }
}