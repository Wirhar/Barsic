package com.my.rnbarsic;

import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import java.text.DecimalFormat;

public class MAS_WorkTimeCalculatorActivity extends AppCompatActivity {

    // ==================== ПОЛЯ ====================
    // Вкладки
    private TextView tabTotal, tabCalculator, tabDifference;
    private LinearLayout totalMode, calculatorMode, differenceMode;

    // Вкладка "Суммарное время"
    private EditText totalStartHour, totalStartMinute, totalEndHour, totalEndMinute, totalPeopleCount;
    private TextView totalResult, totalSumResult;
    private Button btnTotalCalculate, btnResetTotal;

    // Вкладка "Калькулятор"
    private EditText startHour, startMinute, endHour, endMinute, breakMinutes;
    private TextView resultText, detailResult;
    private Button btnCalculate;

    // Вкладка "Разница"
    private EditText time1Hour, time1Minute, time2Hour, time2Minute;
    private TextView diffResult;
    private Button btnCalcDifference;

    private Toolbar toolbar;

    // Данные для суммирования
    private java.util.List<Double> sessionResults = new java.util.ArrayList<>();
    private double totalSum = 0.0;

    private ParserLogger logger;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            setContentView(R.layout.activity_work_time_calculator);
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Ошибка загрузки: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        try {
            logger = new ParserLogger(this, "WorkTimeCalculator");
            logger.log("WorkTimeCalculator created");
        } catch (Exception e) {
            e.printStackTrace();
        }

        initViews();
        setupListeners();
        setupTabs();

        // Устанавливаем стартовые значения
        setDefaultTotalValues();

        // По умолчанию показываем вкладку "Суммарное время"
        showTab(0);
    }

    // ==================== УСТАНОВКА СТАРТОВЫХ ЗНАЧЕНИЙ ====================
    private void setDefaultTotalValues() {
        // Время начала: 08:00
        totalStartHour.setText("08");
        totalStartMinute.setText("00");
        // Время окончания: 17:00
        totalEndHour.setText("17");
        totalEndMinute.setText("00");
        // Количество человек: 1
        totalPeopleCount.setText("1");
    }

    // ==================== ИНИЦИАЛИЗАЦИЯ ====================
    private void initViews() {
        try {
            toolbar = findViewById(R.id.toolbar);
            if (toolbar != null) {
                setSupportActionBar(toolbar);
                if (getSupportActionBar() != null) {
                    getSupportActionBar().setTitle("⏱ Калькулятор времени");
                    getSupportActionBar().setDisplayHomeAsUpEnabled(true);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        // Вкладки
        tabTotal = findViewById(R.id.tabTotal);
        tabCalculator = findViewById(R.id.tabCalculator);
        tabDifference = findViewById(R.id.tabDifference);
        totalMode = findViewById(R.id.totalMode);
        calculatorMode = findViewById(R.id.calculatorMode);
        differenceMode = findViewById(R.id.differenceMode);

        // Вкладка "Суммарное время"
        totalStartHour = findViewById(R.id.totalStartHour);
        totalStartMinute = findViewById(R.id.totalStartMinute);
        totalEndHour = findViewById(R.id.totalEndHour);
        totalEndMinute = findViewById(R.id.totalEndMinute);
        totalPeopleCount = findViewById(R.id.totalPeopleCount);
        totalResult = findViewById(R.id.totalResult);
        totalSumResult = findViewById(R.id.totalSumResult);
        btnTotalCalculate = findViewById(R.id.btnTotalCalculate);
        btnResetTotal = findViewById(R.id.btnResetTotal);

        // Вкладка "Калькулятор"
        startHour = findViewById(R.id.startHour);
        startMinute = findViewById(R.id.startMinute);
        endHour = findViewById(R.id.endHour);
        endMinute = findViewById(R.id.endMinute);
        breakMinutes = findViewById(R.id.breakMinutes);
        resultText = findViewById(R.id.resultText);
        detailResult = findViewById(R.id.detailResult);
        btnCalculate = findViewById(R.id.btnCalculate);

        // Вкладка "Разница"
        time1Hour = findViewById(R.id.time1Hour);
        time1Minute = findViewById(R.id.time1Minute);
        time2Hour = findViewById(R.id.time2Hour);
        time2Minute = findViewById(R.id.time2Minute);
        diffResult = findViewById(R.id.diffResult);
        btnCalcDifference = findViewById(R.id.btnCalcDifference);
    }

    private void setupListeners() {
        // Вкладка "Суммарное время"
        btnTotalCalculate.setOnClickListener(v -> calculateTotalTime());
        btnResetTotal.setOnClickListener(v -> resetTotalSum());

        // Вкладка "Калькулятор"
        btnCalculate.setOnClickListener(v -> calculateWorkTime());

        // Вкладка "Разница"
        btnCalcDifference.setOnClickListener(v -> calculateTimeDifference());
    }

    private void setupTabs() {
        tabTotal.setOnClickListener(v -> showTab(0));
        tabCalculator.setOnClickListener(v -> showTab(1));
        tabDifference.setOnClickListener(v -> showTab(2));
    }

    // ==================== ПЕРЕКЛЮЧЕНИЕ ВКЛАДОК ====================
    private void showTab(int tabIndex) {
        // Сбрасываем цвета всех вкладок
        tabTotal.setBackgroundColor(getColor(android.R.color.transparent));
        tabCalculator.setBackgroundColor(getColor(android.R.color.transparent));
        tabDifference.setBackgroundColor(getColor(android.R.color.transparent));
        tabTotal.setTextColor(getColor(android.R.color.darker_gray));
        tabCalculator.setTextColor(getColor(android.R.color.darker_gray));
        tabDifference.setTextColor(getColor(android.R.color.darker_gray));

        // Скрываем все вкладки
        totalMode.setVisibility(View.GONE);
        calculatorMode.setVisibility(View.GONE);
        differenceMode.setVisibility(View.GONE);

        // Показываем нужную
        switch (tabIndex) {
            case 0:
                tabTotal.setBackgroundColor(getColor(android.R.color.holo_blue_light));
                tabTotal.setTextColor(getColor(android.R.color.white));
                totalMode.setVisibility(View.VISIBLE);
                if (getSupportActionBar() != null) {
                    getSupportActionBar().setTitle("⏱ Суммарное время");
                }
                break;
            case 1:
                tabCalculator.setBackgroundColor(getColor(android.R.color.holo_blue_light));
                tabCalculator.setTextColor(getColor(android.R.color.white));
                calculatorMode.setVisibility(View.VISIBLE);
                if (getSupportActionBar() != null) {
                    getSupportActionBar().setTitle("⏱ Калькулятор времени");
                }
                break;
            case 2:
                tabDifference.setBackgroundColor(getColor(android.R.color.holo_blue_light));
                tabDifference.setTextColor(getColor(android.R.color.white));
                differenceMode.setVisibility(View.VISIBLE);
                if (getSupportActionBar() != null) {
                    getSupportActionBar().setTitle("⏱ Разница времени");
                }
                break;
        }
    }

    // ==================== РАССЧЕТ СУММАРНОГО ВРЕМЕНИ (ОБНОВЛЁННЫЙ) ====================
    private void calculateTotalTime() {
        try {
            int startH = getIntValue(totalStartHour, 0, 23);
            int startM = getIntValue(totalStartMinute, 0, 59);
            int endH = getIntValue(totalEndHour, 0, 23);
            int endM = getIntValue(totalEndMinute, 0, 59);
            int people = getIntValue(totalPeopleCount, 1, 9999);

            if (startH < 0 || startM < 0 || endH < 0 || endM < 0) {
                Toast.makeText(this, "Введите корректные значения", Toast.LENGTH_SHORT).show();
                return;
            }

            int startTotal = startH * 60 + startM;
            int endTotal = endH * 60 + endM;

            // Если время окончания меньше начала, считаем что это следующий день
            if (endTotal < startTotal) {
                endTotal += 24 * 60;
            }

            int workMinutes = endTotal - startTotal;

            // Умножаем на количество человек
            double totalMinutes = workMinutes * people;

            // Результат в минутах (целое число)
            int totalMinutesInt = (int) totalMinutes;

            // Результат в часах с 7 знаками после запятой
            DecimalFormat df = new DecimalFormat("#.0000000");
            String hoursFormatted = df.format(totalMinutes / 60.0);

            // Строим результат
            String result = "⏱ Общее время:\n" +
                    "📌 " + totalMinutesInt + " минут\n" +
                    "📌 " + hoursFormatted + " часов\n" +
                    "👥 " + people + " чел.";

            totalResult.setText(result);
            totalResult.setVisibility(View.VISIBLE);

            // Добавляем в сумму сессии
            sessionResults.add(totalMinutes);
            totalSum += totalMinutes;

            // Обновляем суммарный итог
            updateTotalSum();

            // Показываем кнопку сброса
            btnResetTotal.setVisibility(View.VISIBLE);

            if (logger != null) {
                logger.log("Total time: " + totalMinutes + " min, " + hoursFormatted + " h, people=" + people);
            }

            // ========== ПЕРЕНОС ВРЕМЕНИ ОКОНЧАНИЯ В НАЧАЛО ==========
            // Сохраняем текущие значения окончания
            String endHourText = totalEndHour.getText().toString().trim();
            String endMinuteText = totalEndMinute.getText().toString().trim();

            // Если поля окончания не пустые, переносим в начало
            if (!endHourText.isEmpty() && !endMinuteText.isEmpty()) {
                totalStartHour.setText(endHourText);
                totalStartMinute.setText(endMinuteText);
            }

            // Очищаем поля окончания
            totalEndHour.setText("");
            totalEndMinute.setText("");

            // Устанавливаем фокус на поле "Час окончания" для быстрого ввода
            totalEndHour.requestFocus();

        } catch (NumberFormatException e) {
            Toast.makeText(this, "Введите числовые значения", Toast.LENGTH_SHORT).show();
            if (logger != null) logger.logError("Number format error", e);
        } catch (Exception e) {
            Toast.makeText(this, "Ошибка: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            if (logger != null) logger.logError("Calculation error", e);
        }
    }

    private void updateTotalSum() {
        if (sessionResults.isEmpty()) {
            totalSumResult.setVisibility(View.GONE);
            return;
        }

        double totalMinutes = totalSum;
        double totalHours = totalMinutes / 60.0;

        // 7 знаков после запятой для суммарного итога
        DecimalFormat df = new DecimalFormat("#.0000000");
        String hoursFormatted = df.format(totalHours);

        totalSumResult.setText("📊 " + (int) totalMinutes + " минут  |  " + hoursFormatted + " часов\n" +
                "📝 Всего расчётов: " + sessionResults.size());
        totalSumResult.setVisibility(View.VISIBLE);
    }

    private void resetTotalSum() {
        sessionResults.clear();
        totalSum = 0.0;
        totalSumResult.setVisibility(View.GONE);
        totalResult.setVisibility(View.GONE);
        btnResetTotal.setVisibility(View.GONE);
        
        // Восстанавливаем стартовые значения
        setDefaultTotalValues();
        
        Toast.makeText(this, "🔄 Итог сброшен", Toast.LENGTH_SHORT).show();
        if (logger != null) logger.log("Total sum reset");
    }

    // ==================== РАССЧЕТ РАБОЧЕГО ВРЕМЕНИ ====================
    private void calculateWorkTime() {
        try {
            int startH = getIntValue(startHour, 0, 23);
            int startM = getIntValue(startMinute, 0, 59);
            int endH = getIntValue(endHour, 0, 23);
            int endM = getIntValue(endMinute, 0, 59);
            int breakMin = getIntValue(breakMinutes, 0, 999);

            if (startH < 0 || startM < 0 || endH < 0 || endM < 0) {
                Toast.makeText(this, "Введите корректные значения", Toast.LENGTH_SHORT).show();
                return;
            }

            int startTotal = startH * 60 + startM;
            int endTotal = endH * 60 + endM;

            if (endTotal < startTotal) {
                endTotal += 24 * 60;
            }

            int workMinutes = endTotal - startTotal - breakMin;

            if (workMinutes < 0) {
                resultText.setText("⚠️ Перерыв больше рабочего времени!");
                resultText.setVisibility(View.VISIBLE);
                detailResult.setText("");
                return;
            }

            int hours = workMinutes / 60;
            int minutes = workMinutes % 60;

            String result = "";
            if (hours > 0) {
                result += hours + " ч ";
            }
            result += minutes + " мин";

            resultText.setText("⏱ " + result);
            resultText.setVisibility(View.VISIBLE);

            String details = "Начало: " + padZero(startH) + ":" + padZero(startM) + "\n" +
                    "Окончание: " + padZero(endH) + ":" + padZero(endM) + "\n" +
                    "Перерыв: " + breakMin + " мин";
            detailResult.setText(details);

            if (logger != null) {
                logger.log("Calculated work time: " + result + " (start=" + startH + ":" + startM +
                        ", end=" + endH + ":" + endM + ", break=" + breakMin + ")");
            }

        } catch (NumberFormatException e) {
            Toast.makeText(this, "Введите числовые значения", Toast.LENGTH_SHORT).show();
            if (logger != null) logger.logError("Number format error", e);
        } catch (Exception e) {
            Toast.makeText(this, "Ошибка: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            if (logger != null) logger.logError("Calculation error", e);
        }
    }

    // ==================== РАССЧЕТ РАЗНИЦЫ ВРЕМЕНИ ====================
    private void calculateTimeDifference() {
        try {
            int t1H = getIntValue(time1Hour, 0, 23);
            int t1M = getIntValue(time1Minute, 0, 59);
            int t2H = getIntValue(time2Hour, 0, 23);
            int t2M = getIntValue(time2Minute, 0, 59);

            if (t1H < 0 || t1M < 0 || t2H < 0 || t2M < 0) {
                Toast.makeText(this, "Введите корректные значения", Toast.LENGTH_SHORT).show();
                return;
            }

            int t1Total = t1H * 60 + t1M;
            int t2Total = t2H * 60 + t2M;

            int diff = Math.abs(t2Total - t1Total);
            int hours = diff / 60;
            int minutes = diff % 60;

            String result = "";
            if (hours > 0) {
                result += hours + " ч ";
            }
            result += minutes + " мин";

            diffResult.setText("📊 Разница: " + result);
            diffResult.setVisibility(View.VISIBLE);

            if (logger != null) {
                logger.log("Time difference: " + result + " (t1=" + t1H + ":" + t1M + ", t2=" + t2H + ":" + t2M + ")");
            }

        } catch (NumberFormatException e) {
            Toast.makeText(this, "Введите числовые значения", Toast.LENGTH_SHORT).show();
            if (logger != null) logger.logError("Number format error", e);
        } catch (Exception e) {
            Toast.makeText(this, "Ошибка: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            if (logger != null) logger.logError("Calculation error", e);
        }
    }

    // ==================== ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ ====================
    private int getIntValue(EditText editText, int min, int max) {
        try {
            String text = editText.getText().toString().trim();
            if (text.isEmpty()) return 0;
            int value = Integer.parseInt(text);
            if (value < min) return min;
            if (value > max) return max;
            return value;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private String padZero(int value) {
        return value < 10 ? "0" + value : String.valueOf(value);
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