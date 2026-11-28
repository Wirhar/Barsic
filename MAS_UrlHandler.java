package com.my.rnbarsic;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.webkit.WebView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

import java.net.URISyntaxException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MAS_UrlHandler {
	private static final String LOG_TAG = "UrlHandler";
	private final AppCompatActivity activity;
	private WebView currentWebView;
	private ParserLogger logger;
	
	private static final Pattern FALLBACK_URL_PATTERN = Pattern.compile("S\\.browser_fallback_url=([^;]+)");
	private static final Pattern URL_VALIDATION_PATTERN = Pattern.compile("^[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}(/.*)?$");
	private static final Set<String> SENSITIVE_PARAMS = new HashSet<>(Arrays.asList(
	"token", "auth", "session", "api_key", "access_token", "id_token", "refresh_token",
	"password", "secret", "credential", "oauth_token", "client_secret", "app_secret"
	));
	
	public MAS_UrlHandler(AppCompatActivity activity) {
		this.activity = activity;
		this.logger = new ParserLogger(activity, "UrlHandler");
		logger.log("MAS_UrlHandler initialized (simplified, no OAuth logic)");
	}
	
	public void setCurrentWebView(WebView webView) { this.currentWebView = webView; }
	
	public boolean handleUrl(WebView view, String url) {
		logger.log("handleUrl: " + redactSensitiveData(url));
		
		if (url != null && url.startsWith("file://")) {
			return false;
		}
		
		if (url == null) return false;
		
		// Обработка специальных схем
		if (url.startsWith("mailto:") || url.startsWith("tel:") || url.startsWith("sms:") ||
		url.startsWith("geo:") || url.startsWith("market:") || url.startsWith("ftp:") ||
		isThirdPartyAppUrl(url)) {
			return handleSpecialScheme(view, url);
		}
		
		if (url.startsWith("intent://")) {
			return handleIntentUrl(view, url);
		}
		
		// OAuth URL больше НЕ ОБРАБАТЫВАЕМ, возвращаем false, чтобы WebView загрузил их
		// (хотя они могут не работать, мы не мешаем)
		if (isAnyAuthUrl(url)) {
			logger.log("Auth URL detected, letting WebView handle (will likely fail but we don't interfere)");
			return false;
		}
		
		return false;
	}
	
	private boolean isAnyAuthUrl(String url) {
		if (url == null) return false;
		String lowerUrl = url.toLowerCase();
		return lowerUrl.contains("accounts.google.com") ||
		lowerUrl.contains("oauth2.googleapis.com") ||
		lowerUrl.contains("discord.com/oauth2") ||
		lowerUrl.contains("pinterest.com/oauth");
	}
	
	private boolean handleSpecialScheme(WebView view, String url) {
		if (url.startsWith("mailto:")) {
			startSafeIntent(new Intent(Intent.ACTION_SENDTO, Uri.parse(url)), "Не удалось открыть почтовый клиент");
			if (view != null) view.stopLoading();
			return true;
		}
		if (url.startsWith("tel:")) {
			startSafeIntent(new Intent(Intent.ACTION_DIAL, Uri.parse(url)), "Не удалось открыть телефонное приложение");
			if (view != null) view.stopLoading();
			return true;
		}
		if (url.startsWith("sms:")) {
			Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
			intent.setType("vnd.android-dir/mms-sms");
			startSafeIntent(intent, "Не удалось открыть приложение для SMS");
			if (view != null) view.stopLoading();
			return true;
		}
		if (url.startsWith("geo:")) {
			return startViewIntent(url, "Не удалось открыть карты");
		}
		if (url.startsWith("market:")) {
			return startViewIntent(url, "Не удалось открыть магазин приложений");
		}
		if (url.startsWith("ftp:")) {
			if (isValidUrl(url)) {
				view.loadUrl(url);
				return true;
			}
			showErrorToast("FTP протокол не поддерживается");
			return false;
		}
		if (isThirdPartyAppUrl(url)) {
			return startViewIntent(url, "Приложение не установлено");
		}
		return false;
	}
	
	private boolean handleIntentUrl(WebView view, String intentUrl) {
		if (activity == null) return false;
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.KITKAT) {
			showErrorToast("Неподдерживаемый тип ссылки");
			return true;
		}
		try {
			Intent intent = Intent.parseUri(intentUrl, Intent.URI_INTENT_SCHEME);
			if (intent.getComponent() != null || intent.hasCategory(Intent.CATEGORY_LAUNCHER)) {
				showErrorToast("Безопасность: недопустимый Intent");
				return true;
			}
			if (isIntentSafe(intent)) {
				try {
					activity.startActivity(intent);
					return true;
					} catch (SecurityException | ActivityNotFoundException e) {
					logger.logError("Failed to start intent", e);
				}
			}
			if (tryFallbackUrl(view, intentUrl)) return true;
			return tryConvertToHttps(view, intentUrl);
			} catch (URISyntaxException e) {
			logger.logError("URISyntaxException in handleIntentUrl", e);
			return false;
		}
	}
	
	private boolean isIntentSafe(Intent intent) {
		return activity != null && activity.getPackageManager().resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null;
	}
	
	private boolean tryFallbackUrl(WebView view, String intentUrl) {
		String fallbackUrl = extractFallbackUrl(intentUrl);
		if (fallbackUrl != null && isValidUrl(fallbackUrl)) {
			view.loadUrl(fallbackUrl);
			return true;
		}
		return false;
	}
	
	private boolean tryConvertToHttps(WebView view, String intentUrl) {
		String httpsUrl = convertToHttpsUrl(intentUrl);
		if (httpsUrl != null && isValidUrl(httpsUrl)) {
			view.loadUrl(httpsUrl);
			return true;
		}
		return false;
	}
	
	private boolean startViewIntent(String url, String errorMessage) {
		try {
			Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
			if (intent.resolveActivity(activity.getPackageManager()) != null) {
				activity.startActivity(intent);
				return true;
				} else {
				showErrorToast(errorMessage);
				return false;
			}
			} catch (ActivityNotFoundException e) {
			showErrorToast(errorMessage);
			return false;
		}
	}
	
	private void startSafeIntent(Intent intent, String errorMessage) {
		try {
			if (intent.resolveActivity(activity.getPackageManager()) != null) {
				activity.startActivity(intent);
				} else {
				showErrorToast(errorMessage);
			}
			} catch (SecurityException | ActivityNotFoundException e) {
			showErrorToast(errorMessage);
		}
	}
	
	private void showErrorToast(String message) {
		if (activity != null) {
			Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
		}
	}
	
	private String extractFallbackUrl(String intentUrl) {
		Matcher matcher = FALLBACK_URL_PATTERN.matcher(intentUrl);
		return matcher.find() ? matcher.group(1) : null;
	}
	
	private String convertToHttpsUrl(String intentUrl) {
		if (!intentUrl.startsWith("intent://")) return null;
		String potentialUrl = intentUrl.substring(8);
		int cutIndex = findFirstSpecialChar(potentialUrl);
		if (cutIndex != -1) potentialUrl = potentialUrl.substring(0, cutIndex);
		if (URL_VALIDATION_PATTERN.matcher(potentialUrl).matches()) {
			return "https://" + potentialUrl;
		}
		return null;
	}
	
	private int findFirstSpecialChar(String url) {
		int hashIndex = url.indexOf('#');
		int queryIndex = url.indexOf('?');
		if (hashIndex == -1 && queryIndex == -1) return -1;
		if (hashIndex == -1) return queryIndex;
		if (queryIndex == -1) return hashIndex;
		return Math.min(hashIndex, queryIndex);
	}
	
	private boolean isThirdPartyAppUrl(String url) {
		return url.startsWith("whatsapp://") || url.startsWith("tg://") ||
		url.startsWith("viber://") || url.startsWith("skype://");
	}
	
	private boolean isValidUrl(String url) {
		try {
			new java.net.URL(url);
			return true;
			} catch (java.net.MalformedURLException e) {
			return false;
		}
	}
	
	public String redactSensitiveData(String url) {
		if (url == null) return null;
		String result = url;
		for (String param : SENSITIVE_PARAMS) {
			result = result.replaceAll("(?i)" + param + "=[^&]*", param + "=***");
		}
		return result;
	}
	
	public void reset() {
		logger.log("MAS_UrlHandler reset");
	}
}