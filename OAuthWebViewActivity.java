package com.my.rnbarsic;

import android.app.ProgressDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class OAuthWebViewActivity extends AppCompatActivity {
	
	private static final String TAG = "OAuthWebViewActivity";
	private static final String EXTRA_AUTH_URL = "auth_url";
	private static final String EXTRA_REDIRECT_PATTERN = "redirect_pattern";
	private static final String EXTRA_PROVIDER = "provider";
	
	public static final String RESULT_TOKEN = "result_token";
	public static final String RESULT_EMAIL = "result_email";
	public static final String RESULT_AUTH_CODE = "auth_code";
	public static final String RESULT_PROVIDER = "provider";
	
	public static final int REQUEST_CODE_OAUTH = 2001;
	
	private WebView webView;
	private ParserLogger logger;
	private ProgressDialog progressDialog;
	private String redirectPattern;
	private String provider;
	private String extractedToken = null;
	private String extractedEmail = null;
	private String extractedAuthCode = null;
	private boolean isReturning = false;
	private int loadAttempts = 0;
	
	// ========== ВНУТРЕННИЙ JS-ИНТЕРФЕЙС ==========
	private class OAuthJSInterface {
		@JavascriptInterface
		public void onTokenReceived(String token, String email) {
			logger.log("JS interface: onTokenReceived called, token length: " + (token != null ? token.length() : 0));
			if (token != null && !token.isEmpty() && !isReturning) {
				extractedToken = token;
				extractedEmail = email;
				returnSuccess();
			}
		}
		
		@JavascriptInterface
		public void onAuthCodeReceived(String code) {
			logger.log("JS interface: onAuthCodeReceived called, code length: " + (code != null ? code.length() : 0));
			if (code != null && !code.isEmpty() && !isReturning) {
				extractedAuthCode = code;
				returnSuccess();
			}
		}
		
		@JavascriptInterface
		public void onTokenError(String error) {
			logger.log("JS interface: onTokenError called: " + error);
			if (!isReturning) {
				setResult(RESULT_CANCELED);
				finish();
			}
		}
	}
	
	// =========================================================================
	
	public static void startForResult(AppCompatActivity activity, String authUrl, String redirectPattern, String provider) {
		Intent intent = new Intent(activity, OAuthWebViewActivity.class);
		intent.putExtra(EXTRA_AUTH_URL, authUrl);
		intent.putExtra(EXTRA_REDIRECT_PATTERN, redirectPattern);
		intent.putExtra(EXTRA_PROVIDER, provider);
		activity.startActivityForResult(intent, REQUEST_CODE_OAUTH);
	}
	
	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		setContentView(R.layout.activity_oauth_webview);
		
		logger = new ParserLogger(this, TAG);
		logger.log("OAuthWebViewActivity created");
		
		Toolbar toolbar = findViewById(R.id.toolbar_oauth);
		if (toolbar != null) {
			setSupportActionBar(toolbar);
			if (getSupportActionBar() != null) {
				getSupportActionBar().setDisplayHomeAsUpEnabled(true);
				getSupportActionBar().setTitle("Авторизация");
			}
		}
		
		webView = findViewById(R.id.web_view_oauth);
		
		progressDialog = new ProgressDialog(this);
		progressDialog.setMessage("Загрузка страницы авторизации...");
		progressDialog.setCancelable(true);
		progressDialog.setOnCancelListener(dialog -> {
			logger.log("User cancelled auth");
			setResult(RESULT_CANCELED);
			finish();
		});
		
		String authUrl = getIntent().getStringExtra("auth_url");
		redirectPattern = getIntent().getStringExtra("redirect_pattern");
		provider = getIntent().getStringExtra("provider");
		
		if (authUrl == null || authUrl.isEmpty()) {
			logger.logError("Auth URL is empty", null);
			finish();
			return;
		}
		
		if (redirectPattern == null || redirectPattern.isEmpty()) {
			redirectPattern = "code=";
		}
		
		// Используем исходный URL без модификации
		logger.log("Auth URL (original): " + redactUrl(authUrl));
		
		setupWebView();
		webView.loadUrl(authUrl);
		logger.log("Loading auth URL");
	}
	
	private void setupWebView() {
		CookieManager.getInstance().setAcceptCookie(true);
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
			CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);
		}
		
		webView.getSettings().setJavaScriptEnabled(true);
		webView.getSettings().setDomStorageEnabled(true);
		webView.getSettings().setAllowFileAccess(true);
		webView.getSettings().setAllowContentAccess(true);
		webView.getSettings().setBuiltInZoomControls(true);
		webView.getSettings().setDisplayZoomControls(false);
		webView.getSettings().setUserAgentString("Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36");
		
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
			webView.getSettings().setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
		}
		
		// Добавляем JavaScript интерфейс
		webView.addJavascriptInterface(new OAuthJSInterface(), "OAuthReceiver");
		
		webView.setWebChromeClient(new WebChromeClient() {
			@Override
			public void onProgressChanged(WebView view, int newProgress) {
				logger.log("Progress: " + newProgress + "%");
				if (newProgress > 80 && progressDialog != null && progressDialog.isShowing()) {
					progressDialog.dismiss();
				}
			}
		});
		
		webView.setWebViewClient(new WebViewClient() {
			@Override
			public boolean shouldOverrideUrlLoading(WebView view, String url) {
				logger.log("shouldOverrideUrlLoading: " + redactUrl(url));
				if (isReturning) return true;
				
				// Позволяем загрузить gsi/transform, чтобы извлечь токен
				if (url.contains("gsi/transform")) {
					logger.log("gsi/transform detected, will try to extract token");
					return false;
				}
				
				// Ищем токен в URL
				String token = extractTokenFromUrl(url);
				if (token != null) {
					logger.log("Token extracted from URL");
					extractedToken = token;
					extractedEmail = extractEmailFromUrl(url);
					returnSuccess();
					return true;
				}
				
				// Ищем auth code
				String authCode = extractAuthCode(url);
				if (authCode != null) {
					logger.log("Auth code extracted from URL");
					extractedAuthCode = authCode;
					returnSuccess();
					return true;
				}
				
				// Ищем фрагмент #access_token
				if (url.contains("#access_token=")) {
					String fragmentToken = extractTokenFromFragment(url);
					if (fragmentToken != null) {
						logger.log("Token extracted from fragment");
						extractedToken = fragmentToken;
						returnSuccess();
						return true;
					}
				}
				
				// Проверяем редирект
				if (redirectPattern != null && url.contains(redirectPattern)) {
					String tokenFromRedirect = extractTokenFromUrl(url);
					if (tokenFromRedirect != null) {
						extractedToken = tokenFromRedirect;
						returnSuccess();
						return true;
					}
					String codeFromRedirect = extractAuthCode(url);
					if (codeFromRedirect != null) {
						extractedAuthCode = codeFromRedirect;
						returnSuccess();
						return true;
					}
				}
				
				view.loadUrl(url);
				return true;
			}
			
			@Override
			public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
				super.onPageStarted(view, url, favicon);
				logger.log("Page started: " + redactUrl(url));
				loadAttempts++;
				if (progressDialog != null && !progressDialog.isShowing()) {
					progressDialog.show();
				}
			}
			
			@Override
			public void onPageFinished(WebView view, String url) {
				super.onPageFinished(view, url);
				logger.log("Page finished: " + redactUrl(url));
				if (progressDialog != null && progressDialog.isShowing()) {
					progressDialog.dismiss();
				}
				
				// На странице выбора аккаунта автоматически выбираем первый
				if (url.contains("accounts.google.com/v3/signin")) {
					injectAutoSelectAccount();
				}
				
				// Обработка gsi/transform – пытаемся извлечь токен через JS
				if (url.contains("gsi/transform")) {
					logger.log("Processing gsi/transform page");
					String jsCode = "javascript:(function() {" +
					"var token = null;" +
					"var hash = window.location.hash;" +
					"if (hash && hash.indexOf('id_token') !== -1) {" +
					"    var match = hash.match(/id_token=([^&]+)/);" +
					"    if (match) token = match[1];" +
					"}" +
					"if (!token) token = localStorage.getItem('id_token') || sessionStorage.getItem('id_token');" +
					"if (token) {" +
					"    console.log('[OAuth] Token extracted from gsi/transform');" +
					"    if (window.OAuthReceiver && window.OAuthReceiver.onTokenReceived) {" +
					"        window.OAuthReceiver.onTokenReceived(token, '');" +
					"    }" +
					"} else {" +
					"    console.log('[OAuth] No token found in gsi/transform');" +
					"    setTimeout(function() {" +
					"        if (window.OAuthReceiver && window.OAuthReceiver.onTokenError) {" +
					"            window.OAuthReceiver.onTokenError('Token not found after GIS flow');" +
					"        }" +
					"    }, 1000);" +
					"}" +
					"setTimeout(function() { window.close(); }, 500);" +
					"})();";
					webView.evaluateJavascript(jsCode, null);
				}
			}
			
			@Override
			public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
				super.onReceivedError(view, errorCode, description, failingUrl);
				logger.logError("WebView error: " + errorCode + " - " + description, null);
				if (progressDialog != null && progressDialog.isShowing()) {
					progressDialog.dismiss();
				}
				if (loadAttempts > 3 && !isReturning) {
					logger.log("Too many errors, cancelling");
					setResult(RESULT_CANCELED);
					finish();
				}
			}
		});
	}
	
	private void injectAutoSelectAccount() {
		String jsCode =
		"javascript:(function() {" +
		"    console.log('[OAuth] Auto-selecting account');" +
		"    setTimeout(function() {" +
		"        var accounts = document.querySelectorAll('[role=\"button\"]');" +
		"        for(var i=0; i<accounts.length; i++) {" +
		"            if(accounts[i].click && accounts[i].innerText) {" +
		"                accounts[i].click();" +
		"                console.log('[OAuth] Clicked account: ' + accounts[i].innerText);" +
		"                return;" +
		"            }" +
		"        }" +
		"        var buttons = document.querySelectorAll('button[jsname]');" +
		"        for(var i=0; i<buttons.length; i++) {" +
		"            if(buttons[i].click && buttons[i].innerText) {" +
		"                if(buttons[i].innerText.indexOf('Продолжить') !== -1 ||" +
		"                   buttons[i].innerText.indexOf('Continue') !== -1) {" +
		"                    buttons[i].click();" +
		"                    console.log('[OAuth] Clicked continue button');" +
		"                    return;" +
		"                }" +
		"            }" +
		"        }" +
		"    }, 2000);" +
		"})();";
		webView.evaluateJavascript(jsCode, null);
		logger.log("Auto-select injected");
	}
	
	private String extractTokenFromFragment(String url) {
		int fragmentIndex = url.indexOf('#');
		if (fragmentIndex == -1) return null;
		String fragment = url.substring(fragmentIndex);
		Pattern pattern = Pattern.compile("[?#&]access_token=([^&]+)");
		Matcher matcher = pattern.matcher(fragment);
		if (matcher.find()) {
			try { return java.net.URLDecoder.decode(matcher.group(1), "UTF-8"); }
			catch (Exception e) { return matcher.group(1); }
		}
		return null;
	}
	
	private String extractTokenFromUrl(String url) {
		if (url == null) return null;
		Pattern idTokenPattern = Pattern.compile("[?#&]id_token=([^&]+)");
		Matcher idMatcher = idTokenPattern.matcher(url);
		if (idMatcher.find()) {
			try { return java.net.URLDecoder.decode(idMatcher.group(1), "UTF-8"); }
			catch (Exception e) { return idMatcher.group(1); }
		}
		Pattern accessPattern = Pattern.compile("[?#&]access_token=([^&]+)");
		Matcher accessMatcher = accessPattern.matcher(url);
		if (accessMatcher.find()) {
			try { return java.net.URLDecoder.decode(accessMatcher.group(1), "UTF-8"); }
			catch (Exception e) { return accessMatcher.group(1); }
		}
		return null;
	}
	
	private String extractAuthCode(String url) {
		Pattern pattern = Pattern.compile("[?&]code=([^&]+)");
		Matcher matcher = pattern.matcher(url);
		if (matcher.find()) {
			try { return java.net.URLDecoder.decode(matcher.group(1), "UTF-8"); }
			catch (Exception e) { return matcher.group(1); }
		}
		return null;
	}
	
	private String extractEmailFromUrl(String url) {
		Pattern pattern = Pattern.compile("[?#&]email=([^&]+)");
		Matcher matcher = pattern.matcher(url);
		if (matcher.find()) {
			try { return java.net.URLDecoder.decode(matcher.group(1), "UTF-8"); }
			catch (Exception e) { return matcher.group(1); }
		}
		return null;
	}
	
	private void returnSuccess() {
		if (isReturning) return;
		isReturning = true;
		logger.log("Authentication successful, returning result");
		
		Intent resultIntent = new Intent();
		resultIntent.putExtra(RESULT_PROVIDER, provider);
		if (extractedToken != null) {
			resultIntent.putExtra(RESULT_TOKEN, extractedToken);
			logger.log("Token returned: " + extractedToken.substring(0, Math.min(20, extractedToken.length())) + "...");
		}
		if (extractedEmail != null) {
			resultIntent.putExtra(RESULT_EMAIL, extractedEmail);
		}
		if (extractedAuthCode != null) {
			resultIntent.putExtra(RESULT_AUTH_CODE, extractedAuthCode);
		}
		
		setResult(RESULT_OK, resultIntent);
		finish();
	}
	
	private String redactUrl(String url) {
		if (url == null) return null;
		return url.replaceAll("code=[^&]+", "code=***")
		.replaceAll("access_token=[^&]+", "access_token=***")
		.replaceAll("id_token=[^&]+", "id_token=***");
	}
	
	@Override
	public boolean onOptionsItemSelected(android.view.MenuItem item) {
		if (item.getItemId() == android.R.id.home) {
			setResult(RESULT_CANCELED);
			finish();
			return true;
		}
		return super.onOptionsItemSelected(item);
	}
	
	@Override
	protected void onDestroy() {
		if (webView != null) {
			webView.stopLoading();
			webView.destroy();
		}
		if (logger != null) {
			logger.close();
		}
		super.onDestroy();
	}
}