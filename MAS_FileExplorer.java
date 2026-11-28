package com.my.rnbarsic;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.ThumbnailUtils;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.text.format.Formatter;
import android.view.ActionMode;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import libcore.util.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MAS_FileExplorer extends AppCompatActivity {

  private static final String TAG = "FileExplorer";
  private static final String INTERNAL_DOWNLOAD_DIR = "downloads";
  private static final int MAX_HTML_SIZE_BYTES = 1024 * 1024; // 1 MB
  private static final int REQUEST_CODE_PICK_FILES = 101;
  private static final int REQUEST_CODE_EXTERNAL_STORAGE = 102;
  private static final int REQUEST_IMAGE_PREVIEW = 1001;
  private static final int REQUEST_CODE_PICK_FOLDER = 103;

  // Режим множественного выбора
  private boolean isMultiSelectMode = false;
  private Set<Integer> selectedPositions = new HashSet<>();
  private ActionMode actionMode;
  private ListView listView;
  private TextView emptyView;
  private TextView currentPathView;
  private List<FileItem> pendingCopyFiles = null;
  private File currentDirectory;
  private List<FileItem> fileList = new ArrayList<>();
  private FileListAdapter adapter;

  private ExecutorService executorService;
  private Handler mainHandler;

  private boolean showHiddenFiles = false;
  private SortType sortType = SortType.NAME_ASC;
  // добавляем проверку Intent
  private boolean isSelectionMode = false;
  private String selectionMimeType = null;
  private String selectionTitle = null;

  // Кэш миниатюр
  private Map<String, Bitmap> thumbnailCache = new HashMap<>();

  private ParserLogger logger;
  private TrashManager trashManager;

  // ========== МЕНЕДЖЕР ЗАГРУЗОК ==========
  private MAS_FileDownloadManager downloadManager;

  private enum SortType {
    NAME_ASC, NAME_DESC, DATE_ASC, DATE_DESC, SIZE_ASC, SIZE_DESC
  }

  // ==================== ВНУТРЕННИЙ КЛАСС ФАЙЛА ====================
  private static class FileItem {
    File file;
    String name;
    boolean isDirectory;
    long size;
    long lastModified;

    FileItem(File file) {
      this.file = file;
      this.name = file.getName();
      this.isDirectory = file.isDirectory();
      this.size = file.length();
      this.lastModified = file.lastModified();
    }

    String getFormattedSize() {
      return Formatter.formatFileSize(null, size);
    }

    String getFormattedDate() {
      SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault());
      return sdf.format(new Date(lastModified));
    }

    String getDisplayName() {
      return name;
    }

    String getInfoText() {
      if (isDirectory) {
        return "📁 папка";
      } else {
        return getFormattedSize();
      }
    }

    String getMimeType() {
      String lower = name.toLowerCase();
      if (lower.endsWith(".jpg") || lower.endsWith(".jpeg"))
        return "image/jpeg";
      if (lower.endsWith(".png"))
        return "image/png";
      if (lower.endsWith(".gif"))
        return "image/gif";
      if (lower.endsWith(".webp"))
        return "image/webp";
      if (lower.endsWith(".mp4"))
        return "video/mp4";
      if (lower.endsWith(".mp3"))
        return "audio/mpeg";
      if (lower.endsWith(".pdf"))
        return "application/pdf";
      if (lower.endsWith(".txt"))
        return "text/plain";
      if (lower.endsWith(".json"))
        return "application/json";
      return "application/octet-stream";
    }

    boolean isImage() {
      return getMimeType().startsWith("image/");
    }

    boolean isVideo() {
      return getMimeType().startsWith("video/");
    }
  }

  // ==================== АДАПТЕР С ПРЕДПРОСМОТРОМ ====================
  private class FileListAdapter extends ArrayAdapter<FileItem> {
    private LayoutInflater inflater;

    FileListAdapter(Context context, List<FileItem> items) {
      super(context, 0, items);
      inflater = LayoutInflater.from(context);
    }

    @NonNull
    @Override
    public View getView(int position, View convertView, @NonNull ViewGroup parent) {
      ViewHolder holder;
      if (convertView == null) {
        convertView = inflater.inflate(R.layout.list_item_file, parent, false);
        holder = new ViewHolder();
        holder.icon = convertView.findViewById(R.id.file_icon);
        holder.name = convertView.findViewById(R.id.file_name);
        holder.info = convertView.findViewById(R.id.file_info);
        convertView.setTag(holder);
      } else {
        holder = (ViewHolder) convertView.getTag();
      }

      FileItem item = getItem(position);
      if (item == null)
        return convertView;

      holder.name.setText(item.getDisplayName());
      holder.name.setTextColor(getColor(android.R.color.white));
      holder.info.setText(item.getInfoText());
      holder.info.setTextColor(getColor(android.R.color.darker_gray));

      if (item.isDirectory) {
        holder.icon.setImageResource(android.R.drawable.ic_menu_sort_by_size);
        holder.icon.setColorFilter(getColor(android.R.color.holo_blue_light));
      } else {
        Bitmap cached = thumbnailCache.get(item.file.getAbsolutePath());
        if (cached != null && !cached.isRecycled()) {
          holder.icon.setImageBitmap(cached);
          holder.icon.setColorFilter(null);
        } else {
          setPlaceholderIcon(holder.icon, item);
          loadThumbnailAsync(item, holder);
        }
      }

      if (isMultiSelectMode) {
        if (selectedPositions.contains(position)) {
          convertView.setBackgroundColor(getColor(android.R.color.holo_blue_light));
        } else {
          convertView.setBackgroundColor(0);
        }
      } else {
        convertView.setBackgroundColor(0);
      }
      return convertView;
    }

    private void setPlaceholderIcon(ImageView iv, FileItem item) {
      if (item.isImage()) {
        iv.setImageResource(android.R.drawable.ic_menu_gallery);
      } else if (item.isVideo()) {
        iv.setImageResource(android.R.drawable.ic_media_play);
      } else {
        iv.setImageResource(android.R.drawable.ic_menu_save);
      }
      iv.setColorFilter(getColor(android.R.color.white));
    }

    private void loadThumbnailAsync(FileItem item, ViewHolder holder) {
      executorService.submit(() -> {
        Bitmap thumb = generateThumbnail(item);
        if (thumb != null) {
          thumbnailCache.put(item.file.getAbsolutePath(), thumb);
          mainHandler.post(() -> {
            if (holder.icon != null) {
              holder.icon.setImageBitmap(thumb);
              holder.icon.setColorFilter(null);
            }
          });
        }
      });
    }

    private Bitmap generateThumbnail(FileItem item) {
      try {
        if (item.isImage()) {
          BitmapFactory.Options options = new BitmapFactory.Options();
          options.inJustDecodeBounds = true;
          BitmapFactory.decodeFile(item.file.getAbsolutePath(), options);
          int scale = Math.max(1, Math.min(options.outWidth / 96, options.outHeight / 96));
          options.inJustDecodeBounds = false;
          options.inSampleSize = scale;
          Bitmap full = BitmapFactory.decodeFile(item.file.getAbsolutePath(), options);
          if (full != null) {
            return ThumbnailUtils.extractThumbnail(full, 96, 96);
          }
        } else if (item.isVideo()) {
          return ThumbnailUtils.createVideoThumbnail(item.file.getAbsolutePath(),
              MediaStore.Video.Thumbnails.MINI_KIND);
        }
      } catch (Exception e) {
        e.printStackTrace();
      }
      return null;
    }
  }

  static class ViewHolder {
    ImageView icon;
    TextView name;
    TextView info;
  }

  // ==================== ЖИЗНЕННЫЙ ЦИКЛ ====================
  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.solution16_file_explorer);

    logger = new ParserLogger(this, TAG);
    logger.log("onCreate");

    // ========== ИНИЦИАЛИЗАЦИЯ МЕНЕДЖЕРА ЗАГРУЗОК ==========
    downloadManager = new MAS_FileDownloadManager(this);
    downloadManager.setCallback(new MAS_FileDownloadManager.DownloadCallback() {
      @Override
      public void onStart(String fileName) {
        runOnUiThread(() -> Toast
            .makeText(MAS_FileExplorer.this, "📥 Загрузка: " + fileName, Toast.LENGTH_SHORT)
            .show());
      }

      @Override
      public void onProgress(int percent) {
        // Можно обновлять прогресс
      }

      @Override
      public void onSuccess(File file) {
        runOnUiThread(() -> {
          Toast.makeText(MAS_FileExplorer.this, "✅ Файл сохранён: " + file.getName(),
              Toast.LENGTH_LONG).show();
          loadDirectoryContents();
        });
      }

      @Override
      public void onError(String error) {
        runOnUiThread(() -> Toast
            .makeText(MAS_FileExplorer.this, "❌ Ошибка: " + error, Toast.LENGTH_LONG).show());
      }

      @Override
      public void onCancel() {
        runOnUiThread(() -> Toast
            .makeText(MAS_FileExplorer.this, "Загрузка отменена", Toast.LENGTH_SHORT).show());
      }
    });

    // Инициализация корзины
    trashManager = new TrashManager(this);
    try {
      trashManager.cleanupOldFiles();
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Failed to cleanup trash", e);
      trashManager = new TrashManager(this);
    }

    executorService = Executors.newSingleThreadExecutor();
    mainHandler = new Handler(Looper.getMainLooper());

    initViews();

    File internalDir = getFilesDir();
    File downloadDir = new File(internalDir, INTERNAL_DOWNLOAD_DIR);
    if (downloadDir.exists() && downloadDir.listFiles() != null
        && downloadDir.listFiles().length > 0) {
      currentDirectory = downloadDir;
    } else {
      if (!downloadDir.exists())
        downloadDir.mkdirs();
      currentDirectory = internalDir;
    }

    loadDirectoryContents();

    // Проверяем, запущено ли для выбора файла
    Intent intent = getIntent();
    if (intent != null) {
      selectionMimeType = intent.getStringExtra("file_mime_type");
      selectionTitle = intent.getStringExtra("selection_title");
      isSelectionMode = selectionMimeType != null || selectionTitle != null;

      if (isSelectionMode) {
        logger.log("Selection mode: mimeType=" + selectionMimeType + ", title=" + selectionTitle);
        // Показываем только файлы с нужным типом
        // Можно добавить фильтрацию или просто показать все файлы
      }
    }
  }

  private void initViews() {
    listView = findViewById(R.id.file_list_view);
    emptyView = findViewById(R.id.empty_view);
    currentPathView = findViewById(R.id.current_path);

    if (currentPathView != null) {
      currentPathView.setTextColor(getColor(android.R.color.white));
    }

    adapter = new FileListAdapter(this, fileList);
    listView.setAdapter(adapter);
    listView.setEmptyView(emptyView);

    if (emptyView != null) {
      emptyView.setTextColor(getColor(android.R.color.white));
    }

    listView.setOnItemClickListener((parent, view, position, id) -> {
      if (position < fileList.size()) {
        FileItem item = fileList.get(position);
        if (item.isDirectory) {
          currentDirectory = item.file;
          loadDirectoryContents();
        } else {
          showFileOptionsDialog(item);
        }
      }
    });

    listView.setOnItemLongClickListener((parent, view, position, id) -> {
      if (position < fileList.size()) {
        if (!isMultiSelectMode) {
          startMultiSelectMode(position);
        } else {
          if (selectedPositions.contains(position)) {
            selectedPositions.remove(position);
          } else {
            selectedPositions.add(position);
          }
          updateActionModeTitle();
          adapter.notifyDataSetChanged();
        }
        return true;
      }
      return false;
    });
  }

  private void loadDirectoryContents() {
    executorService.submit(() -> {
      File[] files = currentDirectory.listFiles();
      List<FileItem> newList = new ArrayList<>();
      if (files != null) {
        for (File file : files) {
          if (!showHiddenFiles && file.isHidden())
            continue;
          newList.add(new FileItem(file));
        }
      }
      sortFileList(newList);

      mainHandler.post(() -> {
        fileList.clear();
        fileList.addAll(newList);
        adapter.notifyDataSetChanged();

        String path = currentDirectory.getAbsolutePath().replace(getFilesDir().getAbsolutePath(),
            "/Внутреннее хранилище");
        if (path.equals("/Внутреннее хранилище"))
          path = "📁 Корень приложения";
        currentPathView.setText(path);
        currentPathView.setTextColor(getColor(android.R.color.white));

        if (fileList.isEmpty()) {
          emptyView.setText("📂 Папка пуста\n\nНажмите на кнопку меню для обновления");
          emptyView.setVisibility(View.VISIBLE);
          emptyView.setTextColor(getColor(android.R.color.white));
        } else {
          emptyView.setVisibility(View.GONE);
        }
      });
    });
  }

  private boolean isRootDirectory() {
    return currentDirectory.getAbsolutePath().equals(getFilesDir().getAbsolutePath());
  }

  private void sortFileList(List<FileItem> list) {
    Comparator<FileItem> comparator;
    switch (sortType) {
      case NAME_ASC:
        comparator = (a, b) -> {
          if (a.isDirectory != b.isDirectory)
            return a.isDirectory ? -1 : 1;
          return a.name.compareToIgnoreCase(b.name);
        };
        break;
      case NAME_DESC:
        comparator = (a, b) -> {
          if (a.isDirectory != b.isDirectory)
            return a.isDirectory ? -1 : 1;
          return b.name.compareToIgnoreCase(a.name);
        };
        break;
      case DATE_ASC:
        comparator = (a, b) -> Long.compare(a.lastModified, b.lastModified);
        break;
      case DATE_DESC:
        comparator = (a, b) -> Long.compare(b.lastModified, a.lastModified);
        break;
      case SIZE_ASC:
        comparator = (a, b) -> Long.compare(a.size, b.size);
        break;
      case SIZE_DESC:
        comparator = (a, b) -> Long.compare(b.size, a.size);
        break;
      default:
        comparator = (a, b) -> {
          if (a.isDirectory != b.isDirectory)
            return a.isDirectory ? -1 : 1;
          return a.name.compareToIgnoreCase(b.name);
        };
    }
    Collections.sort(list, comparator);
  }

  // ==================== ДИАЛОГИ ДЕЙСТВИЙ ====================
  private void showFileOptionsDialog(FileItem item) {
    boolean isInInternal = item.file.getAbsolutePath().startsWith(getFilesDir().getAbsolutePath());

    // Проверяем, является ли файл видео
    boolean isVideoFile = false;
    String fileName = item.name.toLowerCase();
    String[] videoExtensions = { ".mp4", ".mkv", ".avi", ".mov", ".webm", ".3gp", ".flv", ".wmv",
        ".m4v", ".ts" };
    for (String ext : videoExtensions) {
      if (fileName.endsWith(ext)) {
        isVideoFile = true;
        break;
      }
    }

    if (item.name.toLowerCase().endsWith(".json")) {
      new AlertDialog.Builder(this).setTitle(item.name)
          .setItems(new String[] { "📋 Просмотреть ссылки", "📂 Открыть как текст",
              "🔗 Скопировать путь", "🗑️ Удалить (в корзину)" }, (dialog, which) -> {
                if (which == 0) {
                  Intent intent = new Intent(this, JsonFileViewerActivity.class);
                  intent.setData(Uri.fromFile(item.file));
                  startActivity(intent);
                } else if (which == 1) {
                  MAS_TextEditor.viewFile(this, item.file);
                } else if (which == 2) {
                  copyToClipboard(item.file.getAbsolutePath());
                } else {
                  confirmDelete(item);
                }
              })
          .show();
      return;
    }

    // ===== ДЛЯ ВИДЕО ФАЙЛОВ =====
    if (isVideoFile) {
      String[] options;
      if (isInInternal) {
        options = new String[] { "▶️ Воспроизвести видео", "📂 Открыть в другом плеере",
            "🔗 Скопировать путь", "📤 Поделиться", "✅ Выбрать для загрузки",
            "🗑️ Удалить (в корзину)" };
      } else {
        options = new String[] { "▶️ Воспроизвести видео", "📂 Открыть в другом плеере",
            "🔗 Скопировать путь", "📤 Поделиться", "✅ Выбрать для загрузки",
            "📁 Скопировать в приложение", "➡️ Переместить в приложение",
            "🗑️ Удалить (в корзину)" };
      }

      new AlertDialog.Builder(this).setTitle(item.name).setItems(options, (dialog, which) -> {
        switch (which) {
          case 0: // Воспроизвести видео
            MAS_VideoPlayerActivity.start(this, item.file.getAbsolutePath());
            break;
          case 1: // Открыть в другом плеере
            openFileWithExternalPlayer(item.file);
            break;
          case 2: // Копировать путь
            copyToClipboard(item.file.getAbsolutePath());
            break;
          case 3: // Поделиться
            shareFile(item.file);
            break;
          case 4: // Выбрать для загрузки
            Intent resultIntent = new Intent();
            resultIntent.putExtra("selected_file_path", item.file.getAbsolutePath());
            setResult(Activity.RESULT_OK, resultIntent);
            finish();
            break;
          case 5: // Скопировать в приложение
            if (!isInInternal)
              copyToInternalStorage(item);
            break;
          case 6: // Переместить в приложение
            if (!isInInternal)
              moveToInternalStorage(item);
            break;
          case 7: // Удалить
            if (!isInInternal)
              confirmDelete(item);
            break;
        }
      }).show();
      return;
    }

    // ===== ДЛЯ ОСТАЛЬНЫХ ФАЙЛОВ =====
    // Проверяем, запущено ли для выбора файла
    if (isSelectionMode && !item.isDirectory) {
      String[] selectionOptions = { "✅ Выбрать этот файл", "📂 Открыть", "🔗 Скопировать путь",
          "📤 Поделиться", "🗑️ Удалить (в корзину)" };

      new AlertDialog.Builder(this).setTitle(item.name)
          .setItems(selectionOptions, (dialog, which) -> {
            switch (which) {
              case 0: // Выбрать файл
                Intent resultIntent = new Intent();
                resultIntent.putExtra("selected_file_path", item.file.getAbsolutePath());
                setResult(Activity.RESULT_OK, resultIntent);
                finish();
                break;
              case 1: // Открыть
                openFile(item.file);
                break;
              case 2: // Копировать путь
                copyToClipboard(item.file.getAbsolutePath());
                break;
              case 3: // Поделиться
                shareFile(item.file);
                break;
              case 4: // Удалить
                confirmDelete(item);
                break;
            }
          }).show();
      return;
    }

    // Обычные опции для файлов
    String[] options;
    if (isInInternal) {
      options = new String[] { "📂 Открыть", "🔗 Скопировать путь", "📤 Поделиться",
          "✅ Выбрать для загрузки", "🗑️ Удалить (в корзину)" };
    } else {
      options = new String[] { "📂 Открыть", "🔗 Скопировать путь", "📤 Поделиться",
          "✅ Выбрать для загрузки", "📁 Скопировать в приложение", "➡️ Переместить в приложение",
          "🗑️ Удалить (в корзину)" };
    }

    new AlertDialog.Builder(this).setTitle(item.name).setItems(options, (dialog, which) -> {
      switch (which) {
        case 0:
          openFile(item.file);
          break;
        case 1:
          copyToClipboard(item.file.getAbsolutePath());
          break;
        case 2:
          shareFile(item.file);
          break;
        case 3:
          Intent resultIntent = new Intent();
          resultIntent.putExtra("selected_file_path", item.file.getAbsolutePath());
          setResult(Activity.RESULT_OK, resultIntent);
          finish();
          break;
        case 4:
          if (isInInternal) {
            confirmDelete(item);
          } else {
            copyToInternalStorage(item);
          }
          break;
        case 5:
          if (!isInInternal)
            moveToInternalStorage(item);
          break;
        case 6:
          if (!isInInternal)
            confirmDelete(item);
          break;
      }
    }).show();
  }

  private void showFileActionDialog(FileItem item) {
    String[] options;
    if (item.isDirectory) {
      options = new String[] { "✏️ Переименовать", "📋 Копировать путь", "🗑️ Удалить (в корзину)",
          "📁 Переместить в другую папку" };
    } else {
      options = new String[] { "✏️ Переименовать", "📋 Копировать путь", "🗑️ Удалить (в корзину)",
          "📁 Переместить в другую папку" };
    }

    AlertDialog.Builder builder = new AlertDialog.Builder(this);
    builder.setTitle("Действия: " + item.name);
    builder.setItems(options, (dialog, which) -> {
      switch (which) {
        case 0:
          showRenameDialog(item);
          break;
        case 1:
          copyToClipboard(item.file.getAbsolutePath());
          break;
        case 2:
          confirmDelete(item);
          break;
        case 3:
          showMoveToFolderDialog(item);
          break;
      }
    });
    AlertDialog dialog = builder.create();
    dialog.show();
    setDialogTextColor(dialog);
  }

  private void showFileInfo(FileItem item) {
    StringBuilder info = new StringBuilder();
    info.append("📄 Имя: ").append(item.name).append("\n\n");
    info.append("📁 Тип: ").append(item.isDirectory ? "Папка" : "Файл").append("\n");
    info.append("💾 Размер: ").append(item.getFormattedSize()).append("\n");
    info.append("📅 Изменён: ").append(item.getFormattedDate()).append("\n");
    info.append("🔗 Путь: ").append(item.file.getAbsolutePath()).append("\n");
    if (!item.isDirectory) {
      info.append("🎨 MIME: ").append(item.getMimeType()).append("\n");
    }

    AlertDialog.Builder builder = new AlertDialog.Builder(this);
    builder.setTitle("Информация");
    builder.setMessage(info.toString());
    builder.setPositiveButton("OK", null);
    AlertDialog dialog = builder.create();
    dialog.show();
    setDialogTextColor(dialog);
  }

  private void showRenameDialog(FileItem item) {
    EditText input = new EditText(this);
    input.setText(item.name);
    input.setTextColor(getColor(android.R.color.white));
    int dot = item.name.lastIndexOf('.');
    if (dot > 0)
      input.setSelection(0, dot);
    else
      input.selectAll();

    AlertDialog.Builder builder = new AlertDialog.Builder(this);
    builder.setTitle("Переименовать");
    builder.setMessage("Введите новое имя:");
    builder.setView(input);
    builder.setPositiveButton("OK", (dialog, which) -> {
      String newName = input.getText().toString().trim();
      if (!newName.isEmpty())
        renameFile(item, newName);
      else
        Toast.makeText(this, "Имя не может быть пустым", Toast.LENGTH_SHORT).show();
    });
    builder.setNegativeButton("Отмена", null);
    AlertDialog dialog = builder.create();
    dialog.show();
    setDialogTextColor(dialog);
  }

  private void renameFile(FileItem item, String newName) {
    executorService.submit(() -> {
      File newFile = new File(item.file.getParent(), newName);
      if (item.file.renameTo(newFile)) {
        mainHandler.post(() -> {
          Toast.makeText(this, "✅ Переименовано: " + newName, Toast.LENGTH_SHORT).show();
          loadDirectoryContents();
        });
      } else {
        mainHandler
            .post(() -> Toast.makeText(this, "❌ Ошибка переименования", Toast.LENGTH_SHORT).show());
      }
    });
  }

  private void confirmDelete(FileItem item) {
    new AlertDialog.Builder(this).setTitle("Удаление")
        .setMessage("Переместить " + (item.isDirectory ? "папку" : "файл") + " \"" + item.name
            + "\" в корзину?\n\nВы сможете восстановить его в течение 10 дней.")
        .setPositiveButton("В корзину", (dialog, which) -> moveToTrash(item))
        .setNegativeButton("Отмена", null).show();
  }

  private void moveToTrash(FileItem item) {
    executorService.submit(() -> {
      boolean moved = trashManager.moveToTrash(item.file);
      mainHandler.post(() -> {
        if (moved) {
          Toast.makeText(this, "✅ Перемещено в корзину: " + item.name, Toast.LENGTH_SHORT).show();
          thumbnailCache.remove(item.file.getAbsolutePath());
          loadDirectoryContents();
        } else {
          Toast.makeText(this, "❌ Ошибка перемещения в корзину", Toast.LENGTH_SHORT).show();
        }
      });
    });
  }

  private void openFile(File file) {
    if (file == null || !file.exists()) {
      Toast.makeText(this, "❌ Файл не найден", Toast.LENGTH_SHORT).show();
      return;
    }

    try {
      String fileName = file.getName().toLowerCase();
      String mimeType = getMimeType(fileName);

      // ===== ОБРАБОТКА ВИДЕО ФАЙЛОВ (ДОБАВЛЯЕМ ПЕРВОЙ) =====
      // Проверяем расширения видео
      String[] videoExtensions = { ".mp4", ".mkv", ".avi", ".mov", ".webm", ".3gp", ".flv", ".wmv",
          ".m4v", ".ts" };
      boolean isVideoFile = false;
      for (String ext : videoExtensions) {
        if (fileName.endsWith(ext)) {
          isVideoFile = true;
          break;
        }
      }

      // Также проверяем MIME тип
      if (mimeType != null && mimeType.startsWith("video/")) {
        isVideoFile = true;
      }

      if (isVideoFile) {
        logger.log("Opening video file: " + file.getAbsolutePath());
        MAS_VideoPlayerActivity.start(this, file.getAbsolutePath());
        return;
      }

      // ===== ОБРАБОТКА АУДИО ФАЙЛОВ =====
      String[] audioExtensions = { ".mp3", ".wav", ".flac", ".aac", ".ogg", ".m4a" };
      boolean isAudioFile = false;
      for (String ext : audioExtensions) {
        if (fileName.endsWith(ext)) {
          isAudioFile = true;
          break;
        }
      }

      if (isAudioFile) {
        logger.log("Opening audio file: " + file.getAbsolutePath());
        // Можно открыть в WebView или в аудиоплеере
        Intent intent = new Intent(MAS_FileExplorer.this, MAS_www.class);
        intent.putExtra("urlkey", "file://" + file.getAbsolutePath());
        intent.putExtra("list", new ArrayList<>());
        startActivity(intent);
        return;
      }

      // ===== ОБРАБОТКА HTML-ФАЙЛОВ-ОБЁРТОК =====
      if (fileName.endsWith(".html") && fileName.contains("_page.html")) {
        String extractedUrl = extractUrlFromHtmlWrapper(file);
        if (extractedUrl != null && extractedUrl.startsWith("http")) {
          Intent intent = new Intent(MAS_FileExplorer.this, MAS_www.class);
          intent.putExtra("urlkey", extractedUrl);
          intent.putExtra("list", new ArrayList<>());
          startActivity(intent);
          return;
        }
        Intent intent = new Intent(MAS_FileExplorer.this, MAS_www.class);
        intent.putExtra("urlkey", "file://" + file.getAbsolutePath());
        intent.putExtra("list", new ArrayList<>());
        startActivity(intent);
        return;
      }

      // ===== ОБРАБОТКА .html ФАЙЛОВ (ОБЫЧНЫХ) =====
      if (mimeType.equals("text/html") || fileName.endsWith(".html")) {
        String extractedUrl = extractUrlFromHtmlRedirect(file);
        if (extractedUrl != null) {
          Intent intent = new Intent(MAS_FileExplorer.this, MAS_www.class);
          intent.putExtra("urlkey", extractedUrl);
          intent.putExtra("list", new ArrayList<>());
          startActivity(intent);
          return;
        }
        Intent intent = new Intent(MAS_FileExplorer.this, MAS_www.class);
        intent.putExtra("urlkey", "file://" + file.getAbsolutePath());
        intent.putExtra("list", new ArrayList<>());
        startActivity(intent);
        return;
      }

      // ===== ОБРАБОТКА .url ФАЙЛОВ (Windows shortcut) =====
      if (fileName.endsWith(".url")) {
        String videoUrl = readUrlFromShortcutFile(file);
        if (videoUrl != null && !videoUrl.isEmpty()) {
          Intent intent = new Intent(MAS_FileExplorer.this, MAS_www.class);
          intent.putExtra("urlkey", videoUrl);
          intent.putExtra("list", new ArrayList<>());
          startActivity(intent);
          return;
        } else {
          Toast.makeText(this, "❌ Не удалось прочитать ссылку из файла", Toast.LENGTH_SHORT).show();
          return;
        }
      }

      // ===== ОБРАБОТКА .txt ФАЙЛОВ =====
      if (fileName.endsWith(".txt")) {
        MAS_TextEditor.openWithChoice(this, file);
        return;
      }

      // ===== ОБРАБОТКА ИЗОБРАЖЕНИЙ (ГАЛЕРЕЯ) =====
      if (mimeType.startsWith("image/")) {
        List<String> imagePaths = new ArrayList<>();
        int currentPos = -1;
        for (int i = 0; i < fileList.size(); i++) {
          FileItem item = fileList.get(i);
          if (!item.isDirectory && item.isImage()) {
            imagePaths.add(item.file.getAbsolutePath());
            if (item.file.equals(file)) {
              currentPos = imagePaths.size() - 1;
            }
          }
        }
        if (!imagePaths.isEmpty() && currentPos != -1) {
          ImagePreviewActivity.start(this, (ArrayList<String>) imagePaths, currentPos);
          return;
        } else {
          // Fallback
        }
      }

      // ===== ДЛЯ ОСТАЛЬНЫХ ТИПОВ =====
      Uri uri = FileProvider.getUriForFile(this, "com.my.rnbarsic.fileprovider", file);
      Intent intent = new Intent(Intent.ACTION_VIEW);
      intent.setDataAndType(uri, mimeType != null ? mimeType : "*/*");
      intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
      intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

      // Проверяем, есть ли приложение для открытия
      if (intent.resolveActivity(getPackageManager()) != null) {
        startActivity(Intent.createChooser(intent, "Открыть с помощью"));
      } else {
        // Если нет подходящего приложения, открываем в WebView
        Intent webIntent = new Intent(MAS_FileExplorer.this, MAS_www.class);
        webIntent.putExtra("urlkey", "file://" + file.getAbsolutePath());
        webIntent.putExtra("list", new ArrayList<>());
        startActivity(webIntent);
      }

    } catch (Exception e) {
      Toast.makeText(this, "❌ Не удалось открыть: " + e.getMessage(), Toast.LENGTH_SHORT).show();
      if (logger != null)
        logger.logError("Open file error", e);
    }
  }

  private String extractUrlFromHtmlWrapper(File file) {
    if (file == null || !file.exists())
      return null;
    try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
      StringBuilder content = new StringBuilder();
      String line;
      while ((line = reader.readLine()) != null) {
        content.append(line);
        if (content.length() > 10000)
          break;
      }
      String html = content.toString();
      Pattern pattern = Pattern.compile("var targetUrl = '([^']+)';");
      Matcher matcher = pattern.matcher(html);
      if (matcher.find()) {
        return matcher.group(1);
      }
    } catch (IOException e) {
      if (logger != null)
        logger.logError("Error reading HTML wrapper", e);
    }
    return null;
  }

  private String readUrlFromShortcutFile(File file) {
    try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
      String line;
      while ((line = reader.readLine()) != null) {
        if (line.startsWith("URL=")) {
          return line.substring(4).trim();
        }
        if (line.contains("[InternetShortcut]")) {
          String nextLine = reader.readLine();
          if (nextLine != null && nextLine.startsWith("URL=")) {
            return nextLine.substring(4).trim();
          }
        }
      }
    } catch (IOException e) {
      if (logger != null)
        logger.logError("Error reading shortcut file", e);
    }
    return null;
  }

  private String extractUrlFromHtmlRedirect(File file) {
    if (file == null || !file.exists())
      return null;
    if (file.length() > 50 * 1024)
      return null;
    try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
      StringBuilder content = new StringBuilder();
      String line;
      while ((line = reader.readLine()) != null) {
        content.append(line);
        if (content.length() > 10000)
          break;
      }
      String html = content.toString();
      Pattern metaPattern = Pattern.compile(
          "<meta\\s+http-equiv\\s*=\\s*[\"']refresh[\"']\\s+content\\s*=\\s*[\"']\\d+;\\s*url\\s*=\\s*(.+?)[\"']",
          Pattern.CASE_INSENSITIVE);
      Matcher metaMatcher = metaPattern.matcher(html);
      if (metaMatcher.find())
        return metaMatcher.group(1).trim();
      Pattern jsPattern = Pattern.compile(
          "window\\.location(?:\\.href)?\\s*=\\s*[\"'](https?://[^\"']+)[\"']",
          Pattern.CASE_INSENSITIVE);
      Matcher jsMatcher = jsPattern.matcher(html);
      if (jsMatcher.find())
        return jsMatcher.group(1);
    } catch (IOException e) {
      if (logger != null)
        logger.logError("Error extracting URL from HTML", e);
    }
    return null;
  }

  private void shareFile(File file) {
    if (file == null || !file.exists()) {
      Toast.makeText(this, "❌ Файл не найден", Toast.LENGTH_SHORT).show();
      return;
    }
    try {
      Uri fileUri = FileProvider.getUriForFile(this, "com.my.rnbarsic.fileprovider", file);
      if (fileUri == null) {
        Toast.makeText(this, "❌ Не удалось получить URI файла", Toast.LENGTH_SHORT).show();
        return;
      }
      String mimeType = getMimeType(file.getName());
      if (mimeType == null || mimeType.isEmpty())
        mimeType = "*/*";
      Intent shareIntent = new Intent(Intent.ACTION_SEND);
      shareIntent.setType(mimeType);
      shareIntent.putExtra(Intent.EXTRA_STREAM, fileUri);
      shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
      List<ResolveInfo> resInfoList = getPackageManager().queryIntentActivities(shareIntent,
          PackageManager.MATCH_DEFAULT_ONLY);
      for (ResolveInfo resolveInfo : resInfoList) {
        String packageName = resolveInfo.activityInfo.packageName;
        grantUriPermission(packageName, fileUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
      }
      startActivity(Intent.createChooser(shareIntent, "Поделиться через"));
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error sharing file", e);
      Toast.makeText(this, "❌ Ошибка: " + e.getMessage(), Toast.LENGTH_LONG).show();
    }
  }

  private void copyToClipboard(String text) {
    ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
    ClipData clip = ClipData.newPlainText("file_path", text);
    clipboard.setPrimaryClip(clip);
    Toast.makeText(this, "📋 Путь скопирован", Toast.LENGTH_SHORT).show();
  }

  private String getMimeType(String fileName) {
    String lower = fileName.toLowerCase();
    if (lower.endsWith(".jpg") || lower.endsWith(".jpeg"))
      return "image/jpeg";
    if (lower.endsWith(".png"))
      return "image/png";
    if (lower.endsWith(".gif"))
      return "image/gif";
    if (lower.endsWith(".webp"))
      return "image/webp";
    if (lower.endsWith(".mp4"))
      return "video/mp4";
    if (lower.endsWith(".mp3"))
      return "audio/mpeg";
    if (lower.endsWith(".pdf"))
      return "application/pdf";
    if (lower.endsWith(".txt"))
      return "text/plain";
    if (lower.endsWith(".json"))
      return "application/json";
    if (lower.endsWith(".jpg") || lower.endsWith(".jpeg"))
      return "image/jpeg";
    if (lower.endsWith(".png"))
      return "image/png";
    if (lower.endsWith(".gif"))
      return "image/gif";
    if (lower.endsWith(".webp"))
      return "image/webp";
    if (lower.endsWith(".bmp"))
      return "image/bmp";
    if (lower.endsWith(".mp4"))
      return "video/mp4";
    if (lower.endsWith(".mkv"))
      return "video/x-matroska";
    if (lower.endsWith(".avi"))
      return "video/x-msvideo";
    if (lower.endsWith(".mov"))
      return "video/quicktime";
    if (lower.endsWith(".webm"))
      return "video/webm";
    if (lower.endsWith(".3gp"))
      return "video/3gpp";
    if (lower.endsWith(".flv"))
      return "video/x-flv";
    if (lower.endsWith(".wmv"))
      return "video/x-ms-wmv";
    if (lower.endsWith(".m4v"))
      return "video/x-m4v";
    if (lower.endsWith(".ts"))
      return "video/mp2t";
    if (lower.endsWith(".mp3"))
      return "audio/mpeg";
    if (lower.endsWith(".wav"))
      return "audio/wav";
    if (lower.endsWith(".flac"))
      return "audio/flac";
    if (lower.endsWith(".aac"))
      return "audio/aac";
    if (lower.endsWith(".ogg"))
      return "audio/ogg";
    if (lower.endsWith(".m4a"))
      return "audio/mp4";
    if (lower.endsWith(".pdf"))
      return "application/pdf";
    if (lower.endsWith(".txt"))
      return "text/plain";
    if (lower.endsWith(".json"))
      return "application/json";
    if (lower.endsWith(".html") || lower.endsWith(".htm"))
      return "text/html";
    if (lower.endsWith(".xml"))
      return "application/xml";
    if (lower.endsWith(".zip"))
      return "application/zip";
    if (lower.endsWith(".rar"))
      return "application/x-rar-compressed";
    if (lower.endsWith(".apk"))
      return "application/vnd.android.package-archive";
    return "application/octet-stream";
  }

  private void setDialogTextColor(AlertDialog dialog) {
    TextView title = dialog.findViewById(android.R.id.title);
    if (title != null)
      title.setTextColor(getColor(android.R.color.white));
    TextView message = dialog.findViewById(android.R.id.message);
    if (message != null)
      message.setTextColor(getColor(android.R.color.white));
  }

  /**
   * Открывает файл в другом плеере
   */
  private void openFileWithExternalPlayer(File file) {
    if (file == null || !file.exists()) {
      Toast.makeText(this, "❌ Файл не найден", Toast.LENGTH_SHORT).show();
      return;
    }

    try {
      Uri uri = FileProvider.getUriForFile(this, "com.my.rnbarsic.fileprovider", file);
      String mimeType = getMimeType(file.getName());

      Intent intent = new Intent(Intent.ACTION_VIEW);
      intent.setDataAndType(uri, mimeType);
      intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
      intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

      if (intent.resolveActivity(getPackageManager()) != null) {
        startActivity(Intent.createChooser(intent, "Выберите плеер"));
      } else {
        Toast.makeText(this, "❌ Нет приложения для воспроизведения видео", Toast.LENGTH_SHORT)
            .show();
      }
    } catch (Exception e) {
      Toast.makeText(this, "❌ Ошибка: " + e.getMessage(), Toast.LENGTH_SHORT).show();
      if (logger != null)
        logger.logError("Open with external player error", e);
    }
  }

  // ==================== МЕНЮ ====================
  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    getMenuInflater().inflate(R.menu.menu_file_explorer_menu, menu);
    return true;
  }

  @Override
  public boolean onOptionsItemSelected(MenuItem item) {
    int id = item.getItemId();
    if (id == R.id.menu_refresh) {
      loadDirectoryContents();
      return true;
    } else if (id == R.id.menu_sort_name) {
      sortType = SortType.NAME_ASC;
      loadDirectoryContents();
      Toast.makeText(this, "Сортировка: по имени", Toast.LENGTH_SHORT).show();
      return true;
    } else if (id == R.id.menu_sort_date) {
      sortType = SortType.DATE_DESC;
      loadDirectoryContents();
      Toast.makeText(this, "Сортировка: по дате (новые)", Toast.LENGTH_SHORT).show();
      return true;
    } else if (id == R.id.menu_sort_size) {
      sortType = SortType.SIZE_DESC;
      loadDirectoryContents();
      Toast.makeText(this, "Сортировка: по размеру", Toast.LENGTH_SHORT).show();
      return true;
    } else if (id == R.id.menu_show_hidden) {
      showHiddenFiles = !showHiddenFiles;
      loadDirectoryContents();
      Toast.makeText(this, showHiddenFiles ? "Показать скрытые файлы" : "Скрыть скрытые файлы",
          Toast.LENGTH_SHORT).show();
      return true;
    } else if (id == R.id.menu_go_home) {
      currentDirectory = getFilesDir();
      loadDirectoryContents();
      return true;
    } else if (id == R.id.copyfrom_folder) {
      showFileOrFolderPicker();
      return true;
    } else if (id == R.id.menu_create_folder) {
      showCreateFolderOnlyDialog();
      return true;
    } else if (id == R.id.menu_go_downloads) {
      File downloadDir = new File(getFilesDir(), INTERNAL_DOWNLOAD_DIR);
      if (!downloadDir.exists())
        downloadDir.mkdirs();
      currentDirectory = downloadDir;
      loadDirectoryContents();
      return true;
    } else if (id == R.id.menu_trash) {
      showTrashDialog();
      return true;
    }
    return super.onOptionsItemSelected(item);
  }

  private void showTrashDialog() {
    List<TrashManager.TrashItem> trashItems = trashManager.getTrashContents();
    if (trashItems.isEmpty()) {
      Toast.makeText(this, "Корзина пуста", Toast.LENGTH_SHORT).show();
      return;
    }

    String[] itemNames = new String[trashItems.size()];
    for (int i = 0; i < trashItems.size(); i++) {
      TrashManager.TrashItem ti = trashItems.get(i);
      String date = new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
          .format(new Date(ti.deletionTime));
      itemNames[i] = ti.originalName + " (удалён " + date + ")";
    }

    new AlertDialog.Builder(this).setTitle("🗑️ Корзина").setItems(itemNames, (dialog, which) -> {
      TrashManager.TrashItem selected = trashItems.get(which);
      new AlertDialog.Builder(this).setTitle("Действие")
          .setMessage("Что сделать с \"" + selected.originalName + "\"?")
          .setPositiveButton("Восстановить", (d, w) -> {
            boolean restored = trashManager.restoreFromTrash(selected.trashFileName);
            if (restored) {
              Toast.makeText(this, "Файл восстановлен", Toast.LENGTH_SHORT).show();
              loadDirectoryContents();
            } else {
              Toast.makeText(this, "Ошибка восстановления", Toast.LENGTH_SHORT).show();
            }
          }).setNegativeButton("Удалить навсегда", (d, w) -> {
            boolean deleted = trashManager.deletePermanently(selected.trashFileName);
            if (deleted) {
              Toast.makeText(this, "Файл удалён безвозвратно", Toast.LENGTH_SHORT).show();
            } else {
              Toast.makeText(this, "Ошибка удаления", Toast.LENGTH_SHORT).show();
            }
          }).setNeutralButton("Отмена", null).show();
    }).setNegativeButton("Очистить корзину", (d, w) -> {
      new AlertDialog.Builder(this).setTitle("Очистка корзины")
          .setMessage("Все файлы в корзине будут удалены безвозвратно. Продолжить?")
          .setPositiveButton("Очистить", (d2, w2) -> {
            trashManager.emptyTrash();
            Toast.makeText(this, "Корзина очищена", Toast.LENGTH_SHORT).show();
            loadDirectoryContents();
          }).setNegativeButton("Отмена", null).show();
    }).show();
  }

  // ========== МЕТОДЫ КОПИРОВАНИЯ С ИСПОЛЬЗОВАНИЕМ MAS_FileDownloadManager ==========

  private void copyFilesToExternal(List<FileItem> files) {
    if (files == null || files.isEmpty()) {
      mainHandler.post(
          () -> Toast.makeText(this, "Нет файлов для копирования", Toast.LENGTH_SHORT).show());
      return;
    }

    logger.log("copyFilesToExternal: starting for " + files.size() + " files");

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      if (!Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())) {
        mainHandler.post(
            () -> Toast.makeText(this, "Внешнее хранилище недоступно", Toast.LENGTH_SHORT).show());
        return;
      }
    }

    executorService.submit(() -> {
      int copied = 0;
      int failed = 0;
      for (FileItem item : files) {
        if (item.isDirectory) {
          logger.log("Skipping directory: " + item.name);
          continue;
        }
        try {
          byte[] fileData = readFileBytes(item.file);
          if (fileData == null) {
            failed++;
            continue;
          }

          String base64Data = android.util.Base64.encodeToString(fileData,
              android.util.Base64.NO_WRAP);
          String dataUrl = "data:application/octet-stream;base64," + base64Data;

          downloadManager.downloadDirectFile(dataUrl, item.name,
              MAS_FileDownloadManager.StorageType.EXTERNAL);
          copied++;
        } catch (Exception e) {
          logger.logError("Failed to copy file: " + item.name, e);
          failed++;
        }
      }
      final int finalCopied = copied;
      final int finalFailed = failed;
      mainHandler.post(() -> {
        Toast
            .makeText(MAS_FileExplorer.this,
                "Скопировано: " + finalCopied + ", ошибок: " + finalFailed, Toast.LENGTH_LONG)
            .show();
        if (actionMode != null)
          actionMode.finish();
        pendingCopyFiles = null;
        loadDirectoryContents();
      });
    });
  }

  private byte[] readFileBytes(File file) {
    if (file == null || !file.exists())
      return null;
    try (FileInputStream fis = new FileInputStream(file)) {
      byte[] data = new byte[(int) file.length()];
      int total = 0;
      while (total < data.length) {
        int read = fis.read(data, total, data.length - total);
        if (read == -1)
          break;
        total += read;
      }
      return data;
    } catch (IOException e) {
      logger.logError("Failed to read file: " + file.getName(), e);
      return null;
    }
  }

  private void copySelectedFilesToExternal() {
    List<FileItem> selected = getSelectedFiles();
    if (selected.isEmpty()) {
      Toast.makeText(this, "Нет выбранных файлов", Toast.LENGTH_SHORT).show();
      if (actionMode != null)
        actionMode.finish();
      return;
    }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      if (!Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())) {
        Toast.makeText(this, "Внешнее хранилище недоступно", Toast.LENGTH_SHORT).show();
        return;
      }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
        && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      if (ContextCompat.checkSelfPermission(this,
          Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
        pendingCopyFiles = new ArrayList<>(selected);
        ActivityCompat.requestPermissions(this,
            new String[] { Manifest.permission.WRITE_EXTERNAL_STORAGE },
            REQUEST_CODE_EXTERNAL_STORAGE);
        return;
      }
    }
    new AlertDialog.Builder(this).setTitle("Копирование во внешнее хранилище")
        .setMessage("Скопировать " + selected.size() + " файл(ов) в папку Downloads/Barsic?")
        .setPositiveButton("Копировать", (dialog, which) -> {
          copyFilesToExternal(selected);
        }).setNegativeButton("Отмена", null).show();
  }

  private boolean copyFileToInternal(File sourceFile) {
    try {
      File internalDir = new File(getFilesDir(), INTERNAL_DOWNLOAD_DIR);
      if (!internalDir.exists())
        internalDir.mkdirs();

      File destFile = new File(internalDir, sourceFile.getName());
      int counter = 1;
      while (destFile.exists()) {
        String name = sourceFile.getName();
        int dotIndex = name.lastIndexOf('.');
        if (dotIndex > 0) {
          String baseName = name.substring(0, dotIndex);
          String extension = name.substring(dotIndex);
          destFile = new File(internalDir, baseName + "_" + counter + extension);
        } else {
          destFile = new File(internalDir, name + "_" + counter);
        }
        counter++;
      }

      try (FileInputStream fis = new FileInputStream(sourceFile);
          FileOutputStream fos = new FileOutputStream(destFile)) {
        byte[] buffer = new byte[8192];
        int bytesRead;
        while ((bytesRead = fis.read(buffer)) != -1) {
          fos.write(buffer, 0, bytesRead);
        }
        fos.flush();
      }
      return true;
    } catch (IOException e) {
      if (logger != null)
        logger.logError("Error copying file", e);
      return false;
    }
  }

  @Override
  public void onBackPressed() {
    if (!isRootDirectory()) {
      currentDirectory = currentDirectory.getParentFile();
      loadDirectoryContents();
    } else {
      super.onBackPressed();
    }
  }

  @Override
  protected void onDestroy() {
    for (Bitmap bmp : thumbnailCache.values()) {
      if (bmp != null && !bmp.isRecycled())
        bmp.recycle();
    }
    thumbnailCache.clear();

    if (executorService != null && !executorService.isShutdown()) {
      executorService.shutdown();
      try {
        if (!executorService.awaitTermination(1, TimeUnit.SECONDS)) {
          executorService.shutdownNow();
        }
      } catch (InterruptedException e) {
        executorService.shutdownNow();
        Thread.currentThread().interrupt();
      }
    }

    if (downloadManager != null) {
      downloadManager.cleanup();
      downloadManager = null;
    }

    if (logger != null)
      logger.close();
    super.onDestroy();
  }

  private void moveToInternalStorage(FileItem item) {
    if (item.isDirectory) {
      Toast.makeText(this, "Перемещение папок не поддерживается", Toast.LENGTH_SHORT).show();
      return;
    }
    new AlertDialog.Builder(this).setTitle("Переместить файл")
        .setMessage("Переместить файл \"" + item.name + "\" во внутреннее хранилище приложения?")
        .setPositiveButton("Переместить", (dialog, which) -> {
          executorService.submit(() -> {
            boolean success = performMoveToInternal(item.file);
            mainHandler.post(() -> {
              if (success) {
                Toast.makeText(this, "✅ Файл перемещён во внутреннее хранилище", Toast.LENGTH_LONG)
                    .show();
                loadDirectoryContents();
              } else {
                Toast.makeText(this, "❌ Ошибка перемещения файла", Toast.LENGTH_LONG).show();
              }
            });
          });
        }).setNegativeButton("Отмена", null).show();
  }

  private boolean performMoveToInternal(File sourceFile) {
    try {
      File internalDir = new File(getFilesDir(), INTERNAL_DOWNLOAD_DIR);
      if (!internalDir.exists())
        internalDir.mkdirs();

      File destFile = new File(internalDir, sourceFile.getName());
      int counter = 1;
      while (destFile.exists()) {
        String name = sourceFile.getName();
        int dotIndex = name.lastIndexOf('.');
        if (dotIndex > 0) {
          String baseName = name.substring(0, dotIndex);
          String extension = name.substring(dotIndex);
          destFile = new File(internalDir, baseName + "_" + counter + extension);
        } else {
          destFile = new File(internalDir, name + "_" + counter);
        }
        counter++;
      }

      try (FileInputStream fis = new FileInputStream(sourceFile);
          FileOutputStream fos = new FileOutputStream(destFile)) {
        byte[] buffer = new byte[8192];
        int bytesRead;
        while ((bytesRead = fis.read(buffer)) != -1) {
          fos.write(buffer, 0, bytesRead);
        }
        fos.flush();
      }

      boolean deleted = sourceFile.delete();
      if (deleted) {
        return true;
      } else {
        destFile.delete();
        return false;
      }
    } catch (IOException e) {
      if (logger != null)
        logger.logError("Error moving file to internal storage", e);
      return false;
    }
  }

  private void copyToInternalStorage(FileItem item) {
    if (item.isDirectory) {
      Toast.makeText(this, "Копирование папок не поддерживается", Toast.LENGTH_SHORT).show();
      return;
    }
    executorService.submit(() -> {
      boolean success = copyFileToInternal(item.file);
      mainHandler.post(() -> {
        if (success) {
          Toast.makeText(this, "✅ Файл скопирован во внутреннее хранилище", Toast.LENGTH_LONG)
              .show();
          loadDirectoryContents();
        } else {
          Toast.makeText(this, "❌ Ошибка копирования", Toast.LENGTH_LONG).show();
        }
      });
    });
  }

  private void showFileOrFolderPicker() {
    String[] options = { "📁 Выбрать папку (скопировать все файлы)", "📄 Выбрать отдельные файлы" };
    new AlertDialog.Builder(this).setTitle("Копирование во внутреннее хранилище")
        .setItems(options, (dialog, which) -> {
          if (which == 0) {
            pickFolder();
          } else {
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.setType("*/*");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            startActivityForResult(intent, REQUEST_CODE_PICK_FILES);
          }
        }).setNegativeButton("Отмена", null).show();
  }

  private void pickFolder() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) {
      Toast.makeText(this, "Выбор папки доступен только на Android 5.0+", Toast.LENGTH_LONG).show();
      return;
    }
    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
    intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI,
        Uri.parse(Environment.getExternalStorageDirectory().getAbsolutePath()));
    startActivityForResult(intent, REQUEST_CODE_PICK_FOLDER);
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    if (requestCode == REQUEST_IMAGE_PREVIEW && resultCode == RESULT_OK && data != null) {
      ArrayList<String> updatedPaths = data.getStringArrayListExtra("image_paths");
      if (updatedPaths != null) {
        Set<String> newPathsSet = new HashSet<>(updatedPaths);
        List<FileItem> newFileList = new ArrayList<>();
        for (FileItem item : fileList) {
          if (!item.isImage() || newPathsSet.contains(item.file.getAbsolutePath())) {
            newFileList.add(item);
          }
        }
        fileList.clear();
        fileList.addAll(newFileList);
        adapter.notifyDataSetChanged();
        if (fileList.isEmpty())
          emptyView.setVisibility(View.VISIBLE);
        loadDirectoryContents();
      }
      String selectedPath = data.getStringExtra("selected_file_path");
      if (selectedPath != null) {
        Intent resultIntent = new Intent();
        resultIntent.putExtra("selected_file_path", selectedPath);
        setResult(Activity.RESULT_OK, resultIntent);
        finish();
        return;
      }
    } else if (requestCode == REQUEST_CODE_PICK_FILES && resultCode == RESULT_OK && data != null) {
      List<Uri> uris = new ArrayList<>();
      if (data.getData() != null) {
        uris.add(data.getData());
      } else if (data.getClipData() != null) {
        for (int i = 0; i < data.getClipData().getItemCount(); i++) {
          uris.add(data.getClipData().getItemAt(i).getUri());
        }
      }
      if (!uris.isEmpty()) {
        copyFilesFromUris(uris);
      }
    } else if (requestCode == REQUEST_CODE_PICK_FOLDER && resultCode == RESULT_OK && data != null) {
      Uri treeUri = data.getData();
      if (treeUri != null) {
        final int takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION;
        getContentResolver().takePersistableUriPermission(treeUri, takeFlags);
        copyFilesFromUriTree(treeUri);
      }
    }
  }

  private void copyFilesFromUriTree(Uri treeUri) {
    new AlertDialog.Builder(this).setTitle("Копирование папки")
        .setMessage("Скопировать все файлы из выбранной папки во внутреннее хранилище?")
        .setPositiveButton("Копировать", (dialog, which) -> {
          android.app.ProgressDialog progressDialog = new android.app.ProgressDialog(this);
          progressDialog.setMessage("Сбор списка файлов...");
          progressDialog.setCancelable(false);
          progressDialog.show();

          executorService.submit(() -> {
            try {
              String rootDocId = DocumentsContract.getTreeDocumentId(treeUri);
              List<Uri> allFiles = new ArrayList<>();
              collectFilesFromTreeUri(treeUri, rootDocId, allFiles);

              runOnUiThread(() -> {
                progressDialog.dismiss();
                if (allFiles.isEmpty()) {
                  Toast.makeText(this, "В выбранной папке нет файлов", Toast.LENGTH_SHORT).show();
                  return;
                }

                new AlertDialog.Builder(this).setTitle("Подтверждение")
                    .setMessage("Найдено " + allFiles.size()
                        + " файлов. Скопировать их во внутреннее хранилище?")
                    .setPositiveButton("Копировать", (d, w) -> {
                      executorService.submit(() -> {
                        int copied = 0, failed = 0;
                        for (Uri fileUri : allFiles) {
                          if (copyFileFromUriToInternal(fileUri))
                            copied++;
                          else
                            failed++;
                        }
                        final int finalCopied = copied, finalFailed = failed;
                        runOnUiThread(() -> {
                          Toast.makeText(this,
                              "Скопировано: " + finalCopied + ", ошибок: " + finalFailed,
                              Toast.LENGTH_LONG).show();
                          loadDirectoryContents();
                        });
                      });
                    }).setNegativeButton("Отмена", null).show();
              });
            } catch (Exception e) {
              runOnUiThread(() -> {
                progressDialog.dismiss();
                logger.logError("Error copying folder", e);
                Toast.makeText(this, "Ошибка: " + e.getMessage(), Toast.LENGTH_SHORT).show();
              });
            }
          });
        }).setNegativeButton("Отмена", null).show();
  }

  private void collectFilesFromTreeUri(Uri treeUri, String docId, List<Uri> outList) {
    try {
      Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId);
      try (Cursor cursor = getContentResolver().query(childrenUri,
          new String[] { DocumentsContract.Document.COLUMN_DOCUMENT_ID,
              DocumentsContract.Document.COLUMN_MIME_TYPE,
              DocumentsContract.Document.COLUMN_DISPLAY_NAME },
          null, null, null)) {

        if (cursor == null)
          return;
        while (cursor.moveToNext()) {
          String childDocId = cursor.getString(0);
          String mimeType = cursor.getString(1);
          String displayName = cursor.getString(2);
          if (displayName == null)
            displayName = "file";

          Uri childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childDocId);

          if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mimeType)) {
            collectFilesFromTreeUri(treeUri, childDocId, outList);
          } else {
            outList.add(childUri);
            logger.log("Found file: " + displayName);
          }
        }
      }
    } catch (Exception e) {
      logger.logError("Error collecting files from tree URI", e);
    }
  }

  private void copyFilesFromUris(List<Uri> uris) {
    if (uris == null || uris.isEmpty()) {
      Toast.makeText(this, "Нет файлов для копирования", Toast.LENGTH_SHORT).show();
      return;
    }
    new AlertDialog.Builder(this).setTitle("Копирование файлов")
        .setMessage("Скопировать " + uris.size() + " файл(ов) во внутреннее хранилище?")
        .setPositiveButton("Копировать", (dialog, which) -> {
          executorService.submit(() -> {
            int copied = 0, failed = 0;
            for (Uri uri : uris) {
              if (copyFileFromUriToInternal(uri))
                copied++;
              else
                failed++;
            }
            final int finalCopied = copied, finalFailed = failed;
            mainHandler.post(() -> {
              Toast.makeText(this, "Скопировано: " + finalCopied + ", ошибок: " + finalFailed,
                  Toast.LENGTH_LONG).show();
              loadDirectoryContents();
            });
          });
        }).setNegativeButton("Отмена", null).show();
  }

  private boolean copyFileFromUriToInternal(Uri sourceUri) {
    String fileName = getFileNameFromUri(sourceUri);
    if (fileName == null || fileName.isEmpty())
      fileName = "file_" + System.currentTimeMillis();
    File internalDir = new File(getFilesDir(), INTERNAL_DOWNLOAD_DIR);
    if (!internalDir.exists())
      internalDir.mkdirs();
    File destFile = new File(internalDir, fileName);
    int counter = 1;
    while (destFile.exists()) {
      int dotIndex = fileName.lastIndexOf('.');
      if (dotIndex > 0) {
        String baseName = fileName.substring(0, dotIndex);
        String extension = fileName.substring(dotIndex);
        destFile = new File(internalDir, baseName + "_" + counter + extension);
      } else {
        destFile = new File(internalDir, fileName + "_" + counter);
      }
      counter++;
    }
    try (InputStream inputStream = getContentResolver().openInputStream(sourceUri);
        FileOutputStream outputStream = new FileOutputStream(destFile)) {
      byte[] buffer = new byte[8192];
      int bytesRead;
      while ((bytesRead = inputStream.read(buffer)) != -1) {
        outputStream.write(buffer, 0, bytesRead);
      }
      outputStream.flush();
      return true;
    } catch (Exception e) {
      if (logger != null)
        logger.logError("Error copying file from URI", e);
      return false;
    }
  }

  private String getFileNameFromUri(Uri uri) {
    String fileName = null;
    if (uri.getScheme().equals("content")) {
      try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
        if (cursor != null && cursor.moveToFirst()) {
          int nameIndex = cursor.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME);
          if (nameIndex != -1)
            fileName = cursor.getString(nameIndex);
        }
      } catch (Exception e) {
        if (logger != null)
          logger.logError("Error getting file name from URI", e);
      }
    }
    if (fileName == null || fileName.isEmpty()) {
      String path = uri.getPath();
      if (path != null) {
        int lastSlash = path.lastIndexOf('/');
        if (lastSlash != -1)
          fileName = path.substring(lastSlash + 1);
      }
    }
    return fileName;
  }

  private void copyFilesFromPath(String folderPath) {
    File sourceDir = new File(folderPath);
    if (!sourceDir.exists()) {
      Toast.makeText(this, "Папка не найдена", Toast.LENGTH_SHORT).show();
      return;
    }
    File[] files = sourceDir.listFiles();
    if (files == null || files.length == 0) {
      Toast.makeText(this, "Папка пуста", Toast.LENGTH_SHORT).show();
      return;
    }
    new AlertDialog.Builder(this).setTitle("Копирование")
        .setMessage("Скопировать все файлы из выбранной папки?")
        .setPositiveButton("Копировать", (dialog, which) -> {
          executorService.submit(() -> {
            int copied = 0;
            for (File file : files) {
              if (!file.isDirectory() && copyFileToInternal(file))
                copied++;
            }
            final int finalCopied = copied;
            mainHandler.post(() -> {
              Toast.makeText(this, "Скопировано файлов: " + finalCopied, Toast.LENGTH_LONG).show();
              loadDirectoryContents();
            });
          });
        }).setNegativeButton("Отмена", null).show();
  }

  private String getPathFromUri(Uri uri) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      String docId = DocumentsContract.getTreeDocumentId(uri);
      String[] split = docId.split(":");
      if (split.length > 1)
        return Environment.getExternalStorageDirectory() + "/" + split[1];
      return null;
    } else {
      String[] projection = { MediaStore.Files.FileColumns.DATA };
      try (Cursor cursor = getContentResolver().query(uri, projection, null, null, null)) {
        if (cursor != null && cursor.moveToFirst()) {
          int columnIndex = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA);
          if (columnIndex != -1)
            return cursor.getString(columnIndex);
        }
      } catch (Exception e) {
        if (logger != null)
          logger.logError("Error getting path from URI", e);
      }
      return null;
    }
  }

  private void copyAllFilesFromFolder(File folder) {
    List<File> allFiles = new ArrayList<>();
    collectAllFiles(folder, allFiles);
    if (allFiles.isEmpty()) {
      Toast.makeText(this, "В выбранной папке нет файлов", Toast.LENGTH_SHORT).show();
      return;
    }
    new AlertDialog.Builder(this).setTitle("Копирование папки")
        .setMessage(
            "Скопировать все " + allFiles.size() + " файлов из папки \"" + folder.getName() + "\"?")
        .setPositiveButton("Копировать", (dialog, which) -> {
          executorService.submit(() -> {
            int copied = 0;
            for (File file : allFiles) {
              if (copyFileToInternal(file))
                copied++;
            }
            final int finalCopied = copied;
            mainHandler.post(() -> {
              Toast.makeText(this, "Скопировано файлов: " + finalCopied, Toast.LENGTH_LONG).show();
              loadDirectoryContents();
            });
          });
        }).setNegativeButton("Отмена", null).show();
  }

  private void collectAllFiles(File dir, List<File> files) {
    File[] fileList = dir.listFiles();
    if (fileList != null) {
      for (File file : fileList) {
        if (file.isDirectory())
          collectAllFiles(file, files);
        else
          files.add(file);
      }
    }
  }

  private void showMoveToFolderDialog(FileItem item) {
    List<File> folders = getAllFolders(getFilesDir());
    if (folders.isEmpty()) {
      Toast.makeText(this, "Нет доступных папок для перемещения", Toast.LENGTH_SHORT).show();
      return;
    }
    String[] folderNames = new String[folders.size()];
    for (int i = 0; i < folders.size(); i++) {
      String path = folders.get(i).getAbsolutePath().replace(getFilesDir().getAbsolutePath(),
          "/Внутреннее хранилище");
      folderNames[i] = path;
    }
    new AlertDialog.Builder(this).setTitle("Выберите папку для перемещения\nФайл: " + item.name)
        .setItems(folderNames, (dialog, which) -> {
          File targetFolder = folders.get(which);
          moveFileToFolder(item, targetFolder);
        }).setNeutralButton("➕ Создать новую папку", (dialog, which) -> {
          showCreateFolderDialog(item);
        }).setNegativeButton("Отмена", null).show();
  }

  private List<File> getAllFolders(File directory) {
    List<File> folders = new ArrayList<>();
    collectUniqueFolders(directory, folders);
    return folders;
  }

  private void collectUniqueFolders(File dir, List<File> folders) {
    if (folders.contains(dir))
      return;
    folders.add(dir);
    File[] files = dir.listFiles();
    if (files != null) {
      for (File file : files) {
        if (file.isDirectory() && !file.getName().startsWith(".")) {
          collectUniqueFolders(file, folders);
        }
      }
    }
  }

  private void showCreateFolderDialog(FileItem item) {
    EditText input = new EditText(this);
    input.setTextColor(getColor(android.R.color.white));
    input.setHint("Название папки");
    new AlertDialog.Builder(this).setTitle("Создать новую папку")
        .setMessage("Файл \"" + item.name + "\" будет перемещён в новую папку").setView(input)
        .setPositiveButton("Создать и переместить", (dialog, which) -> {
          String folderName = input.getText().toString().trim();
          if (!folderName.isEmpty()) {
            folderName = folderName.replaceAll("[<>:\"/\\\\|?*]", "_");
            createAndMoveToNewFolder(item, folderName);
          } else
            Toast.makeText(this, "Имя папки не может быть пустым", Toast.LENGTH_SHORT).show();
        }).setNegativeButton("Отмена", null).show();
  }

  private void createAndMoveToNewFolder(FileItem item, String folderName) {
    File newFolder = new File(getFilesDir(), folderName);
    int counter = 1;
    while (newFolder.exists()) {
      newFolder = new File(getFilesDir(), folderName + "_" + counter);
      counter++;
    }
    if (newFolder.mkdirs()) {
      Toast.makeText(this, "Папка создана: " + newFolder.getName(), Toast.LENGTH_SHORT).show();
      moveFileToFolder(item, newFolder);
    } else
      Toast.makeText(this, "Не удалось создать папку", Toast.LENGTH_SHORT).show();
  }

  private void moveFileToFolder(FileItem item, File targetFolder) {
    executorService.submit(() -> {
      try {
        File destFile = new File(targetFolder, item.file.getName());
        int counter = 1;
        while (destFile.exists()) {
          String name = item.file.getName();
          int dotIndex = name.lastIndexOf('.');
          if (dotIndex > 0) {
            String baseName = name.substring(0, dotIndex);
            String extension = name.substring(dotIndex);
            destFile = new File(targetFolder, baseName + "_" + counter + extension);
          } else {
            destFile = new File(targetFolder, name + "_" + counter);
          }
          counter++;
        }
        if (item.file.renameTo(destFile)) {
          mainHandler.post(() -> {
            Toast.makeText(this, "✅ Файл перемещён в: " + targetFolder.getName(), Toast.LENGTH_LONG)
                .show();
            loadDirectoryContents();
          });
        } else {
          if (copyFileToInternalWithDestination(item.file, destFile)) {
            item.file.delete();
            mainHandler.post(() -> {
              Toast.makeText(this, "✅ Файл перемещён в: " + targetFolder.getName(),
                  Toast.LENGTH_LONG).show();
              loadDirectoryContents();
            });
          } else
            mainHandler.post(
                () -> Toast.makeText(this, "❌ Ошибка перемещения файла", Toast.LENGTH_LONG).show());
        }
      } catch (Exception e) {
        if (logger != null)
          logger.logError("Error moving file", e);
        mainHandler.post(
            () -> Toast.makeText(this, "❌ Ошибка: " + e.getMessage(), Toast.LENGTH_LONG).show());
      }
    });
  }

  private boolean copyFileToInternalWithDestination(File sourceFile, File destFile) {
    try (FileInputStream fis = new FileInputStream(sourceFile);
        FileOutputStream fos = new FileOutputStream(destFile)) {
      byte[] buffer = new byte[8192];
      int bytesRead;
      while ((bytesRead = fis.read(buffer)) != -1)
        fos.write(buffer, 0, bytesRead);
      fos.flush();
      return true;
    } catch (IOException e) {
      if (logger != null)
        logger.logError("Error copying file with destination", e);
      return false;
    }
  }

  private void showCreateFolderOnlyDialog() {
    EditText input = new EditText(this);
    input.setTextColor(getColor(android.R.color.white));
    input.setHint("Название папки");
    new AlertDialog.Builder(this).setTitle("Создать новую папку").setView(input)
        .setPositiveButton("Создать", (dialog, which) -> {
          String folderName = input.getText().toString().trim();
          if (!folderName.isEmpty()) {
            folderName = folderName.replaceAll("[<>:\"/\\\\|?*]", "_");
            createNewFolder(folderName);
          } else
            Toast.makeText(this, "Имя папки не может быть пустым", Toast.LENGTH_SHORT).show();
        }).setNegativeButton("Отмена", null).show();
  }

  private void createNewFolder(String folderName) {
    File newFolder = new File(currentDirectory, folderName);
    int counter = 1;
    while (newFolder.exists()) {
      newFolder = new File(currentDirectory, folderName + "_" + counter);
      counter++;
    }
    if (newFolder.mkdirs()) {
      Toast.makeText(this, "✅ Папка создана: " + newFolder.getName(), Toast.LENGTH_SHORT).show();
      loadDirectoryContents();
    } else
      Toast.makeText(this, "❌ Не удалось создать папку", Toast.LENGTH_SHORT).show();
  }

  private void showMoveAllFilesDialog() {
    List<File> files = new ArrayList<>();
    for (FileItem item : fileList) {
      if (!item.isDirectory)
        files.add(item.file);
    }
    if (files.isEmpty()) {
      Toast.makeText(this, "Нет файлов для перемещения", Toast.LENGTH_SHORT).show();
      return;
    }
    List<File> folders = getAllFolders(getFilesDir());
    String[] folderNames = new String[folders.size()];
    for (int i = 0; i < folders.size(); i++) {
      String path = folders.get(i).getAbsolutePath().replace(getFilesDir().getAbsolutePath(),
          "/Внутреннее хранилище");
      folderNames[i] = path;
    }
    new AlertDialog.Builder(this)
        .setTitle("Переместить все файлы (" + files.size() + " шт.) в папку")
        .setItems(folderNames, (dialog, which) -> {
          File targetFolder = folders.get(which);
          moveAllFilesToFolder(files, targetFolder);
        }).setNeutralButton("➕ Создать новую папку", (dialog, which) -> {
          showCreateFolderForAllFiles(files);
        }).setNegativeButton("Отмена", null).show();
  }

  private void moveAllFilesToFolder(List<File> files, File targetFolder) {
    executorService.submit(() -> {
      int moved = 0, failed = 0;
      for (File file : files) {
        File destFile = new File(targetFolder, file.getName());
        int counter = 1;
        while (destFile.exists()) {
          String name = file.getName();
          int dotIndex = name.lastIndexOf('.');
          if (dotIndex > 0) {
            String baseName = name.substring(0, dotIndex);
            String extension = name.substring(dotIndex);
            destFile = new File(targetFolder, baseName + "_" + counter + extension);
          } else {
            destFile = new File(targetFolder, name + "_" + counter);
          }
          counter++;
        }
        if (file.renameTo(destFile)) {
          moved++;
        } else
          failed++;
      }
      final int finalMoved = moved, finalFailed = failed;
      mainHandler.post(() -> {
        Toast.makeText(this, "Перемещено: " + finalMoved + ", ошибок: " + finalFailed,
            Toast.LENGTH_LONG).show();
        loadDirectoryContents();
      });
    });
  }

  private void showCreateFolderForAllFiles(List<File> files) {
    EditText input = new EditText(this);
    input.setTextColor(getColor(android.R.color.white));
    input.setHint("Название папки");
    new AlertDialog.Builder(this).setTitle("Создать новую папку для " + files.size() + " файлов")
        .setView(input).setPositiveButton("Создать и переместить", (dialog, which) -> {
          String folderName = input.getText().toString().trim();
          if (!folderName.isEmpty()) {
            folderName = folderName.replaceAll("[<>:\"/\\\\|?*]", "_");
            File newFolder = new File(getFilesDir(), folderName);
            int counter = 1;
            while (newFolder.exists()) {
              newFolder = new File(getFilesDir(), folderName + "_" + counter);
              counter++;
            }
            if (newFolder.mkdirs()) {
              Toast.makeText(this, "Папка создана: " + newFolder.getName(), Toast.LENGTH_SHORT)
                  .show();
              moveAllFilesToFolder(files, newFolder);
            } else
              Toast.makeText(this, "Не удалось создать папку", Toast.LENGTH_SHORT).show();
          } else
            Toast.makeText(this, "Имя папки не может быть пустым", Toast.LENGTH_SHORT).show();
        }).setNegativeButton("Отмена", null).show();
  }

  // ==================== МНОЖЕСТВЕННЫЙ ВЫБОР ====================
  private void startMultiSelectMode(int position) {
    isMultiSelectMode = true;
    selectedPositions.clear();
    selectedPositions.add(position);
    if (actionMode == null) {
      actionMode = startActionMode(new MultiSelectActionModeCallback());
    }
    updateActionModeTitle();
    adapter.notifyDataSetChanged();
  }

  private void updateActionModeTitle() {
    if (actionMode != null)
      actionMode.setTitle("Выбрано: " + selectedPositions.size());
  }

  private class MultiSelectActionModeCallback implements ActionMode.Callback {
    @Override
    public boolean onCreateActionMode(ActionMode mode, Menu menu) {
      mode.getMenuInflater().inflate(R.menu.menu_multi_select_menu, menu);
      return true;
    }

    @Override
    public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
      return false;
    }

    @Override
    public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
      int id = item.getItemId();
      if (id == R.id.action_delete) {
        showDeleteSelectedDialog();
        return true;
      } else if (id == R.id.action_move) {
        showMoveSelectedDialog();
        return true;
      } else if (id == R.id.action_select_all) {
        selectAllFiles();
        return true;
      } else if (id == R.id.action_copy_external) {
        copySelectedFilesToExternal();
        return true;
      }
      return false;
    }

    @Override
    public void onDestroyActionMode(ActionMode mode) {
      isMultiSelectMode = false;
      selectedPositions.clear();
      actionMode = null;
      adapter.notifyDataSetChanged();
    }
  }

  @Override
  public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
      @NonNull int[] grantResults) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    if (requestCode == REQUEST_CODE_EXTERNAL_STORAGE) {
      if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
        if (pendingCopyFiles != null && !pendingCopyFiles.isEmpty()) {
          copyFilesToExternal(pendingCopyFiles);
          if (actionMode != null)
            actionMode.finish();
          pendingCopyFiles = null;
        } else {
          copySelectedFilesToExternal();
        }
      } else {
        Toast.makeText(this, "Разрешение не получено", Toast.LENGTH_SHORT).show();
        pendingCopyFiles = null;
      }
    }
  }

  private List<FileItem> getSelectedFiles() {
    List<FileItem> selected = new ArrayList<>();
    for (int position : selectedPositions) {
      if (position < fileList.size())
        selected.add(fileList.get(position));
    }
    return selected;
  }

  private void showDeleteSelectedDialog() {
    List<FileItem> selected = getSelectedFiles();
    if (selected.isEmpty()) {
      Toast.makeText(this, "Нет выбранных файлов", Toast.LENGTH_SHORT).show();
      if (actionMode != null)
        actionMode.finish();
      return;
    }
    new AlertDialog.Builder(this).setTitle("Удаление файлов")
        .setMessage("Переместить " + selected.size()
            + " файл(ов) в корзину?\n\nВы сможете восстановить их в течение 10 дней.")
        .setPositiveButton("В корзину", (dialog, which) -> {
          for (FileItem item : selected) {
            moveToTrash(item);
          }
          if (actionMode != null)
            actionMode.finish();
        }).setNegativeButton("Отмена", null).show();
  }

  private void deleteSelectedFiles(List<FileItem> selected) {
    for (FileItem item : selected) {
      moveToTrash(item);
    }
  }

  private void showMoveSelectedDialog() {
    List<FileItem> selected = getSelectedFiles();
    if (selected.isEmpty()) {
      Toast.makeText(this, "Нет выбранных файлов", Toast.LENGTH_SHORT).show();
      if (actionMode != null)
        actionMode.finish();
      return;
    }
    List<File> folders = getAllFolders(getFilesDir());
    if (folders.isEmpty()) {
      Toast.makeText(this, "Нет доступных папок для перемещения", Toast.LENGTH_SHORT).show();
      if (actionMode != null)
        actionMode.finish();
      return;
    }
    String[] folderNames = new String[folders.size()];
    for (int i = 0; i < folders.size(); i++) {
      String path = folders.get(i).getAbsolutePath().replace(getFilesDir().getAbsolutePath(),
          "/Внутреннее хранилище");
      folderNames[i] = path;
    }
    new AlertDialog.Builder(this).setTitle("Переместить " + selected.size() + " файл(ов) в папку")
        .setItems(folderNames, (dialog, which) -> {
          File targetFolder = folders.get(which);
          moveSelectedFilesToFolder(selected, targetFolder);
        }).setNeutralButton("➕ Создать новую папку", (dialog, which) -> {
          showCreateFolderForSelected(selected);
        }).setNegativeButton("Отмена", null).show();
  }

  private void moveSelectedFilesToFolder(List<FileItem> selected, File targetFolder) {
    executorService.submit(() -> {
      int moved = 0, failed = 0;
      for (FileItem item : selected) {
        File destFile = new File(targetFolder, item.file.getName());
        int counter = 1;
        while (destFile.exists()) {
          String name = item.file.getName();
          int dotIndex = name.lastIndexOf('.');
          if (dotIndex > 0) {
            String baseName = name.substring(0, dotIndex);
            String extension = name.substring(dotIndex);
            destFile = new File(targetFolder, baseName + "_" + counter + extension);
          } else {
            destFile = new File(targetFolder, name + "_" + counter);
          }
          counter++;
        }
        if (item.file.renameTo(destFile)) {
          moved++;
        } else
          failed++;
      }
      final int finalMoved = moved, finalFailed = failed;
      mainHandler.post(() -> {
        Toast.makeText(this, "Перемещено: " + finalMoved + ", ошибок: " + finalFailed,
            Toast.LENGTH_LONG).show();
        if (actionMode != null)
          actionMode.finish();
        loadDirectoryContents();
      });
    });
  }

  private void showCreateFolderForSelected(List<FileItem> selected) {
    EditText input = new EditText(this);
    input.setTextColor(getColor(android.R.color.white));
    input.setHint("Название папки");
    new AlertDialog.Builder(this).setTitle("Создать новую папку для " + selected.size() + " файлов")
        .setView(input).setPositiveButton("Создать и переместить", (dialog, which) -> {
          String folderName = input.getText().toString().trim();
          if (!folderName.isEmpty()) {
            folderName = folderName.replaceAll("[<>:\"/\\\\|?*]", "_");
            File newFolder = new File(getFilesDir(), folderName);
            int counter = 1;
            while (newFolder.exists()) {
              newFolder = new File(getFilesDir(), folderName + "_" + counter);
              counter++;
            }
            if (newFolder.mkdirs()) {
              Toast.makeText(this, "Папка создана: " + newFolder.getName(), Toast.LENGTH_SHORT)
                  .show();
              moveSelectedFilesToFolder(selected, newFolder);
            } else
              Toast.makeText(this, "Не удалось создать папку", Toast.LENGTH_SHORT).show();
          } else
            Toast.makeText(this, "Имя папки не может быть пустым", Toast.LENGTH_SHORT).show();
        }).setNegativeButton("Отмена", null).show();
  }

  // В методе выбора файла
  private void selectFile(File file) {
    Intent resultIntent = new Intent();
    resultIntent.putExtra("selected_file_path", file.getAbsolutePath());
    setResult(Activity.RESULT_OK, resultIntent);
    finish();
  }

  private void selectAllFiles() {
    selectedPositions.clear();
    for (int i = 0; i < fileList.size(); i++)
      selectedPositions.add(i);
    updateActionModeTitle();
    adapter.notifyDataSetChanged();
  }
}