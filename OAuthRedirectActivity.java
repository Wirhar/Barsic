package com.my.rnbarsic;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import libcore.util.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import libcore.util.Nullable;

/**
 * Activity для перехвата redirect URI:
 * - http://localhost/oauth2callback
 * - com.my.rnbarsic://oauth2callback
 * - https://accounts.google.com/gsi/transform
 */
public class OAuthRedirectActivity extends AppCompatActivity {

    private static final String TAG = "OAuthRedirectActivity";
    private ParserLogger logger;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        logger = new ParserLogger(this, TAG);
        logger.log("OAuthRedirectActivity created");
        handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        if (intent == null) {
            logger.logError("Intent is null", null);
            setResult(RESULT_CANCELED);
            finish();
            return;
        }

        Uri uri = intent.getData();
        if (uri == null) {
            logger.logError("Intent data (URI) is null", null);
            setResult(RESULT_CANCELED);
            finish();
            return;
        }

        String url = uri.toString();
        logger.log("Redirect URI: " + url);

        // Извлекаем токен из URL (из фрагмента или параметров)
        String token = extractTokenFromUrl(url);
        
        if (token != null) {
            logger.log("Token extracted: " + token.substring(0, Math.min(20, token.length())) + "...");
            Intent resultIntent = new Intent();
            resultIntent.putExtra("token", token);
            // Также передаём email, если есть
            String email = extractEmailFromUrl(url);
            if (email != null) {
                resultIntent.putExtra("email", email);
            }
            setResult(RESULT_OK, resultIntent);
            Toast.makeText(this, "✅ Токен получен", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        // Извлекаем auth code
        String code = uri.getQueryParameter("code");
        if (code != null && !code.isEmpty()) {
            logger.log("Authorization code received, length: " + code.length());
            Intent resultIntent = new Intent();
            resultIntent.putExtra("auth_code", code);
            setResult(RESULT_OK, resultIntent);
            Toast.makeText(this, "✅ Код авторизации получен", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        // Извлекаем state (иногда полезен)
        String state = uri.getQueryParameter("state");
        if (state != null) {
            logger.log("State: " + state);
        }

        String error = uri.getQueryParameter("error");
        if (error != null) {
            logger.logError("Authorization error: " + error, null);
            Toast.makeText(this, "❌ Ошибка: " + error, Toast.LENGTH_LONG).show();
            setResult(RESULT_CANCELED);
            finish();
            return;
        }

        logger.log("No token or code found in redirect");
        Toast.makeText(this, "Не удалось получить токен", Toast.LENGTH_SHORT).show();
        setResult(RESULT_CANCELED);
        finish();
    }

    private String extractTokenFromUrl(String url) {
        if (url == null) return null;
        
        // Проверяем фрагмент (#access_token=... или #id_token=...)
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
        
        // Проверяем параметры запроса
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
        
        // Проверяем code (иногда это тоже токен)
        Pattern codePattern = Pattern.compile("[?&]code=([^&]+)");
        Matcher codeMatcher = codePattern.matcher(url);
        if (codeMatcher.find()) {
            try { return java.net.URLDecoder.decode(codeMatcher.group(1), "UTF-8"); }
            catch (Exception e) { return codeMatcher.group(1); }
        }
        
        return null;
    }

    private String extractEmailFromUrl(String url) {
        if (url == null) return null;
        Pattern pattern = Pattern.compile("[?#&]email=([^&]+)");
        Matcher matcher = pattern.matcher(url);
        if (matcher.find()) {
            try { return java.net.URLDecoder.decode(matcher.group(1), "UTF-8"); }
            catch (Exception e) { return matcher.group(1); }
        }
        return null;
    }
}