package com.my.rnbarsic;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import libcore.util.Nullable;

public class MAS_TextEditor extends AppCompatActivity {

  private static final String TAG = "TextEditor";
  private static final String EXTRA_FILE_PATH = "file_path";
  private static final String EXTRA_READ_ONLY = "read_only";
  private static final String EXTRA_NEW_DOCUMENT = "new_document";
  private static final int REQUEST_CODE_OPEN_FILE = 1001;

  private EditText editText;
  private TextView lineNumbers;
  private ScrollView scrollView;
  private Toolbar toolbar;
  private File currentFile;
  private boolean isReadOnly = false;
  private boolean isNewDocument = false;
  private boolean isModified = false;
  private String originalContent;
  private String originalFileName;

  private ParserLogger logger;

  @Override
  protected void onCreate(@Nullable Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    logDebug("=== onCreate START ===");

    try {
      setContentView(R.layout.activity_text_editor);
      logDebug("setContentView completed");
    } catch (Exception e) {
      logError("setContentView failed", e);
      finish();
      return;
    }

    initLogger();
    initViews();
    parseIntent();

    if (isNewDocument) {
      createNewDocument();
    } else {
      loadFileContent();
    }

    setupTextWatcher();
    updateLineNumbers();

    logDebug("=== onCreate END ===");
  }

  private void logDebug(String message) {
    if (logger != null) {
      logger.log(message);
    } else {
      Log.d(TAG, message);
    }
  }

  private void logError(String message, Throwable e) {
    String errorMsg = message + (e != null ? " - " + e.getMessage() : "");
    if (logger != null) {
      logger.logError(message, e);
    } else {
      Log.e(TAG, errorMsg, e);
    }
  }

  private void initLogger() {
    try {
      logger = new ParserLogger(this, TAG);
      logger.log("=== TextEditor initialized ===");
      logDebug("Logger created successfully");
    } catch (Exception e) {
      Log.e(TAG, "Failed to init logger", e);
    }
  }

  private void initViews() {
    logDebug("initViews START");

    toolbar = findViewById(R.id.toolbar_editor);
    editText = findViewById(R.id.editor_content);
    lineNumbers = findViewById(R.id.editor_line_numbers);
    scrollView = findViewById(R.id.editor_scroll);

    logDebug("toolbar=" + (toolbar != null) + ", editText=" + (editText != null) + ", lineNumbers="
        + (lineNumbers != null) + ", scrollView=" + (scrollView != null));

    if (toolbar == null) {
      logError("Toolbar is null - check layout file", null);
      Toast.makeText(this, "Ошибка инициализации интерфейса", Toast.LENGTH_SHORT).show();
      finish();
      return;
    }

    try {
      setSupportActionBar(toolbar);
      if (getSupportActionBar() != null) {
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        logDebug("ActionBar configured");
      }
    } catch (Exception e) {
      logError("Failed to set ActionBar", e);
    }

    if (editText != null) {
      editText.setTextSize(14);
      editText.setHorizontallyScrolling(false);
      logDebug("EditText configured");
    }

    logDebug("initViews END");
  }

  private void parseIntent() {
    logDebug("parseIntent START");

    Intent intent = getIntent();
    if (intent == null) {
      logError("Intent is null", null);
      Toast.makeText(this, "Ошибка: нет данных", Toast.LENGTH_SHORT).show();
      finish();
      return;
    }

    String filePath = intent.getStringExtra(EXTRA_FILE_PATH);
    isReadOnly = intent.getBooleanExtra(EXTRA_READ_ONLY, false);
    isNewDocument = intent.getBooleanExtra(EXTRA_NEW_DOCUMENT, false);

    logDebug(
        "filePath=" + filePath + ", isReadOnly=" + isReadOnly + ", isNewDocument=" + isNewDocument);

    if (!isNewDocument && filePath != null && !filePath.isEmpty()) {
      currentFile = new File(filePath);
      originalFileName = currentFile.getName();
      logDebug("File object created: " + currentFile.getAbsolutePath() + ", exists="
          + currentFile.exists() + ", canRead=" + currentFile.canRead());

      if (getSupportActionBar() != null) {
        getSupportActionBar().setTitle(isReadOnly ? "📄 Просмотр" : "✏️ Редактирование");
        getSupportActionBar().setSubtitle(currentFile.getName());
        logDebug("ActionBar title set");
      }
    } else if (!isNewDocument) {
      logError("File path is null or empty", null);
      Toast.makeText(this, "Ошибка: путь к файлу не указан", Toast.LENGTH_SHORT).show();
      finish();
      return;
    }

    if (isReadOnly && editText != null) {
      editText.setFocusable(false);
      editText.setFocusableInTouchMode(false);
      editText.setClickable(false);
      editText.setCursorVisible(false);
      logDebug("Read-only mode configured");
    }

    logDebug("parseIntent END");
  }

  private void createNewDocument() {
    logDebug("createNewDocument START");

    String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
        .format(new Date());
    String defaultName = "new_document_" + timestamp + ".txt";

    // Создаём временный файл в кэше
    File cacheDir = getCacheDir();
    currentFile = new File(cacheDir, defaultName);
    originalFileName = defaultName;

    originalContent = "";
    isModified = false;

    if (editText != null) {
      editText.setText("");
      editText.setSelection(0);
    }

    if (getSupportActionBar() != null) {
      getSupportActionBar().setTitle("✏️ Новый документ");
      getSupportActionBar().setSubtitle(defaultName);
    }

    logDebug("New document created: " + currentFile.getAbsolutePath());
    logDebug("createNewDocument END");
  }

  /**
   * Открывает файловый менеджер для выбора текстового файла
   */
  private void openFileFromManager() {
    logDebug("openFileFromManager START");

    Intent intent = new Intent(this, MAS_FileExplorer.class);
    // Запускаем с ожиданием результата
    startActivityForResult(intent, REQUEST_CODE_OPEN_FILE);

    logDebug("openFileFromManager END");
  }

  /**
   * Открывает выбранный файл
   */
  private void openSelectedFile(String filePath) {
    logDebug("openSelectedFile: " + filePath);

    if (filePath == null || filePath.isEmpty()) {
      Toast.makeText(this, "Путь к файлу не указан", Toast.LENGTH_SHORT).show();
      return;
    }

    File file = new File(filePath);
    if (!file.exists()) {
      Toast.makeText(this, "Файл не существует: " + file.getName(), Toast.LENGTH_SHORT).show();
      return;
    }

    // Проверяем, является ли файл текстовым
    String name = file.getName().toLowerCase();
    if (!name.endsWith(".txt") && !name.endsWith(".json") && !name.endsWith(".xml")
        && !name.endsWith(".html") && !name.endsWith(".css") && !name.endsWith(".js")
        && !name.endsWith(".md") && !name.endsWith(".csv") && !name.endsWith(".log")) {

      new AlertDialog.Builder(this).setTitle("Предупреждение")
          .setMessage("Файл \"" + file.getName() + "\" может не быть текстовым. Открыть как текст?")
          .setPositiveButton("Открыть", (dialog, which) -> {
            openFile(file);
          }).setNegativeButton("Отмена", null).show();
      return;
    }

    openFile(file);
  }

  /**
   * Открывает файл в редакторе
   */
  private void openFile(File file) {
    logDebug("openFile: " + file.getAbsolutePath());

    // Если есть несохранённые изменения, спрашиваем
    if (isModified && !isNewDocument && currentFile != null) {
      new AlertDialog.Builder(this).setTitle("Несохранённые изменения")
          .setMessage("Открыть другой файл? Несохранённые изменения будут потеряны.")
          .setPositiveButton("Открыть без сохранения", (dialog, which) -> {
            performOpenFile(file);
          }).setNegativeButton("Отмена", null).show();
      return;
    }

    performOpenFile(file);
  }

  private void performOpenFile(File file) {
    logDebug("performOpenFile: " + file.getAbsolutePath());

    // Проверяем размер файла
    long fileSize = file.length();
    if (fileSize > 5 * 1024 * 1024) { // 5 MB
      new AlertDialog.Builder(this).setTitle("Файл слишком большой")
          .setMessage("Размер файла " + (fileSize / 1024 / 1024)
              + " MB. Открытие может быть медленным. Продолжить?")
          .setPositiveButton("Открыть", (dialog, which) -> {
            loadFile(file);
          }).setNegativeButton("Отмена", null).show();
      return;
    }

    loadFile(file);
  }

  private void loadFile(File file) {
    currentFile = file;
    originalFileName = file.getName();
    isNewDocument = false;
    isReadOnly = false;

    if (getSupportActionBar() != null) {
      getSupportActionBar().setTitle("✏️ Редактирование");
      getSupportActionBar().setSubtitle(file.getName());
    }

    if (editText != null) {
      editText.setFocusable(true);
      editText.setFocusableInTouchMode(true);
      editText.setClickable(true);
      editText.setCursorVisible(true);
    }

    loadFileContent();
    Toast.makeText(this, "📂 Открыт: " + file.getName(), Toast.LENGTH_SHORT).show();
    logDebug("File loaded: " + file.getAbsolutePath());
  }

  private void loadFileContent() {
    logDebug("loadFileContent START");

    if (currentFile == null) {
      logError("currentFile is null", null);
      Toast.makeText(this, "Файл не найден", Toast.LENGTH_SHORT).show();
      finish();
      return;
    }

    // Если файл не существует, создаём его
    if (!currentFile.exists()) {
      logDebug("File does not exist, creating: " + currentFile.getAbsolutePath());
      try {
        File parentDir = currentFile.getParentFile();
        if (parentDir != null && !parentDir.exists()) {
          parentDir.mkdirs();
        }
        boolean created = currentFile.createNewFile();
        logDebug("File created: " + created);
        if (!created) {
          logError("Failed to create file: " + currentFile.getAbsolutePath(), null);
          Toast.makeText(this, "Не удалось создать файл", Toast.LENGTH_SHORT).show();
          finish();
          return;
        }
      } catch (IOException e) {
        logError("Error creating file: " + e.getMessage(), e);
        Toast.makeText(this, "Ошибка создания файла: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        finish();
        return;
      }
    }

    if (!currentFile.exists()) {
      logError("File still does not exist: " + currentFile.getAbsolutePath(), null);
      Toast.makeText(this, "Файл не существует: " + currentFile.getName(), Toast.LENGTH_SHORT)
          .show();
      finish();
      return;
    }

    long fileSize = currentFile.length();
    long fileSizeKB = fileSize / 1024;
    logDebug("File size: " + fileSize + " bytes (" + fileSizeKB + " KB)");

    if (fileSize == 0) {
      logDebug("File is empty");
      originalContent = "";
      if (editText != null) {
        editText.setText("");
      }
      return;
    }

    try (BufferedReader reader = new BufferedReader(new FileReader(currentFile))) {
      StringBuilder content = new StringBuilder();
      String line;
      int lineCount = 0;
      int charCount = 0;

      while ((line = reader.readLine()) != null) {
        content.append(line).append("\n");
        lineCount++;
        charCount += line.length() + 1;
      }

      originalContent = content.toString();
      logDebug("File loaded: " + lineCount + " lines, " + charCount + " chars");

      if (editText != null) {
        editText.setText(originalContent);
        editText.setSelection(0);
        logDebug("EditText updated");
      } else {
        logError("editText is null, cannot set text", null);
      }

    } catch (IOException e) {
      logError("Error reading file: " + e.getMessage(), e);
      Toast.makeText(this, "Ошибка чтения файла: " + e.getMessage(), Toast.LENGTH_SHORT).show();
    }

    logDebug("loadFileContent END");
  }

  private void setupTextWatcher() {
    logDebug("setupTextWatcher START, isReadOnly=" + isReadOnly);

    if (isReadOnly || editText == null) {
      logDebug("TextWatcher not set up");
      return;
    }

    editText.addTextChangedListener(new TextWatcher() {
      @Override
      public void beforeTextChanged(CharSequence s, int start, int count, int after) {
      }

      @Override
      public void onTextChanged(CharSequence s, int start, int before, int count) {
        if (originalContent != null) {
          boolean wasModified = isModified;
          isModified = !s.toString().equals(originalContent);
          if (wasModified != isModified) {
            logDebug("Modified state changed: " + isModified);
            if (getSupportActionBar() != null && !isNewDocument) {
              String title = (isReadOnly ? "📄 Просмотр" : "✏️ Редактирование");
              String subtitle = currentFile.getName() + (isModified ? " *" : "");
              getSupportActionBar().setTitle(title);
              getSupportActionBar().setSubtitle(subtitle);
            } else if (isNewDocument) {
              String subtitle = originalFileName + (isModified ? " *" : "");
              getSupportActionBar().setSubtitle(subtitle);
            }
          }
        }
        updateLineNumbers();
        invalidateOptionsMenu();
      }

      @Override
      public void afterTextChanged(Editable s) {
      }
    });
    logDebug("TextWatcher set up");
  }

  private void updateLineNumbers() {
    if (lineNumbers == null || editText == null)
      return;

    String text = editText.getText().toString();
    int lines = text.split("\n", -1).length;

    StringBuilder numbers = new StringBuilder();
    for (int i = 1; i <= lines; i++) {
      numbers.append(i).append("\n");
    }

    lineNumbers.setText(numbers);
  }

  private void saveFile() {
    logDebug("saveFile START");

    if (isReadOnly) {
      logDebug("Save attempted in read-only mode");
      Toast.makeText(this, "Файл открыт только для чтения", Toast.LENGTH_SHORT).show();
      return;
    }

    if (editText == null || currentFile == null) {
      logError(
          "Cannot save: editText=" + (editText != null) + ", currentFile=" + (currentFile != null),
          null);
      return;
    }

    if (isNewDocument) {
      saveAsNewFile();
      return;
    }

    String newContent = editText.getText().toString();
    logDebug("Saving " + newContent.length() + " chars to " + currentFile.getAbsolutePath());

    try (FileWriter writer = new FileWriter(currentFile)) {
      writer.write(newContent);
      originalContent = newContent;
      isModified = false;

      if (getSupportActionBar() != null) {
        String subtitle = currentFile.getName();
        getSupportActionBar().setSubtitle(subtitle);
      }

      logDebug("File saved successfully");
      Toast.makeText(this, "✅ Файл сохранён", Toast.LENGTH_SHORT).show();
      invalidateOptionsMenu();
    } catch (IOException e) {
      logError("Error saving file: " + e.getMessage(), e);
      Toast.makeText(this, "❌ Ошибка сохранения: " + e.getMessage(), Toast.LENGTH_SHORT).show();
    }

    logDebug("saveFile END");
  }

  private void saveAsNewFile() {
    logDebug("saveAsNewFile START");

    AlertDialog.Builder builder = new AlertDialog.Builder(this);
    builder.setTitle("Сохранить как...");

    final EditText input = new EditText(this);
    input.setText(originalFileName);
    input.setSelection(0, originalFileName.lastIndexOf('.'));
    input.setHint("Имя файла");

    builder.setView(input);
    builder.setPositiveButton("Сохранить", (dialog, which) -> {
      String newFileName = input.getText().toString().trim();
      if (!newFileName.isEmpty()) {
        if (!newFileName.endsWith(".txt")) {
          newFileName += ".txt";
        }
        performSaveAs(newFileName);
      } else {
        Toast.makeText(this, "Имя файла не может быть пустым", Toast.LENGTH_SHORT).show();
      }
    });
    builder.setNegativeButton("Отмена", null);
    builder.show();
  }

  private void performSaveAs(String newFileName) {
    logDebug("performSaveAs: " + newFileName);

    String newContent = editText.getText().toString();

    // Сохраняем в ту же папку, где находится текущий файл, а не в downloads
    File parentDir = currentFile.getParentFile();
    if (parentDir == null) {
      // Если родительской папки нет, используем стандартную
      parentDir = new File(getFilesDir(), "downloads");
      if (!parentDir.exists()) {
        parentDir.mkdirs();
      }
    }

    File newFile = new File(parentDir, newFileName);

    if (newFile.exists()) {
      new AlertDialog.Builder(this).setTitle("Файл существует")
          .setMessage("Файл \"" + newFileName + "\" уже существует. Заменить?")
          .setPositiveButton("Заменить", (dialog, which) -> {
            saveToFile(newFile, newContent);
          }).setNegativeButton("Отмена", null).show();
    } else {
      saveToFile(newFile, newContent);
    }
  }

  private void saveToFile(File file, String content) {
    try (FileWriter writer = new FileWriter(file)) {
      writer.write(content);

      currentFile = file;
      originalFileName = file.getName();
      isNewDocument = false;
      originalContent = content;
      isModified = false;

      if (getSupportActionBar() != null) {
        getSupportActionBar().setTitle("✏️ Редактирование");
        getSupportActionBar().setSubtitle(file.getName());
      }

      logDebug("File saved as: " + file.getAbsolutePath());
      Toast.makeText(this, "✅ Файл сохранён: " + file.getName(), Toast.LENGTH_LONG).show();
      invalidateOptionsMenu();

    } catch (IOException e) {
      logError("Error saving file: " + e.getMessage(), e);
      Toast.makeText(this, "❌ Ошибка сохранения: " + e.getMessage(), Toast.LENGTH_SHORT).show();
    }
  }

  private void renameFile() {
    logDebug("renameFile START");

    if (isNewDocument) {
      saveAsNewFile();
      return;
    }

    AlertDialog.Builder builder = new AlertDialog.Builder(this);
    builder.setTitle("Переименовать файл");

    final EditText input = new EditText(this);
    String oldName = currentFile.getName();
    input.setText(oldName);
    input.setSelection(0, oldName.lastIndexOf('.'));
    input.setHint("Новое имя файла");

    builder.setView(input);
    builder.setPositiveButton("Переименовать", (dialog, which) -> {
      String newFileName = input.getText().toString().trim();
      if (!newFileName.isEmpty()) {
        if (!newFileName.endsWith(".txt")) {
          newFileName += ".txt";
        }
        performRename(newFileName);
      } else {
        Toast.makeText(this, "Имя файла не может быть пустым", Toast.LENGTH_SHORT).show();
      }
    });
    builder.setNegativeButton("Отмена", null);
    builder.show();
  }

  private void performRename(String newFileName) {
    logDebug("performRename: " + newFileName);

    File parentDir = currentFile.getParentFile();
    File newFile = new File(parentDir, newFileName);

    if (newFile.exists()) {
      new AlertDialog.Builder(this).setTitle("Файл существует")
          .setMessage("Файл \"" + newFileName + "\" уже существует. Заменить?")
          .setPositiveButton("Заменить", (dialog, which) -> {
            executeRename(newFile);
          }).setNegativeButton("Отмена", null).show();
    } else {
      executeRename(newFile);
    }
  }

  private void executeRename(File newFile) {
    String currentContent = editText.getText().toString();

    try (FileWriter writer = new FileWriter(newFile)) {
      writer.write(currentContent);

      boolean deleted = currentFile.delete();
      logDebug("Old file deleted: " + deleted);

      String oldFileName = currentFile.getName();
      currentFile = newFile;
      originalFileName = newFile.getName();
      originalContent = currentContent;
      isModified = false;

      if (getSupportActionBar() != null) {
        getSupportActionBar().setTitle("✏️ Редактирование");
        getSupportActionBar().setSubtitle(currentFile.getName());
      }

      logDebug("File renamed from " + oldFileName + " to " + newFile.getName());
      Toast.makeText(this, "✅ Файл переименован в: " + newFile.getName(), Toast.LENGTH_LONG).show();
      invalidateOptionsMenu();

    } catch (IOException e) {
      logError("Error renaming file: " + e.getMessage(), e);
      Toast.makeText(this, "❌ Ошибка переименования: " + e.getMessage(), Toast.LENGTH_SHORT).show();
    }
  }

  private void searchText() {
    logDebug("Search dialog opened");

    AlertDialog.Builder builder = new AlertDialog.Builder(this);
    builder.setTitle("Поиск");

    final EditText input = new EditText(this);
    input.setHint("Введите текст для поиска");
    input.setSingleLine();

    builder.setView(input);
    builder.setPositiveButton("Найти", (dialog, which) -> {
      String searchText = input.getText().toString();
      logDebug("Searching for: " + searchText);
      if (!searchText.isEmpty() && editText != null) {
        findText(searchText);
      }
    });
    builder.setNegativeButton("Отмена", (dialog, which) -> {
      logDebug("Search cancelled");
    });
    builder.show();
  }

  private void findText(String searchText) {
    if (editText == null)
      return;

    String content = editText.getText().toString();
    int index = content.toLowerCase().indexOf(searchText.toLowerCase());

    if (index >= 0) {
      editText.setSelection(index, index + searchText.length());
      editText.requestFocus();
      logDebug("Text found at position " + index);
      Toast.makeText(this, "✅ Текст найден", Toast.LENGTH_SHORT).show();
    } else {
      logDebug("Text not found: " + searchText);
      Toast.makeText(this, "❌ Текст не найден", Toast.LENGTH_SHORT).show();
    }
  }

  private void showFileInfo() {
    if (currentFile == null) {
      logError("Cannot show info: currentFile is null", null);
      return;
    }

    long fileSize = currentFile.length();
    String sizeStr;
    if (fileSize < 1024) {
      sizeStr = fileSize + " B";
    } else if (fileSize < 1024 * 1024) {
      sizeStr = (fileSize / 1024) + " KB";
    } else {
      sizeStr = String.format("%.2f MB", fileSize / (1024.0 * 1024.0));
    }

    String info = "📄 Имя: " + currentFile.getName() + "\n" + "📁 Путь: "
        + currentFile.getAbsolutePath() + "\n" + "💾 Размер: " + sizeStr + "\n" + "📅 Изменён: "
        + new SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault())
            .format(new Date(currentFile.lastModified()))
        + "\n" + "✏️ Режим: " + (isReadOnly ? "Только чтение" : "Редактирование")
        + (isModified ? "\n⚠️ Есть несохранённые изменения" : "");

    logDebug("Showing file info");

    new AlertDialog.Builder(this).setTitle("Информация о файле").setMessage(info)
        .setPositiveButton("OK", null).show();
  }

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    logDebug("onCreateOptionsMenu, isReadOnly=" + isReadOnly + ", isNewDocument=" + isNewDocument);

    if (isReadOnly) {
      // Режим просмотра
      menu.add(0, 1, 0, "🔍 Поиск").setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
      menu.add(0, 2, 0, "ℹ️ Информация").setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
      menu.add(0, 3, 0, "✏️ Редактировать").setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
      menu.add(0, 4, 0, "📄 Сохранить как...").setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
      menu.add(0, 5, 0, "📂 Открыть файл").setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
    } else {
      // Режим редактирования
      menu.add(0, 1, 0, "💾 Сохранить").setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
      menu.add(0, 2, 0, "🔍 Поиск").setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
      menu.add(0, 3, 0, "ℹ️ Информация").setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
      menu.add(0, 4, 0, "📄 Сохранить как...").setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
      menu.add(0, 5, 0, "✏️ Переименовать").setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
      menu.add(0, 6, 0, "📖 Просмотр").setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
      menu.add(0, 7, 0, "📂 Открыть файл").setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
    }
    return true;
  }

  @Override
  public boolean onOptionsItemSelected(MenuItem item) {
    switch (item.getItemId()) {
      case android.R.id.home:
        logDebug("Home button pressed");
        onBackPressed();
        return true;
      case 1:
        if (isReadOnly) {
          searchText();
        } else {
          saveFile();
        }
        return true;
      case 2:
        if (isReadOnly) {
          showFileInfo();
        } else {
          searchText();
        }
        return true;
      case 3:
        showFileInfo();
        return true;
      case 4:
        logDebug("Save as...");
        saveAsNewFile();
        return true;
      case 5:
        if (!isReadOnly) {
          logDebug("Rename file");
          renameFile();
        } else {
          logDebug("Open file");
          openFileFromManager();
        }
        return true;
      case 6:
        logDebug("Switching to viewer mode");
        openInViewerMode();
        return true;
      case 7:
        logDebug("Open file");
        openFileFromManager();
        return true;
    }
    return super.onOptionsItemSelected(item);
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);

    if (requestCode == REQUEST_CODE_OPEN_FILE && resultCode == RESULT_OK && data != null) {
      String filePath = data.getStringExtra("selected_file_path");
      if (filePath != null && !filePath.isEmpty()) {
        logDebug("File selected: " + filePath);
        openSelectedFile(filePath);
      } else {
        logDebug("No file selected or file path is empty");
        Toast.makeText(this, "Файл не выбран", Toast.LENGTH_SHORT).show();
      }
    }
  }

  private void openInViewerMode() {
    logDebug("openInViewerMode");
    if (currentFile != null && currentFile.exists()) {
      MAS_TextViewer.showTextFile(this, currentFile);
    } else if (currentFile != null && !currentFile.exists()) {
      saveAsNewFile();
    }
    finish();
  }

  @Override
  public void onBackPressed() {
    logDebug("onBackPressed, isReadOnly=" + isReadOnly + ", isModified=" + isModified);

    if (!isReadOnly && isModified && editText != null) {
      logDebug("Showing save dialog");
      new AlertDialog.Builder(this).setTitle("Несохранённые изменения")
          .setMessage("Сохранить изменения перед выходом?")
          .setPositiveButton("Сохранить", (dialog, which) -> {
            logDebug("User chose to save");
            saveFile();
            super.onBackPressed();
          }).setNegativeButton("Не сохранять", (dialog, which) -> {
            logDebug("User chose not to save");
            super.onBackPressed();
          }).setNeutralButton("Отмена", (dialog, which) -> {
            logDebug("User cancelled exit");
          }).show();
    } else {
      logDebug("No unsaved changes, exiting");
      super.onBackPressed();
    }
  }

  @Override
  protected void onResume() {
    super.onResume();
    logDebug("onResume");
  }

  @Override
  protected void onPause() {
    super.onPause();
    logDebug("onPause");
  }

  @Override
  protected void onDestroy() {
    logDebug("onDestroy");
    if (logger != null) {
      logger.close();
      logger = null;
    }
    super.onDestroy();
  }

  // ==================== СТАТИЧЕСКИЕ МЕТОДЫ ====================

  public static void editFile(Context context, File file) {
    Log.d(TAG, "editFile called: " + (file != null ? file.getAbsolutePath() : "null"));
    if (file == null || !file.exists()) {
      Log.e(TAG, "Cannot edit: file is null or doesn't exist");
      Toast.makeText(context, "Файл не найден", Toast.LENGTH_SHORT).show();
      return;
    }

    Intent intent = new Intent(context, MAS_TextEditor.class);
    intent.putExtra(EXTRA_FILE_PATH, file.getAbsolutePath());
    intent.putExtra(EXTRA_READ_ONLY, false);
    intent.putExtra(EXTRA_NEW_DOCUMENT, false);
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    context.startActivity(intent);
    Log.d(TAG, "editFile intent started");
  }

  public static void viewFile(Context context, File file) {
    Log.d(TAG, "viewFile called: " + (file != null ? file.getAbsolutePath() : "null"));
    if (file == null || !file.exists()) {
      Log.e(TAG, "Cannot view: file is null or doesn't exist");
      Toast.makeText(context, "Файл не найден", Toast.LENGTH_SHORT).show();
      return;
    }

    Intent intent = new Intent(context, MAS_TextEditor.class);
    intent.putExtra(EXTRA_FILE_PATH, file.getAbsolutePath());
    intent.putExtra(EXTRA_READ_ONLY, true);
    intent.putExtra(EXTRA_NEW_DOCUMENT, false);
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    context.startActivity(intent);
    Log.d(TAG, "viewFile intent started");
  }

  public static void newDocument(Context context) {
    Log.d(TAG, "newDocument called");
    Intent intent = new Intent(context, MAS_TextEditor.class);
    intent.putExtra(EXTRA_NEW_DOCUMENT, true);
    intent.putExtra(EXTRA_READ_ONLY, false);
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    context.startActivity(intent);
    Log.d(TAG, "newDocument intent started");
  }

  public static void openWithChoice(Context context, File file) {
    Log.d(TAG, "openWithChoice called: " + (file != null ? file.getName() : "null"));
    if (file == null || !file.exists()) {
      Log.e(TAG, "Cannot open: file is null or doesn't exist");
      Toast.makeText(context, "Файл не найден", Toast.LENGTH_SHORT).show();
      return;
    }

    new AlertDialog.Builder(context).setTitle("Открыть файл").setMessage(file.getName())
        .setPositiveButton("✏️ Редактировать", (dialog, which) -> {
          Log.d(TAG, "User chose edit mode");
          editFile(context, file);
        }).setNegativeButton("📄 Только просмотр", (dialog, which) -> {
          Log.d(TAG, "User chose view mode");
          viewFile(context, file);
        }).setNeutralButton("📖 Просмотр (HTML)", (dialog, which) -> {
          Log.d(TAG, "User chose HTML viewer");
          MAS_TextViewer.showTextFile(context, file);
        }).show();
  }
}