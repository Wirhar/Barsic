package com.my.rnbarsic;

import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;

public class MAS_FractionConverterActivity extends AppCompatActivity {

    // ==================== ПОЛЯ ====================
    private EditText sourceDenominator;    // Знаменатель исходной дроби (например, 12)
    private EditText decimalValue;         // Значение в десятичной записи (например, 0.213)
    private EditText targetDenominator;    // Целевой знаменатель (например, 10)
    private TextView resultText;
    private TextView detailResult;
    private Button btnConvert;
    private Toolbar toolbar;

    private ParserLogger logger;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            setContentView(R.layout.activity_fraction_converter);
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Ошибка загрузки: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        try {
            logger = new ParserLogger(this, "FractionConverter");
            logger.log("FractionConverter created");
        } catch (Exception e) {
            e.printStackTrace();
        }

        initViews();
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
                    getSupportActionBar().setTitle("📐 Конвертер дробей");
                    getSupportActionBar().setDisplayHomeAsUpEnabled(true);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        sourceDenominator = findViewById(R.id.sourceDenominator);
        decimalValue = findViewById(R.id.decimalValue);
        targetDenominator = findViewById(R.id.targetDenominator);
        resultText = findViewById(R.id.resultText);
        detailResult = findViewById(R.id.detailResult);
        btnConvert = findViewById(R.id.btnConvert);
    }

    private void setupListeners() {
        btnConvert.setOnClickListener(v -> convertFraction());
    }

    private void setDefaultValues() {
        sourceDenominator.setText("12");
        decimalValue.setText("0.213");
        targetDenominator.setText("10");
        clearResults();
    }

    private void clearResults() {
        resultText.setVisibility(View.GONE);
        resultText.setText("");
        detailResult.setText("");
    }

    // ==================== ОСНОВНАЯ ЛОГИКА КОНВЕРТАЦИИ ====================
    private void convertFraction() {
        try {
            String sourceDenomStr = sourceDenominator.getText().toString().trim();
            String decimalStr = decimalValue.getText().toString().trim();
            String targetDenomStr = targetDenominator.getText().toString().trim();

            // Проверка ввода
            if (sourceDenomStr.isEmpty()) {
                showError("Введите знаменатель исходной дроби");
                return;
            }
            if (decimalStr.isEmpty()) {
                showError("Введите десятичное значение");
                return;
            }
            if (targetDenomStr.isEmpty()) {
                showError("Введите целевой знаменатель");
                return;
            }

            int sourceDenom = Integer.parseInt(sourceDenomStr);
            double decimal = Double.parseDouble(decimalStr);
            int targetDenom = Integer.parseInt(targetDenomStr);

            if (sourceDenom <= 0) {
                showError("Знаменатель должен быть больше 0");
                return;
            }
            if (targetDenom <= 0) {
                showError("Целевой знаменатель должен быть больше 0");
                return;
            }

            // ============================================================
            // ЛОГИКА РАСЧЁТА:
            // 1. Исходная дробь: числитель/знаменатель = десятичное значение
            // 2. Находим числитель: числитель = десятичное значение × знаменатель
            // 3. Затем пересчитываем с новым знаменателем:
            //    новое значение = числитель / новый знаменатель
            // ============================================================

            // Шаг 1: Находим числитель исходной дроби
            BigDecimal sourceDenomBD = new BigDecimal(sourceDenom);
            BigDecimal decimalBD = new BigDecimal(decimalStr);
            BigDecimal numerator = decimalBD.multiply(sourceDenomBD);
            
            // Округляем числитель до 10 знаков для точности
            numerator = numerator.setScale(10, RoundingMode.HALF_UP);

            // Шаг 2: Вычисляем новое десятичное значение с целевым знаменателем
            BigDecimal targetDenomBD = new BigDecimal(targetDenom);
            BigDecimal result = numerator.divide(targetDenomBD, 10, RoundingMode.HALF_UP);
            
            // Округляем до 7 знаков после запятой
            result = result.setScale(7, RoundingMode.HALF_UP);

            // Форматируем результат
            DecimalFormat df = new DecimalFormat("#.0000000");
            String formattedResult = df.format(result);

            // Детальная информация
            String details = "📊 Исходная дробь:\n";
            details += "   🔹 Знаменатель: " + sourceDenom + "\n";
            details += "   🔹 Десятичное значение: " + decimalStr + "\n";
            details += "   🔹 Числитель: " + decimalStr + " × " + sourceDenom + " = " + numerator.toPlainString() + "\n\n";
            details += "📊 Пересчёт с новым знаменателем:\n";
            details += "   🔹 Целевой знаменатель: " + targetDenom + "\n";
            details += "   🔹 " + numerator.toPlainString() + " / " + targetDenom + " = " + formattedResult;

            // Проверка на целое число (если результат целый, убираем .0000000)
            String displayResult = formattedResult;
            if (result.stripTrailingZeros().scale() <= 0) {
                displayResult = result.stripTrailingZeros().toPlainString();
            }

            // Показываем результат
            resultText.setText("📌 Результат: " + displayResult);
            resultText.setVisibility(View.VISIBLE);
            detailResult.setText(details);

            if (logger != null) {
                logger.log("Fraction conversion: " + decimalStr + " (denom=" + sourceDenom + 
                          ") → " + displayResult + " (denom=" + targetDenom + ")");
            }

        } catch (NumberFormatException e) {
            showError("Введите корректные числовые значения");
            if (logger != null) logger.logError("Number format error", e);
        } catch (Exception e) {
            showError("Ошибка: " + e.getMessage());
            if (logger != null) logger.logError("Conversion error", e);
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