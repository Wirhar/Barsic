package com.my.rnbarsic;

import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import android.content.pm.PackageManager;

public class TechUnitListActivity extends AppCompatActivity {
  private static final String TAG = "TechUnitListActivity";
  private static final int REQUEST_CODE_EXTERNAL_STORAGE = 102;

  private ListView listView;
  private TextView emptyView;
  private TechUnitStorageManager storageManager;
  private MotorStorageManager motorStorageManager;
  private ParserLogger logger;
  private List<TechUnit> techUnits = new ArrayList<>();
  private ArrayAdapter<String> adapter;

  private ProgressDialog progressDialog;
  private Gson gson = new GsonBuilder().setPrettyPrinting().create();
  private ActivityResultLauncher<Intent> restoreFileLauncher;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_tech_unit_list);

    try {
      logger = new ParserLogger(this, TAG);
      logger.log("TechUnitListActivity created");
    } catch (Exception e) {
      e.printStackTrace();
    }

    if (getSupportActionBar() != null) {
      getSupportActionBar().setTitle("⚙️ Технологические единицы");
      getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    }

    storageManager = new TechUnitStorageManager(this);
    motorStorageManager = new MotorStorageManager(this);

    // Регистрируем launcher для выбора файла восстановления
    restoreFileLauncher = registerForActivityResult(
        new ActivityResultContracts.StartActivityForResult(), result -> {
          if (result.getResultCode() == RESULT_OK && result.getData() != null) {
            Uri uri = result.getData().getData();
            if (uri != null) {
              restoreFromBackup(uri);
            }
          }
        });

    initViews();
    loadUnits();
  }

  private void initViews() {
    listView = findViewById(R.id.techUnitListView);
    emptyView = findViewById(R.id.emptyView);

    adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, new ArrayList<>());
    listView.setAdapter(adapter);

    listView.setOnItemClickListener((parent, view, position, id) -> {
      if (position < techUnits.size()) {
        TechUnit unit = techUnits.get(position);
        openTechUnitEditor(unit);
      }
    });

    listView.setOnItemLongClickListener((parent, view, position, id) -> {
      if (position < techUnits.size()) {
        showUnitActions(techUnits.get(position));
        return true;
      }
      return false;
    });
  }

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    getMenuInflater().inflate(R.menu.tech_unit_menu, menu);
    return true;
  }

  @Override
  public boolean onOptionsItemSelected(@NonNull MenuItem item) {
    int id = item.getItemId();

    if (id == android.R.id.home) {
      finish();
      return true;
    } else if (id == R.id.menu_add_tech_unit) {
      openTechUnitEditor(null);
      return true;
    } else if (id == R.id.menu_refresh) {
      loadUnits();
      return true;
    } else if (id == R.id.menu_backup_tech_units) {
      createBackup();
      return true;
    } else if (id == R.id.menu_restore_tech_units) {
      restoreBackup();
      return true;
    }

    return super.onOptionsItemSelected(item);
  }

  private void loadUnits() {
    if (storageManager == null) {
      storageManager = new TechUnitStorageManager(this);
    }

    techUnits = storageManager.getAllTechUnits();
    updateAdapter();

    if (logger != null)
      logger.log("Loaded " + techUnits.size() + " tech units");
  }

  private void updateAdapter() {
    List<String> displayItems = new ArrayList<>();
    for (TechUnit unit : techUnits) {
      displayItems.add(unit.getDisplayName());
    }
    adapter.clear();
    adapter.addAll(displayItems);
    adapter.notifyDataSetChanged();

    emptyView.setVisibility(techUnits.isEmpty() ? View.VISIBLE : View.GONE);
    listView.setVisibility(techUnits.isEmpty() ? View.GONE : View.VISIBLE);
  }

  private void openTechUnitEditor(TechUnit unit) {
    Intent intent = new Intent(this, TechUnitEditorActivity.class);
    if (unit != null) {
      intent.putExtra("tech_unit_id", unit.getId());
    }
    startActivity(intent);
  }

  private void showUnitActions(TechUnit unit) {
    String[] options = { "✏️ Редактировать", "🗑️ Удалить" };

    new AlertDialog.Builder(this).setTitle(unit.getName()).setItems(options, (dialog, which) -> {
      if (which == 0) {
        openTechUnitEditor(unit);
      } else {
        confirmDelete(unit);
      }
    }).show();
  }

  private void confirmDelete(TechUnit unit) {
    new AlertDialog.Builder(this).setTitle("Удаление")
        .setMessage("Удалить технологическую единицу \"" + unit.getName() + "\"?")
        .setPositiveButton("Удалить", (dialog, which) -> {
          if (storageManager.deleteTechUnit(unit.getId())) {
            Toast.makeText(this, "✅ Удалено", Toast.LENGTH_SHORT).show();
            loadUnits();
          } else {
            Toast.makeText(this, "❌ Ошибка удаления", Toast.LENGTH_SHORT).show();
          }
        }).setNegativeButton("Отмена", null).show();
  }

  // ==================== БЭКАП И ВОССТАНОВЛЕНИЕ ====================

  private void createBackup() {
    // Проверяем разрешения для Android 10-
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      if (ContextCompat.checkSelfPermission(this,
          android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
        ActivityCompat.requestPermissions(this,
            new String[] { android.Manifest.permission.WRITE_EXTERNAL_STORAGE },
            REQUEST_CODE_EXTERNAL_STORAGE);
        return;
      }
    }

    showProgressDialog("Создание бэкапа...", "Сбор данных...");

    new Thread(() -> {
      try {
        // Создаём папку Backup если её нет
        File backupDir = new File(getFilesDir(), "Backup");
        if (!backupDir.exists()) {
          backupDir.mkdirs();
        }

        // Формируем имя файла с датой
        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
            .format(new Date());
        File backupFile = new File(backupDir, "tech_units_backup_" + timestamp + ".zip");

        // Создаём ZIP архив
        createBackupZip(backupFile);

        runOnUiThread(() -> {
          dismissProgressDialog();
          Toast
              .makeText(TechUnitListActivity.this, "✅ Бэкап создан: " + backupFile.getAbsolutePath()
                  + "\nРазмер: " + formatFileSize(backupFile.length()), Toast.LENGTH_LONG)
              .show();
          if (logger != null)
            logger.log("Tech units backup created: " + backupFile.getAbsolutePath());
        });

      } catch (Exception e) {
        runOnUiThread(() -> {
          dismissProgressDialog();
          Toast.makeText(TechUnitListActivity.this, "❌ Ошибка создания бэкапа: " + e.getMessage(),
              Toast.LENGTH_LONG).show();
          if (logger != null)
            logger.logError("Backup error", e);
        });
      }
    }).start();
  }

  private void createBackupZip(File zipFile) throws IOException {
    try (ZipOutputStream zos = new ZipOutputStream(
        new BufferedOutputStream(new FileOutputStream(zipFile)))) {

      // 1. Бэкапим технологические единицы
      File techUnitsDir = storageManager.getTechUnitsRootFolder();
      if (techUnitsDir.exists()) {
        addDirectoryToZip(zos, techUnitsDir, "tech_units/");
      }

      // 2. Бэкапим электродвигатели
      File motorsDir = motorStorageManager.getMotorsRootFolder();
      if (motorsDir.exists()) {
        addDirectoryToZip(zos, motorsDir, "electric_motors/");
      }

      // 3. Создаём метаданные
      BackupMetadata metadata = new BackupMetadata();
      metadata.timestamp = System.currentTimeMillis();
      metadata.type = "tech_units_and_motors";
      try {
        metadata.appVersion = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
      } catch (Exception e) {
        metadata.appVersion = "1.0";
      }
      metadata.techUnitsCount = techUnits.size();
      metadata.motorsCount = motorStorageManager.getAllMotors().size();

      String metadataJson = gson.toJson(metadata);
      ZipEntry metadataEntry = new ZipEntry("backup_metadata.json");
      zos.putNextEntry(metadataEntry);
      zos.write(metadataJson.getBytes("UTF-8"));
      zos.closeEntry();

      if (logger != null)
        logger.log(
            "Backup completed: " + zipFile.getAbsolutePath() + " (" + zipFile.length() + " bytes)");
    }
  }

  private void addDirectoryToZip(ZipOutputStream zos, File dir, String basePath)
      throws IOException {
    if (!dir.exists() || !dir.isDirectory())
      return;

    File[] files = dir.listFiles();
    if (files == null)
      return;

    for (File file : files) {
      String entryPath = basePath + file.getName();
      if (file.isDirectory()) {
        // Добавляем запись для папки
        ZipEntry dirEntry = new ZipEntry(entryPath + "/");
        zos.putNextEntry(dirEntry);
        zos.closeEntry();
        // Рекурсивно добавляем содержимое
        addDirectoryToZip(zos, file, entryPath + "/");
      } else {
        ZipEntry entry = new ZipEntry(entryPath);
        entry.setTime(file.lastModified());
        zos.putNextEntry(entry);

        try (FileInputStream fis = new FileInputStream(file)) {
          byte[] buffer = new byte[8192];
          int bytesRead;
          while ((bytesRead = fis.read(buffer)) != -1) {
            zos.write(buffer, 0, bytesRead);
          }
        }
        zos.closeEntry();
      }
    }
  }

  private void restoreBackup() {
    // Показываем диалог выбора источника
    String[] options = { "📁 Внешнее хранилище (выбрать файл)",
        "📂 Внутреннее хранилище (папка Backup)" };

    new AlertDialog.Builder(this).setTitle("Восстановление данных")
        .setItems(options, (dialog, which) -> {
          if (which == 0) {
            openExternalFilePicker();
          } else {
            openInternalBackupPicker();
          }
        }).setNegativeButton("Отмена", null).show();
  }

  private void openExternalFilePicker() {
    Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
    intent.setType("application/zip");
    intent.addCategory(Intent.CATEGORY_OPENABLE);
    restoreFileLauncher.launch(Intent.createChooser(intent, "Выберите файл бэкапа"));
  }

  private void openInternalBackupPicker() {
    File backupDir = new File(getFilesDir(), "Backup");
    if (!backupDir.exists()) {
      Toast.makeText(this, "Папка Backup не найдена", Toast.LENGTH_SHORT).show();
      return;
    }

    File[] backupFiles = backupDir
        .listFiles((dir, name) -> name.startsWith("tech_units_backup_") && name.endsWith(".zip"));
    if (backupFiles == null || backupFiles.length == 0) {
      Toast.makeText(this, "Нет файлов бэкапа в папке Backup", Toast.LENGTH_SHORT).show();
      return;
    }

    String[] fileNames = new String[backupFiles.length];
    SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault());
    for (int i = 0; i < backupFiles.length; i++) {
      String dateStr = backupFiles[i].getName().replace("tech_units_backup_", "").replace(".zip",
          "");
      fileNames[i] = backupFiles[i].getName() + "  (" + dateStr + ")";
    }

    new AlertDialog.Builder(this).setTitle("Выберите файл для восстановления")
        .setItems(fileNames, (dialog, which) -> {
          restoreFromBackup(Uri.fromFile(backupFiles[which]));
        }).setNegativeButton("Отмена", null).show();
  }

  private void restoreFromBackup(Uri uri) {
    showProgressDialog("Восстановление данных...", "Распаковка архива...");

    new Thread(() -> {
      try {
        File tempDir = new File(getCacheDir(), "restore_temp_" + System.currentTimeMillis());
        tempDir.mkdirs();

        // Распаковываем архив
        unzipUri(uri, tempDir);

        // Проверяем метаданные
        File metadataFile = new File(tempDir, "backup_metadata.json");
        if (metadataFile.exists()) {
          try (FileInputStream fis = new FileInputStream(metadataFile)) {
            byte[] data = new byte[(int) metadataFile.length()];
            fis.read(data);
            String json = new String(data, "UTF-8");
            BackupMetadata metadata = gson.fromJson(json, BackupMetadata.class);
            if (logger != null)
              logger.log("Restoring backup from: " + new Date(metadata.timestamp));
          }
        }

        // Восстанавливаем технологические единицы
        File techUnitsDir = new File(tempDir, "tech_units");
        if (techUnitsDir.exists() && techUnitsDir.isDirectory()) {
          // Сначала очищаем существующие данные
          File currentTechUnitsDir = storageManager.getTechUnitsRootFolder();
          if (currentTechUnitsDir.exists()) {
            deleteRecursive(currentTechUnitsDir);
          }
          currentTechUnitsDir.mkdirs();

          // Копируем данные из бэкапа
          copyDirectory(techUnitsDir, currentTechUnitsDir);
          if (logger != null)
            logger.log("Tech units restored from backup");
        }

        // Восстанавливаем электродвигатели
        File motorsDir = new File(tempDir, "electric_motors");
        if (motorsDir.exists() && motorsDir.isDirectory()) {
          File currentMotorsDir = motorStorageManager.getMotorsRootFolder();
          if (currentMotorsDir.exists()) {
            deleteRecursive(currentMotorsDir);
          }
          currentMotorsDir.mkdirs();

          copyDirectory(motorsDir, currentMotorsDir);
          if (logger != null)
            logger.log("Electric motors restored from backup");
        }

        // Удаляем временную папку
        deleteRecursive(tempDir);

        runOnUiThread(() -> {
          dismissProgressDialog();
          Toast.makeText(TechUnitListActivity.this, "✅ Данные восстановлены!", Toast.LENGTH_LONG)
              .show();
          loadUnits();
          if (logger != null)
            logger.log("Restore completed successfully");
        });

      } catch (Exception e) {
        runOnUiThread(() -> {
          dismissProgressDialog();
          Toast.makeText(TechUnitListActivity.this, "❌ Ошибка восстановления: " + e.getMessage(),
              Toast.LENGTH_LONG).show();
          if (logger != null)
            logger.logError("Restore error", e);
        });
      }
    }).start();
  }

  private void unzipUri(Uri uri, File destDir) throws IOException {
    try (InputStream inputStream = getContentResolver().openInputStream(uri);
        ZipInputStream zis = new ZipInputStream(new BufferedInputStream(inputStream))) {

      ZipEntry entry;
      while ((entry = zis.getNextEntry()) != null) {
        File destFile = new File(destDir, entry.getName());
        if (entry.isDirectory()) {
          destFile.mkdirs();
        } else {
          destFile.getParentFile().mkdirs();
          try (FileOutputStream fos = new FileOutputStream(destFile)) {
            byte[] buffer = new byte[8192];
            int bytesRead;
            while ((bytesRead = zis.read(buffer)) != -1) {
              fos.write(buffer, 0, bytesRead);
            }
          }
        }
        zis.closeEntry();
      }
    }
  }

  private void copyDirectory(File sourceDir, File destDir) throws IOException {
    if (!sourceDir.exists() || !sourceDir.isDirectory())
      return;
    if (!destDir.exists()) {
      destDir.mkdirs();
    }

    File[] files = sourceDir.listFiles();
    if (files != null) {
      for (File file : files) {
        File destFile = new File(destDir, file.getName());
        if (file.isDirectory()) {
          copyDirectory(file, destFile);
        } else {
          try (FileInputStream fis = new FileInputStream(file);
              FileOutputStream fos = new FileOutputStream(destFile)) {
            byte[] buffer = new byte[8192];
            int bytesRead;
            while ((bytesRead = fis.read(buffer)) != -1) {
              fos.write(buffer, 0, bytesRead);
            }
          }
        }
      }
    }
  }

  private void deleteRecursive(File file) {
    if (file == null)
      return;
    if (file.isDirectory()) {
      File[] children = file.listFiles();
      if (children != null) {
        for (File child : children) {
          deleteRecursive(child);
        }
      }
    }
    file.delete();
  }

  private String formatFileSize(long size) {
    if (size < 1024)
      return size + " B";
    if (size < 1024 * 1024)
      return String.format(Locale.getDefault(), "%.2f KB", size / 1024.0);
    if (size < 1024 * 1024 * 1024)
      return String.format(Locale.getDefault(), "%.2f MB", size / (1024.0 * 1024.0));
    return String.format(Locale.getDefault(), "%.2f GB", size / (1024.0 * 1024.0 * 1024.0));
  }

  private void showProgressDialog(String title, String message) {
    if (progressDialog == null) {
      progressDialog = new ProgressDialog(this);
      progressDialog.setCancelable(false);
    }
    progressDialog.setTitle(title);
    progressDialog.setMessage(message);
    progressDialog.show();
  }

  private void dismissProgressDialog() {
    if (progressDialog != null && progressDialog.isShowing()) {
      progressDialog.dismiss();
    }
  }

  // ==================== МЕТАДАННЫЕ БЭКАПА ====================
  private static class BackupMetadata {
    long timestamp;
    String type;
    String appVersion;
    int techUnitsCount;
    int motorsCount;
  }

  @Override
  public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
      @NonNull int[] grantResults) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    if (requestCode == REQUEST_CODE_EXTERNAL_STORAGE) {
      if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
        createBackup();
      } else {
        Toast.makeText(this, "Необходимо разрешение для создания бэкапа", Toast.LENGTH_LONG).show();
      }
    }
  }

  @Override
  protected void onResume() {
    super.onResume();
    loadUnits();
  }

  @Override
  protected void onDestroy() {
    super.onDestroy();
    if (storageManager != null) {
      storageManager.close();
      storageManager = null;
    }
    if (motorStorageManager != null) {
      motorStorageManager.close();
      motorStorageManager = null;
    }
    if (logger != null) {
      logger.close();
      logger = null;
    }
    dismissProgressDialog();
  }

  private void showUnitDetails(TechUnit unit) {
    StringBuilder details = new StringBuilder();
    details.append("📋 ИНФОРМАЦИЯ О ТЕХНОЛОГИЧЕСКОЙ ЕДИНИЦЕ\n\n");
    details.append("🏷️ Название: ").append(unit.getName()).append("\n");
    details.append("📍 Расположение: ").append(unit.getLocation()).append("\n");
    details.append("🔄 Характер работы: ").append(unit.getOperationMode()).append("\n");
    details.append("🔌 Место подключения: ").append(unit.getConnectionPoint()).append("\n");

    details.append("\n⚙️ Передача крутящего момента:\n");
    details.append("  Тип: ").append(unit.getTransmissionType()).append("\n");
    details.append("  Внутренний диаметр: ").append(unit.getInnerDiameter()).append(" мм\n");

    // Для полумуфты
    if ("Полумуфта".equals(unit.getTransmissionType())) {
      details.append("  Тип полумуфты: ").append(unit.getCouplingType()).append("\n");
      details.append("  Наружный диаметр: ").append(unit.getCouplingOuterDiameter())
          .append(" мм\n");
      details.append("  Длина полумуфты: ").append(unit.getCouplingLength()).append(" мм\n");
      details.append("  Кол-во болтов: ").append(unit.getCouplingBoltCount()).append("\n");
      details.append("  Диаметр болтов: ").append(unit.getCouplingBoltDiameter()).append(" мм\n");
    }
    // Для шкива
    else if ("Шкив".equals(unit.getTransmissionType())) {
      details.append("  Тип шкива: ").append(unit.getPulleyType()).append("\n");
      details.append("  Наружный диаметр: ").append(unit.getPulleyOuterDiameter()).append(" мм\n");
      details.append("  Ширина шкива: ").append(unit.getPulleyWidth()).append(" мм\n");
      details.append("  Кол-во ручьёв: ").append(unit.getPulleyGrooves()).append("\n");
      details.append("  Угол ручья: ").append(unit.getPulleyGrooveAngle()).append("°\n");
    }
    // Для моторедуктора
    else if ("Моторедуктор".equals(unit.getTransmissionType())) {
      details.append("  Тип соединения: ").append(unit.getReducerConnectionType()).append("\n");
      details.append("  Диаметр выходного вала: ").append(unit.getReducerOutputShaftDiameter())
          .append(" мм\n");
      details.append("  Межосевое расстояние: ").append(unit.getReducerMountingDistance())
          .append(" мм\n");
      if (unit.getReducerMountingType() != null && !unit.getReducerMountingType().isEmpty()) {
        details.append("  Тип монтажа: ").append(unit.getReducerMountingType()).append("\n");
      }
    }

    // Электрические параметры (если есть)
    if (unit.getMotorAssignments() != null && !unit.getMotorAssignments().isEmpty()) {
      details.append("\n🔌 Применяемые двигатели (").append(unit.getMotorAssignments().size())
          .append(" шт.):\n");
      for (TechUnit.MotorAssignment assignment : unit.getMotorAssignments()) {
        details.append("  • ").append(assignment.getMotorBrand()).append(" (")
            .append(assignment.getMotorPower()).append(" кВт, ").append(assignment.getMotorRpm())
            .append(" об/мин) - ").append(assignment.getPurpose()).append("\n");
      }
    }

    // График ремонта
    if (unit.getRepairRecords() != null && !unit.getRepairRecords().isEmpty()) {
      details.append("\n📊 График ремонта (").append(unit.getRepairRecords().size())
          .append(" записей):\n");
      for (TechUnit.RepairRecord record : unit.getRepairRecords()) {
        details.append("  • ").append(record.getMotorBrand()).append(" - ")
            .append(record.getRepairType()).append(" (").append(record.getDisplayDate())
            .append(")\n");
      }
    }

    // Фотографии
    int totalPhotos = 0;
    if (unit.getElectricalSchemes() != null)
      totalPhotos += unit.getElectricalSchemes().size();
    if (unit.getControlPanels() != null)
      totalPhotos += unit.getControlPanels().size();
    if (unit.getPhotos() != null)
      totalPhotos += unit.getPhotos().size();
    if (totalPhotos > 0) {
      details.append("\n📸 Фотоматериалы: ").append(totalPhotos).append(" шт.");
      if (unit.getElectricalSchemes() != null && !unit.getElectricalSchemes().isEmpty()) {
        details.append("\n  • Схемы: ").append(unit.getElectricalSchemes().size()).append(" шт.");
      }
      if (unit.getControlPanels() != null && !unit.getControlPanels().isEmpty()) {
        details.append("\n  • Пульты: ").append(unit.getControlPanels().size()).append(" шт.");
      }
      if (unit.getPhotos() != null && !unit.getPhotos().isEmpty()) {
        details.append("\n  • Общие фото: ").append(unit.getPhotos().size()).append(" шт.");
      }
    }

    if (unit.getNotes() != null && !unit.getNotes().isEmpty()) {
      details.append("\n\n📝 Заметки: ").append(unit.getNotes());
    }

    new AlertDialog.Builder(this).setTitle("📄 Детали").setMessage(details.toString())
        .setPositiveButton("Закрыть", null)
        .setNeutralButton("Редактировать", (dialog, which) -> openTechUnitEditor(unit)).show();
  }
}