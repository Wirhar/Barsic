package com.my.rnbarsic;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkInfo;
import android.os.Build;
import android.text.TextUtils;
import android.webkit.CookieManager;
import android.util.Log;
import android.webkit.WebView;
import android.webkit.WebSettings;
import android.os.Handler;
import android.os.Looper;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.tasks.Task;

public class MAS_GoogleAuthManager {
	private static final String TAG = "GoogleAuthManager";
	private static final int RC_SIGN_IN = 9001;
	private final AppCompatActivity activity;
	private final WebView webView;
	private GoogleSignInClient googleSignInClient;
	private GoogleAuthCallback callback;
	private ActivityResultLauncher<Intent> signInLauncher;
	private boolean isInitialized = false;
	private ParserLogger logger;
	private SharedPreferences prefs;
	private static final String PREF_NAME = "google_auth";
	private static final String KEY_ID_TOKEN = "id_token";
	private static final String KEY_EMAIL = "email";
	private static final String KEY_DISPLAY_NAME = "display_name";
	private static final String KEY_TOKEN_EXPIRE = "token_expire";
	private static final long TOKEN_VALIDITY_MS = 3600000; // 1 час
	private final Handler mainHandler = new Handler(Looper.getMainLooper());
	
	public interface GoogleAuthCallback {
		void onSuccess(String idToken, String email, String displayName);
		void onError(String errorMessage);
		void onCancel();
	}
	
	public MAS_GoogleAuthManager(AppCompatActivity activity, WebView webView) {
		if (activity == null || webView == null) throw new IllegalArgumentException("Activity and WebView cannot be null");
		this.activity = activity;
		this.webView = webView;
		try {
			this.logger = new ParserLogger(activity, TAG);
			logger.log("GoogleAuthManager constructor started");
			} catch (Exception e) {
			Log.e(TAG, "Failed to init logger", e);
		}
		configureWebView();
		initStorage();
		registerLauncher();
		logger.log("GoogleAuthManager initialized");
	}
	
	private void initStorage() {
		prefs = activity.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
		logger.log("Using normal SharedPreferences for API " + Build.VERSION.SDK_INT);
	}
	
	private void configureWebView() {
		WebSettings settings = webView.getSettings();
		settings.setJavaScriptEnabled(true);
		settings.setDomStorageEnabled(true);
		settings.setAllowFileAccess(true);
		settings.setAllowContentAccess(true);
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
			CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);
			settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
		}
	}
	
	private boolean isNetworkAvailable() {
		ConnectivityManager cm = (ConnectivityManager) activity.getSystemService(Context.CONNECTIVITY_SERVICE);
		if (cm == null) return false;
		try {
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
				Network network = cm.getActiveNetwork();
				if (network == null) return false;
				NetworkCapabilities capabilities = cm.getNetworkCapabilities(network);
				return capabilities != null && (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
				capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
				capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
				} else {
				@SuppressWarnings("deprecation")
				NetworkInfo activeNetwork = cm.getActiveNetworkInfo();
				return activeNetwork != null && activeNetwork.isConnectedOrConnecting();
			}
			} catch (SecurityException e) {
			Log.e(TAG, "Permission denied for network access", e);
			return false;
		}
	}
	
	/**
	* Проверяет, доступны ли Google Play Services на устройстве.
	* Используется для fallback-решений.
	*/
	public boolean isGooglePlayServicesAvailable() {
		try {
			int resultCode = com.google.android.gms.common.GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(activity);
			boolean available = resultCode == com.google.android.gms.common.ConnectionResult.SUCCESS;
			logger.log("Google Play Services available: " + available);
			return available;
			} catch (Exception e) {
			logger.logError("Failed to check Google Play Services", e);
			return false;
		}
	}
	
	private void configureGoogleSignIn() {
		if (callback == null) {
			logger.log("ERROR: Callback not set before configuration");
			return;
		}
		if (!isNetworkAvailable()) {
			callback.onError("Нет подключения к интернету");
			return;
		}
		String clientId = getClientId();
		if (TextUtils.isEmpty(clientId)) {
			callback.onError("Не указан Web Client ID. Проверьте strings.xml");
			return;
		}
		try {
			GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
			.requestIdToken(clientId)
			.requestEmail()
			.requestProfile()
			.build();
			googleSignInClient = GoogleSignIn.getClient(activity, gso);
			isInitialized = true;
			logger.log("Google Sign-In configured successfully with client ID: " +
			clientId.substring(0, Math.min(10, clientId.length())) + "...");
			} catch (Exception e) {
			logger.logException("Failed to configure Google Sign-In", e);
			if (callback != null) callback.onError("Ошибка конфигурации: " + e.getMessage());
		}
	}
	
	private String getClientId() {
		try {
			int resId = activity.getResources().getIdentifier("default_web_client_id", "string", activity.getPackageName());
			if (resId != 0) {
				String clientId = activity.getString(resId);
				logger.log("Client ID found: " + clientId.substring(0, Math.min(20, clientId.length())) + "...");
				return clientId;
			}
			} catch (Exception e) {
			logger.logException("Failed to get client ID", e);
		}
		return null;
	}
	
	private void registerLauncher() {
		try {
			signInLauncher = activity.registerForActivityResult(
			new ActivityResultContracts.StartActivityForResult(),
			result -> {
				if (logger != null) logger.log("Activity result received, resultCode=" + result.getResultCode());
				if (callback == null) {
					logger.log("ERROR: Callback is null");
					return;
				}
				if (result.getResultCode() == AppCompatActivity.RESULT_OK) {
					Intent data = result.getData();
					if (data != null)
					handleSignInResult(GoogleSignIn.getSignedInAccountFromIntent(data));
					else
					callback.onError("Пустой результат авторизации");
					} else if (result.getResultCode() == AppCompatActivity.RESULT_CANCELED) {
					callback.onCancel();
					} else {
					callback.onError("Авторизация прервана");
				}
			});
			logger.log("Activity result launcher registered successfully");
			} catch (Exception e) {
			logger.logException("Failed to register launcher", e);
			if (callback != null) callback.onError("Ошибка регистрации: " + e.getMessage());
		}
	}
	
	public void startGoogleSignIn() {
		if (callback == null) {
			logger.log("ERROR: Callback not set");
			return;
		}
		if (!isNetworkAvailable()) {
			callback.onError("Нет подключения к интернету");
			return;
		}
		if (googleSignInClient == null || !isInitialized) configureGoogleSignIn();
		if (googleSignInClient == null) {
			callback.onError("Ошибка инициализации Google Sign-In");
			return;
		}
		try {
			signInLauncher.launch(googleSignInClient.getSignInIntent());
			logger.log("Google Sign-In intent launched");
			} catch (Exception e) {
			logger.logException("Failed to start Google Sign-In", e);
			callback.onError("Ошибка запуска: " + e.getMessage());
		}
	}
	
	private void handleSignInResult(Task<GoogleSignInAccount> completedTask) {
		if (callback == null) {
			logger.log("ERROR: Callback is null");
			return;
		}
		try {
			GoogleSignInAccount account = completedTask.getResult(ApiException.class);
			if (account == null) {
				callback.onError("Аккаунт Google не получен");
				return;
			}
			String idToken = account.getIdToken();
			String email = account.getEmail();
			String displayName = account.getDisplayName();
			
			if (TextUtils.isEmpty(idToken)) {
				logger.log("idToken is null, trying silent sign-in");
				if (googleSignInClient != null) {
					googleSignInClient.silentSignIn().addOnCompleteListener(task -> {
						if (task.isSuccessful()) {
							GoogleSignInAccount silentAccount = task.getResult();
							if (silentAccount != null && silentAccount.getIdToken() != null) {
								String silentToken = silentAccount.getIdToken();
								saveTokens(silentToken, email, displayName);
								callback.onSuccess(silentToken, email, displayName);
								injectAuthResultToWebView(silentToken, email, displayName);
								} else {
								callback.onError("Не удалось получить токен. Проверьте client_id");
							}
							} else {
							callback.onError("Не удалось получить токен через silent sign-in");
						}
					});
					return;
					} else {
					callback.onError("Не удалось получить токен. Проверьте client_id");
					return;
				}
			}
			
			saveTokens(idToken, email, displayName);
			callback.onSuccess(idToken, email, displayName);
			injectAuthResultToWebView(idToken, email, displayName);
			} catch (ApiException e) {
			int statusCode = e.getStatusCode();
			String errorMessage;
			switch (statusCode) {
				case 4: errorMessage = "Требуется вход в аккаунт"; break;
				case 7: errorMessage = "Ошибка сети. Проверьте подключение"; break;
				case 8: errorMessage = "Внутренняя ошибка сервисов Google"; break;
				case 10: errorMessage = "Ошибка конфигурации приложения. Проверьте client_id"; break;
				case 12500: errorMessage = "Ошибка входа. Попробуйте позже"; break;
				case 12501: errorMessage = "Вход отменен пользователем"; break;
				case 12502: errorMessage = "Сетевая ошибка. Проверьте подключение"; break;
				default: errorMessage = "Ошибка входа: " + statusCode;
			}
			callback.onError(errorMessage);
			} catch (Exception e) {
			logger.logException("Unexpected error during sign-in", e);
			callback.onError("Неожиданная ошибка: " + e.getMessage());
		}
	}
	
	private void saveTokens(String idToken, String email, String displayName) {
		if (prefs == null) return;
		SharedPreferences.Editor editor = prefs.edit();
		if (idToken != null) editor.putString(KEY_ID_TOKEN, idToken);
		if (email != null) editor.putString(KEY_EMAIL, email);
		if (displayName != null) editor.putString(KEY_DISPLAY_NAME, displayName);
		editor.putLong(KEY_TOKEN_EXPIRE, System.currentTimeMillis() + TOKEN_VALIDITY_MS);
		editor.apply();
		logger.log("Tokens saved");
	}
	
	private String getToken() {
		if (prefs == null) return null;
		long expireTime = prefs.getLong(KEY_TOKEN_EXPIRE, 0);
		if (System.currentTimeMillis() > expireTime) {
			logger.log("Token expired");
			return null;
		}
		return prefs.getString(KEY_ID_TOKEN, null);
	}
	
	private String getEmail() { return prefs != null ? prefs.getString(KEY_EMAIL, null) : null; }
	private String getDisplayName() { return prefs != null ? prefs.getString(KEY_DISPLAY_NAME, null) : null; }
	
	public void clearTokens() {
		if (prefs != null) {
			prefs.edit().clear().apply();
			logger.log("Tokens cleared");
		}
	}
	
	public void addJavaScriptInterface() {
		try {
			webView.addJavascriptInterface(new Object() {
				@android.webkit.JavascriptInterface
				public void signInWithGoogle() { startGoogleSignIn(); }
				@android.webkit.JavascriptInterface
				public void signOut() { signOutFromGoogle(); }
				@android.webkit.JavascriptInterface
				public String getCurrentEmail() { return getEmail(); }
				@android.webkit.JavascriptInterface
				public boolean isSignedIn() { return MAS_GoogleAuthManager.this.isSignedIn(); }
				@android.webkit.JavascriptInterface
				public String getVersion() { return "2.1.0"; }
			}, "GoogleAuth");
			logger.log("GoogleAuth JS interface added");
			} catch (Exception e) {
			logger.logException("Failed to add JavaScript interface", e);
		}
	}
	
	public void injectAuthResultToWebView(String token, String email, String displayName) {
		if (webView == null) return;
		
		String escapedToken = escapeJsString(token);
		String escapedEmail = email != null ? escapeJsString(email) : "";
		
		String jsCode = "javascript:(function() { " +
		"console.log('[GoogleAuth] Injecting token'); " +
		"localStorage.setItem('id_token', '" + escapedToken + "'); " +
		"localStorage.setItem('email', '" + escapedEmail + "'); " +
		"sessionStorage.setItem('id_token', '" + escapedToken + "'); " +
		"document.cookie = 'id_token=" + escapedToken + "; path=/'; " +
		"var event = new CustomEvent('googleAuthSuccess', { detail: { idToken: '" + escapedToken + "', email: '" + escapedEmail + "' } }); " +
		"window.dispatchEvent(event); " +
		"if (window.google && window.google.accounts && window.google.accounts.id && window.google.accounts.id.callback) { " +
		"    window.google.accounts.id.callback({ credential: '" + escapedToken + "' }); " +
		"} " +
		"})();";
		
		webView.post(() -> {
			webView.evaluateJavascript(jsCode, null);
			logger.log("Google token injected for: " + email);
			
			mainHandler.postDelayed(() -> {
				logger.log("Reloading WebView");
				webView.reload();
			}, 500);
		});
	}
	
	public void injectAuthResultToCurrentPageOnly(String token, String email, String displayName) {
		if (webView == null) return;
		
		String escapedToken = escapeJsString(token);
		String escapedEmail = email != null ? escapeJsString(email) : "";
		
		String jsCode = "javascript:(function() { " +
		"localStorage.setItem('id_token', '" + escapedToken + "'); " +
		"localStorage.setItem('email', '" + escapedEmail + "'); " +
		"sessionStorage.setItem('id_token', '" + escapedToken + "'); " +
		"var event = new CustomEvent('googleAuthSuccess', { detail: { idToken: '" + escapedToken + "', email: '" + escapedEmail + "' } }); " +
		"window.dispatchEvent(event); " +
		"if (window.google && window.google.accounts && window.google.accounts.id && window.google.accounts.id.callback) { " +
		"    window.google.accounts.id.callback({ credential: '" + escapedToken + "' }); " +
		"} " +
		"window.postMessage({ type: 'googleAuthSuccess', idToken: '" + escapedToken + "', email: '" + escapedEmail + "' }, '*'); " +
		"})();";
		
		webView.post(() -> webView.evaluateJavascript(jsCode, null));
		logger.log("Google token injected (no reload)");
	}
	
	private String escapeJsString(String str) {
		if (str == null) return "";
		return str.replace("\\", "\\\\")
		.replace("'", "\\'")
		.replace("\"", "\\\"")
		.replace("\n", "\\n")
		.replace("\r", "\\r");
	}
	
	private void injectSignOutToWebView() {
		String jsCode = "javascript:(function() { try { " +
		"localStorage.removeItem('id_token'); " +
		"localStorage.removeItem('email'); " +
		"sessionStorage.removeItem('id_token'); " +
		"document.cookie = 'id_token=; path=/; max-age=0'; " +
		"var event = new CustomEvent('googleSignOut'); " +
		"window.dispatchEvent(event); " +
		"} catch(e) {} })();";
		webView.post(() -> webView.evaluateJavascript(jsCode, null));
	}
	
	public void signOutFromGoogle() {
		clearTokens();
		if (googleSignInClient != null) {
			googleSignInClient.signOut().addOnCompleteListener(task -> {
				injectSignOutToWebView();
				webView.reload();
				logger.log("Signed out from Google");
			});
			} else {
			injectSignOutToWebView();
			webView.reload();
		}
	}
	
	public void setCallback(GoogleAuthCallback callback) {
		this.callback = callback;
		logger.log("Callback set");
	}
	
	public GoogleAuthCallback getCallback() {
		return callback;
	}
	
	public GoogleSignInAccount getCurrentAccount() {
		try {
			return GoogleSignIn.getLastSignedInAccount(activity);
			} catch (Exception e) {
			logger.logException("Failed to get current account", e);
			return null;
		}
	}
	
	public boolean isSignedIn() {
		return getToken() != null || getCurrentAccount() != null;
	}
	
	public void silentSignIn(GoogleAuthCallback callback) {
		if (callback == null) return;
		String savedToken = getToken();
		if (savedToken != null) {
			callback.onSuccess(savedToken, getEmail(), getDisplayName());
			injectAuthResultToWebView(savedToken, getEmail(), getDisplayName());
			return;
		}
		if (!isNetworkAvailable()) {
			callback.onError("Нет подключения к интернету");
			return;
		}
		this.callback = callback;
		if (googleSignInClient == null || !isInitialized) configureGoogleSignIn();
		if (googleSignInClient != null) {
			googleSignInClient.silentSignIn().addOnCompleteListener(activity, this::handleSignInResult);
			} else {
			callback.onError("Ошибка инициализации Google Sign-In");
		}
	}
	
	public void handleActivityResult(int requestCode, int resultCode, Intent data) {
		if (requestCode == RC_SIGN_IN && data != null && callback != null) {
			handleSignInResult(GoogleSignIn.getSignedInAccountFromIntent(data));
		}
	}
	
	public void reloadWebView() { webView.post(webView::reload); }
	public void loadUrl(String url) { if (!TextUtils.isEmpty(url)) webView.post(() -> webView.loadUrl(url)); }
	public void clearAuthData() {
		clearTokens();
		if (googleSignInClient != null) {
			googleSignInClient.revokeAccess();
			googleSignInClient.signOut();
		}
		injectSignOutToWebView();
		webView.reload();
	}
	
	public boolean isGoogleServicesAvailable() {
		try {
			return GoogleSignIn.getLastSignedInAccount(activity) != null || googleSignInClient != null;
			} catch (Exception e) {
			return false;
		}
	}
	
	public String getCurrentUserEmail() {
		String email = getEmail();
		if (email != null) return email;
		GoogleSignInAccount account = getCurrentAccount();
		return account != null ? account.getEmail() : null;
	}
	
	public String getCurrentUserDisplayName() {
		String name = getDisplayName();
		if (name != null) return name;
		GoogleSignInAccount account = getCurrentAccount();
		return account != null ? account.getDisplayName() : null;
	}
	
	public boolean isInitialized() { return isInitialized; }
}