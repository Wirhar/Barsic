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

public class MAS_LightingCalculatorActivity extends AppCompatActivity {

    // ==================== ПОЛЯ ====================
    private Spinner roomTypeSpinner, reflectionSpinner, lampTypeSpinner;
    private EditText roomArea, roomHeight, fixtureCount;
    private TextView resultText, detailResult, recommendationResult;
    private Button btnCalculate;
    private Toolbar toolbar;

    private ParserLogger logger;

    // Типы помещений и нормы освещённости (люкс)
    private String[] roomTypes = {
            "Гостиная",
            "Спальня",
            "Кухня",
            "Ванная комната",
            "Прихожая",
            "Детская комната",
            "Кабинет",
            "Гараж",
            "Склад",
            "Офис",
            "Магазин",
            "Производственный цех"
    };

    // Статические карты с данными
    private static final Map<String, Double> ILLUMINATION_NORM_MAP = new HashMap<>();
    private static final Map<String, Double> LAMP_LUMEN_MAP = new HashMap<>();

    static {
        // Нормы освещённости в люксах (СНиП)
        ILLUMINATION_NORM_MAP.put("Гостиная", 150.0);
        ILLUMINATION_NORM_MAP.put("Спальня", 100.0);
        ILLUMINATION_NORM_MAP.put("Кухня", 200.0);
        ILLUMINATION_NORM_MAP.put("Ванная комната", 150.0);
        ILLUMINATION_NORM_MAP.put("Прихожая", 100.0);
        ILLUMINATION_NORM_MAP.put("Детская комната", 200.0);
        ILLUMINATION_NORM_MAP.put("Кабинет", 300.0);
        ILLUMINATION_NORM_MAP.put("Гараж", 75.0);
        ILLUMINATION_NORM_MAP.put("Склад", 50.0);
        ILLUMINATION_NORM_MAP.put("Офис", 400.0);
        ILLUMINATION_NORM_MAP.put("Магазин", 300.0);
        ILLUMINATION_NORM_MAP.put("Производственный цех", 500.0);

        // Световой поток ламп (люмен)
        LAMP_LUMEN_MAP.put("Лампа накаливания 60W", 750.0);
        LAMP_LUMEN_MAP.put("Лампа накаливания 100W", 1350.0);
        LAMP_LUMEN_MAP.put("Галогенная 50W", 900.0);
        LAMP_LUMEN_MAP.put("Галогенная 100W", 1900.0);
        LAMP_LUMEN_MAP.put("Люминесцентная 18W", 1200.0);
        LAMP_LUMEN_MAP.put("Люминесцентная 36W", 2500.0);
        LAMP_LUMEN_MAP.put("Светодиодная 7W (600 lm)", 600.0);
        LAMP_LUMEN_MAP.put("Светодиодная 10W (900 lm)", 900.0);
        LAMP_LUMEN_MAP.put("Светодиодная 15W (1500 lm)", 1500.0);
        LAMP_LUMEN_MAP.put("Светодиодная 20W (2000 lm)", 2000.0);
        LAMP_LUMEN_MAP.put("Светодиодная 30W (3000 lm)", 3000.0);
        LAMP_LUMEN_MAP.put("Светодиодная 50W (5000 lm)", 5000.0);
    }

    // Коэффициенты отражения
    private String[] reflectionTypes = {
            "Светлые стены (70-80%)",
            "Средние стены (50-60%)",
            "Тёмные стены (30-40%)"
    };

    private double[] reflectionFactors = {0.75, 0.55, 0.35};

    // Типы ламп
    private String[] lampTypes = {
            "Лампа накаливания 60W",
            "Лампа накаливания 100W",
            "Галогенная 50W",
            "Галогенная 100W",
            "Люминесцентная 18W",
            "Люминесцентная 36W",
            "Светодиодная 7W (600 lm)",
            "Светодиодная 10W (900 lm)",
            "Светодиодная 15W (1500 lm)",
            "Светодиодная 20W (2000 lm)",
            "Светодиодная 30W (3000 lm)",
            "Светодиодная 50W (5000 lm)"
    };

    private int selectedRoomType = 0;
    private int selectedReflection = 0;
    private int selectedLampType = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            setContentView(R.layout.activity_lighting_calculator);
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Ошибка загрузки: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        try {
            logger = new ParserLogger(this, "LightingCalculator");
            logger.log("LightingCalculator created");
        } catch (Exception e) {
            e.printStackTrace();
        }

        initViews();
        setupSpinners();
        setupListeners();
        setDefaultValues();
    }

    // ==================== ИНИЦИАЛИЗАЦИЯ ====================
    private void initViews() {
        try {
            toolbar = findViewById(R.id.toolbar);
            if (toolbar != null) {
                setSupportActionBar(toolbar);
                if (getSupportActionBar() != null) {
                    getSupportActionBar().setTitle("💡 Расчёт освещения");
                    getSupportActionBar().setDisplayHomeAsUpEnabled(true);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        roomTypeSpinner = findViewById(R.id.roomTypeSpinner);
        reflectionSpinner = findViewById(R.id.reflectionSpinner);
        lampTypeSpinner = findViewById(R.id.lampTypeSpinner);
        roomArea = findViewById(R.id.roomArea);
        roomHeight = findViewById(R.id.roomHeight);
        fixtureCount = findViewById(R.id.fixtureCount);
        resultText = findViewById(R.id.resultText);
        detailResult = findViewById(R.id.detailResult);
        recommendationResult = findViewById(R.id.recommendationResult);
        btnCalculate = findViewById(R.id.btnCalculate);
    }

    private void setupSpinners() {
        // Тип помещения
        ArrayAdapter<String> roomAdapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                roomTypes
        );
        roomAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        roomTypeSpinner.setAdapter(roomAdapter);

        roomTypeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                selectedRoomType = position;
                if (logger != null) {
                    logger.log("Room type selected: " + roomTypes[position]);
                }
                clearResults();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        // Коэффициент отражения
        ArrayAdapter<String> reflectionAdapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                reflectionTypes
        );
        reflectionAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        reflectionSpinner.setAdapter(reflectionAdapter);

        reflectionSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                selectedReflection = position;
                if (logger != null) {
                    logger.log("Reflection selected: " + reflectionTypes[position]);
                }
                clearResults();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        // Тип ламп
        ArrayAdapter<String> lampAdapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                lampTypes
        );
        lampAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        lampTypeSpinner.setAdapter(lampAdapter);

        lampTypeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                selectedLampType = position;
                if (logger != null) {
                    logger.log("Lamp type selected: " + lampTypes[position]);
                }
                clearResults();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void setupListeners() {
        btnCalculate.setOnClickListener(v -> calculateLighting());
    }

    private void setDefaultValues() {
        roomArea.setText("20");
        roomHeight.setText("3");
        fixtureCount.setText("");
        clearResults();
    }

    private void clearResults() {
        resultText.setVisibility(View.GONE);
        resultText.setText("");
        detailResult.setText("");
        recommendationResult.setVisibility(View.GONE);
        recommendationResult.setText("");
    }

    // ==================== ОСНОВНОЙ РАССЧЁТ ====================
    private void calculateLighting() {
        try {
            // Получаем значения
            String areaStr = roomArea.getText().toString().trim();
            String heightStr = roomHeight.getText().toString().trim();
            String countStr = fixtureCount.getText().toString().trim();

            if (areaStr.isEmpty()) {
                showError("Введите площадь помещения");
                return;
            }
            if (heightStr.isEmpty()) {
                showError("Введите высоту помещения");
                return;
            }

            double area = Double.parseDouble(areaStr);
            double height = Double.parseDouble(heightStr);

            if (area <= 0) {
                showError("Площадь должна быть больше 0");
                return;
            }
            if (height <= 0) {
                showError("Высота должна быть больше 0");
                return;
            }

            // Коэффициент использования светового потока (зависит от отражения и высоты)
            double utilizationFactor = getUtilizationFactor(height, selectedReflection);

            // Норма освещённости для выбранного помещения
            double illuminationNorm = ILLUMINATION_NORM_MAP.get(roomTypes[selectedRoomType]);

            // Световой поток одной лампы
            double lumenPerLamp = LAMP_LUMEN_MAP.get(lampTypes[selectedLampType]);

            // Коэффициент запаса (1.2-1.5)
            double safetyFactor = 1.3;

            // Расчёт общего светового потока
            double totalLumen = illuminationNorm * area / utilizationFactor * safetyFactor;

            // Расчёт необходимого количества светильников
            double requiredFixtures = totalLumen / lumenPerLamp;
            int requiredFixturesInt = (int) Math.ceil(requiredFixtures);

            // Если пользователь указал количество светильников
            int userFixtures = 0;
            boolean hasUserFixtures = false;
            if (!countStr.isEmpty()) {
                userFixtures = Integer.parseInt(countStr);
                if (userFixtures > 0) {
                    hasUserFixtures = true;
                }
            }

            // Форматируем результат
            DecimalFormat df1 = new DecimalFormat("#.##");
            DecimalFormat df2 = new DecimalFormat("#");

            // Результат
            String result;
            String details;
            String recommendation = "";

            if (hasUserFixtures) {
                // Расчёт по заданному количеству светильников
                double actualLumen = userFixtures * lumenPerLamp;
                double actualIllumination = actualLumen * utilizationFactor / (area * safetyFactor);
                double percent = (actualIllumination / illuminationNorm) * 100;

                result = "💡 Освещённость: " + df1.format(actualIllumination) + " лк";

                details = "📊 Параметры расчёта:\n" +
                        "   🔹 Помещение: " + roomTypes[selectedRoomType] + "\n" +
                        "   🔹 Площадь: " + df1.format(area) + " м²\n" +
                        "   🔹 Высота: " + df1.format(height) + " м\n" +
                        "   🔹 Тип ламп: " + lampTypes[selectedLampType] + "\n" +
                        "   🔹 Световой поток: " + df1.format(lumenPerLamp) + " лм\n" +
                        "   🔹 Количество светильников: " + userFixtures + " шт.\n" +
                        "─────────────────────\n" +
                        "📊 Результат:\n" +
                        "   🔹 Фактическая освещённость: " + df1.format(actualIllumination) + " лк\n" +
                        "   🔹 Норма освещённости: " + df1.format(illuminationNorm) + " лк\n" +
                        "   🔹 Соответствие норме: " + df1.format(percent) + "%";

                if (actualIllumination < illuminationNorm * 0.9) {
                    recommendation = "⚠️ Недостаточная освещённость!\n" +
                            "• Рекомендуется увеличить количество светильников до " + requiredFixturesInt + " шт.\n" +
                            "• Или использовать более мощные лампы";
                } else if (actualIllumination > illuminationNorm * 1.2) {
                    recommendation = "💡 Освещённость выше нормы.\n" +
                            "• Можно уменьшить количество светильников для экономии электроэнергии";
                } else {
                    recommendation = "✅ Освещённость соответствует норме!";
                }
            } else {
                // Расчёт необходимого количества светильников
                result = "💡 Рекомендуемое количество: " + requiredFixturesInt + " шт.";

                details = "📊 Параметры расчёта:\n" +
                        "   🔹 Помещение: " + roomTypes[selectedRoomType] + "\n" +
                        "   🔹 Площадь: " + df1.format(area) + " м²\n" +
                        "   🔹 Высота: " + df1.format(height) + " м\n" +
                        "   🔹 Тип ламп: " + lampTypes[selectedLampType] + "\n" +
                        "   🔹 Световой поток: " + df1.format(lumenPerLamp) + " лм\n" +
                        "─────────────────────\n" +
                        "📊 Результат:\n" +
                        "   🔹 Необходимый световой поток: " + df1.format(totalLumen) + " лм\n" +
                        "   🔹 Требуемое количество светильников: " + requiredFixturesInt + " шт.\n" +
                        "   🔹 Норма освещённости: " + df1.format(illuminationNorm) + " лк";

                recommendation = "💡 Рекомендации:\n" +
                        "• Установите " + requiredFixturesInt + " светильников по " + 
                        lampTypes[selectedLampType] + "\n" +
                        "• Рекомендуемое расстояние между светильниками: " + 
                        df1.format(height * 1.2) + " м\n" +
                        "• Высота подвеса: " + df1.format(height * 0.7) + " м от пола";
            }

            resultText.setText(result);
            resultText.setVisibility(View.VISIBLE);
            detailResult.setText(details);
            recommendationResult.setText(recommendation);
            recommendationResult.setVisibility(View.VISIBLE);

            if (logger != null) {
                logger.log("Lighting calculation: Room=" + roomTypes[selectedRoomType] + 
                          ", Area=" + df1.format(area) + "m², Fixtures=" + 
                          (hasUserFixtures ? userFixtures : requiredFixturesInt));
            }

        } catch (NumberFormatException e) {
            showError("Введите корректные числовые значения");
            if (logger != null) logger.logError("Number format error", e);
        } catch (Exception e) {
            showError("Ошибка: " + e.getMessage());
            if (logger != null) logger.logError("Calculation error", e);
        }
    }

    /**
     * Расчёт коэффициента использования светового потока
     */
    private double getUtilizationFactor(double height, int reflectionIndex) {
        // Базовые коэффициенты в зависимости от высоты
        double baseFactor;
        if (height <= 2.5) {
            baseFactor = 0.75;
        } else if (height <= 3.5) {
            baseFactor = 0.65;
        } else if (height <= 4.5) {
            baseFactor = 0.55;
        } else {
            baseFactor = 0.45;
        }

        // Корректировка на отражение
        double reflectionFactor = reflectionFactors[reflectionIndex];
        return baseFactor * (0.7 + 0.3 * reflectionFactor);
    }

    // ==================== ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ ====================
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