package com.my.rnbarsic;

import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import java.text.DecimalFormat;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

public class MAS_CableCalculatorActivity extends AppCompatActivity {

    // ==================== ПОЛЯ ====================
    private EditText cableCurrent, cableVoltage, cableLength, cableVoltageDrop;
    private EditText cablePower, cableAmbientTemp, cableStartupFactor;
    private TextView startupLabel, currentLabel;
    private Spinner cableMaterial, cableInstallation, cableApplication, calculationMode;
    private TextView cableResult, cableDetailResult, cableRecommendation;
    private Button btnCalculate, btnCalcPower;

    private Toolbar toolbar;
    private ParserLogger logger;

    private String[] materials = {"Медь", "Алюминий"};
    private String[] installations = {
            "В воздухе (открыто)",
            "В трубе (скрыто)",
            "В земле",
            "В кабельном канале"
    };
    private String[] applications = {
            "Освещение",
            "Розеточная сеть (бытовая)",
            "Силовая сеть (промышленная)",
            "Электродвигатель",
            "Сварочный аппарат"
    };
    private String[] modes = {
            "По току нагрузки",
            "По допустимому току (максимальный длительный)"
    };

    private int selectedMaterial = 0;
    private int selectedInstallation = 0;
    private int selectedApplication = 0;
    private int selectedMode = 0;

    private static final TreeMap<Double, Double[]> COPPER_CURRENT_TABLE = new TreeMap<>();
    private static final TreeMap<Double, Double[]> ALUMINUM_CURRENT_TABLE = new TreeMap<>();

    private static class ApplicationConfig {
        double minSection;
        double safetyFactor;
        double voltageDropLimit;
        boolean considerStartup;
        double startupFactor;
        String description;

        ApplicationConfig(double minSection, double safetyFactor, double voltageDropLimit,
                         boolean considerStartup, double startupFactor, String description) {
            this.minSection = minSection;
            this.safetyFactor = safetyFactor;
            this.voltageDropLimit = voltageDropLimit;
            this.considerStartup = considerStartup;
            this.startupFactor = startupFactor;
            this.description = description;
        }
    }

    private static final Map<String, ApplicationConfig> APP_CONFIGS = new HashMap<>();
    static {
        APP_CONFIGS.put("Освещение", new ApplicationConfig(1.5, 5.0, 3.0, false, 1.0,
                "Пониженный коэффициент запаса, строгие требования по потере напряжения"));

        APP_CONFIGS.put("Розеточная сеть (бытовая)", new ApplicationConfig(2.5, 1.15, 4.0, false, 1.0,
                "Средний коэффициент запаса, учёт одновременности включения"));

        APP_CONFIGS.put("Силовая сеть (промышленная)", new ApplicationConfig(4.0, 1.2, 5.0, true, 6.0,
                "Повышенный коэффициент запаса, учёт пусковых токов"));

        APP_CONFIGS.put("Электродвигатель", new ApplicationConfig(2.5, 1.25, 5.0, true, 7.0,
                "Высокий коэффициент запаса, учёт кратности пускового тока 5-7"));

        APP_CONFIGS.put("Сварочный аппарат", new ApplicationConfig(4.0, 1.3, 6.0, true, 3.0,
                "Повышенный коэффициент запаса, учёт ПВ (продолжительность включения)"));
    }

    static {
        // Медь: [открыто, в трубе, в земле, в канале]
        COPPER_CURRENT_TABLE.put(0.75, new Double[]{15.0, 12.0, 18.0, 14.0});
        COPPER_CURRENT_TABLE.put(1.0, new Double[]{17.0, 14.0, 20.0, 16.0});
        COPPER_CURRENT_TABLE.put(1.5, new Double[]{23.0, 19.0, 27.0, 21.0});
        COPPER_CURRENT_TABLE.put(2.5, new Double[]{30.0, 25.0, 35.0, 28.0});
        COPPER_CURRENT_TABLE.put(4.0, new Double[]{41.0, 35.0, 47.0, 38.0});
        COPPER_CURRENT_TABLE.put(6.0, new Double[]{54.0, 46.0, 61.0, 50.0});
        COPPER_CURRENT_TABLE.put(10.0, new Double[]{80.0, 70.0, 88.0, 75.0});
        COPPER_CURRENT_TABLE.put(16.0, new Double[]{105.0, 90.0, 116.0, 98.0});
        COPPER_CURRENT_TABLE.put(25.0, new Double[]{140.0, 120.0, 154.0, 130.0});
        COPPER_CURRENT_TABLE.put(35.0, new Double[]{170.0, 145.0, 187.0, 158.0});
        COPPER_CURRENT_TABLE.put(50.0, new Double[]{215.0, 185.0, 236.0, 200.0});
        COPPER_CURRENT_TABLE.put(70.0, new Double[]{265.0, 230.0, 292.0, 246.0});
        COPPER_CURRENT_TABLE.put(95.0, new Double[]{330.0, 285.0, 363.0, 307.0});
        COPPER_CURRENT_TABLE.put(120.0, new Double[]{385.0, 330.0, 423.0, 358.0});
        COPPER_CURRENT_TABLE.put(150.0, new Double[]{440.0, 380.0, 484.0, 410.0});
        COPPER_CURRENT_TABLE.put(185.0, new Double[]{510.0, 440.0, 561.0, 475.0});
        COPPER_CURRENT_TABLE.put(240.0, new Double[]{605.0, 520.0, 665.0, 563.0});

        // Алюминий: [открыто, в трубе, в земле, в канале]
        ALUMINUM_CURRENT_TABLE.put(2.5, new Double[]{24.0, 20.0, 28.0, 22.0});
        ALUMINUM_CURRENT_TABLE.put(4.0, new Double[]{32.0, 28.0, 37.0, 30.0});
        ALUMINUM_CURRENT_TABLE.put(6.0, new Double[]{42.0, 36.0, 48.0, 39.0});
        ALUMINUM_CURRENT_TABLE.put(10.0, new Double[]{60.0, 50.0, 66.0, 56.0});
        ALUMINUM_CURRENT_TABLE.put(16.0, new Double[]{80.0, 68.0, 88.0, 74.0});
        ALUMINUM_CURRENT_TABLE.put(25.0, new Double[]{105.0, 90.0, 115.0, 98.0});
        ALUMINUM_CURRENT_TABLE.put(35.0, new Double[]{130.0, 110.0, 143.0, 121.0});
        ALUMINUM_CURRENT_TABLE.put(50.0, new Double[]{165.0, 140.0, 181.0, 153.0});
        ALUMINUM_CURRENT_TABLE.put(70.0, new Double[]{205.0, 175.0, 225.0, 191.0});
        ALUMINUM_CURRENT_TABLE.put(95.0, new Double[]{250.0, 215.0, 275.0, 233.0});
        ALUMINUM_CURRENT_TABLE.put(120.0, new Double[]{295.0, 250.0, 324.0, 275.0});
        ALUMINUM_CURRENT_TABLE.put(150.0, new Double[]{340.0, 290.0, 374.0, 317.0});
        ALUMINUM_CURRENT_TABLE.put(185.0, new Double[]{390.0, 335.0, 429.0, 363.0});
        ALUMINUM_CURRENT_TABLE.put(240.0, new Double[]{465.0, 395.0, 511.0, 433.0});
    }

    private static final double COPPER_RESISTIVITY = 0.0175;
    private static final double ALUMINUM_RESISTIVITY = 0.028;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            setContentView(R.layout.activity_cable_calculator);
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Ошибка загрузки: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        try {
            logger = new ParserLogger(this, "CableCalculator");
            logger.log("CableCalculator created");
        } catch (Exception e) {
            e.printStackTrace();
        }

        initViews();
        setupSpinners();
        setupListeners();
        setDefaultValues();
        updateModeUI();
    }

    private void initViews() {
        try {
            toolbar = findViewById(R.id.toolbar);
            if (toolbar != null) {
                setSupportActionBar(toolbar);
                if (getSupportActionBar() != null) {
                    getSupportActionBar().setTitle("🔌 Расчёт сечения кабеля");
                    getSupportActionBar().setDisplayHomeAsUpEnabled(true);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        cableCurrent = findViewById(R.id.cableCurrent);
        cableVoltage = findViewById(R.id.cableVoltage);
        cableLength = findViewById(R.id.cableLength);
        cableVoltageDrop = findViewById(R.id.cableVoltageDrop);
        cablePower = findViewById(R.id.cablePower);
        cableAmbientTemp = findViewById(R.id.cableAmbientTemp);
        cableStartupFactor = findViewById(R.id.cableStartupFactor);
        startupLabel = findViewById(R.id.startupLabel);
        currentLabel = findViewById(R.id.currentLabel);
        cableMaterial = findViewById(R.id.cableMaterial);
        cableInstallation = findViewById(R.id.cableInstallation);
        cableApplication = findViewById(R.id.cableApplication);
        calculationMode = findViewById(R.id.calculationMode);
        cableResult = findViewById(R.id.cableResult);
        cableDetailResult = findViewById(R.id.cableDetailResult);
        cableRecommendation = findViewById(R.id.cableRecommendation);
        btnCalculate = findViewById(R.id.btnCableCalculate);
        btnCalcPower = findViewById(R.id.btnCalcPower);
    }

    private void setupSpinners() {
        ArrayAdapter<String> modeAdapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                modes
        );
        modeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        calculationMode.setAdapter(modeAdapter);

        calculationMode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                selectedMode = position;
                updateModeUI();
                clearResults();
                if (logger != null) {
                    logger.log("Mode selected: " + modes[position]);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        ArrayAdapter<String> materialAdapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                materials
        );
        materialAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        cableMaterial.setAdapter(materialAdapter);

        cableMaterial.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                selectedMaterial = position;
                if (logger != null) {
                    logger.log("Material selected: " + materials[position]);
                }
                clearResults();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        ArrayAdapter<String> installationAdapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                installations
        );
        installationAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        cableInstallation.setAdapter(installationAdapter);

        cableInstallation.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                selectedInstallation = position;
                if (logger != null) {
                    logger.log("Installation selected: " + installations[position]);
                }
                clearResults();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        ArrayAdapter<String> applicationAdapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                applications
        );
        applicationAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        cableApplication.setAdapter(applicationAdapter);

        cableApplication.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                selectedApplication = position;
                if (logger != null) {
                    logger.log("Application selected: " + applications[position]);
                }
                updateStartupFactorVisibility();
                clearResults();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void updateModeUI() {
        if (selectedMode == 0) {
            currentLabel.setText("⚡ Ток нагрузки (А):");
            cableCurrent.setHint("Введите ток нагрузки (А)");
            cableCurrent.setText("6");
        } else {
            currentLabel.setText("⚡ Табличный ток (А):");
            cableCurrent.setHint("Введите допустимый ток из таблицы ПУЭ (А)");
            cableCurrent.setText("30");
        }
        clearResults();
    }

    private void updateStartupFactorVisibility() {
        ApplicationConfig config = APP_CONFIGS.get(applications[selectedApplication]);
        if (config != null && config.considerStartup) {
            startupLabel.setVisibility(View.VISIBLE);
            cableStartupFactor.setVisibility(View.VISIBLE);
            cableStartupFactor.setText(String.valueOf(config.startupFactor));
            if (logger != null) {
                logger.log("Startup factor visible for: " + applications[selectedApplication]);
            }
        } else {
            startupLabel.setVisibility(View.GONE);
            cableStartupFactor.setVisibility(View.GONE);
            if (logger != null) {
                logger.log("Startup factor hidden for: " + applications[selectedApplication]);
            }
        }
    }

    private void setupListeners() {
        btnCalculate.setOnClickListener(v -> calculateCableSection());
        btnCalcPower.setOnClickListener(v -> calculatePowerFromCurrent());
    }

    private void setDefaultValues() {
        cableCurrent.setText("6");
        cableVoltage.setText("220");
        cableLength.setText("50");
        cableVoltageDrop.setText("5");
        cablePower.setText("");
        cableAmbientTemp.setText("25");
        cableStartupFactor.setText("");
        updateModeUI();
        updateStartupFactorVisibility();
    }

    private void clearResults() {
        cableResult.setVisibility(View.GONE);
        cableRecommendation.setVisibility(View.GONE);
        cableDetailResult.setText("");
    }

    private void calculatePowerFromCurrent() {
        try {
            double current = getDoubleValue(cableCurrent, 0.001, 100000);
            double voltage = getDoubleValue(cableVoltage, 1, 100000);

            if (current <= 0) {
                showError("Ток должен быть больше 0");
                return;
            }
            if (voltage <= 0) {
                showError("Напряжение должно быть больше 0");
                return;
            }

            double powerSinglePhase = voltage * current;
            double powerThreePhase = voltage * current * 1.73;

            DecimalFormat df = new DecimalFormat("#.##");

            String result = "📊 Расчёт мощности:\n" +
                    "─────────────────────\n" +
                    "⚡ Ток: " + df.format(current) + " А\n" +
                    "⚡ Напряжение: " + df.format(voltage) + " В\n" +
                    "─────────────────────\n" +
                    "🔌 Мощность (однофазная): " + df.format(powerSinglePhase / 1000) + " кВт\n" +
                    "🔌 Мощность (трёхфазная): " + df.format(powerThreePhase / 1000) + " кВт";

            cableResult.setText(result);
            cableResult.setVisibility(View.VISIBLE);
            cableRecommendation.setVisibility(View.GONE);

            if (logger != null) {
                logger.log("Power calculation: I=" + current + "A, U=" + voltage + "V, P1=" +
                        df.format(powerSinglePhase / 1000) + "kW, P3=" +
                        df.format(powerThreePhase / 1000) + "kW");
            }

        } catch (NumberFormatException e) {
            showError("Введите корректные значения");
            if (logger != null) logger.logError("Number format error", e);
        } catch (Exception e) {
            showError("Ошибка: " + e.getMessage());
            if (logger != null) logger.logError("Calculation error", e);
        }
    }

    // ==================== ОСНОВНОЙ РАССЧЁТ ====================
    private void calculateCableSection() {
        try {
            // Входные данные
            double inputCurrent = getDoubleValue(cableCurrent, 0.001, 100000);
            double voltage = getDoubleValue(cableVoltage, 1, 100000);
            double length = getDoubleValue(cableLength, 0.1, 100000);
            double ambientTemp = getDoubleValue(cableAmbientTemp, -40, 60);

            ApplicationConfig config = APP_CONFIGS.get(applications[selectedApplication]);
            if (config == null) {
                showError("Ошибка конфигурации применения");
                return;
            }

            double startupFactor = 1.0;
            if (config.considerStartup) {
                String startupText = cableStartupFactor.getText().toString().trim();
                if (!startupText.isEmpty()) {
                    startupFactor = Double.parseDouble(startupText);
                } else {
                    startupFactor = config.startupFactor;
                }
                if (startupFactor < 1.0) startupFactor = config.startupFactor;
            }

            if (inputCurrent <= 0) {
                showError("Ток должен быть больше 0");
                return;
            }
            if (voltage <= 0) {
                showError("Напряжение должно быть больше 0");
                return;
            }
            if (length <= 0) {
                showError("Длина должна быть больше 0");
                return;
            }

            String materialName = materials[selectedMaterial];
            String installationName = installations[selectedInstallation];
            String applicationName = applications[selectedApplication];
            String modeName = modes[selectedMode];

            // ============================================================
            // ОДНА И ТА ЖЕ ФОРМУЛА: Iтабл = Iнагр × Кзапаса
            // Но в зависимости от режима ищем разные неизвестные
            // ============================================================
            double loadCurrent;      // Ток нагрузки
            double tableCurrent;     // Табличный ток (из ПУЭ)
            double designCurrent;    // Ток для выбора сечения

            if (selectedMode == 0) {
                // ============================================================
                // РЕЖИМ 1: "По току нагрузки"
                // Известно: Iнагр (вводит пользователь)
                // Ищем: Iтабл = Iнагр × Кзапаса
                // Сечение выбираем по Iтабл
                // ============================================================
                loadCurrent = inputCurrent;
                tableCurrent = loadCurrent * config.safetyFactor;
                designCurrent = tableCurrent;
            } else {
                // ============================================================
                // РЕЖИМ 2: "По допустимому току"
                // Известно: Iтабл (вводит пользователь)
                // Ищем: Iнагр = Iтабл / Кзапаса
                // Сечение выбираем по Iтабл (введённому значению!)
                // ============================================================
                tableCurrent = inputCurrent;                     // Iтабл = Iвх (ЗАДАН)
                loadCurrent = tableCurrent / config.safetyFactor; // Iнагр = Iтабл / Кзап
                designCurrent = tableCurrent;                    // ВАЖНО: сечение выбираем по Iтабл!
            }

            // ========== ПОЛУЧЕНИЕ ТАБЛИЦЫ ==========
            TreeMap<Double, Double[]> currentTable = selectedMaterial == 0 ?
                    COPPER_CURRENT_TABLE : ALUMINUM_CURRENT_TABLE;

            // ========== УЧЁТ ТЕМПЕРАТУРЫ ==========
            double tempCoeff = 1.0;
            if (ambientTemp > 25) {
                tempCoeff = 1 - 0.004 * (ambientTemp - 25);
                if (tempCoeff < 0.7) tempCoeff = 0.7;
            } else if (ambientTemp < 15) {
                tempCoeff = 1 + 0.004 * (15 - ambientTemp);
                if (tempCoeff > 1.15) tempCoeff = 1.15;
            }

            // ========== ПОИСК СЕЧЕНИЯ ==========
            // ВАЖНО: ищем сечение по designCurrent, который равен tableCurrent
            Double selectedSection = null;
            double actualTableCurrent = 0;
            double minDiff = Double.MAX_VALUE;

            for (Map.Entry<Double, Double[]> entry : currentTable.entrySet()) {
                double section = entry.getKey();
                Double[] values = entry.getValue();
                double allowedCurrent = values[selectedInstallation] * tempCoeff;

                if (allowedCurrent >= designCurrent) {
                    double diff = allowedCurrent - designCurrent;
                    if (diff < minDiff) {
                        minDiff = diff;
                        selectedSection = section;
                        actualTableCurrent = allowedCurrent;
                    }
                }
            }

            if (selectedSection == null) {
                Map.Entry<Double, Double[]> lastEntry = currentTable.lastEntry();
                selectedSection = lastEntry.getKey();
                Double[] values = lastEntry.getValue();
                actualTableCurrent = values[selectedInstallation] * tempCoeff;
                showError("Ток превышает максимальное значение. Выбрано максимальное сечение.");
            }

            double section = selectedSection;

            // ========== МИНИМАЛЬНОЕ СЕЧЕНИЕ ПО ПРИМЕНЕНИЮ ==========
            if (section < config.minSection) {
                for (Map.Entry<Double, Double[]> entry : currentTable.entrySet()) {
                    double s = entry.getKey();
                    if (s >= config.minSection) {
                        selectedSection = s;
                        section = s;
                        Double[] values = entry.getValue();
                        actualTableCurrent = values[selectedInstallation] * tempCoeff;
                        break;
                    }
                }
            }

            // ========== РАСЧЁТ ПАДЕНИЯ НАПРЯЖЕНИЯ ==========
            double resistivity = selectedMaterial == 0 ? COPPER_RESISTIVITY : ALUMINUM_RESISTIVITY;
            double resistance = resistivity * (length * 2) / section;
            double voltageDrop = resistance * loadCurrent;
            double voltageDropPercentActual = (voltageDrop / voltage) * 100;

            double voltageDropLimit = config.voltageDropLimit;
            if (voltageDropPercentActual > voltageDropLimit) {
                for (Map.Entry<Double, Double[]> entry : currentTable.entrySet()) {
                    double s = entry.getKey();
                    if (s > section) {
                        double nextResistance = resistivity * (length * 2) / s;
                        double nextVoltageDrop = nextResistance * loadCurrent;
                        double nextVoltageDropPercent = (nextVoltageDrop / voltage) * 100;

                        if (nextVoltageDropPercent <= voltageDropLimit) {
                            selectedSection = s;
                            section = s;
                            voltageDrop = nextVoltageDrop;
                            voltageDropPercentActual = nextVoltageDropPercent;
                            Double[] values = entry.getValue();
                            actualTableCurrent = values[selectedInstallation] * tempCoeff;
                            break;
                        }
                    }
                }
            }

            // ========== СТАТУС НАГРУЗКИ ==========
            double loadFactor = loadCurrent / actualTableCurrent;
            String overloadStatus;
            if (loadFactor > 1.0) {
                overloadStatus = "⚠️ ПЕРЕГРУЗКА! Ток превышает допустимый!";
            } else if (loadFactor > 0.8) {
                overloadStatus = "⚠️ Высокая загрузка (" + String.format("%.0f", loadFactor * 100) + "%)";
            } else if (loadFactor > 0.6) {
                overloadStatus = "✅ Нормальная загрузка (" + String.format("%.0f", loadFactor * 100) + "%)";
            } else {
                overloadStatus = "✅ Низкая загрузка (" + String.format("%.0f", loadFactor * 100) + "%)";
            }

            // ========== РЕКОМЕНДУЕМЫЙ АВТОМАТ ==========
            double recommendedBreaker = Math.ceil(designCurrent / 10) * 10;
            if (recommendedBreaker < 6) recommendedBreaker = 6;
            if (recommendedBreaker > 100) {
                recommendedBreaker = Math.ceil(designCurrent / 50) * 50;
            }

            // ========== ФОРМАТИРОВАНИЕ ==========
            DecimalFormat df1 = new DecimalFormat("#.##");
            DecimalFormat df2 = new DecimalFormat("#.00");
            DecimalFormat df0 = new DecimalFormat("#");

            String result = "🔌 Рекомендуемое сечение: " + df0.format(section) + " мм²";
            cableResult.setText(result);
            cableResult.setVisibility(View.VISIBLE);

            StringBuilder details = new StringBuilder();
            details.append("📐 Режим расчёта: ").append(modeName).append("\n");
            details.append("📐 Материал: ").append(materialName).append("\n");
            details.append("📦 Прокладка: ").append(installationName).append("\n");
            details.append("🏭 Применение: ").append(applicationName).append("\n");
            details.append("📋 ").append(config.description).append("\n");
            details.append("─────────────────────\n");

            if (selectedMode == 0) {
                details.append("⚡ Ток нагрузки (введён): ").append(df1.format(loadCurrent)).append(" А\n");
                details.append("📊 Табличный ток (рассчитан): ").append(df1.format(tableCurrent)).append(" А\n");
                details.append("📊 Коэффициент запаса: ").append(String.format("%.0f", config.safetyFactor * 100)).append("%\n");
            } else {
                details.append("📊 Табличный ток (введён): ").append(df1.format(tableCurrent)).append(" А\n");
                details.append("⚡ Ток нагрузки (рассчитан): ").append(df1.format(loadCurrent)).append(" А\n");
                details.append("📊 Коэффициент запаса: ").append(String.format("%.0f", config.safetyFactor * 100)).append("%\n");
                details.append("📊 Сечение выбрано по табличному току: ").append(df1.format(tableCurrent)).append(" А\n");
            }

            if (config.considerStartup) {
                double startupCurrent = loadCurrent * startupFactor;
                details.append("⚡ Пусковой ток: ").append(df1.format(startupCurrent)).append(" А (кратность ").append(df1.format(startupFactor)).append(")\n");
            }

            details.append("─────────────────────\n");
            details.append("🔌 Сечение: ").append(df0.format(section)).append(" мм²\n");
            details.append("📊 Допустимый ток по таблице: ").append(df1.format(actualTableCurrent)).append(" А\n");
            details.append("📉 Потеря напряжения: ").append(df2.format(voltageDropPercentActual)).append("% (допустимо ").append(df2.format(voltageDropLimit)).append("%)\n");
            details.append("📉 Падение напряжения: ").append(df2.format(voltageDrop)).append(" В\n");
            details.append("─────────────────────\n");
            details.append("🔧 Статус нагрузки: ").append(overloadStatus).append("\n");
            details.append("🔧 Рекомендуемый автомат: ").append(df0.format(recommendedBreaker)).append(" А\n");
            details.append("📌 Минимальное сечение для применения: ").append(df0.format(config.minSection)).append(" мм²");

            cableDetailResult.setText(details.toString());

            // ============================================================
            // РЕКОМЕНДАЦИИ
            // ============================================================
            StringBuilder recommendation = new StringBuilder();
            recommendation.append("💡 Рекомендации:\n");
            recommendation.append("• Сечение кабеля: ").append(df0.format(section)).append(" мм²\n");
            recommendation.append("• Автомат защиты: ").append(df0.format(recommendedBreaker)).append(" А\n");
            recommendation.append("• Табличный ток: ").append(df1.format(tableCurrent)).append(" А\n");
            recommendation.append("• Ток нагрузки: ").append(df1.format(loadCurrent)).append(" А\n");
            recommendation.append("• Запас по току: ").append(String.format("%.0f", (actualTableCurrent / loadCurrent - 1) * 100)).append("%\n");
            recommendation.append("• Потеря напряжения: ").append(df2.format(voltageDropPercentActual)).append("% (допустимо ").append(df2.format(voltageDropLimit)).append("%)\n");

            if (voltageDropPercentActual > voltageDropLimit) {
                recommendation.append("⚠️ Потеря напряжения превышает допустимую!\n");
                recommendation.append("• Рекомендуется увеличить сечение кабеля\n");
            }

            cableRecommendation.setText(recommendation.toString());
            cableRecommendation.setVisibility(View.VISIBLE);

            if (logger != null) {
                logger.log("Cable calculation: Mode=" + modeName +
                        ", I_load=" + df1.format(loadCurrent) + "A" +
                        ", I_table=" + df1.format(tableCurrent) + "A" +
                        ", Section=" + df0.format(section) + "mm²" +
                        ", VoltageDrop=" + df2.format(voltageDropPercentActual) + "%");
            }

        } catch (NumberFormatException e) {
            showError("Введите корректные числовые значения");
            if (logger != null) logger.logError("Number format error", e);
        } catch (Exception e) {
            showError("Ошибка: " + e.getMessage());
            if (logger != null) logger.logError("Calculation error", e);
        }
    }

    // ==================== ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ ====================
    private double getDoubleValue(EditText editText, double min, double max) {
        try {
            String text = editText.getText().toString().trim();
            if (text.isEmpty()) return 0;
            double value = Double.parseDouble(text);
            if (value < min) return min;
            if (value > max) return max;
            return value;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void showError(String message) {
        Toast.makeText(this, "⚠️ " + message, Toast.LENGTH_LONG).show();
        clearResults();
        if (logger != null) logger.logError("Error: " + message, null);
    }

    // ==================== МЕНЮ ====================
    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (logger != null) {
            try {
                logger.close();
            } catch (Exception e) {
                e.printStackTrace();
            }
            logger = null;
        }
    }
}