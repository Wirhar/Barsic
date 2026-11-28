package com.my.rnbarsic;

import android.app.AlertDialog;
import android.content.Context;
import android.webkit.WebView;
import android.widget.Toast;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.List;

public class PasswordAutofillHelper {

    private final Context context;
    private WebView webView;
    private final PasswordManager passwordManager;
    private ParserLogger logger;
    
    private boolean isSavingInProgress = false;
    private String lastSavedLogin = null;
    private String lastSavedUrl = null;
    private String lastSavedPassword = null;
    
    private boolean isDetectorInstalled = false;
    private String lastCheckedUrl = null;
    private long lastCheckTime = 0;
    private static final long CHECK_COOLDOWN_MS = 5000;
    
    private boolean isAutofillDialogShowing = false;
    private String currentPageUrl = null;
    private boolean passwordsLoadedForCurrentPage = false;
    private List<PasswordItem> cachedPasswords = null;
    
    // Callback для показа плавающей кнопки
    private FloatingButtonCallback floatingButtonCallback;

    public interface FloatingButtonCallback {
        void showFloatingButton();
        void hideFloatingButton();
    }

    public PasswordAutofillHelper(Context context, WebView webView) {
        this.context = context;
        this.webView = webView;
        this.passwordManager = PasswordManager.getInstance(context);
        this.logger = new ParserLogger(context, "PasswordAutofillHelper");
        logger.log("PasswordAutofillHelper initialized");
    }

    public void setFloatingButtonCallback(FloatingButtonCallback callback) {
        this.floatingButtonCallback = callback;
    }

    public void setWebView(WebView webView) {
        this.webView = webView;
        this.isDetectorInstalled = false;
        this.lastCheckedUrl = null;
        this.passwordsLoadedForCurrentPage = false;
        this.cachedPasswords = null;
        if (webView != null) {
            this.currentPageUrl = webView.getUrl();
        }
    }

    /**
     * Проверяет страницу на наличие формы входа.
     * Только загружает пароли в кэш.
     */
    public void checkForLoginForm(String url) {
        logger.log("=== checkForLoginForm START ===");
        logger.log("URL: " + url);
        
        if (url == null || url.startsWith("file://") || url.contains("accounts.google.com") || url.contains("oauth")) {
            logger.log("Skipping: invalid URL");
            return;
        }

        this.currentPageUrl = url;

        long now = System.currentTimeMillis();
        if (lastCheckedUrl != null && lastCheckedUrl.equals(url) && (now - lastCheckTime) < CHECK_COOLDOWN_MS) {
            logger.log("Skipping: URL checked recently (" + (now - lastCheckTime) + "ms ago)");
            return;
        }
        lastCheckedUrl = url;
        lastCheckTime = now;

        if (!isLoginFormPage(url)) {
            logger.log("URL does not look like a login page, skipping");
            return;
        }

        logger.log("Page looks like login form, setting up autofill detectors");
        
        isDetectorInstalled = false;
        injectFormDetectionJs();

        if (!passwordsLoadedForCurrentPage) {
            logger.log("Loading passwords into cache for: " + url);
            passwordManager.findPasswordForUrl(url, new PasswordManager.PasswordFindCallback() {
                @Override
                public void onFound(List<PasswordItem> items) {
                    if (!items.isEmpty()) {
                        cachedPasswords = items;
                        passwordsLoadedForCurrentPage = true;
                        logger.log("Cached " + items.size() + " passwords for: " + url);
                    } else {
                        logger.log("No saved passwords for: " + url);
                        cachedPasswords = null;
                    }
                }

                @Override
                public void onNotFound() {
                    logger.log("No saved passwords for: " + url);
                    cachedPasswords = null;
                }

                @Override
                public void onError(String error) {
                    logger.logError("Autofill check error", new Exception(error));
                    cachedPasswords = null;
                }
            });
        }
        
        logger.log("=== checkForLoginForm END ===");
    }

    private boolean isLoginFormPage(String url) {
        if (url == null) return false;
        String lower = url.toLowerCase();
        return lower.contains("/login") || 
               lower.contains("/signin") || 
               lower.contains("/sign-in") ||
               lower.contains("/auth") ||
               lower.contains("/oauth") ||
               lower.contains("/register") ||
               lower.contains("/sign-up") ||
               lower.contains("/signup") ||
               lower.contains("/account") ||
               lower.contains("/profile") ||
               lower.contains("/cabinet") ||
               lower.contains("/lk");
    }

    /**
     * Внедряет JS для отслеживания фокуса на полях ввода.
     * При фокусе показывает плавающую кнопку.
     */
    private void injectFormDetectionJs() {
        if (webView == null) {
            logger.log("injectFormDetectionJs: webView is null!");
            return;
        }
        
        if (isDetectorInstalled) {
            logger.log("Detector already installed, skipping");
            return;
        }
        
        logger.log("Injecting form field detector...");
        
        String jsCode = "javascript:(function() {" +
            "if (window.__passwordDetectorInstalled) {" +
            "    console.log('[Password] Detector already installed');" +
            "    return;" +
            "}" +
            "window.__passwordDetectorInstalled = true;" +
            "console.log('[Password] Field detector installed');" +
            
            // Функция для уведомления Android о фокусе на поле
            "function notifyFieldFocused(field, type) {" +
            "    if (window.__notifyShowing) return;" +
            "    window.__notifyShowing = true;" +
            "    " +
            "    var fieldInfo = {" +
            "        type: type," +
            "        tagName: field.tagName," +
            "        id: field.id || ''," +
            "        name: field.name || ''," +
            "        className: field.className || ''" +
            "    };" +
            "    " +
            "    if (window.Android && window.Android.onFieldFocused) {" +
            "        window.Android.onFieldFocused(JSON.stringify(fieldInfo));" +
            "    }" +
            "    " +
            "    setTimeout(function() { window.__notifyShowing = false; }, 1000);" +
            "}" +
            
            // Функция для поиска полей формы
            "function findFormFields() {" +
            "    var loginField = null;" +
            "    var passField = null;" +
            "    var form = null;" +
            "    " +
            "    var loginSelectors = ['input[type=\"email\"]', 'input[type=\"text\"]', 'input[name=\"login\"]', " +
            "    'input[name=\"email\"]', 'input[name=\"username\"]', 'input[name=\"user\"]', " +
            "    'input[id*=\"login\"]', 'input[id*=\"email\"]', 'input[id*=\"user\"]', " +
            "    'input[placeholder*=\"email\"]', 'input[placeholder*=\"логин\"]', " +
            "    'input[placeholder*=\"Login\"]', 'input[placeholder*=\"Email\"]'];" +
            "    " +
            "    for (var i = 0; i < loginSelectors.length; i++) {" +
            "        var el = document.querySelector(loginSelectors[i]);" +
            "        if (el && el.offsetParent !== null) { loginField = el; break; }" +
            "    }" +
            "    " +
            "    if (!loginField) {" +
            "        var inputs = document.querySelectorAll('input');" +
            "        for (var i = 0; i < inputs.length; i++) {" +
            "            var inp = inputs[i];" +
            "            if (inp.type !== 'password' && inp.type !== 'hidden' && inp.type !== 'submit' && " +
            "                inp.offsetParent !== null && inp.type !== 'checkbox' && inp.type !== 'radio') {" +
            "                loginField = inp; break;" +
            "            }" +
            "        }" +
            "    }" +
            "    " +
            "    var passSelectors = ['input[type=\"password\"]', 'input[name=\"password\"]', " +
            "    'input[id*=\"password\"]', 'input[placeholder*=\"пароль\"]', 'input[placeholder*=\"Password\"]'];" +
            "    for (var i = 0; i < passSelectors.length; i++) {" +
            "        var el = document.querySelector(passSelectors[i]);" +
            "        if (el && el.offsetParent !== null) { passField = el; break; }" +
            "    }" +
            "    " +
            "    if (loginField && passField) {" +
            "        form = loginField.closest('form');" +
            "        if (!form) form = passField.closest('form');" +
            "        return { loginField: loginField, passField: passField, form: form };" +
            "    }" +
            "    return null;" +
            "}" +
            
            // Установка слушателей
            "function setupFieldListeners() {" +
            "    var fields = findFormFields();" +
            "    if (!fields) {" +
            "        console.log('[Password] No login/password fields found');" +
            "        return;" +
            "    }" +
            "    " +
            "    console.log('[Password] Found login and password fields');" +
            "    " +
            "    // Обработчик фокуса для поля логина" +
            "    if (fields.loginField && !fields.loginField.__listenerAdded) {" +
            "        fields.loginField.__listenerAdded = true;" +
            "        fields.loginField.addEventListener('focus', function(e) {" +
            "            console.log('[Password] Login field focused');" +
            "            notifyFieldFocused(this, 'login');" +
            "        });" +
            "        fields.loginField.addEventListener('click', function(e) {" +
            "            console.log('[Password] Login field clicked');" +
            "            notifyFieldFocused(this, 'login');" +
            "        });" +
            "    }" +
            "    " +
            "    // Обработчик фокуса для поля пароля" +
            "    if (fields.passField && !fields.passField.__listenerAdded) {" +
            "        fields.passField.__listenerAdded = true;" +
            "        fields.passField.addEventListener('focus', function(e) {" +
            "            console.log('[Password] Password field focused');" +
            "            notifyFieldFocused(this, 'password');" +
            "        });" +
            "        fields.passField.addEventListener('click', function(e) {" +
            "            console.log('[Password] Password field clicked');" +
            "            notifyFieldFocused(this, 'password');" +
            "        });" +
            "    }" +
            "    " +
            "    // Отслеживаем отправку формы" +
            "    if (fields.form && !fields.form.__submitListenerAdded) {" +
            "        fields.form.__submitListenerAdded = true;" +
            "        fields.form.addEventListener('submit', function(e) {" +
            "            console.log('[Password] Form submitted');" +
            "            var login = fields.loginField ? fields.loginField.value : '';" +
            "            var password = fields.passField ? fields.passField.value : '';" +
            "            if (login && password && window.Android && window.Android.onLoginSubmit) {" +
            "                window.Android.onLoginSubmit(JSON.stringify({" +
            "                    login: login," +
            "                    password: password" +
            "                }));" +
            "            }" +
            "        });" +
            "    }" +
            "}" +
            
            // Запускаем установку слушателей многократно
            "function trySetup() {" +
            "    if (document.readyState === 'complete' || document.readyState === 'interactive') {" +
            "        setupFieldListeners();" +
            "    } else {" +
            "        setTimeout(trySetup, 500);" +
            "    }" +
            "}" +
            
            "trySetup();" +
            "setTimeout(setupFieldListeners, 1000);" +
            "setTimeout(setupFieldListeners, 2000);" +
            "setTimeout(setupFieldListeners, 3000);" +
            "setInterval(setupFieldListeners, 5000);" +
            
            // MutationObserver для отслеживания появления новых полей
            "var observer = new MutationObserver(function() {" +
            "    setupFieldListeners();" +
            "});" +
            "observer.observe(document.body, { childList: true, subtree: true, attributes: true });" +
            "console.log('[Password] Field detector fully installed');" +
            "})();";
            
        webView.evaluateJavascript(jsCode, null);
        isDetectorInstalled = true;
        logger.log("Field detector injected successfully");
    }

    /**
     * Обрабатывает фокус на поле ввода.
     * ПОКАЗЫВАЕТ ПЛАВАЮЩУЮ КНОПКУ.
     */
    public void onFieldFocused(String jsonData) {
        logger.log("=== onFieldFocused CALLED ===");
        logger.log("jsonData: " + jsonData);
        
        // Если диалог уже показан - скрываем кнопку
        if (isAutofillDialogShowing) {
            logger.log("Dialog showing, hiding button");
            if (floatingButtonCallback != null) {
                floatingButtonCallback.hideFloatingButton();
            }
            return;
        }
        
        // Если пароли уже загружены - показываем кнопку
        if (passwordsLoadedForCurrentPage && cachedPasswords != null && !cachedPasswords.isEmpty()) {
            logger.log("Showing floating button");
            if (floatingButtonCallback != null) {
                floatingButtonCallback.showFloatingButton();
            }
            return;
        }
        
        // Если пароли ещё не загружены - загружаем
        if (!passwordsLoadedForCurrentPage && currentPageUrl != null) {
            logger.log("Passwords not loaded yet, loading now");
            passwordManager.findPasswordForUrl(currentPageUrl, new PasswordManager.PasswordFindCallback() {
                @Override
                public void onFound(List<PasswordItem> items) {
                    if (!items.isEmpty()) {
                        cachedPasswords = items;
                        passwordsLoadedForCurrentPage = true;
                        logger.log("Loaded " + items.size() + " passwords for autofill");
                        if (floatingButtonCallback != null) {
                            floatingButtonCallback.showFloatingButton();
                        }
                    } else {
                        logger.log("No passwords found for autofill");
                        cachedPasswords = null;
                        if (floatingButtonCallback != null) {
                            floatingButtonCallback.hideFloatingButton();
                        }
                        Toast.makeText(context, "Нет сохранённых паролей для этого сайта", Toast.LENGTH_SHORT).show();
                    }
                }
                @Override
                public void onNotFound() {
                    logger.log("No passwords found for autofill");
                    cachedPasswords = null;
                    if (floatingButtonCallback != null) {
                        floatingButtonCallback.hideFloatingButton();
                    }
                    Toast.makeText(context, "Нет сохранённых паролей для этого сайта", Toast.LENGTH_SHORT).show();
                }
                @Override
                public void onError(String error) {
                    logger.logError("Error loading passwords for autofill", new Exception(error));
                    cachedPasswords = null;
                    if (floatingButtonCallback != null) {
                        floatingButtonCallback.hideFloatingButton();
                    }
                    Toast.makeText(context, "Ошибка загрузки паролей: " + error, Toast.LENGTH_SHORT).show();
                }
            });
            return;
        }
        
        // Если паролей нет в кэше
        if (cachedPasswords == null || cachedPasswords.isEmpty()) {
            logger.log("No passwords in cache");
            if (floatingButtonCallback != null) {
                floatingButtonCallback.hideFloatingButton();
            }
        }
    }
    
    /**
     * Открывает диалог со списком сохранённых паролей.
     * Вызывается по нажатию на плавающую кнопку.
     */
    public void showAutofillDialog() {
        if (cachedPasswords == null || cachedPasswords.isEmpty()) {
            logger.log("No cached passwords to show");
            Toast.makeText(context, "Нет сохранённых паролей для этого сайта", Toast.LENGTH_SHORT).show();
            return;
        }
        
        if (isAutofillDialogShowing) {
            logger.log("Dialog already showing");
            return;
        }
        
        isAutofillDialogShowing = true;
        logger.log("Showing autofill dialog with " + cachedPasswords.size() + " entries");
        
        // Скрываем плавающую кнопку
        if (floatingButtonCallback != null) {
            floatingButtonCallback.hideFloatingButton();
        }
        
        String[] accountNames = new String[cachedPasswords.size() + 1];
        for (int i = 0; i < cachedPasswords.size(); i++) {
            PasswordItem item = cachedPasswords.get(i);
            String display = item.getLogin();
            if (item.getSiteName() != null && !item.getSiteName().isEmpty()) {
                display = item.getSiteName() + " - " + display;
            }
            accountNames[i] = display;
        }
        accountNames[cachedPasswords.size()] = "➕ Добавить новый пароль";
        
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle("🔐 Выберите учётную запись")
                .setItems(accountNames, (dialog, which) -> {
                    isAutofillDialogShowing = false;
                    
                    if (which == cachedPasswords.size()) {
                        showAddPasswordDialog();
                        return;
                    }
                    
                    PasswordItem selected = cachedPasswords.get(which);
                    fillFormFields(selected);
                    Toast.makeText(context, "✅ Поля заполнены для " + selected.getLogin(), Toast.LENGTH_SHORT).show();
                    logger.log("User selected autofill for: " + selected.getLogin());
                })
                .setNegativeButton("✖ Закрыть", (dialog, which) -> {
                    isAutofillDialogShowing = false;
                    logger.log("User closed autofill dialog");
                })
                .setOnDismissListener(dialog -> {
                    isAutofillDialogShowing = false;
                })
                .show();
    }
    
    /**
     * Скрывает плавающую кнопку
     */
    public void hideFloatingButton() {
        if (floatingButtonCallback != null) {
            floatingButtonCallback.hideFloatingButton();
        }
    }
    
    private void showAddPasswordDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle("➕ Добавить пароль");
        
        final android.widget.EditText loginInput = new android.widget.EditText(context);
        loginInput.setHint("Логин или email");
        loginInput.setTextColor(android.graphics.Color.WHITE);
        loginInput.setHintTextColor(android.graphics.Color.GRAY);
        
        final android.widget.EditText passwordInput = new android.widget.EditText(context);
        passwordInput.setHint("Пароль");
        passwordInput.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        passwordInput.setTextColor(android.graphics.Color.WHITE);
        passwordInput.setHintTextColor(android.graphics.Color.GRAY);
        
        android.widget.LinearLayout layout = new android.widget.LinearLayout(context);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        layout.setPadding(40, 20, 40, 20);
        layout.addView(loginInput);
        layout.addView(passwordInput);
        
        builder.setView(layout);
        builder.setPositiveButton("Сохранить", (dialog, which) -> {
            String login = loginInput.getText().toString().trim();
            String password = passwordInput.getText().toString().trim();
            if (login.isEmpty() || password.isEmpty()) {
                Toast.makeText(context, "Заполните все поля", Toast.LENGTH_SHORT).show();
                return;
            }
            if (currentPageUrl != null) {
                String siteName = getSiteNameFromUrl(currentPageUrl);
                autoSavePassword(currentPageUrl, login, password);
            } else {
                Toast.makeText(context, "Неизвестный URL", Toast.LENGTH_SHORT).show();
            }
        });
        builder.setNegativeButton("Отмена", null);
        builder.show();
    }

    /**
     * Обрабатывает отправку формы для сохранения пароля.
     */
    public void onLoginSubmit(String jsonData) {
        logger.log("=== onLoginSubmit CALLED ===");
        logger.log("jsonData: " + jsonData);
        
        if (isSavingInProgress) {
            logger.log("Saving already in progress, skipping");
            return;
        }
        
        try {
            JSONObject obj = new JSONObject(jsonData);
            String login = obj.optString("login", "");
            String password = obj.optString("password", "");
            
            logger.log("Login: " + login);
            logger.log("Password length: " + (password != null ? password.length() : 0));
            
            if (login.isEmpty() || password.isEmpty() || login.length() < 2 || password.length() < 2) {
                logger.log("Login or password too short, skipping");
                return;
            }
            
            String currentUrl = webView != null ? webView.getUrl() : null;
            if (currentUrl == null) currentUrl = currentPageUrl;
            
            if (currentUrl != null && !currentUrl.contains("accounts.google.com") && 
                !currentUrl.contains("oauth") && !currentUrl.contains("gsi")) {
                logger.log("Saving password for: " + currentUrl);
                autoSavePassword(currentUrl, login, password);
            } else {
                logger.log("URL contains OAuth, delaying save");
                lastSavedLogin = login;
                lastSavedPassword = password;
            }
            
        } catch (JSONException e) {
            logger.logError("Failed to parse login data: " + jsonData, e);
        }
        logger.log("=== onLoginSubmit END ===");
    }

    public void onLoginDataDetected(String jsonData) {
        logger.log("=== onLoginDataDetected CALLED ===");
        logger.log("jsonData: " + jsonData);
        
        if (isSavingInProgress) {
            logger.log("Saving already in progress, skipping");
            return;
        }
        
        try {
            JSONObject obj = new JSONObject(jsonData);
            String login = obj.optString("login", "");
            String password = obj.optString("password", "");
            
            logger.log("Parsed login: '" + login + "'");
            logger.log("Parsed password length: " + (password != null ? password.length() : 0));
            
            if (login.isEmpty() || password.isEmpty() || login.length() < 2 || password.length() < 2) {
                logger.log("Login or password too short, skipping");
                return;
            }

            if (isPasswordFromAutofill(login, password)) {
                logger.log("Password appears to be from autofill, skipping save");
                return;
            }
            
            String currentUrl = webView != null ? webView.getUrl() : null;
            if (currentUrl == null) currentUrl = currentPageUrl;
            
            if (currentUrl != null && !currentUrl.contains("accounts.google.com") && 
                !currentUrl.contains("oauth") && !currentUrl.contains("gsi")) {
                logger.log("SAVING: URL is valid, auto-saving password");
                autoSavePassword(currentUrl, login, password);
            } else {
                logger.log("URL contains OAuth, delaying save");
                lastSavedLogin = login;
                lastSavedPassword = password;
            }
        } catch (JSONException e) {
            logger.logError("Failed to parse login data: " + jsonData, e);
        } catch (Exception e) {
            logger.logError("Unexpected error in onLoginDataDetected", e);
        }
        logger.log("=== onLoginDataDetected END ===");
    }

    private boolean isPasswordFromAutofill(String login, String password) {
        if (lastSavedUrl != null && lastSavedLogin != null && lastSavedLogin.equals(login)) {
            logger.log("Password matches last saved for this URL, likely autofill");
            return true;
        }
        return false;
    }

    private void autoSavePassword(String url, String login, String password) {
        logger.log("=== autoSavePassword START ===");
        logger.log("URL: " + url);
        logger.log("Login: " + login);
        
        if (isSavingInProgress) {
            logger.log("Saving already in progress, skipping");
            return;
        }
        if (login == null || password == null || login.isEmpty() || password.isEmpty() || login.length() < 2 || password.length() < 2) {
            logger.log("Login or password is too short, skipping");
            return;
        }
        if (url == null || url.isEmpty() || url.contains("accounts.google.com") || url.contains("oauth") || url.contains("gsi")) {
            logger.log("Invalid URL for saving: " + url);
            return;
        }
        
        if (lastSavedUrl != null && lastSavedUrl.equals(url) && 
            lastSavedLogin != null && lastSavedLogin.equals(login)) {
            logger.log("Already saved for this URL/login, skipping");
            return;
        }
        
        isSavingInProgress = true;
        String siteName = getSiteNameFromUrl(url);
        logger.log("Site name: " + siteName);
        
        passwordManager.findPasswordForUrl(url, new PasswordManager.PasswordFindCallback() {
            @Override
            public void onFound(List<PasswordItem> items) {
                logger.log("Found " + items.size() + " existing passwords for URL");
                for (PasswordItem item : items) {
                    if (item.getLogin() != null && item.getLogin().equals(login)) {
                        logger.log("Password already saved for: " + login + " on " + siteName);
                        isSavingInProgress = false;
                        if (cachedPasswords == null) {
                            cachedPasswords = items;
                            passwordsLoadedForCurrentPage = true;
                        }
                        return;
                    }
                }
                performAutoSave(url, siteName, login, password);
            }

            @Override
            public void onNotFound() {
                logger.log("No existing passwords for URL, saving");
                performAutoSave(url, siteName, login, password);
            }

            @Override
            public void onError(String error) {
                logger.logError("Error checking existing passwords", new Exception(error));
                performAutoSave(url, siteName, login, password);
            }
        });
        logger.log("=== autoSavePassword END ===");
    }
    
    private void performAutoSave(String url, String siteName, String login, String password) {
        logger.log("=== performAutoSave START ===");
        logger.log("Saving for: " + siteName + " (" + login + ")");
        
        passwordManager.savePassword(siteName, url, login, password, new PasswordManager.PasswordCallback() {
            @Override
            public void onResult(PasswordItem item, boolean success) {
                isSavingInProgress = false;
                if (success) {
                    lastSavedUrl = url;
                    lastSavedLogin = login;
                    lastSavedPassword = password;
                    logger.log("✅ Password auto-saved for: " + siteName + " (" + login + ")");
                    Toast.makeText(context, "🔐 Пароль сохранён для " + siteName, Toast.LENGTH_SHORT).show();
                    if (cachedPasswords != null) {
                        boolean exists = false;
                        for (PasswordItem p : cachedPasswords) {
                            if (p.getLogin() != null && p.getLogin().equals(login)) {
                                exists = true;
                                break;
                            }
                        }
                        if (!exists) {
                            cachedPasswords.add(item);
                        }
                    } else {
                        cachedPasswords = new java.util.ArrayList<>();
                        cachedPasswords.add(item);
                        passwordsLoadedForCurrentPage = true;
                    }
                } else {
                    logger.log("❌ Failed to auto-save password for: " + siteName);
                }
            }

            @Override
            public void onError(String error) {
                isSavingInProgress = false;
                logger.logError("Auto-save error", new Exception(error));
            }
        });
        logger.log("=== performAutoSave END ===");
    }

    private String getSiteNameFromUrl(String url) {
        if (url == null) return "Сайт";
        try {
            android.net.Uri uri = android.net.Uri.parse(url);
            String host = uri.getHost();
            if (host == null) return "Сайт";
            host = host.replaceFirst("^www\\.", "");
            String[] parts = host.split("\\.");
            if (parts.length > 0 && !parts[0].isEmpty()) {
                return parts[0].substring(0, 1).toUpperCase() + parts[0].substring(1);
            }
            return host;
        } catch (Exception e) {
            return "Сайт";
        }
    }

    private void fillFormFields(PasswordItem item) {
        if (webView == null) return;
        
        String escapedLogin = escapeJsString(item.getLogin());
        String escapedPassword = escapeJsString(item.getPassword());

        String jsCode = "javascript:(function() {" +
                "var loginField = null;" +
                "var passField = null;" +

                "var loginSelectors = ['input[type=\"email\"]', 'input[type=\"text\"]', 'input[name=\"login\"]', " +
                "'input[name=\"email\"]', 'input[name=\"username\"]', 'input[name=\"user\"]', " +
                "'input[id*=\"login\"]', 'input[id*=\"email\"]', 'input[id*=\"user\"]', " +
                "'input[placeholder*=\"email\"]', 'input[placeholder*=\"логин\"]', " +
                "'input[placeholder*=\"Login\"]', 'input[placeholder*=\"Email\"]'];" +
                "for (var i = 0; i < loginSelectors.length; i++) {" +
                "    var el = document.querySelector(loginSelectors[i]);" +
                "    if (el && el.offsetParent !== null) { loginField = el; break; }" +
                "}" +
                "if (!loginField) {" +
                "    var inputs = document.querySelectorAll('input');" +
                "    for (var i = 0; i < inputs.length; i++) {" +
                "        var inp = inputs[i];" +
                "        if (inp.type !== 'password' && inp.type !== 'hidden' && inp.type !== 'submit' && inp.offsetParent !== null) {" +
                "            loginField = inp; break;" +
                "        }" +
                "    }" +
                "}" +

                "var passSelectors = ['input[type=\"password\"]', 'input[name=\"password\"]', " +
                "'input[id*=\"password\"]', 'input[placeholder*=\"пароль\"]', 'input[placeholder*=\"Password\"]'];" +
                "for (var i = 0; i < passSelectors.length; i++) {" +
                "    var el = document.querySelector(passSelectors[i]);" +
                "    if (el && el.offsetParent !== null) { passField = el; break; }" +
                "}" +

                "if (loginField) {" +
                "    loginField.value = '" + escapedLogin + "';" +
                "    loginField.dispatchEvent(new Event('input', { bubbles: true }));" +
                "    loginField.dispatchEvent(new Event('change', { bubbles: true }));" +
                "    loginField.dispatchEvent(new Event('blur', { bubbles: true }));" +
                "}" +
                "if (passField) {" +
                "    passField.value = '" + escapedPassword + "';" +
                "    passField.dispatchEvent(new Event('input', { bubbles: true }));" +
                "    passField.dispatchEvent(new Event('change', { bubbles: true }));" +
                "    passField.dispatchEvent(new Event('blur', { bubbles: true }));" +
                "}" +

                "if (loginField && passField) {" +
                "    var notification = document.createElement('div');" +
                "    notification.style.cssText = 'position:fixed;bottom:20px;left:50%;transform:translateX(-50%);" +
                "background:#4caf50;color:white;padding:12px 24px;border-radius:8px;z-index:9999;" +
                "font-family:sans-serif;font-size:14px;box-shadow:0 4px 12px rgba(0,0,0,0.3);';" +
                "    notification.textContent = '✅ Поля заполнены';" +
                "    document.body.appendChild(notification);" +
                "    setTimeout(function() { notification.remove(); }, 3000);" +
                "}" +
                "})();";

        webView.evaluateJavascript(jsCode, null);
        logger.log("Autofill applied for: " + item.getSiteName() + " (" + item.getLogin() + ")");
    }

    private String escapeJsString(String str) {
        if (str == null) return "";
        return str.replace("\\", "\\\\")
                .replace("'", "\\'")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }
    
    public void resetForNewPage() {
        logger.log("resetForNewPage called");
        isAutofillDialogShowing = false;
        passwordsLoadedForCurrentPage = false;
        cachedPasswords = null;
        isDetectorInstalled = false;
        if (floatingButtonCallback != null) {
            floatingButtonCallback.hideFloatingButton();
        }
    }
    
    public void setCurrentPageUrl(String url) {
        this.currentPageUrl = url;
        if (url != null && !url.equals(lastCheckedUrl)) {
            passwordsLoadedForCurrentPage = false;
            cachedPasswords = null;
        }
    }
}