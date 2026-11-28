package com.my.rnbarsic;

import android.Manifest;
import android.app.AlertDialog;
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
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MotorEditorActivity extends AppCompatActivity {
    private static final String TAG = "MotorEditorActivity";
    private static final int REQUEST_CODE_PICK_PHOTOS = 1001;
    private static final int REQUEST_CODE_CAMERA = 1002;
    private static final int REQUEST_CODE_STORAGE = 1003;
    private static final int MAX_PHOTOS = 10;

    private EditText brandInput;
    private EditText powerInput;
    private Spinner rpmSpinner;
    private Spinner typeSpinner;
    private EditText efficiencyInput;
    private EditText powerFactorInput;
    private Spinner connectionSpinner;
    private EditText currentStarInput;
    private EditText voltageStarInput;
    private EditText currentDeltaInput;
    private EditText voltageDeltaInput;
    private Spinner ipSpinner;
    private EditText weightInput;
    private Spinner mountingSpinner;
    private EditText bearingFrontInput;
    private EditText bearingRearInput;
    private EditText shaftDiameterInput;
    private EditText shaftLengthInput;
    private EditText mountingHoleDistanceInput;
    private EditText mountingHoleWidthInput;
    private EditText mountingHoleLengthInput;
    private EditText flangeDiameterInput;
    private EditText centerHeightInput;
    private Button saveButton;
    private Button deleteButton;
    private Button addPhotosButton;
    private RecyclerView photosRecyclerView;
    private LinearLayout photosContainer;

    // НОВЫЕ ПОЛЯ
    private Spinner operationModeSpinner;
    private Spinner climateTypeSpinner;
    private Spinner bearingTypeSpinner;
    private EditText mountingHoleDiameterInput;
    private EditText keywayWidthInput;
    private EditText keywayDepthInput;
    private EditText rotorCurrentInput;       // Для синхронных
    private Spinner excitationTypeSpinner;    // Для DC
    private EditText armatureCurrentInput;    // Для DC
    private EditText excitationCurrentInput;  // Для DC
    private EditText armatureVoltageInput;    // Для DC
    private EditText excitationVoltageInput;  // Для DC
    private EditText rotorVoltageInput;  // Напряжение ротора для синхронных
    
    private MotorStorageManager storageManager;
    private ParserLogger logger;
    private ElectricMotor motor;
    private String motorId;
    private PhotoAdapter photoAdapter;
    private List<String> photoPaths = new ArrayList<>();
    private boolean isNewMotor = true;
    private DecimalFormat df = new DecimalFormat("#.##");
    private String currentPhotoPath;

    private static final String[] MOTOR_TYPES = {
        "Асинхронный трёхфазный",
        "Асинхронный однофазный",
        "Синхронный трёхфазный",
        "Синхронный однофазный",
        "Двигатель постоянного тока"
    };

    private static final String[] CONNECTION_TYPES = {
        "Звезда", "Треугольник", "Звезда/Треугольник"
    };

    private static final String[] MOUNTING_TYPES = {
        "IM1001 (на лапах)",
        "IM2001 (с фланцем)",
        "IM3001 (комбинированный)",
        "IM3011 (вертикальный)"
    };

    private static final String[] IP_TYPES = {
        "IP20", "IP21", "IP22", "IP23",
        "IP44", "IP54", "IP55", "IP56",
        "IP65", "IP66", "IP67", "IP68"
    };

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        
        try {
            setContentView(R.layout.activity_motor_editor);
            Toast.makeText(this, "Разметка загружена", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Ошибка загрузки разметки: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        try {
            logger = new ParserLogger(this, TAG);
            logger.log("MotorEditorActivity created");
        } catch (Exception e) {
            e.printStackTrace();
        }

        try {
            storageManager = new MotorStorageManager(this);
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Ошибка инициализации хранилища", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        initViews();
        setupSpinners();
        
        motorId = getIntent().getStringExtra("motor_id");
        if (motorId != null && !motorId.isEmpty()) {
            loadMotor(motorId);
            isNewMotor = false;
        } else {
            motor = new ElectricMotor();
            isNewMotor = true;
        }

        setupListeners();
        updateUI();
    }

    private void initViews() {
        try {
            brandInput = findViewById(R.id.editorBrand);
            powerInput = findViewById(R.id.editorPower);
            rpmSpinner = findViewById(R.id.editorRpmSpinner);
            typeSpinner = findViewById(R.id.editorMotorType);
            efficiencyInput = findViewById(R.id.editorEfficiency);
            powerFactorInput = findViewById(R.id.editorPowerFactor);
            connectionSpinner = findViewById(R.id.editorConnection);
            currentStarInput = findViewById(R.id.editorCurrentStar);
            voltageStarInput = findViewById(R.id.editorVoltageStar);
            currentDeltaInput = findViewById(R.id.editorCurrentDelta);
            voltageDeltaInput = findViewById(R.id.editorVoltageDelta);
            ipSpinner = findViewById(R.id.editorIpSpinner);
            weightInput = findViewById(R.id.editorWeight);
            mountingSpinner = findViewById(R.id.editorMounting);
            bearingFrontInput = findViewById(R.id.editorBearingFront);
            bearingRearInput = findViewById(R.id.editorBearingRear);
            shaftDiameterInput = findViewById(R.id.editorShaftDiameter);
            shaftLengthInput = findViewById(R.id.editorShaftLength);
            mountingHoleDistanceInput = findViewById(R.id.editorMountingHoleDistance);
            mountingHoleWidthInput = findViewById(R.id.editorMountingHoleWidth);
            mountingHoleLengthInput = findViewById(R.id.editorMountingHoleLength);
            flangeDiameterInput = findViewById(R.id.editorFlangeDiameter);
            centerHeightInput = findViewById(R.id.editorCenterHeight);
            saveButton = findViewById(R.id.editorSaveButton);
            deleteButton = findViewById(R.id.editorDeleteButton);
            addPhotosButton = findViewById(R.id.editorAddPhotos);
            photosRecyclerView = findViewById(R.id.editorPhotosRecyclerView);
            photosContainer = findViewById(R.id.editorPhotosContainer);

            // НОВЫЕ ПОЛЯ
            operationModeSpinner = findViewById(R.id.editorOperationMode);
            climateTypeSpinner = findViewById(R.id.editorClimateType);
            bearingTypeSpinner = findViewById(R.id.editorBearingType);
            mountingHoleDiameterInput = findViewById(R.id.editorMountingHoleDiameter);
            keywayWidthInput = findViewById(R.id.editorKeywayWidth);
            keywayDepthInput = findViewById(R.id.editorKeywayDepth);
            rotorCurrentInput = findViewById(R.id.editorRotorCurrent);
            excitationTypeSpinner = findViewById(R.id.editorExcitationType);
            armatureCurrentInput = findViewById(R.id.editorArmatureCurrent);
            excitationCurrentInput = findViewById(R.id.editorExcitationCurrent);
            armatureVoltageInput = findViewById(R.id.editorArmatureVoltage);
            excitationVoltageInput = findViewById(R.id.editorExcitationVoltage);
            rotorVoltageInput = findViewById(R.id.editorRotorVoltage);
            
            if (photosRecyclerView != null) {
                photosRecyclerView.setLayoutManager(new GridLayoutManager(this, 3));
                photoAdapter = new PhotoAdapter(photoPaths, this::onPhotoClick, this::onPhotoDelete);
                photosRecyclerView.setAdapter(photoAdapter);
            }
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Ошибка инициализации views: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void setupSpinners() {
        try {
            ArrayAdapter<String> typeAdapter = new ArrayAdapter<>(
                    this, android.R.layout.simple_spinner_item, MOTOR_TYPES);
            typeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            if (typeSpinner != null) typeSpinner.setAdapter(typeAdapter);

            ArrayAdapter<String> connectionAdapter = new ArrayAdapter<>(
                    this, android.R.layout.simple_spinner_item, CONNECTION_TYPES);
            connectionAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            if (connectionSpinner != null) connectionSpinner.setAdapter(connectionAdapter);

            // Настройка спиннера для оборотов
            String[] rpmStrings = new String[ElectricMotor.STANDARD_RPM.length];
            for (int i = 0; i < ElectricMotor.STANDARD_RPM.length; i++) {
                rpmStrings[i] = String.valueOf(ElectricMotor.STANDARD_RPM[i]);
            }
            ArrayAdapter<String> rpmAdapter = new ArrayAdapter<>(
                    this, android.R.layout.simple_spinner_item, rpmStrings);
            rpmAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            if (rpmSpinner != null) rpmSpinner.setAdapter(rpmAdapter);

            // Настройка спиннера для IP
            ArrayAdapter<String> ipAdapter = new ArrayAdapter<>(
                    this, android.R.layout.simple_spinner_item, IP_TYPES);
            ipAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            if (ipSpinner != null) ipSpinner.setAdapter(ipAdapter);

            ArrayAdapter<String> mountingAdapter = new ArrayAdapter<>(
                    this, android.R.layout.simple_spinner_item, MOUNTING_TYPES);
            mountingAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            if (mountingSpinner != null) mountingSpinner.setAdapter(mountingAdapter);

            // НОВЫЕ СПИННЕРЫ
            ArrayAdapter<String> operationModeAdapter = new ArrayAdapter<>(
                    this, android.R.layout.simple_spinner_item, ElectricMotor.OPERATION_MODES);
            operationModeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            if (operationModeSpinner != null) operationModeSpinner.setAdapter(operationModeAdapter);

            ArrayAdapter<String> climateAdapter = new ArrayAdapter<>(
                    this, android.R.layout.simple_spinner_item, ElectricMotor.CLIMATE_TYPES);
            climateAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            if (climateTypeSpinner != null) climateTypeSpinner.setAdapter(climateAdapter);

            ArrayAdapter<String> bearingTypeAdapter = new ArrayAdapter<>(
                    this, android.R.layout.simple_spinner_item, ElectricMotor.BEARING_TYPES);
            bearingTypeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            if (bearingTypeSpinner != null) bearingTypeSpinner.setAdapter(bearingTypeAdapter);

            ArrayAdapter<String> excitationAdapter = new ArrayAdapter<>(
                    this, android.R.layout.simple_spinner_item, ElectricMotor.EXCITATION_TYPES);
            excitationAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            if (excitationTypeSpinner != null) excitationTypeSpinner.setAdapter(excitationAdapter);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void loadMotor(String id) {
        try {
            motor = storageManager.getMotorById(id);
            if (motor != null) {
                photoPaths.clear();
                if (motor.getPhotoPaths() != null) {
                    photoPaths.addAll(motor.getPhotoPaths());
                }
                updateUI();
                if (logger != null) logger.log("Loaded motor: " + motor.getBrand());
            } else {
                Toast.makeText(this, "Двигатель не найден", Toast.LENGTH_SHORT).show();
                finish();
            }
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Ошибка загрузки двигателя", Toast.LENGTH_SHORT).show();
            finish();
        }
    }

    private void setupListeners() {
        if (saveButton != null) {
            saveButton.setOnClickListener(v -> saveMotor());
        }
        
        if (deleteButton != null) {
            deleteButton.setOnClickListener(v -> confirmDelete());
        }
        
        if (addPhotosButton != null) {
            addPhotosButton.setOnClickListener(v -> showPhotoSourceDialog());
        }

        if (mountingSpinner != null) {
            mountingSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    updateMountingFieldsVisibility(position);
                }
                @Override
                public void onNothingSelected(AdapterView<?> parent) {}
            });
        }

        // Обновление блоков при выборе типа двигателя
        if (typeSpinner != null) {
            typeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                    updateElectricalBlocks();
                }
                @Override
                public void onNothingSelected(AdapterView<?> parent) {}
            });
        }
    }

    private void updateElectricalBlocks() {
        String motorType = getSpinnerSelection(typeSpinner);
        View connectionBlock = findViewById(R.id.connectionBlock);
        View syncBlock = findViewById(R.id.syncBlock);
        View dcBlock = findViewById(R.id.dcBlock);
        View powerFactorBlock = findViewById(R.id.powerFactorBlock);
        
        if (motorType.contains("Синхронный")) {
            if (connectionBlock != null) connectionBlock.setVisibility(View.VISIBLE);
            if (syncBlock != null) syncBlock.setVisibility(View.VISIBLE);
            if (dcBlock != null) dcBlock.setVisibility(View.GONE);
            if (powerFactorBlock != null) powerFactorBlock.setVisibility(View.VISIBLE);
        } else if (motorType.equals("Двигатель постоянного тока")) {
            if (connectionBlock != null) connectionBlock.setVisibility(View.GONE);
            if (syncBlock != null) syncBlock.setVisibility(View.GONE);
            if (dcBlock != null) dcBlock.setVisibility(View.VISIBLE);
            if (powerFactorBlock != null) powerFactorBlock.setVisibility(View.GONE);
        } else {
            // Асинхронные
            if (connectionBlock != null) connectionBlock.setVisibility(View.VISIBLE);
            if (syncBlock != null) syncBlock.setVisibility(View.GONE);
            if (dcBlock != null) dcBlock.setVisibility(View.GONE);
            if (powerFactorBlock != null) powerFactorBlock.setVisibility(View.VISIBLE);
        }
    }

    private void updateMountingFieldsVisibility(int mountingPosition) {
        if (mountingPosition < 0 || mountingPosition >= MOUNTING_TYPES.length) return;
        
        String mounting = MOUNTING_TYPES[mountingPosition];
        
        boolean showFeet = mounting.contains("на лапах") || mounting.contains("комбинированный");
        View feetGroup = findViewById(R.id.editorFeetGroup);
        if (feetGroup != null) {
            feetGroup.setVisibility(showFeet ? View.VISIBLE : View.GONE);
        }
        
        boolean showFlange = mounting.contains("фланцем") || mounting.contains("комбинированный");
        View flangeGroup = findViewById(R.id.editorFlangeGroup);
        if (flangeGroup != null) {
            flangeGroup.setVisibility(showFlange ? View.VISIBLE : View.GONE);
        }
    }

    private void updateUI() {
        if (motor == null) return;

        try {
            if (brandInput != null) brandInput.setText(motor.getBrand() != null ? motor.getBrand() : "");
            if (powerInput != null) powerInput.setText(motor.getPower() > 0 ? df.format(motor.getPower()) : "");
            
            // Устанавливаем обороты в спиннер
            if (rpmSpinner != null) {
                String rpmStr = String.valueOf(motor.getRpm());
                for (int i = 0; i < ElectricMotor.STANDARD_RPM.length; i++) {
                    if (String.valueOf(ElectricMotor.STANDARD_RPM[i]).equals(rpmStr)) {
                        rpmSpinner.setSelection(i);
                        break;
                    }
                }
            }
            
            if (typeSpinner != null) setSpinnerSelection(typeSpinner, MOTOR_TYPES, motor.getMotorType());
            
            if (efficiencyInput != null) efficiencyInput.setText(motor.getEfficiency() > 0 ? df.format(motor.getEfficiency()) : "");
            if (powerFactorInput != null) powerFactorInput.setText(motor.getPowerFactor() > 0 ? df.format(motor.getPowerFactor()) : "");
            
            if (connectionSpinner != null) setSpinnerSelection(connectionSpinner, CONNECTION_TYPES, motor.getConnectionType());
            
            if (currentStarInput != null) currentStarInput.setText(motor.getCurrentStar() > 0 ? df.format(motor.getCurrentStar()) : "");
            if (voltageStarInput != null) voltageStarInput.setText(motor.getVoltageStar() > 0 ? df.format(motor.getVoltageStar()) : "");
            if (currentDeltaInput != null) currentDeltaInput.setText(motor.getCurrentDelta() > 0 ? df.format(motor.getCurrentDelta()) : "");
            if (voltageDeltaInput != null) voltageDeltaInput.setText(motor.getVoltageDelta() > 0 ? df.format(motor.getVoltageDelta()) : "");
            
            if (ipSpinner != null) setSpinnerSelection(ipSpinner, IP_TYPES, motor.getIpRating());
            
            if (weightInput != null) weightInput.setText(motor.getWeight() > 0 ? df.format(motor.getWeight()) : "");
            
            if (mountingSpinner != null) setSpinnerSelection(mountingSpinner, MOUNTING_TYPES, motor.getMountingType());
            
            if (bearingFrontInput != null) bearingFrontInput.setText(motor.getBearingFront() != null ? motor.getBearingFront() : "");
            if (bearingRearInput != null) bearingRearInput.setText(motor.getBearingRear() != null ? motor.getBearingRear() : "");
            if (shaftDiameterInput != null) shaftDiameterInput.setText(motor.getShaftDiameter() > 0 ? df.format(motor.getShaftDiameter()) : "");
            if (shaftLengthInput != null) shaftLengthInput.setText(motor.getShaftLength() > 0 ? df.format(motor.getShaftLength()) : "");
            if (mountingHoleDistanceInput != null) mountingHoleDistanceInput.setText(motor.getMountingHoleDistance() > 0 ? df.format(motor.getMountingHoleDistance()) : "");
            if (mountingHoleWidthInput != null) mountingHoleWidthInput.setText(motor.getMountingHoleWidth() > 0 ? df.format(motor.getMountingHoleWidth()) : "");
            if (mountingHoleLengthInput != null) mountingHoleLengthInput.setText(motor.getMountingHoleLength() > 0 ? df.format(motor.getMountingHoleLength()) : "");
            if (flangeDiameterInput != null) flangeDiameterInput.setText(motor.getFlangeDiameter() > 0 ? df.format(motor.getFlangeDiameter()) : "");
            if (centerHeightInput != null) centerHeightInput.setText(motor.getCenterHeight() > 0 ? df.format(motor.getCenterHeight()) : "");

            // НОВЫЕ ПОЛЯ
            if (operationModeSpinner != null) setSpinnerSelection(operationModeSpinner, ElectricMotor.OPERATION_MODES, motor.getOperationMode());
            if (climateTypeSpinner != null) setSpinnerSelection(climateTypeSpinner, ElectricMotor.CLIMATE_TYPES, motor.getClimateType());
            if (bearingTypeSpinner != null) setSpinnerSelection(bearingTypeSpinner, ElectricMotor.BEARING_TYPES, motor.getBearingType());
            if (mountingHoleDiameterInput != null) mountingHoleDiameterInput.setText(motor.getMountingHoleDiameter() > 0 ? df.format(motor.getMountingHoleDiameter()) : "");
            if (keywayWidthInput != null) keywayWidthInput.setText(motor.getKeywayWidth() > 0 ? df.format(motor.getKeywayWidth()) : "");
            if (keywayDepthInput != null) keywayDepthInput.setText(motor.getKeywayDepth() > 0 ? df.format(motor.getKeywayDepth()) : "");
            if (rotorCurrentInput != null) rotorCurrentInput.setText(motor.getRotorCurrent() > 0 ? df.format(motor.getRotorCurrent()) : "");
            if (excitationTypeSpinner != null) setSpinnerSelection(excitationTypeSpinner, ElectricMotor.EXCITATION_TYPES, motor.getExcitationType());
            if (armatureCurrentInput != null) armatureCurrentInput.setText(motor.getArmatureCurrent() > 0 ? df.format(motor.getArmatureCurrent()) : "");
            if (excitationCurrentInput != null) excitationCurrentInput.setText(motor.getExcitationCurrent() > 0 ? df.format(motor.getExcitationCurrent()) : "");
            if (armatureVoltageInput != null) armatureVoltageInput.setText(motor.getArmatureVoltage() > 0 ? df.format(motor.getArmatureVoltage()) : "");
            if (excitationVoltageInput != null) excitationVoltageInput.setText(motor.getExcitationVoltage() > 0 ? df.format(motor.getExcitationVoltage()) : "");

            if (deleteButton != null) deleteButton.setVisibility(isNewMotor ? View.GONE : View.VISIBLE);
            updatePhotoUI();
            if (rotorVoltageInput != null) rotorVoltageInput.setText(motor.getRotorVoltage() > 0 ? df.format(motor.getRotorVoltage()) : "");
            
            if (mountingSpinner != null) {
                int mountPos = mountingSpinner.getSelectedItemPosition();
                updateMountingFieldsVisibility(mountPos);
            }
            
            updateElectricalBlocks();
            
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void setSpinnerSelection(Spinner spinner, String[] items, String value) {
        if (spinner == null || items == null) return;
        if (TextUtils.isEmpty(value)) {
            spinner.setSelection(0);
            return;
        }
        for (int i = 0; i < items.length; i++) {
            if (items[i].equals(value)) {
                spinner.setSelection(i);
                return;
            }
        }
        spinner.setSelection(0);
    }

    private void updatePhotoUI() {
        if (photoAdapter != null) {
            photoAdapter.updatePhotos(photoPaths);
        }
        if (photosContainer != null) {
            photosContainer.setVisibility(photoPaths.isEmpty() ? View.GONE : View.VISIBLE);
        }
        if (addPhotosButton != null) {
            addPhotosButton.setText(photoPaths.size() >= MAX_PHOTOS ? 
                    "📸 Максимум фото (" + MAX_PHOTOS + ")" : 
                    "📸 Добавить фото (" + photoPaths.size() + "/" + MAX_PHOTOS + ")");
            addPhotosButton.setEnabled(photoPaths.size() < MAX_PHOTOS);
        }
    }

    private void showPhotoSourceDialog() {
        if (photoPaths.size() >= MAX_PHOTOS) {
            Toast.makeText(this, "Максимум " + MAX_PHOTOS + " фото", Toast.LENGTH_SHORT).show();
            return;
        }

        String[] options = {
                "📸 Камера",
                "📁 Галерея / Файлы",
                "📂 Внутреннее хранилище приложения"
        };

        new AlertDialog.Builder(this)
                .setTitle("Выберите источник фото")
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 0:
                            checkPermissionsAndOpenCamera();
                            break;
                        case 1:
                            openGallery();
                            break;
                        case 2:
                            openInternalStoragePicker();
                            break;
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void checkPermissionsAndOpenCamera() {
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

        openCamera();
    }

    private void openCamera() {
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

    private void openGallery() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("image/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(Intent.createChooser(intent, "Выберите фото"), REQUEST_CODE_PICK_PHOTOS);
    }

    private void openInternalStoragePicker() {
        Intent intent = new Intent(this, MAS_FileExplorer.class);
        startActivityForResult(intent, REQUEST_CODE_STORAGE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        
        if (requestCode == REQUEST_CODE_CAMERA && resultCode == RESULT_OK) {
            if (currentPhotoPath != null) {
                File photoFile = new File(currentPhotoPath);
                if (photoFile.exists()) {
                    savePhotoFromFile(photoFile);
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
                savePhotos(uris);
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
                        savePhotoFromFile(selectedFile);
                    } else {
                        Toast.makeText(this, "Выбранный файл не является изображением", Toast.LENGTH_SHORT).show();
                    }
                }
            }
        }
    }

    private void savePhotoFromFile(File sourceFile) {
        if (photoPaths.size() >= MAX_PHOTOS) {
            Toast.makeText(this, "Максимум " + MAX_PHOTOS + " фото", Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            File motorFolder = storageManager.getMotorFolder(motor.getId());
            if (!motorFolder.exists()) {
                motorFolder.mkdirs();
            }

            String fileName = "photo_" + System.currentTimeMillis() + ".jpg";
            File destFile = new File(motorFolder, fileName);

            try (FileInputStream fis = new FileInputStream(sourceFile);
                 FileOutputStream fos = new FileOutputStream(destFile)) {
                byte[] buffer = new byte[8192];
                int bytesRead;
                while ((bytesRead = fis.read(buffer)) != -1) {
                    fos.write(buffer, 0, bytesRead);
                }
                fos.flush();
            }

            photoPaths.add(destFile.getAbsolutePath());
            motor.setPhotoPaths(photoPaths);
            storageManager.saveMotor(motor);
            updatePhotoUI();
            Toast.makeText(this, "✅ Фото добавлено", Toast.LENGTH_SHORT).show();
            
            if (currentPhotoPath != null) {
                new File(currentPhotoPath).delete();
                currentPhotoPath = null;
            }

        } catch (Exception e) {
            logger.logError("Error saving photo", e);
            Toast.makeText(this, "Ошибка сохранения фото: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void savePhotos(List<Uri> uris) {
        if (uris.isEmpty()) return;
        
        int remaining = MAX_PHOTOS - photoPaths.size();
        if (uris.size() > remaining) {
            Toast.makeText(this, "Можно добавить только " + remaining + " фото", Toast.LENGTH_SHORT).show();
            uris = uris.subList(0, remaining);
        }

        File motorFolder = storageManager.getMotorFolder(motor.getId());
        if (!motorFolder.exists()) {
            motorFolder.mkdirs();
        }

        int saved = 0;
        for (Uri uri : uris) {
            try {
                String fileName = "photo_" + System.currentTimeMillis() + "_" + saved + ".jpg";
                File photoFile = new File(motorFolder, fileName);
                
                try (InputStream input = getContentResolver().openInputStream(uri);
                     FileOutputStream output = new FileOutputStream(photoFile)) {
                    byte[] buffer = new byte[8192];
                    int bytesRead;
                    while ((bytesRead = input.read(buffer)) != -1) {
                        output.write(buffer, 0, bytesRead);
                    }
                    output.flush();
                }
                
                photoPaths.add(photoFile.getAbsolutePath());
                saved++;
            } catch (Exception e) {
                if (logger != null) logger.logError("Error saving photo", e);
            }
        }

        if (saved > 0) {
            motor.setPhotoPaths(photoPaths);
            storageManager.saveMotor(motor);
            updatePhotoUI();
            Toast.makeText(this, "✅ Добавлено " + saved + " фото", Toast.LENGTH_SHORT).show();
            if (logger != null) logger.log("Added " + saved + " photos to motor: " + motor.getBrand());
        }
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

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        
        if (requestCode == REQUEST_CODE_CAMERA) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                openCamera();
            } else {
                Toast.makeText(this, "Для использования камеры необходимо разрешение", Toast.LENGTH_LONG).show();
            }
            return;
        }

        if (requestCode == REQUEST_CODE_STORAGE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                openInternalStoragePicker();
            } else {
                Toast.makeText(this, "Необходимо разрешение для доступа к файлам", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void saveMotor() {
        try {
            String brand = brandInput != null ? brandInput.getText().toString().trim() : "";
            if (brand.isEmpty()) {
                Toast.makeText(this, "Введите марку двигателя", Toast.LENGTH_SHORT).show();
                if (brandInput != null) brandInput.requestFocus();
                return;
            }

            double power = parseDouble(powerInput != null ? powerInput.getText().toString() : "");
            if (power <= 0) {
                Toast.makeText(this, "Введите мощность (кВт)", Toast.LENGTH_SHORT).show();
                if (powerInput != null) powerInput.requestFocus();
                return;
            }

            int rpm = 0;
            if (rpmSpinner != null && rpmSpinner.getSelectedItem() != null) {
                try {
                    rpm = Integer.parseInt(rpmSpinner.getSelectedItem().toString());
                } catch (NumberFormatException e) {
                    rpm = 0;
                }
            }
            if (rpm <= 0) {
                Toast.makeText(this, "Выберите обороты", Toast.LENGTH_SHORT).show();
                return;
            }

            motor.setBrand(brand);
            motor.setPower(power);
            motor.setRpm(rpm);
            motor.setMotorType(getSpinnerSelection(typeSpinner));
            motor.setEfficiency(parseDouble(efficiencyInput != null ? efficiencyInput.getText().toString() : ""));
            motor.setPowerFactor(parseDouble(powerFactorInput != null ? powerFactorInput.getText().toString() : ""));
            motor.setConnectionType(getSpinnerSelection(connectionSpinner));
            motor.setCurrentStar(parseDouble(currentStarInput != null ? currentStarInput.getText().toString() : ""));
            motor.setVoltageStar(parseDouble(voltageStarInput != null ? voltageStarInput.getText().toString() : ""));
            motor.setCurrentDelta(parseDouble(currentDeltaInput != null ? currentDeltaInput.getText().toString() : ""));
            motor.setVoltageDelta(parseDouble(voltageDeltaInput != null ? voltageDeltaInput.getText().toString() : ""));
            motor.setIpRating(getSpinnerSelection(ipSpinner));
            motor.setWeight(parseDouble(weightInput != null ? weightInput.getText().toString() : ""));
            motor.setMountingType(getSpinnerSelection(mountingSpinner));
            motor.setBearingFront(bearingFrontInput != null ? bearingFrontInput.getText().toString().trim() : "");
            motor.setBearingRear(bearingRearInput != null ? bearingRearInput.getText().toString().trim() : "");
            motor.setShaftDiameter(parseDouble(shaftDiameterInput != null ? shaftDiameterInput.getText().toString() : ""));
            motor.setShaftLength(parseDouble(shaftLengthInput != null ? shaftLengthInput.getText().toString() : ""));
            motor.setMountingHoleDistance(parseDouble(mountingHoleDistanceInput != null ? mountingHoleDistanceInput.getText().toString() : ""));
            motor.setMountingHoleWidth(parseDouble(mountingHoleWidthInput != null ? mountingHoleWidthInput.getText().toString() : ""));
            motor.setMountingHoleLength(parseDouble(mountingHoleLengthInput != null ? mountingHoleLengthInput.getText().toString() : ""));
            motor.setFlangeDiameter(parseDouble(flangeDiameterInput != null ? flangeDiameterInput.getText().toString() : ""));
            motor.setCenterHeight(parseDouble(centerHeightInput != null ? centerHeightInput.getText().toString() : ""));

            // НОВЫЕ ПОЛЯ
            motor.setOperationMode(getSpinnerSelection(operationModeSpinner));
            motor.setClimateType(getSpinnerSelection(climateTypeSpinner));
            motor.setBearingType(getSpinnerSelection(bearingTypeSpinner));
            motor.setMountingHoleDiameter(parseDouble(mountingHoleDiameterInput != null ? mountingHoleDiameterInput.getText().toString() : ""));
            motor.setKeywayWidth(parseDouble(keywayWidthInput != null ? keywayWidthInput.getText().toString() : ""));
            motor.setKeywayDepth(parseDouble(keywayDepthInput != null ? keywayDepthInput.getText().toString() : ""));
            motor.setRotorCurrent(parseDouble(rotorCurrentInput != null ? rotorCurrentInput.getText().toString() : ""));
            motor.setExcitationType(getSpinnerSelection(excitationTypeSpinner));
            motor.setArmatureCurrent(parseDouble(armatureCurrentInput != null ? armatureCurrentInput.getText().toString() : ""));
            motor.setExcitationCurrent(parseDouble(excitationCurrentInput != null ? excitationCurrentInput.getText().toString() : ""));
            motor.setArmatureVoltage(parseDouble(armatureVoltageInput != null ? armatureVoltageInput.getText().toString() : ""));
            motor.setExcitationVoltage(parseDouble(excitationVoltageInput != null ? excitationVoltageInput.getText().toString() : ""));
            motor.setRotorVoltage(parseDouble(rotorVoltageInput != null ? rotorVoltageInput.getText().toString() : ""));
            
            if (storageManager.saveMotor(motor)) {
                Toast.makeText(this, "✅ Двигатель сохранён", Toast.LENGTH_SHORT).show();
                if (logger != null) logger.log("Motor saved: " + motor.getBrand());
                finish();
            } else {
                Toast.makeText(this, "❌ Ошибка сохранения", Toast.LENGTH_SHORT).show();
                if (logger != null) logger.log("Error saving motor");
            }
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Ошибка сохранения: " + e.getMessage(), Toast.LENGTH_SHORT).show();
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

    private String getSpinnerSelection(Spinner spinner) {
        if (spinner == null) return "";
        Object selected = spinner.getSelectedItem();
        return selected != null ? selected.toString() : "";
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this)
                .setTitle("Удаление двигателя")
                .setMessage("Удалить двигатель \"" + motor.getBrand() + "\"?")
                .setPositiveButton("Удалить", (dialog, which) -> {
                    if (storageManager.deleteMotor(motor.getId())) {
                        Toast.makeText(this, "✅ Двигатель удалён", Toast.LENGTH_SHORT).show();
                        if (logger != null) logger.log("Motor deleted: " + motor.getBrand());
                        finish();
                    } else {
                        Toast.makeText(this, "❌ Ошибка удаления", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void onPhotoClick(int position) {
        if (position >= 0 && position < photoPaths.size()) {
            try {
                ArrayList<String> imagePaths = new ArrayList<>(photoPaths);
                ImagePreviewActivity.start(this, imagePaths, position);
            } catch (Exception e) {
                try {
                    Intent intent = new Intent(Intent.ACTION_VIEW);
                    File file = new File(photoPaths.get(position));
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

    private void onPhotoDelete(int position) {
        if (position >= 0 && position < photoPaths.size()) {
            new AlertDialog.Builder(this)
                    .setTitle("Удаление фото")
                    .setMessage("Удалить это фото?")
                    .setPositiveButton("Удалить", (dialog, which) -> {
                        String path = photoPaths.get(position);
                        File file = new File(path);
                        if (file.exists()) {
                            file.delete();
                        }
                        photoPaths.remove(position);
                        motor.setPhotoPaths(photoPaths);
                        storageManager.saveMotor(motor);
                        updatePhotoUI();
                        Toast.makeText(this, "Фото удалено", Toast.LENGTH_SHORT).show();
                        if (logger != null) logger.log("Photo deleted from motor: " + motor.getBrand());
                    })
                    .setNegativeButton("Отмена", null)
                    .show();
        }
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
    }

    // PhotoAdapter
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