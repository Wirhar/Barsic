package com.my.rnbarsic;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.browser.customtabs.CustomTabsIntent;
import androidx.core.content.ContextCompat;
import android.util.Log;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CustomTabsOAuthManager {
    
    private static final String TAG = "CustomTabsOAuthManager";
    private final AppCompatActivity activity;
    private final ParserLogger logger;
    private ActivityResultLauncher<Intent> customTabsLauncher;
    private boolean isLauncherRegistered = false;
    private boolean isAuthInProgress = false;
    private OAuthCallback callback;
    private String pendingReturnUrl;
    private String pendingAuthUrl;

    private static final String TOKEN_PREFS_NAME = "oauth_tokens_dummy";
    
    // Константы для OAuth
    private static final String REDIRECT_URI = "http://localhost/oauth2callback";
    private static final String CLIENT_ID = "220335438906-n0bj5hqf2rhdkqdl67m5dtrv53b9h74g.apps.googleusercontent.com";
    private static final int REQUEST_CODE_OAUTH = 2001;

    public interface OAuthCallback {
        void onSuccess();
        void onError(String error);
        void onCancel();
    }

    public CustomTabsOAuthManager(AppCompatActivity activity) {
        this.activity = activity;
        this.logger = new ParserLogger(activity, TAG);
        logger.log("CustomTabsOAuthManager initialized (без собственного client_id)");
        registerLauncher();
    }

    private void registerLauncher() {
        if (isLauncherRegistered || activity == null) return;
        try {
            customTabsLauncher = activity.registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    logger.log("Custom Tabs closed, resultCode=" + result.getResultCode());
                    isAuthInProgress = false;
                    
                    // Обрабатываем результат от OAuthRedirectActivity
                    Intent data = result.getData();
                    if (data != null) {
                        String token = data.getStringExtra("token");
                        String authCode = data.getStringExtra("auth_code");
                        if (token != null || authCode != null) {
                            logger.log("Token/AuthCode received from OAuthRedirectActivity!");
                            if (callback != null) callback.onSuccess();
                            return;
                        }
                    }
                    
                    if (result.getResultCode() == Activity.RESULT_OK) {
                        logger.log("Auth tab finished with RESULT_OK");
                        if (callback != null) callback.onSuccess();
                    } else if (result.getResultCode() == Activity.RESULT_CANCELED) {
                        logger.log("Auth cancelled by user");
                        if (callback != null) callback.onCancel();
                    } else {
                        logger.log("Auth tab finished with unknown result");
                        if (callback != null) callback.onSuccess();
                    }
                }
            );
            isLauncherRegistered = true;
            logger.log("Custom Tabs launcher registered");
        } catch (Exception e) {
            logger.logException("Failed to register launcher", e);
        }
    }

    public void setCallback(OAuthCallback callback) {
        this.callback = callback;
    }

    public void startAuth(String authUrl, String returnUrl) {
        if (authUrl == null || authUrl.isEmpty()) {
            logger.logError("startAuth: authUrl is null or empty", null);
            if (callback != null) callback.onError("URL авторизации пуст");
            return;
        }
        if (isAuthInProgress) {
            logger.log("Auth already in progress, skipping");
            return;
        }
        
        pendingAuthUrl = authUrl;
        logger.log("Starting Custom Tabs auth with URL: " + redactUrl(authUrl));
        isAuthInProgress = true;
        this.pendingReturnUrl = returnUrl;

        if (customTabsLauncher == null) {
            registerLauncher();
            if (customTabsLauncher == null) {
                if (callback != null) callback.onError("Ошибка инициализации");
                isAuthInProgress = false;
                return;
            }
        }

        try {
            CustomTabsIntent.Builder builder = new CustomTabsIntent.Builder();
            builder.setToolbarColor(ContextCompat.getColor(activity, android.R.color.holo_blue_dark));
            builder.setShowTitle(true);
            builder.setUrlBarHidingEnabled(true);
            CustomTabsIntent customTabsIntent = builder.build();
            Intent intent = customTabsIntent.intent;
            intent.setData(Uri.parse(authUrl));
            intent.addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY);
            
            customTabsLauncher.launch(intent);
            logger.log("Custom Tabs opened");
        } catch (Exception e) {
            logger.logException("Failed to open Custom Tabs", e);
            try {
                Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(authUrl));
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                activity.startActivity(intent);
                logger.log("Opened in system browser as fallback");
            } catch (Exception ex) {
                logger.logException("Failed to open fallback browser", ex);
                if (callback != null) callback.onError("Не удалось открыть браузер");
                isAuthInProgress = false;
            }
        }
    }

    // Запуск авторизации через OAuthRedirectActivity
    public void startGoogleAuthWithRedirect() {
        logger.log("startGoogleAuthWithRedirect called");
        // Используем redirect_uri, который перехватывает OAuthRedirectActivity
        String authUrl = "https://accounts.google.com/o/oauth2/v2/auth" +
                "?client_id=" + CLIENT_ID +
                "&redirect_uri=" + REDIRECT_URI +
                "&response_type=token" +
                "&scope=email%20profile" +
                "&prompt=select_account";
        startAuth(authUrl, null);
    }

    public void startPinterestAuth() {
        logger.log("startPinterestAuth called");
        String authUrl = "https://www.pinterest.com/oauth/" +
                "?client_id=507909475032614448" +
                "&redirect_uri=" + REDIRECT_URI +
                "&response_type=code" +
                "&scope=user_accounts:read";
        startAuth(authUrl, null);
    }

    public void startGoogleAuth(String returnUrl) {
        logger.log("startGoogleAuth(String) called");
        startGoogleAuthWithRedirect();
    }

    public void startGoogleAuth() {
        startGoogleAuth(null);
    }

    public boolean isAuthInProgress() {
        return isAuthInProgress;
    }

    public String getPendingReturnUrl() {
        return pendingReturnUrl;
    }

    public void clearPendingReturnUrl() {
        pendingReturnUrl = null;
    }

    public void clearTokens() {
        logger.log("clearTokens called (no-op)");
        SharedPreferences prefs = activity.getSharedPreferences(TOKEN_PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().clear().apply();
    }

    public String getSavedEmail() {
        logger.log("getSavedEmail called, returning empty string");
        return "";
    }

    public boolean isAuthorized() {
        logger.log("isAuthorized called, returning false");
        return false;
    }

    public void onTokenReceived(String token, String email, String displayName) {
        logger.log("onTokenReceived called, but tokens are not stored in this simplified version");
    }

    private String redactUrl(String url) {
        if (url == null) return null;
        return url.replaceAll("code=[^&]+", "code=***")
                .replaceAll("access_token=[^&]+", "access_token=***")
                .replaceAll("id_token=[^&]+", "id_token=***");
    }

    public String extractTokenFromUrl(String url) {
        if (url == null) return null;
        
        int fragmentIndex = url.indexOf('#');
        if (fragmentIndex != -1) {
            String fragment = url.substring(fragmentIndex);
            Pattern accessPattern = Pattern.compile("[?#&]access_token=([^&]+)");
            Matcher accessMatcher = accessPattern.matcher(fragment);
            if (accessMatcher.find()) {
                try { return java.net.URLDecoder.decode(accessMatcher.group(1), "UTF-8"); }
                catch (Exception e) { return accessMatcher.group(1); }
            }
            Pattern idPattern = Pattern.compile("[?#&]id_token=([^&]+)");
            Matcher idMatcher = idPattern.matcher(fragment);
            if (idMatcher.find()) {
                try { return java.net.URLDecoder.decode(idMatcher.group(1), "UTF-8"); }
                catch (Exception e) { return idMatcher.group(1); }
            }
        }
        
        Pattern accessPattern = Pattern.compile("[?&]access_token=([^&]+)");
        Matcher accessMatcher = accessPattern.matcher(url);
        if (accessMatcher.find()) {
            try { return java.net.URLDecoder.decode(accessMatcher.group(1), "UTF-8"); }
            catch (Exception e) { return accessMatcher.group(1); }
        }
        Pattern idPattern = Pattern.compile("[?&]id_token=([^&]+)");
        Matcher idMatcher = idPattern.matcher(url);
        if (idMatcher.find()) {
            try { return java.net.URLDecoder.decode(idMatcher.group(1), "UTF-8"); }
            catch (Exception e) { return idMatcher.group(1); }
        }
        
        Pattern codePattern = Pattern.compile("[?&]code=([^&]+)");
        Matcher codeMatcher = codePattern.matcher(url);
        if (codeMatcher.find()) {
            try { return java.net.URLDecoder.decode(codeMatcher.group(1), "UTF-8"); }
            catch (Exception e) { return codeMatcher.group(1); }
        }
        
        return null;
    }

    public void handleOAuthResult(int resultCode, Intent data) {
        if (resultCode == Activity.RESULT_OK && data != null) {
            String token = data.getStringExtra("token");
            String authCode = data.getStringExtra("auth_code");
            String email = data.getStringExtra("email");
            
            if (token != null) {
                logger.log("Token received from OAuthRedirectActivity");
                isAuthInProgress = false;
                if (callback != null) callback.onSuccess();
                return;
            }
            if (authCode != null) {
                logger.log("Auth code received from OAuthRedirectActivity");
                isAuthInProgress = false;
                if (callback != null) callback.onSuccess();
                return;
            }
        }
        
        if (resultCode == Activity.RESULT_CANCELED) {
            logger.log("OAuth cancelled by user");
            isAuthInProgress = false;
            if (callback != null) callback.onCancel();
        }
    }

    public void destroy() {
        logger.close();
    }
}