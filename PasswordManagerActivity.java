package com.my.rnbarsic;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class PasswordManagerActivity extends AppCompatActivity {

    private static final String TAG = "PasswordManagerActivity";

    private ListView listView;
    private TextView emptyView;
    private PasswordManager passwordManager;
    private List<PasswordItem> passwordList = new ArrayList<>();
    private ArrayAdapter<String> adapter;
    private ParserLogger logger;

    private ActivityResultLauncher<Intent> importFileLauncher;

    // Данные для предзаполнения диалога добавления (из MAS_www)
    private String pendingUrl = "";
    private String pendingTitle = "";

    // Ссылки на поля диалога для кнопки "Этот сайт"
    private EditText dialogSiteNameInput;
    private EditText dialogUrlInput;
    private EditText dialogLoginInput;
    private EditText dialogPasswordInput;
    private AlertDialog currentDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_password_manager);

        logger = new ParserLogger(this, TAG);
        logger.log("PasswordManagerActivity created");

        passwordManager = PasswordManager.getInstance(this);

        Toolbar toolbar = findViewById(R.id.toolbar_password_manager);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("Пароли");
        }

        listView = findViewById(R.id.password_list_view);
        emptyView = findViewById(R.id.password_empty_view);
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, new ArrayList<>());
        listView.setAdapter(adapter);

        listView.setOnItemClickListener((parent, view, position, id) -> {
            if (position < passwordList.size()) {
                showPasswordDetails(passwordList.get(position));
            }
        });

        listView.setOnItemLongClickListener((parent, view, position, id) -> {
            if (position < passwordList.size()) {
                showPasswordActions(passwordList.get(position));
                return true;
            }
            return false;
        });

        importFileLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        Uri uri = result.getData().getData();
                        if (uri != null) {
                            importPasswordFile(uri);
                        }
                    }
                }
        );

        // Получаем данные из Intent (если пришли из MAS_www)
        Bundle extras = getIntent().getExtras();
        if (extras != null) {
            pendingUrl = extras.getString("current_url", "");
            pendingTitle = extras.getString("current_title", "");
            if (!pendingUrl.isEmpty()) {
                logger.log("Received pending URL: " + pendingUrl);
            }
        }

        loadPasswords();
    }

    private void loadPasswords() {
        passwordManager.getAllPasswords(new PasswordManager.PasswordListCallback() {
            @Override
            public void onListLoaded(List<PasswordItem> items) {
                passwordList.clear();
                passwordList.addAll(items);
                updateAdapter();
                logger.log("Loaded " + items.size() + " passwords");
            }

            @Override
            public void onError(String error) {
                Toast.makeText(PasswordManagerActivity.this, "Ошибка: " + error, Toast.LENGTH_SHORT).show();
                logger.logError("Load error", new Exception(error));
            }
        });
    }

    private void updateAdapter() {
        List<String> displayItems = new ArrayList<>();
        for (PasswordItem item : passwordList) {
            displayItems.add(item.getDisplayName() + " | " + item.getUrl());
        }
        adapter.clear();
        adapter.addAll(displayItems);
        adapter.notifyDataSetChanged();

        if (emptyView != null) {
            emptyView.setVisibility(passwordList.isEmpty() ? View.VISIBLE : View.GONE);
            if (passwordList.isEmpty()) {
                emptyView.setText("Нет сохранённых паролей\n\nНажмите + для добавления");
            }
        }
    }

    private void showAddPasswordDialog() {
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_add_password, null);
        dialogSiteNameInput = dialogView.findViewById(R.id.password_site_name);
        dialogUrlInput = dialogView.findViewById(R.id.password_url);
        dialogLoginInput = dialogView.findViewById(R.id.password_login);
        dialogPasswordInput = dialogView.findViewById(R.id.password_password);

        dialogUrlInput.setHint("https://example.com");

        // Предзаполняем поля, если есть данные из MAS_www
        if (!pendingUrl.isEmpty()) {
            dialogUrlInput.setText(pendingUrl);
            String siteName = pendingTitle;
            if (siteName == null || siteName.isEmpty()) {
                siteName = getSiteNameFromUrl(pendingUrl);
            }
            if (siteName != null && !siteName.isEmpty() && !siteName.equals(pendingUrl)) {
                dialogSiteNameInput.setText(siteName);
            }
            logger.log("Prefilled dialog with URL: " + dialogUrlInput.getText().toString());
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Добавить пароль");
        builder.setView(dialogView);

        // Кнопка "Этот сайт" - заполняет поля из текущего pendingUrl
        builder.setNeutralButton("🌐 Этот сайт", (dialogInterface, which) -> {
            if (!pendingUrl.isEmpty()) {
                dialogUrlInput.setText(pendingUrl);
                String siteName = pendingTitle;
                if (siteName == null || siteName.isEmpty()) {
                    siteName = getSiteNameFromUrl(pendingUrl);
                }
                if (siteName != null && !siteName.isEmpty() && !siteName.equals(pendingUrl)) {
                    dialogSiteNameInput.setText(siteName);
                }
                Toast.makeText(this, "✅ Данные сайта вставлены", Toast.LENGTH_SHORT).show();
                logger.log("User clicked 'This site' button, filled URL: " + pendingUrl);
            } else {
                Toast.makeText(this, "❌ Нет данных о текущем сайте", Toast.LENGTH_SHORT).show();
            }
        });

        builder.setPositiveButton("Сохранить", (dialogInterface, which) -> {
            String siteName = dialogSiteNameInput.getText().toString().trim();
            String url = dialogUrlInput.getText().toString().trim();
            String login = dialogLoginInput.getText().toString().trim();
            String password = dialogPasswordInput.getText().toString().trim();

            if (login.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "Логин и пароль обязательны", Toast.LENGTH_SHORT).show();
                return;
            }

            if (url.isEmpty()) {
                Toast.makeText(this, "Введите URL сайта", Toast.LENGTH_SHORT).show();
                return;
            }

            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                url = "https://" + url;
            }

            // Если название сайта не указано, извлекаем из URL
            if (siteName.isEmpty()) {
                siteName = getSiteNameFromUrl(url);
            }

            passwordManager.savePassword(siteName, url, login, password,
                    new PasswordManager.PasswordCallback() {
                        @Override
                        public void onResult(PasswordItem item, boolean success) {
                            if (success) {
                                Toast.makeText(PasswordManagerActivity.this,
                                        "Пароль сохранён", Toast.LENGTH_SHORT).show();
                                pendingUrl = "";
                                pendingTitle = "";
                                loadPasswords();
                            }
                        }

                        @Override
                        public void onError(String error) {
                            Toast.makeText(PasswordManagerActivity.this,
                                    "Ошибка: " + error, Toast.LENGTH_SHORT).show();
                        }
                    });
        });

        builder.setNegativeButton("Отмена", (dialogInterface, which) -> {
            pendingUrl = "";
            pendingTitle = "";
            dialogSiteNameInput = null;
            dialogUrlInput = null;
            dialogLoginInput = null;
            dialogPasswordInput = null;
        });

        currentDialog = builder.create();
        currentDialog.show();
    }

    /**
     * Извлекает имя сайта из URL
     */
    private String getSiteNameFromUrl(String url) {
        if (url == null || url.isEmpty()) return "";
        try {
            Uri uri = Uri.parse(url);
            String host = uri.getHost();
            if (host == null) return "";
            host = host.replaceFirst("^www\\.", "");
            host = host.replaceFirst("^m\\.", "");
            String[] parts = host.split("\\.");
            if (parts.length > 0 && !parts[0].isEmpty()) {
                String name = parts[0].substring(0, 1).toUpperCase() + parts[0].substring(1);
                return name;
            }
            return host;
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * Диалог просмотра записи с кнопками действий
     */
    private void showPasswordDetails(PasswordItem item) {
        StringBuilder info = new StringBuilder();
        info.append("Сайт: ").append(item.getSiteName()).append("\n\n");
        info.append("URL: ").append(item.getUrl()).append("\n\n");
        info.append("Логин: ").append(item.getLogin()).append("\n\n");
        info.append("Пароль: ").append(item.getPassword()).append("\n\n");
        info.append("Добавлено: ").append(new java.text.SimpleDateFormat(
                "dd.MM.yyyy HH:mm", java.util.Locale.getDefault())
                .format(new java.util.Date(item.getTimestamp())));

        new AlertDialog.Builder(this)
                .setTitle("Информация")
                .setMessage(info.toString())
                .setPositiveButton("✏️ Редактировать", (dialog, which) -> {
                    showEditPasswordDialog(item);
                })
                .setNeutralButton("📋 Логин", (dialog, which) -> {
                    copyToClipboard(item.getLogin(), "Логин скопирован");
                })
                .setNegativeButton("🔑 Пароль", (dialog, which) -> {
                    copyToClipboard(item.getPassword(), "Пароль скопирован");
                })
                .show();
    }

    private void showPasswordActions(PasswordItem item) {
        String[] options = {
                "Просмотр",
                "Редактировать",
                "Копировать логин",
                "Копировать пароль",
                "Перейти на сайт",
                "Заполнить данные на сайте",
                "Удалить"
        };

        new AlertDialog.Builder(this)
                .setTitle(item.getSiteName())
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 0:
                            showPasswordDetails(item);
                            break;
                        case 1:
                            showEditPasswordDialog(item);
                            break;
                        case 2:
                            copyToClipboard(item.getLogin(), "Логин скопирован");
                            break;
                        case 3:
                            copyToClipboard(item.getPassword(), "Пароль скопирован");
                            break;
                        case 4:
                            openWebsite(item.getUrl());
                            break;
                        case 5:
                            fillFormOnWebsite(item);
                            break;
                        case 6:
                            confirmDelete(item);
                            break;
                    }
                })
                .show();
    }

    /**
     * Заполняет форму на сайте сохранёнными данными
     * Использует существующий экземпляр MAS_www если он есть
     */
    private void fillFormOnWebsite(PasswordItem item) {
        logger.log("fillFormOnWebsite called for: " + item.getSiteName());
        
        MAS_www.setAutofillData(item.getLogin(), item.getPassword(), item.getSiteName());
        
        Intent intent = new Intent(this, MAS_www.class);
        intent.putExtra("urlkey", item.getUrl());
        intent.putExtra("list", new ArrayList<>());
        intent.putExtra("autofill_login", item.getLogin());
        intent.putExtra("autofill_password", item.getPassword());
        intent.putExtra("autofill_site", item.getSiteName());
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
        
        Toast.makeText(this, "🔐 Открытие " + item.getSiteName() + " с автозаполнением", Toast.LENGTH_SHORT).show();
    }

    private void showEditPasswordDialog(PasswordItem item) {
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_add_password, null);
        EditText siteNameInput = dialogView.findViewById(R.id.password_site_name);
        EditText urlInput = dialogView.findViewById(R.id.password_url);
        EditText loginInput = dialogView.findViewById(R.id.password_login);
        EditText passwordInput = dialogView.findViewById(R.id.password_password);

        siteNameInput.setText(item.getSiteName());
        urlInput.setText(item.getUrl());
        loginInput.setText(item.getLogin());
        passwordInput.setText(item.getPassword());

        new AlertDialog.Builder(this)
                .setTitle("Редактировать пароль")
                .setView(dialogView)
                .setPositiveButton("Сохранить", (dialog, which) -> {
                    String siteName = siteNameInput.getText().toString().trim();
                    String url = urlInput.getText().toString().trim();
                    String login = loginInput.getText().toString().trim();
                    String password = passwordInput.getText().toString().trim();

                    if (login.isEmpty() || password.isEmpty()) {
                        Toast.makeText(this, "Логин и пароль обязательны", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    if (url.isEmpty()) {
                        Toast.makeText(this, "Введите URL сайта", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    if (!url.startsWith("http://") && !url.startsWith("https://")) {
                        url = "https://" + url;
                    }

                    PasswordItem updatedItem = new PasswordItem(siteName, url, login, password);
                    updatedItem.setId(item.getId());
                    updatedItem.setTimestamp(item.getTimestamp());

                    passwordManager.savePasswordItem(updatedItem, new PasswordManager.PasswordCallback() {
                        @Override
                        public void onResult(PasswordItem result, boolean success) {
                            if (success) {
                                Toast.makeText(PasswordManagerActivity.this,
                                        "Пароль обновлён", Toast.LENGTH_SHORT).show();
                                loadPasswords();
                            } else {
                                Toast.makeText(PasswordManagerActivity.this,
                                        "Ошибка обновления", Toast.LENGTH_SHORT).show();
                            }
                        }

                        @Override
                        public void onError(String error) {
                            Toast.makeText(PasswordManagerActivity.this,
                                    "Ошибка: " + error, Toast.LENGTH_SHORT).show();
                        }
                    });
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void confirmDelete(PasswordItem item) {
        new AlertDialog.Builder(this)
                .setTitle("Удаление")
                .setMessage("Удалить пароль для \"" + item.getSiteName() + "\"?")
                .setPositiveButton("Удалить", (dialog, which) -> {
                    passwordManager.deletePassword(item.getId(), new PasswordManager.PasswordCallback() {
                        @Override
                        public void onResult(PasswordItem result, boolean success) {
                            if (success) {
                                Toast.makeText(PasswordManagerActivity.this,
                                        "Удалено", Toast.LENGTH_SHORT).show();
                                loadPasswords();
                            }
                        }

                        @Override
                        public void onError(String error) {
                            Toast.makeText(PasswordManagerActivity.this,
                                    "Ошибка: " + error, Toast.LENGTH_SHORT).show();
                        }
                    });
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void copyToClipboard(String text, String message) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = ClipData.newPlainText("password", text);
        clipboard.setPrimaryClip(clip);
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void openWebsite(String url) {
        if (url == null || url.isEmpty()) {
            Toast.makeText(this, "URL не указан", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(this, MAS_www.class);
        intent.putExtra("urlkey", url);
        intent.putExtra("list", new ArrayList<>());
        startActivity(intent);
    }

    // ==================== ИМПОРТ/ЭКСПОРТ ====================

    private void showImportExportDialog() {
        String[] options = {
                "Экспорт (создать копию)",
                "Импорт (добавить из файла)",
                "Импорт (заменить все)",
                "Очистить все"
        };

        new AlertDialog.Builder(this)
                .setTitle("Управление данными")
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 0:
                            exportPasswords();
                            break;
                        case 1:
                            importPasswords(false);
                            break;
                        case 2:
                            importPasswords(true);
                            break;
                        case 3:
                            confirmClearAll();
                            break;
                    }
                })
                .show();
    }

    private void exportPasswords() {
        passwordManager.exportPasswords(new PasswordManager.ExportCallback() {
            @Override
            public void onExportResult(String filePath, boolean success) {
                if (success) {
                    Toast.makeText(PasswordManagerActivity.this,
                            "Экспорт завершён: " + filePath, Toast.LENGTH_LONG).show();
                    logger.log("Exported passwords to: " + filePath);
                }
            }

            @Override
            public void onError(String error) {
                Toast.makeText(PasswordManagerActivity.this,
                        "Ошибка экспорта: " + error, Toast.LENGTH_LONG).show();
                logger.logError("Export error", new Exception(error));
            }
        });
    }

    private void importPasswords(boolean replaceAll) {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("*/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain"});
        importFileLauncher.launch(intent);
    }

    private void importPasswordFile(Uri uri) {
        try {
            File tempFile = new File(getCacheDir(), "temp_import_" + System.currentTimeMillis() + ".json");
            java.io.InputStream is = getContentResolver().openInputStream(uri);
            if (is != null) {
                java.io.FileOutputStream fos = new java.io.FileOutputStream(tempFile);
                byte[] buffer = new byte[8192];
                int len;
                while ((len = is.read(buffer)) != -1) {
                    fos.write(buffer, 0, len);
                }
                fos.close();
                is.close();
            }

            new AlertDialog.Builder(this)
                    .setTitle("Импорт")
                    .setMessage("Добавить пароли из файла?")
                    .setPositiveButton("Добавить", (dialog, which) -> {
                        passwordManager.importPasswords(tempFile, new PasswordManager.ImportCallback() {
                            @Override
                            public void onImportResult(int count, String message) {
                                Toast.makeText(PasswordManagerActivity.this,
                                        message, Toast.LENGTH_LONG).show();
                                tempFile.delete();
                                loadPasswords();
                            }

                            @Override
                            public void onError(String error) {
                                Toast.makeText(PasswordManagerActivity.this,
                                        "Ошибка: " + error, Toast.LENGTH_LONG).show();
                                tempFile.delete();
                            }
                        });
                    })
                    .setNegativeButton("Отмена", (dialog, which) -> {
                        tempFile.delete();
                    })
                    .show();

        } catch (Exception e) {
            logger.logError("Import error", e);
            Toast.makeText(this, "Ошибка чтения файла: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void confirmClearAll() {
        new AlertDialog.Builder(this)
                .setTitle("Очистка")
                .setMessage("Удалить все сохранённые пароли?")
                .setPositiveButton("Удалить всё", (dialog, which) -> {
                    passwordManager.clearAllPasswords(new PasswordManager.ClearCallback() {
                        @Override
                        public void onCleared(boolean success) {
                            if (success) {
                                Toast.makeText(PasswordManagerActivity.this,
                                        "Все пароли удалены", Toast.LENGTH_SHORT).show();
                                loadPasswords();
                            }
                        }

                        @Override
                        public void onError(String error) {
                            Toast.makeText(PasswordManagerActivity.this,
                                    "Ошибка: " + error, Toast.LENGTH_SHORT).show();
                        }
                    });
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    // ==================== МЕНЮ ====================

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_password_manager, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == android.R.id.home) {
            finish();
            return true;
        } else if (id == R.id.action_add_password) {
            showAddPasswordDialog();
            return true;
        } else if (id == R.id.action_manage) {
            showImportExportDialog();
            return true;
        } else if (id == R.id.action_refresh) {
            loadPasswords();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (currentDialog != null && currentDialog.isShowing()) {
            currentDialog.dismiss();
            currentDialog = null;
        }
        if (logger != null) {
            logger.close();
        }
    }
}