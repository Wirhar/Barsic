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

import java.math.BigInteger;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MAS_BaseConverterActivity extends AppCompatActivity {

    // ==================== ПОЛЯ ====================
    private EditText inputNumber;
    private Spinner fromBaseSpinner, toBaseSpinner;
    private TextView resultText, detailResult, tableResult;
    private Button btnConvert;
    private Toolbar toolbar;

    private ParserLogger logger;

    // Доступные системы счисления
    private String[] bases = {
            "Двоичная (2)",
            "Троичная (3)",
            "Четверичная (4)",
            "Пятеричная (5)",
            "Шестеричная (6)",
            "Семеричная (7)",
            "Восьмеричная (8)",
            "Девятеричная (9)",
            "Десятичная (10)",
            "Одиннадцатеричная (11)",
            "Двенадцатеричная (12)",
            "Тринадцатеричная (13)",
            "Четырнадцатеричная (14)",
            "Пятнадцатеричная (15)",
            "Шестнадцатеричная (16)"
    };

    // Цифры для систем > 10
    private static final String DIGITS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";

    private int fromBase = 2;
    private int toBase = 10;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            setContentView(R.layout.activity_base_converter);
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Ошибка загрузки: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        try {
            logger = new ParserLogger(this, "BaseConverter");
            logger.log("BaseConverter created");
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
                    getSupportActionBar().setTitle("🔄 Конвертер систем счисления");
                    getSupportActionBar().setDisplayHomeAsUpEnabled(true);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        inputNumber = findViewById(R.id.inputNumber);
        fromBaseSpinner = findViewById(R.id.fromBaseSpinner);
        toBaseSpinner = findViewById(R.id.toBaseSpinner);
        resultText = findViewById(R.id.resultText);
        detailResult = findViewById(R.id.detailResult);
        tableResult = findViewById(R.id.tableResult);
        btnConvert = findViewById(R.id.btnConvert);
    }

    private void setupSpinners() {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                bases
        );
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);

        fromBaseSpinner.setAdapter(adapter);
        toBaseSpinner.setAdapter(adapter);

        fromBaseSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                fromBase = extractBase(bases[position]);
                updateInputHint();
                clearResults();
                if (logger != null) {
                    logger.log("From base selected: " + fromBase);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        toBaseSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                toBase = extractBase(bases[position]);
                clearResults();
                if (logger != null) {
                    logger.log("To base selected: " + toBase);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void updateInputHint() {
        String hint = "Введите число в системе " + fromBase;
        if (fromBase <= 10) {
            hint += " (цифры 0-" + (fromBase - 1) + ")";
        } else {
            hint += " (цифры 0-9 и A-" + DIGITS.charAt(fromBase - 1) + ")";
        }
        inputNumber.setHint(hint);
    }

    private int extractBase(String baseString) {
        int start = baseString.indexOf('(');
        int end = baseString.indexOf(')');
        if (start != -1 && end != -1) {
            return Integer.parseInt(baseString.substring(start + 1, end));
        }
        return 10;
    }

    private void setupListeners() {
        btnConvert.setOnClickListener(v -> convertNumber());
    }

    private void setDefaultValues() {
        fromBaseSpinner.setSelection(7); // Восьмеричная
        toBaseSpinner.setSelection(8);   // Десятичная
        inputNumber.setText("1010");
        clearResults();
        updateInputHint();
    }

    private void clearResults() {
        resultText.setVisibility(View.GONE);
        resultText.setText("");
        detailResult.setText("");
        tableResult.setText("");
    }

    // ==================== ОСНОВНАЯ ЛОГИКА КОНВЕРТАЦИИ ====================
    private void convertNumber() {
        try {
            String number = inputNumber.getText().toString().trim();

            if (number.isEmpty()) {
                showError("Введите число");
                return;
            }

            // Проверка валидности числа для исходной системы
            if (!isValidNumber(number, fromBase)) {
                showError("Число содержит недопустимые символы для системы " + fromBase);
                return;
            }

            // Конвертация в десятичную систему
            BigInteger decimalValue = convertToDecimal(number, fromBase);

            // Конвертация из десятичной в целевую систему
            String result = convertFromDecimal(decimalValue, toBase);

            // Показываем результат
            resultText.setText("📌 Результат: " + result);
            resultText.setVisibility(View.VISIBLE);

            // Детальная информация
            String details = "🔹 " + number + " (" + fromBase + ") → " + result + " (" + toBase + ")\n";
            details += "🔹 Десятичное представление: " + decimalValue.toString() + " (10)";
            detailResult.setText(details);

            // Показываем таблицу соответствий
            showConversionTable(number, decimalValue, result);

            if (logger != null) {
                logger.log("Conversion: " + number + " (base " + fromBase + ") → " + 
                          result + " (base " + toBase + ") = " + decimalValue.toString());
            }

        } catch (NumberFormatException e) {
            showError("Ошибка: число слишком большое");
            if (logger != null) logger.logError("Number format error", e);
        } catch (Exception e) {
            showError("Ошибка: " + e.getMessage());
            if (logger != null) logger.logError("Conversion error", e);
        }
    }

    /**
     * Проверяет, что число содержит только допустимые символы для данной системы
     */
    private boolean isValidNumber(String number, int base) {
        if (number == null || number.isEmpty()) return false;

        String upperNumber = number.toUpperCase();
        String validDigits = DIGITS.substring(0, base);

        for (char c : upperNumber.toCharArray()) {
            if (validDigits.indexOf(c) == -1) {
                return false;
            }
        }
        return true;
    }

    /**
     * Конвертирует число из любой системы в десятичную
     */
    private BigInteger convertToDecimal(String number, int base) {
        String upperNumber = number.toUpperCase();
        BigInteger result = BigInteger.ZERO;
        BigInteger baseBig = BigInteger.valueOf(base);

        for (int i = 0; i < upperNumber.length(); i++) {
            char c = upperNumber.charAt(i);
            int digitValue = DIGITS.indexOf(c);

            if (digitValue < 0 || digitValue >= base) {
                throw new NumberFormatException("Invalid digit: " + c);
            }

            result = result.multiply(baseBig).add(BigInteger.valueOf(digitValue));
        }

        return result;
    }

    /**
     * Конвертирует десятичное число в любую систему
     */
    private String convertFromDecimal(BigInteger decimal, int base) {
        if (decimal.equals(BigInteger.ZERO)) {
            return "0";
        }

        BigInteger baseBig = BigInteger.valueOf(base);
        StringBuilder result = new StringBuilder();
        BigInteger temp = decimal;

        while (!temp.equals(BigInteger.ZERO)) {
            int remainder = temp.mod(baseBig).intValue();
            result.insert(0, DIGITS.charAt(remainder));
            temp = temp.divide(baseBig);
        }

        return result.toString();
    }

    /**
     * Показывает таблицу соответствий для быстрой конвертации
     */
    private void showConversionTable(String originalNumber, BigInteger decimalValue, String result) {
        StringBuilder table = new StringBuilder();

        // Заголовок
        table.append("📊 Соответствия для ").append(originalNumber).append(":\n\n");

        // Показываем в разных системах
        int[] basesToShow = {2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16};

        for (int base : basesToShow) {
            String converted = convertFromDecimal(decimalValue, base);
            String baseName = getBaseName(base);
            table.append(String.format("%-12s", baseName)).append(" → ").append(converted).append("\n");
        }

        tableResult.setText(table.toString());
    }

    private String getBaseName(int base) {
        switch (base) {
            case 2: return "Двоичная (2)";
            case 3: return "Троичная (3)";
            case 4: return "Четверичная (4)";
            case 5: return "Пятеричная (5)";
            case 6: return "Шестеричная (6)";
            case 7: return "Семеричная (7)";
            case 8: return "Восьмеричная (8)";
            case 9: return "Девятеричная (9)";
            case 10: return "Десятичная (10)";
            case 11: return "Одиннадцатеричная (11)";
            case 12: return "Двенадцатеричная (12)";
            case 13: return "Тринадцатеричная (13)";
            case 14: return "Четырнадцатеричная (14)";
            case 15: return "Пятнадцатеричная (15)";
            case 16: return "Шестнадцатеричная (16)";
            default: return base + " (?)";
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