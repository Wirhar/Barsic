package com.my.rnbarsic;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.WebView;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Менеджер для хранения и управления паролями.
 * Хранит данные в файле Passwords.json в папке Password.
 */
public class PasswordManager {
    private static final String TAG = "PasswordManager";
    private static final String PASSWORD_DIR = "Password";
    private static final String PASSWORD_FILE = "Passwords.json";

    private static volatile PasswordManager instance;
    private final Context context;
    private final ExecutorService executor;
    private final Handler mainHandler;
    private final Gson gson;
    private ParserLogger logger;

    private PasswordManager(Context context) {
        this.context = context.getApplicationContext();
        this.executor = Executors.newSingleThreadExecutor();
        this.mainHandler = new Handler(Looper.getMainLooper());
        this.gson = new GsonBuilder().setPrettyPrinting().create();
        this.logger = new ParserLogger(context, TAG);
        logger.log("PasswordManager initialized");
    }

    public static PasswordManager getInstance(Context context) {
        if (instance == null) {
            synchronized (PasswordManager.class) {
                if (instance == null) {
                    instance = new PasswordManager(context);
                }
            }
        }
        return instance;
    }

    // ==================== ОСНОВНЫЕ МЕТОДЫ ====================

    /**
     * Сохраняет пароль в хранилище
     */
    public void savePassword(String siteName, String url, String login, String password, PasswordCallback callback) {
        if (login == null || login.isEmpty() || password == null || password.isEmpty()) {
            postError(callback, "Логин и пароль не могут быть пустыми");
            return;
        }

        String normalizedUrl = UrlNormalizer.normalizeUrl(url);
        if (normalizedUrl == null) {
            postError(callback, "Некорректный URL");
            return;
        }

        PasswordItem item = new PasswordItem(siteName, normalizedUrl, login, password);
        savePasswordItem(item, callback);
    }

    /**
     * Сохраняет объект пароля в хранилище
     */
    public void savePasswordItem(PasswordItem item, PasswordCallback callback) {
        executor.execute(() -> {
            try {
                File passwordFile = getPasswordFile();
                List<PasswordItem> items = loadItemsFromFile(passwordFile);

                // Проверяем, есть ли уже запись для этого URL и логина
                boolean found = false;
                for (int i = 0; i < items.size(); i++) {
                    PasswordItem existing = items.get(i);
                    if (existing.getUrl() != null && existing.getUrl().equals(item.getUrl()) &&
                            existing.getLogin() != null && existing.getLogin().equals(item.getLogin())) {
                        // Обновляем существующую запись
                        items.set(i, item);
                        found = true;
                        break;
                    }
                }

                if (!found) {
                    items.add(item);
                }

                saveItemsToFile(passwordFile, items);
                logger.log("Password saved for: " + item.getSiteName() + " (" + item.getLogin() + ")");
                postResult(callback, item, true);

            } catch (Exception e) {
                logger.logError("Failed to save password", e);
                postError(callback, "Ошибка сохранения: " + e.getMessage());
            }
        });
    }

    /**
     * Получает все сохранённые пароли
     */
    public void getAllPasswords(PasswordListCallback callback) {
        executor.execute(() -> {
            try {
                File passwordFile = getPasswordFile();
                List<PasswordItem> items = loadItemsFromFile(passwordFile);
                postList(callback, items);
            } catch (Exception e) {
                logger.logError("Failed to load passwords", e);
                postListError(callback, "Ошибка загрузки: " + e.getMessage());
            }
        });
    }

    /**
     * Ищет пароль по URL
     */
    public void findPasswordForUrl(String url, PasswordFindCallback callback) {
        if (url == null || url.isEmpty()) {
            postFindError(callback, "URL не может быть пустым");
            return;
        }

        String normalizedUrl = UrlNormalizer.normalizeUrl(url);
        if (normalizedUrl == null) {
            postFindError(callback, "Некорректный URL");
            return;
        }

        executor.execute(() -> {
            try {
                File passwordFile = getPasswordFile();
                List<PasswordItem> items = loadItemsFromFile(passwordFile);
                List<PasswordItem> results = new ArrayList<>();

                for (PasswordItem item : items) {
                    if (item.getUrl() != null && item.getUrl().equals(normalizedUrl)) {
                        results.add(item);
                    }
                }

                // Если не найдено точное совпадение, ищем по домену
                if (results.isEmpty()) {
                    String domain = getDomainFromUrl(normalizedUrl);
                    if (domain != null) {
                        for (PasswordItem item : items) {
                            String itemDomain = getDomainFromUrl(item.getUrl());
                            if (itemDomain != null && itemDomain.equals(domain)) {
                                results.add(item);
                            }
                        }
                    }
                }

                postFindResult(callback, results);

            } catch (Exception e) {
                logger.logError("Failed to find password", e);
                postFindError(callback, "Ошибка поиска: " + e.getMessage());
            }
        });
    }

    /**
     * Удаляет пароль по ID
     */
    public void deletePassword(String id, PasswordCallback callback) {
        executor.execute(() -> {
            try {
                File passwordFile = getPasswordFile();
                List<PasswordItem> items = loadItemsFromFile(passwordFile);
                List<PasswordItem> newItems = new ArrayList<>();

                for (PasswordItem item : items) {
                    if (!item.getId().equals(id)) {
                        newItems.add(item);
                    }
                }

                if (newItems.size() != items.size()) {
                    saveItemsToFile(passwordFile, newItems);
                    logger.log("Password deleted: " + id);
                    postResult(callback, null, true);
                } else {
                    postError(callback, "Запись не найдена");
                }

            } catch (Exception e) {
                logger.logError("Failed to delete password", e);
                postError(callback, "Ошибка удаления: " + e.getMessage());
            }
        });
    }

    /**
     * Удаляет все пароли
     */
    public void clearAllPasswords(ClearCallback callback) {
        executor.execute(() -> {
            try {
                File passwordFile = getPasswordFile();
                if (passwordFile.exists()) {
                    passwordFile.delete();
                }
                logger.log("All passwords cleared");
                postClear(callback, true);
            } catch (Exception e) {
                logger.logError("Failed to clear passwords", e);
                postClearError(callback, "Ошибка очистки: " + e.getMessage());
            }
        });
    }

    /**
     * Экспорт в JSON
     */
    public void exportPasswords(ExportCallback callback) {
        executor.execute(() -> {
            try {
                File passwordFile = getPasswordFile();
                List<PasswordItem> items = loadItemsFromFile(passwordFile);

                // Сохраняем копию в папку Password с временной меткой
                String timestamp = new java.text.SimpleDateFormat("yyyyMMdd_HHmmss",
                        java.util.Locale.getDefault()).format(new java.util.Date());
                File exportFile = new File(getPasswordDir(), "Passwords_export_" + timestamp + ".json");

                try (Writer writer = new OutputStreamWriter(new FileOutputStream(exportFile), "UTF-8")) {
                    gson.toJson(items, writer);
                }

                postExport(callback, exportFile.getAbsolutePath(), true);

            } catch (Exception e) {
                logger.logError("Failed to export passwords", e);
                postExportError(callback, "Ошибка экспорта: " + e.getMessage());
            }
        });
    }

    /**
     * Импорт из JSON файла
     */
    public void importPasswords(File file, ImportCallback callback) {
        executor.execute(() -> {
            try {
                List<PasswordItem> importedItems;
                try (Reader reader = new FileReader(file)) {
                    Type listType = new TypeToken<List<PasswordItem>>() {}.getType();
                    importedItems = gson.fromJson(reader, listType);
                }

                if (importedItems == null || importedItems.isEmpty()) {
                    postImport(callback, 0, "Файл не содержит данных");
                    return;
                }

                File passwordFile = getPasswordFile();
                List<PasswordItem> existingItems = loadItemsFromFile(passwordFile);

                int added = 0;
                for (PasswordItem item : importedItems) {
                    if (item.isValid()) {
                        // Проверяем, есть ли уже такая запись
                        boolean exists = false;
                        for (PasswordItem existing : existingItems) {
                            if (existing.getUrl() != null && existing.getUrl().equals(item.getUrl()) &&
                                    existing.getLogin() != null && existing.getLogin().equals(item.getLogin())) {
                                exists = true;
                                break;
                            }
                        }
                        if (!exists) {
                            existingItems.add(item);
                            added++;
                        }
                    }
                }

                if (added > 0) {
                    saveItemsToFile(passwordFile, existingItems);
                }

                logger.log("Imported " + added + " passwords");
                postImport(callback, added, "Импортировано: " + added);

            } catch (Exception e) {
                logger.logError("Failed to import passwords", e);
                postImportError(callback, "Ошибка импорта: " + e.getMessage());
            }
        });
    }

    // ==================== ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ ====================

    private File getPasswordDir() {
        File dir = new File(context.getFilesDir(), PASSWORD_DIR);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    private File getPasswordFile() {
        return new File(getPasswordDir(), PASSWORD_FILE);
    }

    private List<PasswordItem> loadItemsFromFile(File file) {
        if (!file.exists()) {
            return new ArrayList<>();
        }

        try (Reader reader = new FileReader(file)) {
            Type listType = new TypeToken<List<PasswordItem>>() {}.getType();
            List<PasswordItem> items = gson.fromJson(reader, listType);
            return items != null ? items : new ArrayList<>();
        } catch (IOException e) {
            // Файл повреждён или пуст
            return new ArrayList<>();
        }
    }

    private void saveItemsToFile(File file, List<PasswordItem> items) throws IOException {
        try (Writer writer = new OutputStreamWriter(new FileOutputStream(file), "UTF-8")) {
            gson.toJson(items, writer);
        }
    }

    private String getDomainFromUrl(String url) {
        if (url == null) return null;
        try {
            android.net.Uri uri = android.net.Uri.parse(url);
            String host = uri.getHost();
            if (host == null) return null;
            return host.replaceFirst("^www\\.", "").toLowerCase();
        } catch (Exception e) {
            return null;
        }
    }

    // ==================== CALLBACK МЕТОДЫ ====================

    private void postResult(PasswordCallback callback, PasswordItem item, boolean success) {
        if (callback != null) {
            mainHandler.post(() -> callback.onResult(item, success));
        }
    }

    private void postError(PasswordCallback callback, String error) {
        if (callback != null) {
            mainHandler.post(() -> callback.onError(error));
        }
    }

    private void postList(PasswordListCallback callback, List<PasswordItem> items) {
        if (callback != null) {
            mainHandler.post(() -> callback.onListLoaded(items));
        }
    }

    private void postListError(PasswordListCallback callback, String error) {
        if (callback != null) {
            mainHandler.post(() -> callback.onError(error));
        }
    }

    private void postFindResult(PasswordFindCallback callback, List<PasswordItem> items) {
        if (callback != null) {
            mainHandler.post(() -> callback.onFound(items));
        }
    }

    private void postFindError(PasswordFindCallback callback, String error) {
        if (callback != null) {
            mainHandler.post(() -> callback.onError(error));
        }
    }

    private void postClear(ClearCallback callback, boolean success) {
        if (callback != null) {
            mainHandler.post(() -> callback.onCleared(success));
        }
    }

    private void postClearError(ClearCallback callback, String error) {
        if (callback != null) {
            mainHandler.post(() -> callback.onError(error));
        }
    }

    private void postExport(ExportCallback callback, String path, boolean success) {
        if (callback != null) {
            mainHandler.post(() -> callback.onExportResult(path, success));
        }
    }

    private void postExportError(ExportCallback callback, String error) {
        if (callback != null) {
            mainHandler.post(() -> callback.onError(error));
        }
    }

    private void postImport(ImportCallback callback, int count, String message) {
        if (callback != null) {
            mainHandler.post(() -> callback.onImportResult(count, message));
        }
    }

    private void postImportError(ImportCallback callback, String error) {
        if (callback != null) {
            mainHandler.post(() -> callback.onError(error));
        }
    }

    // ==================== ИНТЕРФЕЙСЫ ====================

    public interface PasswordCallback {
        void onResult(PasswordItem item, boolean success);
        void onError(String error);
    }

    public interface PasswordListCallback {
        void onListLoaded(List<PasswordItem> items);
        void onError(String error);
    }

    public interface PasswordFindCallback {
        void onFound(List<PasswordItem> items);
        void onNotFound();
        void onError(String error);
    }

    public interface ClearCallback {
        void onCleared(boolean success);
        void onError(String error);
    }

    public interface ExportCallback {
        void onExportResult(String filePath, boolean success);
        void onError(String error);
    }

    public interface ImportCallback {
        void onImportResult(int count, String message);
        void onError(String error);
    }
}