package com.my.rnbarsic;

import android.Manifest;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class TechUnitEditorActivity extends AppCompatActivity {
    private static final String TAG = "TechUnitEditorActivity";
    private static final int REQUEST_CODE_PICK_PHOTOS = 1001;
    private static final int REQUEST_CODE_CAMERA = 1002;
    private static final int REQUEST_CODE_STORAGE = 1003;
    private static final int MAX_PHOTOS = 20;

    // Основные поля
    private EditText nameInput;
    private EditText locationInput;
    private Spinner operationModeSpinner;
    private EditText connectionPointInput;
    private EditText notesInput;
    
    // Передача крутящего момента
    private Spinner transmissionTypeSpinner;
    private Spinner couplingTypeSpinner;
    private Spinner pulleyTypeSpinner;
    private EditText innerDiameterInput;
    private EditText couplingOuterDiameterInput;
    private EditText couplingLengthInput;
    private EditText couplingBoltCountInput;
    private EditText couplingBoltDiameterInput;
    private EditText pulleyOuterDiameterInput;
    private EditText pulleyWidthInput;
    private EditText pulleyGroovesInput;
    private EditText pulleyGrooveAngleInput;
    private LinearLayout couplingTypeBlock;
    private LinearLayout pulleyTypeBlock;
    private LinearLayout couplingParamsBlock;
    private LinearLayout pulleyParamsBlock;
    
    // Параметры моторедуктора
    private LinearLayout reducerParamsBlock;
    private Spinner reducerConnectionTypeSpinner;
    private EditText reducerOutputShaftDiameterInput;
    private EditText reducerMountingDistanceInput;
    private EditText reducerMountingTypeInput;
    
    // Двигатели
    private RecyclerView motorRecyclerView;
    private MotorAssignmentAdapter motorAdapter;
    private List<TechUnit.MotorAssignment> motorAssignments = new ArrayList<>();
    
    // График ремонта
    private RecyclerView repairRecyclerView;
    private RepairRecordAdapter repairAdapter;
    private List<TechUnit.RepairRecord> repairRecords = new ArrayList<>();
    private Button addRepairRecordButton;
    
    // Фото
    private Button addSchemeButton;
    private RecyclerView schemeRecyclerView;
    private PhotoAdapter schemeAdapter;
    private List<String> schemePaths = new ArrayList<>();
    
    private Button addControlPanelButton;
    private RecyclerView controlPanelRecyclerView;
    private PhotoAdapter controlPanelAdapter;
    private List<String> controlPanelPaths = new ArrayList<>();
    
    private Button addPhotoButton;
    private RecyclerView photoRecyclerView;
    private PhotoAdapter photoAdapter;
    private List<String> photoPaths = new ArrayList<>();
    
    private Button saveButton;
    private Button deleteButton;
    
    private TechUnitStorageManager storageManager;
    private MotorStorageManager motorStorageManager;
    private ParserLogger logger;
    private TechUnit techUnit;
    private String techUnitId;
    private boolean isNewUnit = true;
    private String currentPhotoPath;

    private static final String[] OPERATION_MODES = {
        "Реверсивный",
        "Не реверсивный"
    };

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tech_unit_editor);

        try {
            logger = new ParserLogger(this, TAG);
            logger.log("TechUnitEditorActivity created");
        } catch (Exception e) {
            e.printStackTrace();
        }

        storageManager = new TechUnitStorageManager(this);
        motorStorageManager = new MotorStorageManager(this);

        initViews();
        setupSpinners();
        
        techUnitId = getIntent().getStringExtra("tech_unit_id");
        if (techUnitId != null && !techUnitId.isEmpty()) {
            loadTechUnit(techUnitId);
            isNewUnit = false;
        } else {
            techUnit = new TechUnit();
            isNewUnit = true;
        }

        setupListeners();
        updateUI();
    }

    private void initViews() {
        nameInput = findViewById(R.id.editorUnitName);
        locationInput = findViewById(R.id.editorUnitLocation);
        operationModeSpinner = findViewById(R.id.editorOperationMode);
        connectionPointInput = findViewById(R.id.editorConnectionPoint);
        notesInput = findViewById(R.id.editorNotes);
        
        // Передача крутящего момента
        transmissionTypeSpinner = findViewById(R.id.editorTransmissionType);
        couplingTypeSpinner = findViewById(R.id.editorCouplingType);
        pulleyTypeSpinner = findViewById(R.id.editorPulleyType);
        innerDiameterInput = findViewById(R.id.editorInnerDiameter);
        couplingOuterDiameterInput = findViewById(R.id.editorCouplingOuterDiameter);
        couplingLengthInput = findViewById(R.id.editorCouplingLength);
        couplingBoltCountInput = findViewById(R.id.editorCouplingBoltCount);
        couplingBoltDiameterInput = findViewById(R.id.editorCouplingBoltDiameter);
        pulleyOuterDiameterInput = findViewById(R.id.editorPulleyOuterDiameter);
        pulleyWidthInput = findViewById(R.id.editorPulleyWidth);
        pulleyGroovesInput = findViewById(R.id.editorPulleyGrooves);
        pulleyGrooveAngleInput = findViewById(R.id.editorPulleyGrooveAngle);
        couplingTypeBlock = findViewById(R.id.couplingTypeBlock);
        pulleyTypeBlock = findViewById(R.id.pulleyTypeBlock);
        couplingParamsBlock = findViewById(R.id.couplingParamsBlock);
        pulleyParamsBlock = findViewById(R.id.pulleyParamsBlock);
        
        // Параметры моторедуктора
        reducerParamsBlock = findViewById(R.id.reducerParamsBlock);
        reducerConnectionTypeSpinner = findViewById(R.id.editorReducerConnectionType);
        reducerOutputShaftDiameterInput = findViewById(R.id.editorReducerOutputShaftDiameter);
        reducerMountingDistanceInput = findViewById(R.id.editorReducerMountingDistance);
        reducerMountingTypeInput = findViewById(R.id.editorReducerMountingType);
        
        // Двигатели
        motorRecyclerView = findViewById(R.id.editorMotorRecyclerView);
        motorRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        motorAdapter = new MotorAssignmentAdapter(motorAssignments, this::onMotorClick, this::onMotorDelete);
        motorRecyclerView.setAdapter(motorAdapter);
        
        // График ремонта
        repairRecyclerView = findViewById(R.id.editorRepairRecyclerView);
        repairRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        repairAdapter = new RepairRecordAdapter(repairRecords, this::onRepairClick, this::onRepairDelete);
        repairRecyclerView.setAdapter(repairAdapter);
        addRepairRecordButton = findViewById(R.id.addRepairRecordButton);
        
        // Схемы
        schemeRecyclerView = findViewById(R.id.editorSchemeRecyclerView);
        schemeRecyclerView.setLayoutManager(new GridLayoutManager(this, 3));
        schemeAdapter = new PhotoAdapter(schemePaths, this::onSchemeClick, this::onSchemeDelete);
        schemeRecyclerView.setAdapter(schemeAdapter);
        addSchemeButton = findViewById(R.id.addSchemeButton);
        
        // Пульты
        controlPanelRecyclerView = findViewById(R.id.editorControlPanelRecyclerView);
        controlPanelRecyclerView.setLayoutManager(new GridLayoutManager(this, 3));
        controlPanelAdapter = new PhotoAdapter(controlPanelPaths, this::onControlPanelClick, this::onControlPanelDelete);
        controlPanelRecyclerView.setAdapter(controlPanelAdapter);
        addControlPanelButton = findViewById(R.id.addControlPanelButton);
        
        // Общие фото
        photoRecyclerView = findViewById(R.id.editorPhotoRecyclerView);
        photoRecyclerView.setLayoutManager(new GridLayoutManager(this, 3));
        photoAdapter = new PhotoAdapter(photoPaths, this::onPhotoClick, this::onPhotoDelete);
        photoRecyclerView.setAdapter(photoAdapter);
        addPhotoButton = findViewById(R.id.addPhotoButton);
        
        saveButton = findViewById(R.id.editorSaveButton);
        deleteButton = findViewById(R.id.editorDeleteButton);
    }

    private void setupSpinners() {
        // Режим работы
        ArrayAdapter<String> modeAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, OPERATION_MODES);
        modeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        operationModeSpinner.setAdapter(modeAdapter);

        // Тип передачи
        ArrayAdapter<String> transmissionAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, TechUnit.TRANSMISSION_TYPES);
        transmissionAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        transmissionTypeSpinner.setAdapter(transmissionAdapter);

        // Тип полумуфты
        ArrayAdapter<String> couplingAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, TechUnit.COUPLING_TYPES);
        couplingAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        couplingTypeSpinner.setAdapter(couplingAdapter);

        // Тип шкива
        ArrayAdapter<String> pulleyAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, TechUnit.PULLEY_TYPES);
        pulleyAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        pulleyTypeSpinner.setAdapter(pulleyAdapter);

        // Тип соединения для моторедуктора
        ArrayAdapter<String> reducerConnectionAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, TechUnit.REDUCER_CONNECTION_TYPES);
        reducerConnectionAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        reducerConnectionTypeSpinner.setAdapter(reducerConnectionAdapter);
    }

    private void loadTechUnit(String id) {
        techUnit = storageManager.getTechUnitById(id);
        if (techUnit != null) {
            motorAssignments.clear();
            if (techUnit.getMotorAssignments() != null) {
                motorAssignments.addAll(techUnit.getMotorAssignments());
            }
            repairRecords.clear();
            if (techUnit.getRepairRecords() != null) {
                repairRecords.addAll(techUnit.getRepairRecords());
            }
            schemePaths.clear();
            if (techUnit.getElectricalSchemes() != null) {
                schemePaths.addAll(techUnit.getElectricalSchemes());
            }
            controlPanelPaths.clear();
            if (techUnit.getControlPanels() != null) {
                controlPanelPaths.addAll(techUnit.getControlPanels());
            }
            photoPaths.clear();
            if (techUnit.getPhotos() != null) {
                photoPaths.addAll(techUnit.getPhotos());
            }
            updateUI();
            if (logger != null) logger.log("Loaded tech unit: " + techUnit.getName());
        } else {
            Toast.makeText(this, "Технологическая единица не найдена", Toast.LENGTH_SHORT).show();
            finish();
        }
    }

    private void setupListeners() {
        saveButton.setOnClickListener(v -> saveTechUnit());
        deleteButton.setOnClickListener(v -> confirmDelete());
        
        // Передача крутящего момента
        transmissionTypeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                updateTransmissionVisibility(position);
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        // Добавление двигателя
        Button addMotorButton = findViewById(R.id.addMotorButton);
        addMotorButton.setOnClickListener(v -> selectMotorFromList());

        // График ремонта
        addRepairRecordButton.setOnClickListener(v -> showAddRepairDialog());

        // Фото
        addSchemeButton.setOnClickListener(v -> showPhotoSourceDialog("схема"));
        addControlPanelButton.setOnClickListener(v -> showPhotoSourceDialog("пульт"));
        addPhotoButton.setOnClickListener(v -> showPhotoSourceDialog("фото"));
    }

    private void updateTransmissionVisibility(int position) {
        String selected = TechUnit.TRANSMISSION_TYPES[position];
        
        couplingTypeBlock.setVisibility(View.GONE);
        pulleyTypeBlock.setVisibility(View.GONE);
        couplingParamsBlock.setVisibility(View.GONE);
        pulleyParamsBlock.setVisibility(View.GONE);
        reducerParamsBlock.setVisibility(View.GONE);
        
        if (selected.equals("Полумуфта")) {
            couplingTypeBlock.setVisibility(View.VISIBLE);
            couplingParamsBlock.setVisibility(View.VISIBLE);
        } else if (selected.equals("Шкив")) {
            pulleyTypeBlock.setVisibility(View.VISIBLE);
            pulleyParamsBlock.setVisibility(View.VISIBLE);
        } else if (selected.equals("Моторедуктор")) {
            reducerParamsBlock.setVisibility(View.VISIBLE);
        }
    }

    private void selectMotorFromList() {
        List<ElectricMotor> motors = motorStorageManager.getAllMotors();
        if (motors.isEmpty()) {
            Toast.makeText(this, "Нет сохранённых двигателей. Сначала создайте двигатель.", Toast.LENGTH_LONG).show();
            return;
        }

        String[] motorNames = new String[motors.size()];
        for (int i = 0; i < motors.size(); i++) {
            ElectricMotor motor = motors.get(i);
            motorNames[i] = motor.getBrand() + " | " + motor.getPower() + " кВт | " + motor.getRpm() + " об/мин";
        }

        new AlertDialog.Builder(this)
                .setTitle("Выберите двигатель")
                .setItems(motorNames, (dialog, which) -> {
                    ElectricMotor selected = motors.get(which);
                    showPurposeDialog(selected);
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showPurposeDialog(ElectricMotor motor) {
        final EditText input = new EditText(this);
        input.setHint("Введите назначение двигателя");
        input.setTextColor(getColor(android.R.color.white));
        input.setHintTextColor(getColor(android.R.color.darker_gray));

        new AlertDialog.Builder(this)
                .setTitle("Назначение двигателя\n" + motor.getBrand())
                .setView(input)
                .setPositiveButton("Добавить", (dialog, which) -> {
                    String purpose = input.getText().toString().trim();
                    if (purpose.isEmpty()) {
                        purpose = "Не указано";
                    }
                    TechUnit.MotorAssignment assignment = new TechUnit.MotorAssignment(
                            motor.getId(),
                            motor.getBrand(),
                            motor.getPower(),
                            motor.getRpm(),
                            purpose
                    );
                    motorAssignments.add(assignment);
                    motorAdapter.updateData(motorAssignments);
                    Toast.makeText(this, "✅ Двигатель добавлен", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void onMotorClick(int position) {
        if (position < motorAssignments.size()) {
            TechUnit.MotorAssignment assignment = motorAssignments.get(position);
            String info = "🏷️ Марка: " + assignment.getMotorBrand() + "\n" +
                         "⚡ Мощность: " + assignment.getMotorPower() + " кВт\n" +
                         "🔄 Обороты: " + assignment.getMotorRpm() + " об/мин\n" +
                         "📋 Назначение: " + assignment.getPurpose();
            
            new AlertDialog.Builder(this)
                    .setTitle("Информация о двигателе")
                    .setMessage(info)
                    .setPositiveButton("Открыть двигатель", (dialog, which) -> {
                        Intent intent = new Intent(this, MotorEditorActivity.class);
                        intent.putExtra("motor_id", assignment.getMotorId());
                        startActivity(intent);
                    })
                    .setNeutralButton("Закрыть", null)
                    .show();
        }
    }

    private void onMotorDelete(int position) {
        if (position < motorAssignments.size()) {
            TechUnit.MotorAssignment assignment = motorAssignments.get(position);
            new AlertDialog.Builder(this)
                    .setTitle("Удаление двигателя")
                    .setMessage("Удалить двигатель \"" + assignment.getMotorBrand() + "\" из технологической единицы?")
                    .setPositiveButton("Удалить", (dialog, which) -> {
                        motorAssignments.remove(position);
                        motorAdapter.updateData(motorAssignments);
                        Toast.makeText(this, "Двигатель удалён", Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton("Отмена", null)
                    .show();
        }
    }

    // ==================== ГРАФИК РЕМОНТА ====================

    private void showAddRepairDialog() {
        if (motorAssignments.isEmpty()) {
            Toast.makeText(this, "Сначала добавьте двигатели в технологическую единицу", Toast.LENGTH_LONG).show();
            return;
        }

        View dialogView = getLayoutInflater().inflate(R.layout.dialog_add_repair, null);
        
        Spinner motorSpinner = dialogView.findViewById(R.id.repairMotorSpinner);
        Spinner repairTypeSpinner = dialogView.findViewById(R.id.repairTypeSpinner);
        TextView dateText = dialogView.findViewById(R.id.repairDateText);
        EditText descriptionInput = dialogView.findViewById(R.id.repairDescriptionInput);
        Button dateButton = dialogView.findViewById(R.id.repairDateButton);

        // Заполняем список двигателей
        String[] motorNames = new String[motorAssignments.size()];
        for (int i = 0; i < motorAssignments.size(); i++) {
            motorNames[i] = motorAssignments.get(i).getMotorBrand() + " (" + 
                           motorAssignments.get(i).getPurpose() + ")";
        }
        ArrayAdapter<String> motorAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, motorNames);
        motorAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        motorSpinner.setAdapter(motorAdapter);

        // Типы ремонта
        String[] repairTypes = {
            "ТО - техническое обслуживание",
            "ТР - текущий ремонт",
            "СР - средний ремонт",
            "КР - капитальный ремонт",
            "Диагностика",
            "Замена подшипников",
            "Замена обмотки",
            "Профилактика"
        };
        ArrayAdapter<String> typeAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, repairTypes);
        typeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        repairTypeSpinner.setAdapter(typeAdapter);

        final Calendar calendar = Calendar.getInstance();
        final long[] selectedDate = {System.currentTimeMillis()};
        dateText.setText(new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(new Date()));

        dateButton.setOnClickListener(v -> {
            DatePickerDialog datePicker = new DatePickerDialog(this,
                (view, year, month, dayOfMonth) -> {
                    Calendar cal = Calendar.getInstance();
                    cal.set(year, month, dayOfMonth);
                    selectedDate[0] = cal.getTimeInMillis();
                    dateText.setText(new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(cal.getTime()));
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH));
            datePicker.show();
        });

        new AlertDialog.Builder(this)
                .setTitle("📊 Добавить запись о ремонте")
                .setView(dialogView)
                .setPositiveButton("Сохранить", (dialog, which) -> {
                    int motorIndex = motorSpinner.getSelectedItemPosition();
                    if (motorIndex < 0 || motorIndex >= motorAssignments.size()) {
                        Toast.makeText(this, "Выберите двигатель", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    
                    TechUnit.MotorAssignment motor = motorAssignments.get(motorIndex);
                    String repairType = repairTypeSpinner.getSelectedItem().toString();
                    String description = descriptionInput.getText().toString().trim();
                    if (description.isEmpty()) {
                        description = "Работы выполнены";
                    }

                    TechUnit.RepairRecord record = new TechUnit.RepairRecord(
                            motor.getMotorId(),
                            motor.getMotorBrand(),
                            selectedDate[0],
                            description,
                            repairType
                    );
                    
                    repairRecords.add(record);
                    repairAdapter.updateData(repairRecords);
                    Toast.makeText(this, "✅ Запись добавлена", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void onRepairClick(int position) {
        if (position < repairRecords.size()) {
            TechUnit.RepairRecord record = repairRecords.get(position);
            String info = "🏷️ Двигатель: " + record.getMotorBrand() + "\n" +
                         "📅 Дата: " + record.getDisplayDate() + "\n" +
                         "📋 Тип: " + record.getRepairType() + "\n" +
                         "📝 Описание: " + record.getWorkDescription();
            
            new AlertDialog.Builder(this)
                    .setTitle("📊 Запись о ремонте")
                    .setMessage(info)
                    .setPositiveButton("Закрыть", null)
                    .show();
        }
    }

    private void onRepairDelete(int position) {
        if (position < repairRecords.size()) {
            new AlertDialog.Builder(this)
                    .setTitle("Удаление записи")
                    .setMessage("Удалить запись о ремонте?")
                    .setPositiveButton("Удалить", (dialog, which) -> {
                        repairRecords.remove(position);
                        repairAdapter.updateData(repairRecords);
                        Toast.makeText(this, "Запись удалена", Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton("Отмена", null)
                    .show();
        }
    }

    // ==================== ФОТО ====================

    private void showPhotoSourceDialog(final String type) {
        String[] options = {
                "📸 Камера",
                "📁 Галерея / Файлы",
                "📂 Внутреннее хранилище приложения"
        };

        new AlertDialog.Builder(this)
                .setTitle("Выберите источник фото для " + type)
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        checkPermissionsAndOpenCamera(type);
                    } else if (which == 1) {
                        openGallery(type);
                    } else {
                        openInternalStoragePicker(type);
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void checkPermissionsAndOpenCamera(final String type) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) 
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.CAMERA},
                    REQUEST_CODE_CAMERA);
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES) 
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.READ_MEDIA_IMAGES},
                        REQUEST_CODE_STORAGE);
                return;
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) 
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.READ_EXTERNAL_STORAGE},
                        REQUEST_CODE_STORAGE);
                return;
            }
        }

        openCamera(type);
    }

    private void openCamera(final String type) {
        try {
            Intent takePictureIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            if (takePictureIntent.resolveActivity(getPackageManager()) != null) {
                File photoFile = createImageFile();
                if (photoFile != null) {
                    currentPhotoPath = photoFile.getAbsolutePath();
                    Uri photoUri = FileProvider.getUriForFile(this,
                            "com.my.rnbarsic.fileprovider", photoFile);
                    takePictureIntent.putExtra(MediaStore.EXTRA_OUTPUT, photoUri);
                    startActivityForResult(takePictureIntent, REQUEST_CODE_CAMERA);
                    getIntent().putExtra("photo_type", type);
                }
            } else {
                Toast.makeText(this, "Камера не доступна", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            logger.logError("Error opening camera", e);
            Toast.makeText(this, "Ошибка открытия камеры: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private File createImageFile() throws IOException {
        String timeStamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
        String imageFileName = "JPEG_" + timeStamp + "_";
        File storageDir = getExternalFilesDir(Environment.DIRECTORY_PICTURES);
        if (storageDir == null || !storageDir.exists()) {
            storageDir = getFilesDir();
        }
        return File.createTempFile(imageFileName, ".jpg", storageDir);
    }

    private void openGallery(final String type) {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("image/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(Intent.createChooser(intent, "Выберите фото"), REQUEST_CODE_PICK_PHOTOS);
        getIntent().putExtra("photo_type", type);
    }

    private void openInternalStoragePicker(final String type) {
        Intent intent = new Intent(this, MAS_FileExplorer.class);
        startActivityForResult(intent, REQUEST_CODE_STORAGE);
        getIntent().putExtra("photo_type", type);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        
        String photoType = getIntent().getStringExtra("photo_type");
        if (photoType == null) photoType = "фото";
        
        if (requestCode == REQUEST_CODE_CAMERA && resultCode == RESULT_OK) {
            if (currentPhotoPath != null) {
                File photoFile = new File(currentPhotoPath);
                if (photoFile.exists()) {
                    savePhotoToType(photoFile, photoType);
                }
            }
            return;
        }

        if (requestCode == REQUEST_CODE_PICK_PHOTOS && resultCode == RESULT_OK && data != null) {
            List<Uri> uris = new ArrayList<>();
            
            if (data.getData() != null) {
                uris.add(data.getData());
            } else if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                    uris.add(data.getClipData().getItemAt(i).getUri());
                }
            }
            
            if (!uris.isEmpty()) {
                savePhotosToType(uris, photoType);
            }
            return;
        }

        if (requestCode == REQUEST_CODE_STORAGE && resultCode == RESULT_OK && data != null) {
            String selectedPath = data.getStringExtra("selected_file_path");
            if (selectedPath != null) {
                File selectedFile = new File(selectedPath);
                if (selectedFile.exists() && selectedFile.isFile()) {
                    String mimeType = getMimeType(selectedFile.getName());
                    if (mimeType != null && mimeType.startsWith("image/")) {
                        savePhotoToType(selectedFile, photoType);
                    } else {
                        Toast.makeText(this, "Выбранный файл не является изображением", Toast.LENGTH_SHORT).show();
                    }
                }
            }
        }
    }

    private void savePhotoToType(File sourceFile, String type) {
        try {
            File unitFolder = storageManager.getTechUnitFolder(techUnit.getId());
            if (!unitFolder.exists()) {
                unitFolder.mkdirs();
            }

            String fileName = type + "_" + System.currentTimeMillis() + ".jpg";
            File destFile = new File(unitFolder, fileName);

            try (FileInputStream fis = new FileInputStream(sourceFile);
                 FileOutputStream fos = new FileOutputStream(destFile)) {
                byte[] buffer = new byte[8192];
                int bytesRead;
                while ((bytesRead = fis.read(buffer)) != -1) {
                    fos.write(buffer, 0, bytesRead);
                }
                fos.flush();
            }

            addPhotoToType(destFile.getAbsolutePath(), type);
            if (currentPhotoPath != null) {
                new File(currentPhotoPath).delete();
                currentPhotoPath = null;
            }

        } catch (Exception e) {
            logger.logError("Error saving photo", e);
            Toast.makeText(this, "Ошибка сохранения фото: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void savePhotosToType(List<Uri> uris, String type) {
        File unitFolder = storageManager.getTechUnitFolder(techUnit.getId());
        if (!unitFolder.exists()) {
            unitFolder.mkdirs();
        }

        int saved = 0;
        for (Uri uri : uris) {
            try {
                String fileName = type + "_" + System.currentTimeMillis() + "_" + saved + ".jpg";
                File photoFile = new File(unitFolder, fileName);
                
                try (InputStream input = getContentResolver().openInputStream(uri);
                     FileOutputStream output = new FileOutputStream(photoFile)) {
                    byte[] buffer = new byte[8192];
                    int bytesRead;
                    while ((bytesRead = input.read(buffer)) != -1) {
                        output.write(buffer, 0, bytesRead);
                    }
                    output.flush();
                }
                
                addPhotoToType(photoFile.getAbsolutePath(), type);
                saved++;
            } catch (Exception e) {
                if (logger != null) logger.logError("Error saving photo", e);
            }
        }

        if (saved > 0) {
            Toast.makeText(this, "✅ Добавлено " + saved + " фото для " + type, Toast.LENGTH_SHORT).show();
            storageManager.saveTechUnit(techUnit);
        }
    }

    private void addPhotoToType(String path, String type) {
        switch (type) {
            case "схема":
                schemePaths.add(path);
                techUnit.addElectricalScheme(path);
                schemeAdapter.updatePhotos(schemePaths);
                break;
            case "пульт":
                controlPanelPaths.add(path);
                techUnit.addControlPanel(path);
                controlPanelAdapter.updatePhotos(controlPanelPaths);
                break;
            case "фото":
            default:
                photoPaths.add(path);
                techUnit.addPhoto(path);
                photoAdapter.updatePhotos(photoPaths);
                break;
        }
        updatePhotoUI();
    }

    private String getMimeType(String fileName) {
        String lower = fileName.toLowerCase();
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".bmp")) return "image/bmp";
        return "application/octet-stream";
    }

    private void updateUI() {
        if (techUnit == null) return;

        nameInput.setText(techUnit.getName() != null ? techUnit.getName() : "");
        locationInput.setText(techUnit.getLocation() != null ? techUnit.getLocation() : "");
        connectionPointInput.setText(techUnit.getConnectionPoint() != null ? techUnit.getConnectionPoint() : "");
        notesInput.setText(techUnit.getNotes() != null ? techUnit.getNotes() : "");

        if (techUnit.getOperationMode() != null) {
            for (int i = 0; i < OPERATION_MODES.length; i++) {
                if (OPERATION_MODES[i].equals(techUnit.getOperationMode())) {
                    operationModeSpinner.setSelection(i);
                    break;
                }
            }
        }

        // Передача крутящего момента
        if (techUnit.getTransmissionType() != null) {
            for (int i = 0; i < TechUnit.TRANSMISSION_TYPES.length; i++) {
                if (TechUnit.TRANSMISSION_TYPES[i].equals(techUnit.getTransmissionType())) {
                    transmissionTypeSpinner.setSelection(i);
                    updateTransmissionVisibility(i);
                    break;
                }
            }
        }

        if (techUnit.getCouplingType() != null) {
            for (int i = 0; i < TechUnit.COUPLING_TYPES.length; i++) {
                if (TechUnit.COUPLING_TYPES[i].equals(techUnit.getCouplingType())) {
                    couplingTypeSpinner.setSelection(i);
                    break;
                }
            }
        }

        if (techUnit.getPulleyType() != null) {
            for (int i = 0; i < TechUnit.PULLEY_TYPES.length; i++) {
                if (TechUnit.PULLEY_TYPES[i].equals(techUnit.getPulleyType())) {
                    pulleyTypeSpinner.setSelection(i);
                    break;
                }
            }
        }

        innerDiameterInput.setText(techUnit.getInnerDiameter() > 0 ? String.valueOf(techUnit.getInnerDiameter()) : "");
        couplingOuterDiameterInput.setText(techUnit.getCouplingOuterDiameter() > 0 ? String.valueOf(techUnit.getCouplingOuterDiameter()) : "");
        couplingLengthInput.setText(techUnit.getCouplingLength() > 0 ? String.valueOf(techUnit.getCouplingLength()) : "");
        couplingBoltCountInput.setText(techUnit.getCouplingBoltCount() > 0 ? String.valueOf(techUnit.getCouplingBoltCount()) : "");
        couplingBoltDiameterInput.setText(techUnit.getCouplingBoltDiameter() > 0 ? String.valueOf(techUnit.getCouplingBoltDiameter()) : "");
        pulleyOuterDiameterInput.setText(techUnit.getPulleyOuterDiameter() > 0 ? String.valueOf(techUnit.getPulleyOuterDiameter()) : "");
        pulleyWidthInput.setText(techUnit.getPulleyWidth() > 0 ? String.valueOf(techUnit.getPulleyWidth()) : "");
        pulleyGroovesInput.setText(techUnit.getPulleyGrooves() > 0 ? String.valueOf(techUnit.getPulleyGrooves()) : "");
        pulleyGrooveAngleInput.setText(techUnit.getPulleyGrooveAngle() > 0 ? String.valueOf(techUnit.getPulleyGrooveAngle()) : "");

        // Параметры моторедуктора
        if (techUnit.getReducerConnectionType() != null) {
            for (int i = 0; i < TechUnit.REDUCER_CONNECTION_TYPES.length; i++) {
                if (TechUnit.REDUCER_CONNECTION_TYPES[i].equals(techUnit.getReducerConnectionType())) {
                    reducerConnectionTypeSpinner.setSelection(i);
                    break;
                }
            }
        }
        reducerOutputShaftDiameterInput.setText(techUnit.getReducerOutputShaftDiameter() > 0 ? 
            String.valueOf(techUnit.getReducerOutputShaftDiameter()) : "");
        reducerMountingDistanceInput.setText(techUnit.getReducerMountingDistance() > 0 ? 
            String.valueOf(techUnit.getReducerMountingDistance()) : "");
        reducerMountingTypeInput.setText(techUnit.getReducerMountingType() != null ? 
            techUnit.getReducerMountingType() : "");

        motorAdapter.updateData(motorAssignments);
        repairAdapter.updateData(repairRecords);
        schemeAdapter.updatePhotos(schemePaths);
        controlPanelAdapter.updatePhotos(controlPanelPaths);
        photoAdapter.updatePhotos(photoPaths);

        deleteButton.setVisibility(isNewUnit ? View.GONE : View.VISIBLE);
        updatePhotoUI();
    }

    private void updatePhotoUI() {
        // Схемы
        findViewById(R.id.schemeContainer).setVisibility(schemePaths.isEmpty() ? View.GONE : View.VISIBLE);
        addSchemeButton.setText(schemePaths.size() >= MAX_PHOTOS ? 
                "📸 Максимум схем (" + MAX_PHOTOS + ")" : 
                "📸 Добавить схему (" + schemePaths.size() + "/" + MAX_PHOTOS + ")");
        addSchemeButton.setEnabled(schemePaths.size() < MAX_PHOTOS);

        // Пульты
        findViewById(R.id.controlPanelContainer).setVisibility(controlPanelPaths.isEmpty() ? View.GONE : View.VISIBLE);
        addControlPanelButton.setText(controlPanelPaths.size() >= MAX_PHOTOS ? 
                "📸 Максимум пультов (" + MAX_PHOTOS + ")" : 
                "📸 Добавить пульт (" + controlPanelPaths.size() + "/" + MAX_PHOTOS + ")");
        addControlPanelButton.setEnabled(controlPanelPaths.size() < MAX_PHOTOS);

        // Общие фото
        findViewById(R.id.photoContainer).setVisibility(photoPaths.isEmpty() ? View.GONE : View.VISIBLE);
        addPhotoButton.setText(photoPaths.size() >= MAX_PHOTOS ? 
                "📸 Максимум фото (" + MAX_PHOTOS + ")" : 
                "📸 Добавить фото (" + photoPaths.size() + "/" + MAX_PHOTOS + ")");
        addPhotoButton.setEnabled(photoPaths.size() < MAX_PHOTOS);
    }

    private void saveTechUnit() {
        String name = nameInput.getText().toString().trim();
        if (name.isEmpty()) {
            Toast.makeText(this, "Введите название", Toast.LENGTH_SHORT).show();
            nameInput.requestFocus();
            return;
        }

        String location = locationInput.getText().toString().trim();
        if (location.isEmpty()) {
            Toast.makeText(this, "Введите место расположения", Toast.LENGTH_SHORT).show();
            locationInput.requestFocus();
            return;
        }

        techUnit.setName(name);
        techUnit.setLocation(location);
        techUnit.setOperationMode(operationModeSpinner.getSelectedItem().toString());
        techUnit.setConnectionPoint(connectionPointInput.getText().toString().trim());
        techUnit.setNotes(notesInput.getText().toString().trim());
        
        // Передача крутящего момента
        techUnit.setTransmissionType(transmissionTypeSpinner.getSelectedItem().toString());
        techUnit.setCouplingType(couplingTypeSpinner.getSelectedItem().toString());
        techUnit.setPulleyType(pulleyTypeSpinner.getSelectedItem().toString());
        techUnit.setInnerDiameter(parseDouble(innerDiameterInput.getText().toString()));
        techUnit.setCouplingOuterDiameter(parseDouble(couplingOuterDiameterInput.getText().toString()));
        techUnit.setCouplingLength(parseDouble(couplingLengthInput.getText().toString()));
        techUnit.setCouplingBoltCount(parseInt(couplingBoltCountInput.getText().toString()));
        techUnit.setCouplingBoltDiameter(parseDouble(couplingBoltDiameterInput.getText().toString()));
        techUnit.setPulleyOuterDiameter(parseDouble(pulleyOuterDiameterInput.getText().toString()));
        techUnit.setPulleyWidth(parseDouble(pulleyWidthInput.getText().toString()));
        techUnit.setPulleyGrooves(parseInt(pulleyGroovesInput.getText().toString()));
        techUnit.setPulleyGrooveAngle(parseDouble(pulleyGrooveAngleInput.getText().toString()));
        
        // Параметры моторедуктора
        techUnit.setReducerConnectionType(reducerConnectionTypeSpinner.getSelectedItem().toString());
        techUnit.setReducerOutputShaftDiameter(parseDouble(reducerOutputShaftDiameterInput.getText().toString()));
        techUnit.setReducerMountingDistance(parseDouble(reducerMountingDistanceInput.getText().toString()));
        techUnit.setReducerMountingType(reducerMountingTypeInput.getText().toString().trim());
        
        techUnit.setMotorAssignments(motorAssignments);
        techUnit.setRepairRecords(repairRecords);
        techUnit.setElectricalSchemes(schemePaths);
        techUnit.setControlPanels(controlPanelPaths);
        techUnit.setPhotos(photoPaths);

        if (storageManager.saveTechUnit(techUnit)) {
            Toast.makeText(this, "✅ Технологическая единица сохранена", Toast.LENGTH_SHORT).show();
            if (logger != null) logger.log("Tech unit saved: " + techUnit.getName());
            finish();
        } else {
            Toast.makeText(this, "❌ Ошибка сохранения", Toast.LENGTH_SHORT).show();
        }
    }

    private double parseDouble(String value) {
        if (TextUtils.isEmpty(value)) return 0;
        try {
            return Double.parseDouble(value.replace(',', '.'));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private int parseInt(String value) {
        if (TextUtils.isEmpty(value)) return 0;
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this)
                .setTitle("Удаление")
                .setMessage("Удалить технологическую единицу \"" + techUnit.getName() + "\"?")
                .setPositiveButton("Удалить", (dialog, which) -> {
                    if (storageManager.deleteTechUnit(techUnit.getId())) {
                        Toast.makeText(this, "✅ Удалено", Toast.LENGTH_SHORT).show();
                        if (logger != null) logger.log("Tech unit deleted: " + techUnit.getName());
                        finish();
                    } else {
                        Toast.makeText(this, "❌ Ошибка удаления", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void onSchemeClick(int position) {
        openPhotoViewer(schemePaths, position);
    }

    private void onSchemeDelete(int position) {
        deletePhotoFromList(schemePaths, position, techUnit.getElectricalSchemes(), schemeAdapter, "схема");
    }

    private void onControlPanelClick(int position) {
        openPhotoViewer(controlPanelPaths, position);
    }

    private void onControlPanelDelete(int position) {
        deletePhotoFromList(controlPanelPaths, position, techUnit.getControlPanels(), controlPanelAdapter, "пульт");
    }

    private void onPhotoClick(int position) {
        openPhotoViewer(photoPaths, position);
    }

    private void onPhotoDelete(int position) {
        deletePhotoFromList(photoPaths, position, techUnit.getPhotos(), photoAdapter, "фото");
    }

    private void openPhotoViewer(List<String> paths, int position) {
        if (position >= 0 && position < paths.size()) {
            try {
                ArrayList<String> imagePaths = new ArrayList<>(paths);
                ImagePreviewActivity.start(this, imagePaths, position);
            } catch (Exception e) {
                try {
                    Intent intent = new Intent(Intent.ACTION_VIEW);
                    File file = new File(paths.get(position));
                    Uri uri = FileProvider.getUriForFile(this,
                            "com.my.rnbarsic.fileprovider", file);
                    intent.setDataAndType(uri, "image/*");
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(intent);
                } catch (Exception ex) {
                    Toast.makeText(this, "Не удалось открыть фото", Toast.LENGTH_SHORT).show();
                }
            }
        }
    }

    private void deletePhotoFromList(List<String> pathList, int position, 
                                     List<String> unitList, PhotoAdapter adapter, String type) {
        if (position >= 0 && position < pathList.size()) {
            new AlertDialog.Builder(this)
                    .setTitle("Удаление фото")
                    .setMessage("Удалить это фото?")
                    .setPositiveButton("Удалить", (dialog, which) -> {
                        String path = pathList.get(position);
                        File file = new File(path);
                        if (file.exists()) {
                            file.delete();
                        }
                        pathList.remove(position);
                        unitList.remove(position);
                        adapter.updatePhotos(pathList);
                        storageManager.saveTechUnit(techUnit);
                        updatePhotoUI();
                        Toast.makeText(this, "Фото удалено", Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton("Отмена", null)
                    .show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        
        if (requestCode == REQUEST_CODE_CAMERA) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                openCamera(getIntent().getStringExtra("photo_type"));
            } else {
                Toast.makeText(this, "Для использования камеры необходимо разрешение", Toast.LENGTH_LONG).show();
            }
            return;
        }

        if (requestCode == REQUEST_CODE_STORAGE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                openInternalStoragePicker(getIntent().getStringExtra("photo_type"));
            } else {
                Toast.makeText(this, "Необходимо разрешение для доступа к файлам", Toast.LENGTH_LONG).show();
            }
        }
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
    }

    // ==================== АДАПТЕР ДЛЯ ДВИГАТЕЛЕЙ ====================
    private static class MotorAssignmentAdapter extends RecyclerView.Adapter<MotorAssignmentAdapter.ViewHolder> {
        private List<TechUnit.MotorAssignment> assignments;
        private final OnMotorClickListener clickListener;
        private final OnMotorDeleteListener deleteListener;

        interface OnMotorClickListener {
            void onMotorClick(int position);
        }

        interface OnMotorDeleteListener {
            void onMotorDelete(int position);
        }

        MotorAssignmentAdapter(List<TechUnit.MotorAssignment> assignments, 
                               OnMotorClickListener clickListener,
                               OnMotorDeleteListener deleteListener) {
            this.assignments = assignments;
            this.clickListener = clickListener;
            this.deleteListener = deleteListener;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_motor_assignment, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            TechUnit.MotorAssignment assignment = assignments.get(position);
            holder.brandText.setText(assignment.getMotorBrand());
            holder.powerText.setText(assignment.getMotorPower() + " кВт");
            holder.rpmText.setText(assignment.getMotorRpm() + " об/мин");
            holder.purposeText.setText("📋 " + assignment.getPurpose());

            holder.itemView.setOnClickListener(v -> {
                if (clickListener != null) clickListener.onMotorClick(position);
            });

            holder.deleteButton.setOnClickListener(v -> {
                if (deleteListener != null) deleteListener.onMotorDelete(position);
            });
        }

        @Override
        public int getItemCount() {
            return assignments != null ? assignments.size() : 0;
        }

        void updateData(List<TechUnit.MotorAssignment> newAssignments) {
            this.assignments = newAssignments;
            notifyDataSetChanged();
        }

        static class ViewHolder extends RecyclerView.ViewHolder {
            TextView brandText, powerText, rpmText, purposeText;
            ImageView deleteButton;

            ViewHolder(@NonNull View itemView) {
                super(itemView);
                brandText = itemView.findViewById(R.id.assignmentMotorBrand);
                powerText = itemView.findViewById(R.id.assignmentMotorPower);
                rpmText = itemView.findViewById(R.id.assignmentMotorRpm);
                purposeText = itemView.findViewById(R.id.assignmentPurpose);
                deleteButton = itemView.findViewById(R.id.assignmentDeleteButton);
            }
        }
    }

    // ==================== АДАПТЕР ДЛЯ РЕМОНТА ====================
    private static class RepairRecordAdapter extends RecyclerView.Adapter<RepairRecordAdapter.ViewHolder> {
        private List<TechUnit.RepairRecord> records;
        private final OnRepairClickListener clickListener;
        private final OnRepairDeleteListener deleteListener;

        interface OnRepairClickListener {
            void onRepairClick(int position);
        }

        interface OnRepairDeleteListener {
            void onRepairDelete(int position);
        }

        RepairRecordAdapter(List<TechUnit.RepairRecord> records,
                            OnRepairClickListener clickListener,
                            OnRepairDeleteListener deleteListener) {
            this.records = records;
            this.clickListener = clickListener;
            this.deleteListener = deleteListener;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_repair_record, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            TechUnit.RepairRecord record = records.get(position);
            holder.motorBrandText.setText(record.getMotorBrand());
            holder.dateText.setText(record.getDisplayDate());
            holder.typeText.setText(record.getRepairType());
            holder.descriptionText.setText(record.getWorkDescription());

            holder.itemView.setOnClickListener(v -> {
                if (clickListener != null) clickListener.onRepairClick(position);
            });

            holder.deleteButton.setOnClickListener(v -> {
                if (deleteListener != null) deleteListener.onRepairDelete(position);
            });
        }

        @Override
        public int getItemCount() {
            return records != null ? records.size() : 0;
        }

        void updateData(List<TechUnit.RepairRecord> newRecords) {
            this.records = newRecords;
            notifyDataSetChanged();
        }

        static class ViewHolder extends RecyclerView.ViewHolder {
            TextView motorBrandText, dateText, typeText, descriptionText;
            ImageView deleteButton;

            ViewHolder(@NonNull View itemView) {
                super(itemView);
                motorBrandText = itemView.findViewById(R.id.repairMotorBrand);
                dateText = itemView.findViewById(R.id.repairDate);
                typeText = itemView.findViewById(R.id.repairType);
                descriptionText = itemView.findViewById(R.id.repairDescription);
                deleteButton = itemView.findViewById(R.id.repairDeleteButton);
            }
        }
    }

    // ==================== АДАПТЕР ДЛЯ ФОТО ====================
    private static class PhotoAdapter extends RecyclerView.Adapter<PhotoAdapter.PhotoViewHolder> {
        private List<String> photos;
        private final OnPhotoClickListener clickListener;
        private final OnPhotoDeleteListener deleteListener;

        interface OnPhotoClickListener {
            void onPhotoClick(int position);
        }

        interface OnPhotoDeleteListener {
            void onPhotoDelete(int position);
        }

        PhotoAdapter(List<String> photos, OnPhotoClickListener clickListener, 
                     OnPhotoDeleteListener deleteListener) {
            this.photos = photos;
            this.clickListener = clickListener;
            this.deleteListener = deleteListener;
        }

        @NonNull
        @Override
        public PhotoViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_motor_photo, parent, false);
            return new PhotoViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull PhotoViewHolder holder, int position) {
            String path = photos.get(position);
            File file = new File(path);
            if (file.exists()) {
                try {
                    android.graphics.Bitmap bitmap = android.graphics.BitmapFactory.decodeFile(path);
                    if (bitmap != null) {
                        holder.imageView.setImageBitmap(bitmap);
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
            
            holder.imageView.setOnClickListener(v -> {
                if (clickListener != null) clickListener.onPhotoClick(position);
            });
            
            holder.deleteButton.setOnClickListener(v -> {
                if (deleteListener != null) deleteListener.onPhotoDelete(position);
            });
        }

        @Override
        public int getItemCount() {
            return photos != null ? photos.size() : 0;
        }

        void updatePhotos(List<String> newPhotos) {
            this.photos = newPhotos;
            notifyDataSetChanged();
        }

        static class PhotoViewHolder extends RecyclerView.ViewHolder {
            ImageView imageView;
            ImageView deleteButton;

            PhotoViewHolder(@NonNull View itemView) {
                super(itemView);
                imageView = itemView.findViewById(R.id.photoImageView);
                deleteButton = itemView.findViewById(R.id.photoDeleteButton);
            }
        }
    }
}