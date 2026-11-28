package com.my.rnbarsic;

import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.view.ActionMode;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MotorListActivity extends AppCompatActivity {
  private static final String TAG = "MotorListActivity";

  private RecyclerView recyclerView;
  private TextView emptyView;
  private MotorListAdapter adapter;
  private MotorStorageManager storageManager;
  private ParserLogger logger;
  private List<ElectricMotor> motors = new ArrayList<>();
  private List<ElectricMotor> filteredMotors = new ArrayList<>();

  private ActionMode actionMode;
  private boolean isSelectionMode = false;
  private int selectedPosition = -1;

  // Параметры фильтрации
  private String filterMotorType = "Все";
  private String filterPower = "Все";
  private String filterRpm = "Все";
  private Double filterShaftDiameter = null;
  private Double filterCenterHeight = null;
  private Double filterFlangeDiameter = null;
  private Double filterMountingHoleWidth = null;
  private Double filterMountingHoleLength = null;

  // Режим сортировки
  private enum SortMode {
    NONE, SHAFT_DIAMETER_ASC, SHAFT_DIAMETER_DESC, CENTER_HEIGHT_ASC, CENTER_HEIGHT_DESC,
    FLANGE_DIAMETER_ASC, FLANGE_DIAMETER_DESC, MOUNTING_HOLE_WIDTH_ASC, MOUNTING_HOLE_WIDTH_DESC,
    MOUNTING_HOLE_LENGTH_ASC, MOUNTING_HOLE_LENGTH_DESC
  }

  private SortMode currentSortMode = SortMode.NONE;

  private AlertDialog filterDialog;
  private ProgressDialog progressDialog;
  private Gson gson = new GsonBuilder().setPrettyPrinting().create();

  // Launcher для выбора JSON файла
  private ActivityResultLauncher<Intent> jsonFileLauncher;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_motor_list);

    try {
      logger = new ParserLogger(this, TAG);
      logger.log("MotorListActivity created");
    } catch (Exception e) {
      e.printStackTrace();
    }

    if (getSupportActionBar() != null) {
      getSupportActionBar().setTitle("⚡ Электродвигателя");
      getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    }

    storageManager = new MotorStorageManager(this);

    // Регистрируем launcher для выбора JSON файла
    jsonFileLauncher = registerForActivityResult(
        new ActivityResultContracts.StartActivityForResult(), result -> {
          if (result.getResultCode() == RESULT_OK && result.getData() != null) {
            Uri uri = result.getData().getData();
            if (uri != null) {
              importJsonFile(uri);
            }
          }
        });

    initViews();
    loadMotors();
  }

  private void initViews() {
    recyclerView = findViewById(R.id.motorRecyclerView);
    emptyView = findViewById(R.id.emptyView);

    recyclerView.setLayoutManager(new LinearLayoutManager(this));

    adapter = new MotorListAdapter(filteredMotors, this::onMotorClick, this::onMotorLongClick);
    recyclerView.setAdapter(adapter);
  }

  @Override
  public boolean onCreateOptionsMenu(Menu menu) {
    getMenuInflater().inflate(R.menu.menu_motor_list_menu, menu);
    return true;
  }

  @Override
  public boolean onOptionsItemSelected(@NonNull MenuItem item) {
    int id = item.getItemId();

    if (id == android.R.id.home) {
      finish();
      return true;
    } else if (id == R.id.menu_add_motor) {
      openMotorEditor(null);
      return true;
    } else if (id == R.id.menu_import_json) {
      showImportSourceDialog();
      return true;
    } else if (id == R.id.menu_refresh) {
      loadMotors();
      return true;
    } else if (id == R.id.menu_delete_all) {
      confirmDeleteAll();
      return true;
    } else if (id == R.id.menu_filter) {
      showFilterDialog();
      return true;
    } else if (id == R.id.menu_sort) {
      showSortDialog();
      return true;
    } else if (id == R.id.menu_clear_filters) {
      clearFilters();
      return true;
    }

    return super.onOptionsItemSelected(item);
  }

  // ==================== ИМПОРТ JSON ====================

  private void showImportSourceDialog() {
    String[] options = { "📁 Выбрать JSON файл из внешнего хранилища",
        "📂 Выбрать JSON файл из внутреннего хранилища" };

    new AlertDialog.Builder(this).setTitle("Импорт двигателей из JSON")
        .setItems(options, (dialog, which) -> {
          if (which == 0) {
            openExternalFilePicker();
          } else {
            openInternalFilePicker();
          }
        }).setNegativeButton("Отмена", null).show();
  }

  private void openExternalFilePicker() {
    Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
    intent.setType("application/json");
    intent.addCategory(Intent.CATEGORY_OPENABLE);
    intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[] { "application/json", "text/plain" });
    jsonFileLauncher.launch(Intent.createChooser(intent, "Выберите JSON файл"));
  }

  private void openInternalFilePicker() {
    // Используем файловый менеджер для выбора из внутреннего хранилища
    Intent intent = new Intent(this, MAS_FileExplorer.class);
    startActivityForResult(intent, 999);
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);

    if (requestCode == 999 && resultCode == RESULT_OK && data != null) {
      String filePath = data.getStringExtra("selected_file_path");
      if (filePath != null) {
        File file = new File(filePath);
        if (file.exists() && file.isFile()) {
          if (file.getName().toLowerCase().endsWith(".json")) {
            importJsonFile(Uri.fromFile(file));
          } else {
            Toast.makeText(this, "Выберите JSON файл", Toast.LENGTH_SHORT).show();
          }
        }
      }
    }
  }

  private void importJsonFile(Uri uri) {
    if (uri == null) {
      Toast.makeText(this, "Файл не выбран", Toast.LENGTH_SHORT).show();
      return;
    }

    showProgressDialog("Импорт двигателей...", "Чтение JSON файла...");

    new Thread(() -> {
      try {
        String jsonContent = readJsonFromUri(uri);
        if (jsonContent == null || jsonContent.isEmpty()) {
          runOnUiThread(() -> {
            dismissProgressDialog();
            Toast.makeText(this, "Файл пуст или не содержит данных", Toast.LENGTH_SHORT).show();
          });
          return;
        }

        // Пытаемся распарсить как одиночный двигатель
        ElectricMotor singleMotor = null;
        List<ElectricMotor> motorList = null;

        try {
          singleMotor = gson.fromJson(jsonContent, ElectricMotor.class);
        } catch (Exception e) {
          // Не удалось распарсить как одиночный - пробуем как список
        }

        if (singleMotor != null && singleMotor.getBrand() != null
            && !singleMotor.getBrand().isEmpty()) {
          // Это одиночный двигатель
          importSingleMotor(singleMotor);
        } else {
          // Пробуем как список
          try {
            motorList = gson.fromJson(jsonContent,
                new com.google.gson.reflect.TypeToken<List<ElectricMotor>>() {
                }.getType());
          } catch (Exception e) {
            runOnUiThread(() -> {
              dismissProgressDialog();
              Toast.makeText(this, "Ошибка парсинга JSON: " + e.getMessage(), Toast.LENGTH_LONG)
                  .show();
            });
            return;
          }

          if (motorList != null && !motorList.isEmpty()) {
            importMotorList(motorList);
          } else {
            runOnUiThread(() -> {
              dismissProgressDialog();
              Toast.makeText(this, "Не удалось найти данные двигателей в файле", Toast.LENGTH_SHORT)
                  .show();
            });
          }
        }

      } catch (Exception e) {
        runOnUiThread(() -> {
          dismissProgressDialog();
          Toast.makeText(this, "Ошибка чтения файла: " + e.getMessage(), Toast.LENGTH_LONG).show();
          if (logger != null)
            logger.logError("Import JSON error", e);
        });
      }
    }).start();
  }

  private String readJsonFromUri(Uri uri) throws Exception {
    StringBuilder content = new StringBuilder();

    if (uri.getScheme() != null && uri.getScheme().equals("content")) {
      try (InputStream inputStream = getContentResolver().openInputStream(uri);
          BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream))) {
        String line;
        while ((line = reader.readLine()) != null) {
          content.append(line);
        }
      }
    } else {
      // file:// или прямой путь
      File file = new File(uri.getPath());
      try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
        String line;
        while ((line = reader.readLine()) != null) {
          content.append(line);
        }
      }
    }

    return content.toString();
  }

  private void importSingleMotor(ElectricMotor motor) {
    // Проверяем, есть ли уже такой двигатель
    boolean exists = false;
    for (ElectricMotor existing : motors) {
      if (existing.getBrand() != null && existing.getBrand().equals(motor.getBrand())
          && existing.getPower() == motor.getPower() && existing.getRpm() == motor.getRpm()) {
        exists = true;
        break;
      }
    }

    if (exists) {
      runOnUiThread(() -> {
        dismissProgressDialog();
        new AlertDialog.Builder(this).setTitle("Двигатель уже существует")
            .setMessage("Двигатель \"" + motor.getBrand() + "\" уже есть в списке. Заменить?")
            .setPositiveButton("Заменить", (dialog, which) -> {
              // Удаляем старый и сохраняем новый
              for (ElectricMotor existing : motors) {
                if (existing.getBrand().equals(motor.getBrand())
                    && existing.getPower() == motor.getPower()
                    && existing.getRpm() == motor.getRpm()) {
                  storageManager.deleteMotor(existing.getId());
                  break;
                }
              }
              motor.setId(String.valueOf(System.currentTimeMillis()));
              storageManager.saveMotor(motor);
              loadMotors();
              Toast.makeText(this, "✅ Двигатель заменён", Toast.LENGTH_SHORT).show();
            }).setNegativeButton("Отмена", (dialog, which) -> {
              Toast.makeText(this, "Импорт отменён", Toast.LENGTH_SHORT).show();
            }).show();
      });
    } else {
      // Сохраняем новый двигатель
      if (motor.getId() == null || motor.getId().isEmpty()) {
        motor.setId(String.valueOf(System.currentTimeMillis()));
      }
      storageManager.saveMotor(motor);
      runOnUiThread(() -> {
        dismissProgressDialog();
        loadMotors();
        Toast.makeText(this, "✅ Двигатель \"" + motor.getBrand() + "\" импортирован",
            Toast.LENGTH_SHORT).show();
      });
    }
  }

  private void importMotorList(List<ElectricMotor> motorList) {
    if (motorList == null || motorList.isEmpty()) {
      runOnUiThread(() -> {
        dismissProgressDialog();
        Toast.makeText(this, "Список двигателей пуст", Toast.LENGTH_SHORT).show();
      });
      return;
    }

    // Считаем сколько новых и сколько дубликатов
    int newCount = 0;
    int duplicateCount = 0;
    List<ElectricMotor> duplicates = new ArrayList<>();

    for (ElectricMotor motor : motorList) {
      // Проверяем, есть ли уже такой двигатель
      boolean exists = false;
      for (ElectricMotor existing : motors) {
        if (existing.getBrand() != null && existing.getBrand().equals(motor.getBrand())
            && existing.getPower() == motor.getPower() && existing.getRpm() == motor.getRpm()) {
          exists = true;
          break;
        }
      }

      if (exists) {
        duplicateCount++;
        duplicates.add(motor);
      } else {
        // Сохраняем новый двигатель
        if (motor.getId() == null || motor.getId().isEmpty()) {
          motor.setId(String.valueOf(System.currentTimeMillis()));
        }
        storageManager.saveMotor(motor);
        newCount++;
      }
    }

    final int finalNewCount = newCount;
    final int finalDuplicateCount = duplicateCount;

    runOnUiThread(() -> {
      dismissProgressDialog();
      loadMotors();

      String message = "✅ Импортировано: " + finalNewCount + " новых двигателей";
      if (finalDuplicateCount > 0) {
        message += "\n⚠️ Пропущено дубликатов: " + finalDuplicateCount;
      }
      Toast.makeText(this, message, Toast.LENGTH_LONG).show();

      if (finalDuplicateCount > 0) {
        // Показываем диалог с дубликатами
        StringBuilder duplicateNames = new StringBuilder();
        for (ElectricMotor motor : duplicates) {
          duplicateNames.append("• ").append(motor.getBrand()).append(" (").append(motor.getPower())
              .append(" кВт, ").append(motor.getRpm()).append(" об/мин)\n");
        }

        new AlertDialog.Builder(this).setTitle("Пропущенные дубликаты")
            .setMessage("Следующие двигатели уже есть в списке:\n\n" + duplicateNames.toString())
            .setPositiveButton("OK", null).show();
      }
    });
  }

  // ==================== ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ ДЛЯ ПРОГРЕССА ====================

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

  // ==================== ОСТАЛЬНЫЕ МЕТОДЫ (без изменений) ====================

  private void loadMotors() {
    if (storageManager == null) {
      storageManager = new MotorStorageManager(this);
    }

    motors = storageManager.getAllMotors();
    applyFilters();

    if (logger != null)
      logger.log("Loaded " + motors.size() + " motors, filtered to " + filteredMotors.size());
  }

  private void applyFilters() {
    filteredMotors.clear();

    for (ElectricMotor motor : motors) {
      boolean matches = true;

      if (!filterMotorType.equals("Все") && motor.getMotorType() != null) {
        if (!motor.getMotorType().equals(filterMotorType)) {
          matches = false;
        }
      }

      if (!filterPower.equals("Все") && matches) {
        try {
          double filterPowerValue = Double.parseDouble(filterPower);
          if (Math.abs(motor.getPower() - filterPowerValue) > 0.01) {
            matches = false;
          }
        } catch (NumberFormatException e) {
          // Если не число, пропускаем
        }
      }

      if (!filterRpm.equals("Все") && matches) {
        try {
          int filterRpmValue = Integer.parseInt(filterRpm);
          if (motor.getRpm() != filterRpmValue) {
            matches = false;
          }
        } catch (NumberFormatException e) {
          // Если не число, пропускаем
        }
      }

      if (filterShaftDiameter != null && matches) {
        if (Math.abs(motor.getShaftDiameter() - filterShaftDiameter) > 0.01) {
          matches = false;
        }
      }

      if (filterCenterHeight != null && matches) {
        if (Math.abs(motor.getCenterHeight() - filterCenterHeight) > 0.01) {
          matches = false;
        }
      }

      if (filterFlangeDiameter != null && matches) {
        if (Math.abs(motor.getFlangeDiameter() - filterFlangeDiameter) > 0.01) {
          matches = false;
        }
      }

      if (filterMountingHoleWidth != null && matches) {
        if (Math.abs(motor.getMountingHoleWidth() - filterMountingHoleWidth) > 0.01) {
          matches = false;
        }
      }

      if (filterMountingHoleLength != null && matches) {
        if (Math.abs(motor.getMountingHoleLength() - filterMountingHoleLength) > 0.01) {
          matches = false;
        }
      }

      if (matches) {
        filteredMotors.add(motor);
      }
    }

    applySorting();

    adapter.updateData(filteredMotors);

    emptyView.setVisibility(filteredMotors.isEmpty() ? View.VISIBLE : View.GONE);
    recyclerView.setVisibility(filteredMotors.isEmpty() ? View.GONE : View.VISIBLE);

    if (filteredMotors.isEmpty() && !motors.isEmpty()) {
      emptyView.setText("📋 Нет двигателей\nсоответствующих фильтрам");
    } else if (filteredMotors.isEmpty()) {
      emptyView.setText("📋 Нет сохранённых двигателей\n\nНажмите ➕ в меню для добавления");
    }
  }

  private void applySorting() {
    if (currentSortMode == SortMode.NONE)
      return;

    Comparator<ElectricMotor> comparator = null;

    switch (currentSortMode) {
      case SHAFT_DIAMETER_ASC:
        comparator = Comparator.comparingDouble(ElectricMotor::getShaftDiameter);
        break;
      case SHAFT_DIAMETER_DESC:
        comparator = Comparator.comparingDouble(ElectricMotor::getShaftDiameter).reversed();
        break;
      case CENTER_HEIGHT_ASC:
        comparator = Comparator.comparingDouble(ElectricMotor::getCenterHeight);
        break;
      case CENTER_HEIGHT_DESC:
        comparator = Comparator.comparingDouble(ElectricMotor::getCenterHeight).reversed();
        break;
      case FLANGE_DIAMETER_ASC:
        comparator = Comparator.comparingDouble(ElectricMotor::getFlangeDiameter);
        break;
      case FLANGE_DIAMETER_DESC:
        comparator = Comparator.comparingDouble(ElectricMotor::getFlangeDiameter).reversed();
        break;
      case MOUNTING_HOLE_WIDTH_ASC:
        comparator = Comparator.comparingDouble(ElectricMotor::getMountingHoleWidth);
        break;
      case MOUNTING_HOLE_WIDTH_DESC:
        comparator = Comparator.comparingDouble(ElectricMotor::getMountingHoleWidth).reversed();
        break;
      case MOUNTING_HOLE_LENGTH_ASC:
        comparator = Comparator.comparingDouble(ElectricMotor::getMountingHoleLength);
        break;
      case MOUNTING_HOLE_LENGTH_DESC:
        comparator = Comparator.comparingDouble(ElectricMotor::getMountingHoleLength).reversed();
        break;
    }

    if (comparator != null) {
      Collections.sort(filteredMotors, comparator);
    }
  }

  private void showFilterDialog() {
    Set<String> motorTypes = new HashSet<>();
    Set<String> powers = new HashSet<>();
    Set<String> rpms = new HashSet<>();
    Set<Double> shaftDiameters = new HashSet<>();
    Set<Double> centerHeights = new HashSet<>();
    Set<Double> flangeDiameters = new HashSet<>();
    Set<Double> mountingHoleWidths = new HashSet<>();
    Set<Double> mountingHoleLengths = new HashSet<>();

    motorTypes.add("Все");
    powers.add("Все");
    rpms.add("Все");

    for (ElectricMotor motor : motors) {
      if (motor.getMotorType() != null && !motor.getMotorType().isEmpty()) {
        motorTypes.add(motor.getMotorType());
      }
      if (motor.getPower() > 0) {
        powers.add(String.valueOf(motor.getPower()));
      }
      if (motor.getRpm() > 0) {
        rpms.add(String.valueOf(motor.getRpm()));
      }
      if (motor.getShaftDiameter() > 0) {
        shaftDiameters.add(motor.getShaftDiameter());
      }
      if (motor.getCenterHeight() > 0) {
        centerHeights.add(motor.getCenterHeight());
      }
      if (motor.getFlangeDiameter() > 0) {
        flangeDiameters.add(motor.getFlangeDiameter());
      }
      if (motor.getMountingHoleWidth() > 0) {
        mountingHoleWidths.add(motor.getMountingHoleWidth());
      }
      if (motor.getMountingHoleLength() > 0) {
        mountingHoleLengths.add(motor.getMountingHoleLength());
      }
    }

    List<String> sortedTypes = new ArrayList<>(motorTypes);
    Collections.sort(sortedTypes);
    List<String> sortedPowers = new ArrayList<>(powers);
    Collections.sort(sortedPowers, (a, b) -> {
      try {
        return Double.compare(Double.parseDouble(a), Double.parseDouble(b));
      } catch (NumberFormatException e) {
        return a.compareTo(b);
      }
    });
    List<String> sortedRpms = new ArrayList<>(rpms);
    Collections.sort(sortedRpms, (a, b) -> {
      try {
        return Integer.compare(Integer.parseInt(a), Integer.parseInt(b));
      } catch (NumberFormatException e) {
        return a.compareTo(b);
      }
    });

    View dialogView = getLayoutInflater().inflate(R.layout.dialog_motor_filter, null);

    Spinner typeSpinner = dialogView.findViewById(R.id.filter_type);
    Spinner powerSpinner = dialogView.findViewById(R.id.filter_power);
    Spinner rpmSpinner = dialogView.findViewById(R.id.filter_rpm);
    Spinner shaftDiameterSpinner = dialogView.findViewById(R.id.filter_shaft_diameter);
    Spinner centerHeightSpinner = dialogView.findViewById(R.id.filter_center_height);
    Spinner flangeDiameterSpinner = dialogView.findViewById(R.id.filter_flange_diameter);
    Spinner mountingHoleWidthSpinner = dialogView.findViewById(R.id.filter_mounting_hole_width);
    Spinner mountingHoleLengthSpinner = dialogView.findViewById(R.id.filter_mounting_hole_length);

    ArrayAdapter<String> typeAdapter = new ArrayAdapter<>(this,
        android.R.layout.simple_spinner_item, sortedTypes);
    typeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    typeSpinner.setAdapter(typeAdapter);
    typeSpinner.setSelection(sortedTypes.indexOf(filterMotorType));

    ArrayAdapter<String> powerAdapter = new ArrayAdapter<>(this,
        android.R.layout.simple_spinner_item, sortedPowers);
    powerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    powerSpinner.setAdapter(powerAdapter);
    powerSpinner.setSelection(sortedPowers.indexOf(filterPower));

    ArrayAdapter<String> rpmAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item,
        sortedRpms);
    rpmAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    rpmSpinner.setAdapter(rpmAdapter);
    rpmSpinner.setSelection(sortedRpms.indexOf(filterRpm));

    ArrayAdapter<String> shaftAdapter = createNumberAdapter(shaftDiameters);
    shaftDiameterSpinner.setAdapter(shaftAdapter);
    if (filterShaftDiameter != null) {
      int pos = shaftAdapter.getPosition(String.valueOf(filterShaftDiameter));
      if (pos >= 0)
        shaftDiameterSpinner.setSelection(pos);
    }

    ArrayAdapter<String> centerAdapter = createNumberAdapter(centerHeights);
    centerHeightSpinner.setAdapter(centerAdapter);
    if (filterCenterHeight != null) {
      int pos = centerAdapter.getPosition(String.valueOf(filterCenterHeight));
      if (pos >= 0)
        centerHeightSpinner.setSelection(pos);
    }

    ArrayAdapter<String> flangeAdapter = createNumberAdapter(flangeDiameters);
    flangeDiameterSpinner.setAdapter(flangeAdapter);
    if (filterFlangeDiameter != null) {
      int pos = flangeAdapter.getPosition(String.valueOf(filterFlangeDiameter));
      if (pos >= 0)
        flangeDiameterSpinner.setSelection(pos);
    }

    ArrayAdapter<String> holeWidthAdapter = createNumberAdapter(mountingHoleWidths);
    mountingHoleWidthSpinner.setAdapter(holeWidthAdapter);
    if (filterMountingHoleWidth != null) {
      int pos = holeWidthAdapter.getPosition(String.valueOf(filterMountingHoleWidth));
      if (pos >= 0)
        mountingHoleWidthSpinner.setSelection(pos);
    }

    ArrayAdapter<String> holeLengthAdapter = createNumberAdapter(mountingHoleLengths);
    mountingHoleLengthSpinner.setAdapter(holeLengthAdapter);
    if (filterMountingHoleLength != null) {
      int pos = holeLengthAdapter.getPosition(String.valueOf(filterMountingHoleLength));
      if (pos >= 0)
        mountingHoleLengthSpinner.setSelection(pos);
    }

    AlertDialog.Builder builder = new AlertDialog.Builder(this);
    builder.setTitle("🔍 Фильтр двигателей");
    builder.setView(dialogView);
    builder.setPositiveButton("Применить", (dialog, which) -> {
      filterMotorType = typeSpinner.getSelectedItem().toString();
      filterPower = powerSpinner.getSelectedItem().toString();
      filterRpm = rpmSpinner.getSelectedItem().toString();

      filterShaftDiameter = parseDoubleFromSpinner(shaftDiameterSpinner);
      filterCenterHeight = parseDoubleFromSpinner(centerHeightSpinner);
      filterFlangeDiameter = parseDoubleFromSpinner(flangeDiameterSpinner);
      filterMountingHoleWidth = parseDoubleFromSpinner(mountingHoleWidthSpinner);
      filterMountingHoleLength = parseDoubleFromSpinner(mountingHoleLengthSpinner);

      applyFilters();
      Toast.makeText(this, "✅ Фильтр применён", Toast.LENGTH_SHORT).show();
    });
    builder.setNegativeButton("Сбросить", (dialog, which) -> {
      clearFilters();
    });
    builder.setNeutralButton("Отмена", null);

    filterDialog = builder.create();
    filterDialog.show();
  }

  private ArrayAdapter<String> createNumberAdapter(Set<Double> values) {
    List<String> sorted = new ArrayList<>();
    sorted.add("Все");
    for (Double val : values) {
      String str = String.format("%.1f", val);
      if (!sorted.contains(str)) {
        sorted.add(str);
      }
    }
    Collections.sort(sorted, (a, b) -> {
      try {
        return Double.compare(Double.parseDouble(a), Double.parseDouble(b));
      } catch (NumberFormatException e) {
        return a.compareTo(b);
      }
    });
    ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item,
        sorted);
    adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    return adapter;
  }

  private Double parseDoubleFromSpinner(Spinner spinner) {
    if (spinner == null || spinner.getSelectedItem() == null)
      return null;
    String value = spinner.getSelectedItem().toString();
    if (value.equals("Все"))
      return null;
    try {
      return Double.parseDouble(value);
    } catch (NumberFormatException e) {
      return null;
    }
  }

  private void clearFilters() {
    filterMotorType = "Все";
    filterPower = "Все";
    filterRpm = "Все";
    filterShaftDiameter = null;
    filterCenterHeight = null;
    filterFlangeDiameter = null;
    filterMountingHoleWidth = null;
    filterMountingHoleLength = null;
    currentSortMode = SortMode.NONE;
    applyFilters();
    Toast.makeText(this, "🧹 Фильтры сброшены", Toast.LENGTH_SHORT).show();
  }

  private void showSortDialog() {
    String[] sortOptions = { "Без сортировки", "Диаметр вала ↑ (возр.)", "Диаметр вала ↓ (убыв.)",
        "Высота центра ↑ (возр.)", "Высота центра ↓ (убыв.)", "Диаметр фланца ↑ (возр.)",
        "Диаметр фланца ↓ (убыв.)", "Ширина между отв. ↑ (возр.)", "Ширина между отв. ↓ (убыв.)",
        "Длина между отв. ↑ (возр.)", "Длина между отв. ↓ (убыв.)" };

    int selectedIndex = 0;
    switch (currentSortMode) {
      case SHAFT_DIAMETER_ASC:
        selectedIndex = 1;
        break;
      case SHAFT_DIAMETER_DESC:
        selectedIndex = 2;
        break;
      case CENTER_HEIGHT_ASC:
        selectedIndex = 3;
        break;
      case CENTER_HEIGHT_DESC:
        selectedIndex = 4;
        break;
      case FLANGE_DIAMETER_ASC:
        selectedIndex = 5;
        break;
      case FLANGE_DIAMETER_DESC:
        selectedIndex = 6;
        break;
      case MOUNTING_HOLE_WIDTH_ASC:
        selectedIndex = 7;
        break;
      case MOUNTING_HOLE_WIDTH_DESC:
        selectedIndex = 8;
        break;
      case MOUNTING_HOLE_LENGTH_ASC:
        selectedIndex = 9;
        break;
      case MOUNTING_HOLE_LENGTH_DESC:
        selectedIndex = 10;
        break;
      default:
        selectedIndex = 0;
    }

    new AlertDialog.Builder(this).setTitle("📊 Сортировка")
        .setSingleChoiceItems(sortOptions, selectedIndex, (dialog, which) -> {
          switch (which) {
            case 0:
              currentSortMode = SortMode.NONE;
              break;
            case 1:
              currentSortMode = SortMode.SHAFT_DIAMETER_ASC;
              break;
            case 2:
              currentSortMode = SortMode.SHAFT_DIAMETER_DESC;
              break;
            case 3:
              currentSortMode = SortMode.CENTER_HEIGHT_ASC;
              break;
            case 4:
              currentSortMode = SortMode.CENTER_HEIGHT_DESC;
              break;
            case 5:
              currentSortMode = SortMode.FLANGE_DIAMETER_ASC;
              break;
            case 6:
              currentSortMode = SortMode.FLANGE_DIAMETER_DESC;
              break;
            case 7:
              currentSortMode = SortMode.MOUNTING_HOLE_WIDTH_ASC;
              break;
            case 8:
              currentSortMode = SortMode.MOUNTING_HOLE_WIDTH_DESC;
              break;
            case 9:
              currentSortMode = SortMode.MOUNTING_HOLE_LENGTH_ASC;
              break;
            case 10:
              currentSortMode = SortMode.MOUNTING_HOLE_LENGTH_DESC;
              break;
          }
          applyFilters();
          Toast.makeText(this, "✅ Сортировка применена", Toast.LENGTH_SHORT).show();
          dialog.dismiss();
        }).setNegativeButton("Отмена", null).show();
  }

  private void onMotorClick(int position) {
    if (isSelectionMode) {
      selectItem(position);
      return;
    }

    ElectricMotor motor = filteredMotors.get(position);
    if (motor != null) {
      openMotorEditor(motor);
    }
  }

  private void onMotorLongClick(int position) {
    if (!isSelectionMode) {
      startSelectionMode(position);
    } else {
      selectItem(position);
    }
  }

  private void selectItem(int position) {
    if (selectedPosition == position) {
      selectedPosition = -1;
      adapter.clearSelection();
      if (actionMode != null) {
        actionMode.finish();
      }
      isSelectionMode = false;
    } else {
      selectedPosition = position;
      adapter.setSelectedPosition(position);
      if (actionMode != null) {
        actionMode.setTitle("Выбран: " + filteredMotors.get(position).getBrand());
      }
    }
  }

  private void startSelectionMode(int position) {
    isSelectionMode = true;
    selectedPosition = position;
    adapter.setSelectedPosition(position);

    if (actionMode == null) {
      actionMode = startSupportActionMode(new ActionMode.Callback() {
        @Override
        public boolean onCreateActionMode(ActionMode mode, Menu menu) {
          mode.getMenuInflater().inflate(R.menu.menu_motor_selection_menu, menu);
          return true;
        }

        @Override
        public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
          return false;
        }

        @Override
        public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
          int id = item.getItemId();
          if (id == R.id.action_edit_motor) {
            editSelectedMotor();
            return true;
          } else if (id == R.id.action_delete_motor) {
            deleteSelectedMotor();
            return true;
          } else if (id == R.id.action_view_motor) {
            viewSelectedMotor();
            return true;
          }
          return false;
        }

        @Override
        public void onDestroyActionMode(ActionMode mode) {
          isSelectionMode = false;
          selectedPosition = -1;
          adapter.clearSelection();
          actionMode = null;
        }
      });
    }

    if (actionMode != null) {
      actionMode.setTitle("Выбран: " + filteredMotors.get(position).getBrand());
    }
  }

  private void editSelectedMotor() {
    if (selectedPosition >= 0 && selectedPosition < filteredMotors.size()) {
      ElectricMotor motor = filteredMotors.get(selectedPosition);
      openMotorEditor(motor);
      if (actionMode != null)
        actionMode.finish();
    }
  }

  private void deleteSelectedMotor() {
    if (selectedPosition >= 0 && selectedPosition < filteredMotors.size()) {
      ElectricMotor motor = filteredMotors.get(selectedPosition);
      confirmDeleteMotor(motor);
      if (actionMode != null)
        actionMode.finish();
    }
  }

  private void viewSelectedMotor() {
    if (selectedPosition >= 0 && selectedPosition < filteredMotors.size()) {
      ElectricMotor motor = filteredMotors.get(selectedPosition);
      showMotorDetails(motor);
      if (actionMode != null)
        actionMode.finish();
    }
  }

  private void openMotorEditor(ElectricMotor motor) {
    Intent intent = new Intent(this, MotorEditorActivity.class);
    if (motor != null) {
      intent.putExtra("motor_id", motor.getId());
    }
    startActivity(intent);
  }

  private void showMotorDetails(ElectricMotor motor) {
    if (motor == null)
      return;

    StringBuilder details = new StringBuilder();
    details.append("📋 ИНФОРМАЦИЯ О ДВИГАТЕЛЕ\n\n");
    details.append("🏷️ Марка: ").append(motor.getBrand()).append("\n");
    details.append("⚡ Мощность: ").append(motor.getPower()).append(" кВт\n");
    details.append("🔄 Обороты: ").append(motor.getRpm()).append(" об/мин\n");
    details.append("📐 Тип: ").append(motor.getMotorType()).append("\n");

    // Добавляем режим работы и климатическое исполнение
    if (motor.getOperationMode() != null && !motor.getOperationMode().isEmpty()) {
      details.append("📊 Режим работы: ").append(motor.getOperationMode()).append("\n");
    }
    if (motor.getClimateType() != null && !motor.getClimateType().isEmpty()) {
      details.append("🌡️ Климатическое исполнение: ").append(motor.getClimateType()).append("\n");
    }

    if (motor.getEfficiency() > 0) {
      details.append("📊 КПД: ").append(motor.getEfficiency()).append("%\n");
    }

    // cos φ только для асинхронных и синхронных (не для DC)
    String motorType = motor.getMotorType();
    if (!motorType.equals("Двигатель постоянного тока") && motor.getPowerFactor() > 0) {
      details.append("📊 cos φ: ").append(motor.getPowerFactor()).append("\n");
    }

    if (motor.getIpRating() != null && !motor.getIpRating().isEmpty()) {
      details.append("🛡️ IP: ").append(motor.getIpRating()).append("\n");
    }
    if (motor.getWeight() > 0) {
      details.append("⚖️ Масса: ").append(motor.getWeight()).append(" кг\n");
    }
    if (motor.getMountingType() != null && !motor.getMountingType().isEmpty()) {
      details.append("🔩 Монтаж: ").append(motor.getMountingType()).append("\n");
    }
    if (motor.getBearingType() != null && !motor.getBearingType().isEmpty()) {
      details.append("🔧 Тип подшипника: ").append(motor.getBearingType()).append("\n");
    }
    if (motor.getBearingFront() != null && !motor.getBearingFront().isEmpty()) {
      details.append("🔧 Подшипник спереди: ").append(motor.getBearingFront()).append("\n");
    }
    if (motor.getBearingRear() != null && !motor.getBearingRear().isEmpty()) {
      details.append("🔧 Подшипник сзади: ").append(motor.getBearingRear()).append("\n");
    }
    if (motor.getShaftDiameter() > 0) {
      details.append("📏 Диаметр вала: ").append(motor.getShaftDiameter()).append(" мм\n");
    }
    if (motor.getCenterHeight() > 0) {
      details.append("📏 Высота центра: ").append(motor.getCenterHeight()).append(" мм\n");
    }
    if (motor.getFlangeDiameter() > 0) {
      details.append("📏 Диаметр фланца: ").append(motor.getFlangeDiameter()).append(" мм\n");
    }
    if (motor.getMountingHoleWidth() > 0) {
      details.append("📏 Ширина между отв.: ").append(motor.getMountingHoleWidth()).append(" мм\n");
    }
    if (motor.getMountingHoleLength() > 0) {
      details.append("📏 Длина между отв.: ").append(motor.getMountingHoleLength()).append(" мм\n");
    }
    if (motor.getMountingHoleDiameter() > 0) {
      details.append("📏 Диаметр крепёжных отв.: ").append(motor.getMountingHoleDiameter())
          .append(" мм\n");
    }
    if (motor.getKeywayWidth() > 0) {
      details.append("📏 Ширина шпоночного паза: ").append(motor.getKeywayWidth()).append(" мм\n");
    }
    if (motor.getKeywayDepth() > 0) {
      details.append("📏 Глубина шпоночного паза: ").append(motor.getKeywayDepth()).append(" мм\n");
    }

    // Электрические параметры
    if (motorType.equals("Двигатель постоянного тока")) {
      // DC двигатель
      if (motor.getExcitationType() != null && !motor.getExcitationType().isEmpty()) {
        details.append("⚡ Способ возбуждения: ").append(motor.getExcitationType()).append("\n");
      }
      if (motor.getArmatureCurrent() > 0) {
        details.append("⚡ Ток якоря: ").append(motor.getArmatureCurrent()).append(" А\n");
      }
      if (motor.getExcitationCurrent() > 0) {
        details.append("⚡ Ток возбуждения: ").append(motor.getExcitationCurrent()).append(" А\n");
      }
      if (motor.getArmatureVoltage() > 0) {
        details.append("⚡ Напряжение якоря: ").append(motor.getArmatureVoltage()).append(" В\n");
      }
      if (motor.getExcitationVoltage() > 0) {
        details.append("⚡ Напряжение возбуждения: ").append(motor.getExcitationVoltage())
            .append(" В\n");
      }
    } else if (motorType.contains("Синхронный")) {
      // Синхронный двигатель
      if (motor.getConnectionType() != null && !motor.getConnectionType().isEmpty()) {
        details.append("⚡ Подключение: ").append(motor.getConnectionType()).append("\n");
      }
      if (motor.getCurrentStar() > 0) {
        details.append("⚡ Ток звезда: ").append(motor.getCurrentStar()).append(" А\n");
      }
      if (motor.getVoltageStar() > 0) {
        details.append("⚡ Напряжение звезда: ").append(motor.getVoltageStar()).append(" В\n");
      }
      if (motor.getCurrentDelta() > 0) {
        details.append("⚡ Ток треугольник: ").append(motor.getCurrentDelta()).append(" А\n");
      }
      if (motor.getVoltageDelta() > 0) {
        details.append("⚡ Напряжение треугольник: ").append(motor.getVoltageDelta()).append(" В\n");
      }
      if (motor.getRotorCurrent() > 0) {
        details.append("⚡ Ток ротора: ").append(motor.getRotorCurrent()).append(" А\n");
      }
      if (motor.getRotorVoltage() > 0) {
        details.append("⚡ Напряжение ротора: ").append(motor.getRotorVoltage()).append(" В\n");
      }
    } else {
      // Асинхронный двигатель
      if (motor.getConnectionType() != null && !motor.getConnectionType().isEmpty()) {
        details.append("⚡ Подключение: ").append(motor.getConnectionType()).append("\n");
      }
      if (motor.getCurrentStar() > 0) {
        details.append("⚡ Ток звезда: ").append(motor.getCurrentStar()).append(" А\n");
      }
      if (motor.getVoltageStar() > 0) {
        details.append("⚡ Напряжение звезда: ").append(motor.getVoltageStar()).append(" В\n");
      }
      if (motor.getCurrentDelta() > 0) {
        details.append("⚡ Ток треугольник: ").append(motor.getCurrentDelta()).append(" А\n");
      }
      if (motor.getVoltageDelta() > 0) {
        details.append("⚡ Напряжение треугольник: ").append(motor.getVoltageDelta()).append(" В\n");
      }
    }

    if (motor.getPhotoPaths() != null && !motor.getPhotoPaths().isEmpty()) {
      details.append("\n📸 Фото: ").append(motor.getPhotoPaths().size()).append(" шт.");
    }

    new AlertDialog.Builder(this).setTitle("📄 Детали двигателя").setMessage(details.toString())
        .setPositiveButton("Закрыть", null)
        .setNeutralButton("Редактировать", (dialog, which) -> openMotorEditor(motor)).show();
  }

  private void confirmDeleteMotor(ElectricMotor motor) {
    new AlertDialog.Builder(this).setTitle("Удаление двигателя")
        .setMessage("Удалить двигатель \"" + motor.getBrand() + "\"?")
        .setPositiveButton("Удалить", (dialog, which) -> {
          boolean deleted = storageManager.deleteMotor(motor.getId());
          if (deleted) {
            Toast.makeText(this, "✅ Двигатель удалён", Toast.LENGTH_SHORT).show();
            loadMotors();
          } else {
            Toast.makeText(this, "❌ Ошибка удаления", Toast.LENGTH_SHORT).show();
          }
        }).setNegativeButton("Отмена", null).show();
  }

  private void confirmDeleteAll() {
    if (motors.isEmpty()) {
      Toast.makeText(this, "Нет двигателей для удаления", Toast.LENGTH_SHORT).show();
      return;
    }

    new AlertDialog.Builder(this).setTitle("Удаление всех двигателей")
        .setMessage("Удалить все " + motors.size() + " двигателей?")
        .setPositiveButton("Удалить все", (dialog, which) -> {
          int deleted = 0;
          for (ElectricMotor motor : motors) {
            if (storageManager.deleteMotor(motor.getId())) {
              deleted++;
            }
          }
          Toast.makeText(this, "Удалено: " + deleted + " из " + motors.size(), Toast.LENGTH_LONG)
              .show();
          loadMotors();
        }).setNegativeButton("Отмена", null).show();
  }

  @Override
  protected void onResume() {
    super.onResume();
    loadMotors();
  }

  @Override
  protected void onDestroy() {
    super.onDestroy();
    if (storageManager != null) {
      storageManager.close();
      storageManager = null;
    }
    if (logger != null) {
      logger.close();
      logger = null;
    }
    if (filterDialog != null && filterDialog.isShowing()) {
      filterDialog.dismiss();
    }
    dismissProgressDialog();
  }
}