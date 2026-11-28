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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.util.HashMap;
import java.util.Map;

public class MAS_UnitConverterActivity extends AppCompatActivity {

    // ==================== ПОЛЯ ====================
    private Spinner categorySpinner, fromUnitSpinner, toUnitSpinner;
    private EditText valueInput;
    private TextView resultText, detailResult;
    private Button btnConvert;
    private Toolbar toolbar;

    private ParserLogger logger;

    // Категории и единицы измерения
    private String[] categories = {
            "📏 Длина",
            "⚖️ Масса",
            "🧪 Объём",
            "🌡️ Температура",
            "⏱️ Время",
            "💾 Информация",
            "📐 Площадь",
            "🚀 Скорость",
            "⚡ Давление",
            "🔋 Энергия",
            "💡 Мощность"
    };

    // Единицы для каждой категории
    private Map<String, String[]> unitsMap = new HashMap<>();
    // Коэффициенты конвертации (относительно базовой единицы)
    private Map<String, Map<String, Double>> conversionMap = new HashMap<>();

    private String selectedCategory = categories[0];
    private String[] currentUnits = {};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            setContentView(R.layout.activity_unit_converter);
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Ошибка загрузки: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        try {
            logger = new ParserLogger(this, "UnitConverter");
            logger.log("UnitConverter created");
        } catch (Exception e) {
            e.printStackTrace();
        }

        initConversionData();
        initViews();
        setupSpinners();
        setupListeners();
        setDefaultValues();
        updateUnits();
    }

    // ==================== ИНИЦИАЛИЗАЦИЯ ДАННЫХ ====================
    private void initConversionData() {
        // Длина (базовая: метр)
        unitsMap.put("📏 Длина", new String[]{
                "Метр (m)",
                "Километр (km)",
                "Сантиметр (cm)",
                "Миллиметр (mm)",
                "Микрометр (µm)",
                "Нанометр (nm)",
                "Миля (mi)",
                "Ярд (yd)",
                "Фут (ft)",
                "Дюйм (in)",
                "Морская миля (nmi)",
                "Астрономическая единица (AU)",
                "Световой год (ly)"
        });
        Map<String, Double> lengthMap = new HashMap<>();
        lengthMap.put("Метр (m)", 1.0);
        lengthMap.put("Километр (km)", 1000.0);
        lengthMap.put("Сантиметр (cm)", 0.01);
        lengthMap.put("Миллиметр (mm)", 0.001);
        lengthMap.put("Микрометр (µm)", 0.000001);
        lengthMap.put("Нанометр (nm)", 1e-9);
        lengthMap.put("Миля (mi)", 1609.344);
        lengthMap.put("Ярд (yd)", 0.9144);
        lengthMap.put("Фут (ft)", 0.3048);
        lengthMap.put("Дюйм (in)", 0.0254);
        lengthMap.put("Морская миля (nmi)", 1852.0);
        lengthMap.put("Астрономическая единица (AU)", 1.495978707e11);
        lengthMap.put("Световой год (ly)", 9.46073047258e15);
        conversionMap.put("📏 Длина", lengthMap);

        // Масса (базовая: килограмм)
        unitsMap.put("⚖️ Масса", new String[]{
                "Килограмм (kg)",
                "Грамм (g)",
                "Миллиграмм (mg)",
                "Микрограмм (µg)",
                "Тонна (t)",
                "Фунт (lb)",
                "Унция (oz)",
                "Карат (ct)",
                "Стоун (st)"
        });
        Map<String, Double> massMap = new HashMap<>();
        massMap.put("Килограмм (kg)", 1.0);
        massMap.put("Грамм (g)", 0.001);
        massMap.put("Миллиграмм (mg)", 0.000001);
        massMap.put("Микрограмм (µg)", 1e-9);
        massMap.put("Тонна (t)", 1000.0);
        massMap.put("Фунт (lb)", 0.45359237);
        massMap.put("Унция (oz)", 0.028349523125);
        massMap.put("Карат (ct)", 0.0002);
        massMap.put("Стоун (st)", 6.35029318);
        conversionMap.put("⚖️ Масса", massMap);

        // Объём (базовый: литр)
        unitsMap.put("🧪 Объём", new String[]{
                "Литр (L)",
                "Миллилитр (mL)",
                "Кубический метр (m³)",
                "Кубический сантиметр (cm³)",
                "Кубический дециметр (dm³)",
                "Галлон (gal)",
                "Кварта (qt)",
                "Пинта (pt)",
                "Баррель (bbl)"
        });
        Map<String, Double> volumeMap = new HashMap<>();
        volumeMap.put("Литр (L)", 1.0);
        volumeMap.put("Миллилитр (mL)", 0.001);
        volumeMap.put("Кубический метр (m³)", 1000.0);
        volumeMap.put("Кубический сантиметр (cm³)", 0.001);
        volumeMap.put("Кубический дециметр (dm³)", 1.0);
        volumeMap.put("Галлон (gal)", 3.785411784);
        volumeMap.put("Кварта (qt)", 0.946352946);
        volumeMap.put("Пинта (pt)", 0.473176473);
        volumeMap.put("Баррель (bbl)", 158.987294928);
        conversionMap.put("🧪 Объём", volumeMap);

        // Температура (особый случай - не линейная)
        unitsMap.put("🌡️ Температура", new String[]{
                "Цельсий (°C)",
                "Фаренгейт (°F)",
                "Кельвин (K)",
                "Реомюр (°Ré)",
                "Ранкин (°R)"
        });

        // Время (базовая: секунда)
        unitsMap.put("⏱️ Время", new String[]{
                "Секунда (s)",
                "Минута (min)",
                "Час (h)",
                "Сутки (day)",
                "Неделя (week)",
                "Месяц (month)",
                "Год (year)",
                "Десятилетие (decade)",
                "Век (century)"
        });
        Map<String, Double> timeMap = new HashMap<>();
        timeMap.put("Секунда (s)", 1.0);
        timeMap.put("Минута (min)", 60.0);
        timeMap.put("Час (h)", 3600.0);
        timeMap.put("Сутки (day)", 86400.0);
        timeMap.put("Неделя (week)", 604800.0);
        timeMap.put("Месяц (month)", 2592000.0);
        timeMap.put("Год (year)", 31536000.0);
        timeMap.put("Десятилетие (decade)", 315360000.0);
        timeMap.put("Век (century)", 3153600000.0);
        conversionMap.put("⏱️ Время", timeMap);

        // Информация (базовая: байт)
        unitsMap.put("💾 Информация", new String[]{
                "Байт (B)",
                "Килобайт (KB)",
                "Мегабайт (MB)",
                "Гигабайт (GB)",
                "Терабайт (TB)",
                "Петабайт (PB)",
                "Бит (bit)",
                "Килобит (Kb)",
                "Мегабит (Mb)",
                "Гигабит (Gb)"
        });
        Map<String, Double> infoMap = new HashMap<>();
        infoMap.put("Байт (B)", 1.0);
        infoMap.put("Килобайт (KB)", 1024.0);
        infoMap.put("Мегабайт (MB)", 1048576.0);
        infoMap.put("Гигабайт (GB)", 1073741824.0);
        infoMap.put("Терабайт (TB)", 1099511627776.0);
        infoMap.put("Петабайт (PB)", 1.125899906842624e15);
        infoMap.put("Бит (bit)", 0.125);
        infoMap.put("Килобит (Kb)", 128.0);
        infoMap.put("Мегабит (Mb)", 131072.0);
        infoMap.put("Гигабит (Gb)", 134217728.0);
        conversionMap.put("💾 Информация", infoMap);

        // Площадь (базовая: квадратный метр)
        unitsMap.put("📐 Площадь", new String[]{
                "Кв. метр (m²)",
                "Кв. километр (km²)",
                "Кв. сантиметр (cm²)",
                "Кв. миллиметр (mm²)",
                "Гектар (ha)",
                "Ар (a)",
                "Акр (ac)",
                "Кв. миля (mi²)",
                "Кв. ярд (yd²)",
                "Кв. фут (ft²)",
                "Кв. дюйм (in²)"
        });
        Map<String, Double> areaMap = new HashMap<>();
        areaMap.put("Кв. метр (m²)", 1.0);
        areaMap.put("Кв. километр (km²)", 1000000.0);
        areaMap.put("Кв. сантиметр (cm²)", 0.0001);
        areaMap.put("Кв. миллиметр (mm²)", 0.000001);
        areaMap.put("Гектар (ha)", 10000.0);
        areaMap.put("Ар (a)", 100.0);
        areaMap.put("Акр (ac)", 4046.8564224);
        areaMap.put("Кв. миля (mi²)", 2589988.110336);
        areaMap.put("Кв. ярд (yd²)", 0.83612736);
        areaMap.put("Кв. фут (ft²)", 0.09290304);
        areaMap.put("Кв. дюйм (in²)", 0.00064516);
        conversionMap.put("📐 Площадь", areaMap);

        // Скорость (базовая: метр в секунду)
        unitsMap.put("🚀 Скорость", new String[]{
                "Метр/сек (m/s)",
                "Километр/час (km/h)",
                "Миля/час (mph)",
                "Узел (kn)",
                "Фут/сек (ft/s)",
                "Метр/мин (m/min)",
                "Километр/мин (km/min)"
        });
        Map<String, Double> speedMap = new HashMap<>();
        speedMap.put("Метр/сек (m/s)", 1.0);
        speedMap.put("Километр/час (km/h)", 0.2777777778);
        speedMap.put("Миля/час (mph)", 0.44704);
        speedMap.put("Узел (kn)", 0.5144444444);
        speedMap.put("Фут/сек (ft/s)", 0.3048);
        speedMap.put("Метр/мин (m/min)", 0.0166666667);
        speedMap.put("Километр/мин (km/min)", 16.6666666667);
        conversionMap.put("🚀 Скорость", speedMap);

        // Давление (базовое: паскаль)
        unitsMap.put("⚡ Давление", new String[]{
                "Паскаль (Pa)",
                "Гектопаскаль (hPa)",
                "Килопаскаль (kPa)",
                "Мегапаскаль (MPa)",
                "Бар (bar)",
                "Миллибар (mbar)",
                "Атмосфера (atm)",
                "Миллиметр рт.ст. (mmHg)",
                "Фунт/кв. дюйм (psi)"
        });
        Map<String, Double> pressureMap = new HashMap<>();
        pressureMap.put("Паскаль (Pa)", 1.0);
        pressureMap.put("Гектопаскаль (hPa)", 100.0);
        pressureMap.put("Килопаскаль (kPa)", 1000.0);
        pressureMap.put("Мегапаскаль (MPa)", 1000000.0);
        pressureMap.put("Бар (bar)", 100000.0);
        pressureMap.put("Миллибар (mbar)", 100.0);
        pressureMap.put("Атмосфера (atm)", 101325.0);
        pressureMap.put("Миллиметр рт.ст. (mmHg)", 133.3223684);
        pressureMap.put("Фунт/кв. дюйм (psi)", 6894.7572931);
        conversionMap.put("⚡ Давление", pressureMap);

        // Энергия (базовая: джоуль)
        unitsMap.put("🔋 Энергия", new String[]{
                "Джоуль (J)",
                "Килоджоуль (kJ)",
                "Мегаджоуль (MJ)",
                "Калория (cal)",
                "Килокалория (kcal)",
                "Ватт-час (Wh)",
                "Киловатт-час (kWh)",
                "Электронвольт (eV)",
                "Британская тепловая единица (BTU)"
        });
        Map<String, Double> energyMap = new HashMap<>();
        energyMap.put("Джоуль (J)", 1.0);
        energyMap.put("Килоджоуль (kJ)", 1000.0);
        energyMap.put("Мегаджоуль (MJ)", 1000000.0);
        energyMap.put("Калория (cal)", 4.184);
        energyMap.put("Килокалория (kcal)", 4184.0);
        energyMap.put("Ватт-час (Wh)", 3600.0);
        energyMap.put("Киловатт-час (kWh)", 3600000.0);
        energyMap.put("Электронвольт (eV)", 1.602176634e-19);
        energyMap.put("Британская тепловая единица (BTU)", 1055.05585262);
        conversionMap.put("🔋 Энергия", energyMap);

        // Мощность (базовая: ватт)
        unitsMap.put("💡 Мощность", new String[]{
                "Ватт (W)",
                "Киловатт (kW)",
                "Мегаватт (MW)",
                "Гигаватт (GW)",
                "Лошадиная сила (л.с.)",
                "Ватт (механический)",
                "Килокалория/час (kcal/h)"
        });
        Map<String, Double> powerMap = new HashMap<>();
        powerMap.put("Ватт (W)", 1.0);
        powerMap.put("Киловатт (kW)", 1000.0);
        powerMap.put("Мегаватт (MW)", 1000000.0);
        powerMap.put("Гигаватт (GW)", 1000000000.0);
        powerMap.put("Лошадиная сила (л.с.)", 735.49875);
        powerMap.put("Ватт (механический)", 1.0);
        powerMap.put("Килокалория/час (kcal/h)", 1.163);
        conversionMap.put("💡 Мощность", powerMap);
    }

    // ==================== ИНИЦИАЛИЗАЦИЯ VIEW ====================
    private void initViews() {
        try {
            toolbar = findViewById(R.id.toolbar);
            if (toolbar != null) {
                setSupportActionBar(toolbar);
                if (getSupportActionBar() != null) {
                    getSupportActionBar().setTitle("📏 Конвертер единиц измерения");
                    getSupportActionBar().setDisplayHomeAsUpEnabled(true);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        categorySpinner = findViewById(R.id.categorySpinner);
        fromUnitSpinner = findViewById(R.id.fromUnitSpinner);
        toUnitSpinner = findViewById(R.id.toUnitSpinner);
        valueInput = findViewById(R.id.valueInput);
        resultText = findViewById(R.id.resultText);
        detailResult = findViewById(R.id.detailResult);
        btnConvert = findViewById(R.id.btnConvert);
    }

    private void setupSpinners() {
        // Категории
        ArrayAdapter<String> categoryAdapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                categories
        );
        categoryAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        categorySpinner.setAdapter(categoryAdapter);

        categorySpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                selectedCategory = categories[position];
                if (logger != null) {
                    logger.log("Category selected: " + selectedCategory);
                }
                updateUnits();
                clearResults();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        // Исходная единица
        fromUnitSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (logger != null) {
                    logger.log("From unit selected: " + currentUnits[position]);
                }
                clearResults();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        // Целевая единица
        toUnitSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (logger != null) {
                    logger.log("To unit selected: " + currentUnits[position]);
                }
                clearResults();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void updateUnits() {
        if (selectedCategory.equals("🌡️ Температура")) {
            currentUnits = unitsMap.get(selectedCategory);
        } else {
            currentUnits = unitsMap.get(selectedCategory);
        }

        if (currentUnits != null) {
            ArrayAdapter<String> unitAdapter = new ArrayAdapter<>(
                    this,
                    android.R.layout.simple_spinner_item,
                    currentUnits
            );
            unitAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            fromUnitSpinner.setAdapter(unitAdapter);
            toUnitSpinner.setAdapter(unitAdapter);

            // Устанавливаем вторую единицу как целевую (если есть)
            if (currentUnits.length > 1) {
                toUnitSpinner.setSelection(1);
            }
        }
    }

    private void setupListeners() {
        btnConvert.setOnClickListener(v -> convertUnits());
    }

    private void setDefaultValues() {
        valueInput.setText("1");
        clearResults();
    }

    private void clearResults() {
        resultText.setVisibility(View.GONE);
        resultText.setText("");
        detailResult.setText("");
    }

    // ==================== ОСНОВНАЯ ЛОГИКА КОНВЕРТАЦИИ ====================
    private void convertUnits() {
        try {
            String valueStr = valueInput.getText().toString().trim();
            if (valueStr.isEmpty()) {
                showError("Введите значение");
                return;
            }

            double value = Double.parseDouble(valueStr);
            String fromUnit = currentUnits[fromUnitSpinner.getSelectedItemPosition()];
            String toUnit = currentUnits[toUnitSpinner.getSelectedItemPosition()];

            if (fromUnit.equals(toUnit)) {
                showError("Выберите разные единицы измерения");
                return;
            }

            double result;

            if (selectedCategory.equals("🌡️ Температура")) {
                result = convertTemperature(value, fromUnit, toUnit);
            } else {
                result = convertLinear(value, fromUnit, toUnit);
            }

            // Форматируем результат
            DecimalFormat df = new DecimalFormat("#.########");
            String formattedResult = df.format(result);

            // Проверка на целое число
            String displayResult = formattedResult;
            if (result == Math.floor(result) && !Double.isInfinite(result)) {
                displayResult = String.valueOf((long) result);
            }

            // Детальная информация
            String details = "📊 " + value + " " + fromUnit + " → " + displayResult + " " + toUnit;

            resultText.setText("📌 Результат: " + displayResult + " " + toUnit);
            resultText.setVisibility(View.VISIBLE);
            detailResult.setText(details);

            if (logger != null) {
                logger.log("Unit conversion: " + value + " " + fromUnit + " → " + displayResult + " " + toUnit);
            }

        } catch (NumberFormatException e) {
            showError("Введите корректное числовое значение");
            if (logger != null) logger.logError("Number format error", e);
        } catch (Exception e) {
            showError("Ошибка: " + e.getMessage());
            if (logger != null) logger.logError("Conversion error", e);
        }
    }

    private double convertLinear(double value, String fromUnit, String toUnit) {
        Map<String, Double> conversionFactors = conversionMap.get(selectedCategory);
        if (conversionFactors == null) {
            return value;
        }

        Double fromFactor = conversionFactors.get(fromUnit);
        Double toFactor = conversionFactors.get(toUnit);

        if (fromFactor == null || toFactor == null) {
            return value;
        }

        // Конвертируем в базовую единицу, затем в целевую
        double baseValue = value * fromFactor;
        return baseValue / toFactor;
    }

    private double convertTemperature(double value, String fromUnit, String toUnit) {
        // Сначала конвертируем в Цельсий
        double celsius;
        switch (fromUnit) {
            case "Цельсий (°C)":
                celsius = value;
                break;
            case "Фаренгейт (°F)":
                celsius = (value - 32) * 5.0 / 9.0;
                break;
            case "Кельвин (K)":
                celsius = value - 273.15;
                break;
            case "Реомюр (°Ré)":
                celsius = value * 5.0 / 4.0;
                break;
            case "Ранкин (°R)":
                celsius = (value - 491.67) * 5.0 / 9.0;
                break;
            default:
                celsius = value;
        }

        // Конвертируем из Цельсия в целевую
        switch (toUnit) {
            case "Цельсий (°C)":
                return celsius;
            case "Фаренгейт (°F)":
                return celsius * 9.0 / 5.0 + 32;
            case "Кельвин (K)":
                return celsius + 273.15;
            case "Реомюр (°Ré)":
                return celsius * 4.0 / 5.0;
            case "Ранкин (°R)":
                return (celsius + 273.15) * 9.0 / 5.0;
            default:
                return celsius;
        }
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