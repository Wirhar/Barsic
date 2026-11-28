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
import java.util.ArrayList;
import java.util.List;

public class MAS_MotorCurrentCalculatorActivity extends AppCompatActivity {

    // ==================== ПОЛЯ ====================
    private EditText motorPower, motorVoltage, motorSpeed, motorFrequency;
    private EditText motorEfficiency, motorCosPhi, motorExcitationCurrent;
    private EditText motorStartupFactor, motorOverloadFactor;
    private Spinner motorType, noLoadMethod;
    private TextView motorResult, motorDetailResult, motorRecommendation;
    private TextView frequencyLabel, cosphiLabel, excitationLabel;
    private Button btnCalculate;

    private Toolbar toolbar;

    private ParserLogger logger;

    // Данные для спиннеров
    private String[] motorTypes = {
            "Асинхронный трёхфазный",
            "Асинхронный однофазный",
            "Синхронный трёхфазный",
            "Синхронный однофазный",
            "Двигатель постоянного тока с независимым возбуждением",
            "Двигатель постоянного тока с параллельным возбуждением",
            "Двигатель постоянного тока с последовательным возбуждением",
            "Двигатель постоянного тока со смешанным возбуждением"
    };
    
    private String[] noLoadMethods = {
            "По паспортным данным (Iхх ≈ 20-40% от Iном)",
            "По эмпирической формуле (Iхх ≈ 0.3 × Iном)"
    };
    
    private int selectedMotorType = 0;
    private int selectedNoLoadMethod = 0;

    // Константы
    private static final double SQRT3 = Math.sqrt(3);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            setContentView(R.layout.activity_motor_current_calculator);
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Ошибка загрузки: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        try {
            logger = new ParserLogger(this, "MotorCurrentCalculator");
            logger.log("MotorCurrentCalculator created");
        } catch (Exception e) {
            e.printStackTrace();
        }

        initViews();
        setupSpinners();
        setupListeners();
        setDefaultValues();
        updateUIVisibility();
    }

    // ==================== ИНИЦИАЛИЗАЦИЯ ====================
    private void initViews() {
        try {
            toolbar = findViewById(R.id.toolbar);
            if (toolbar != null) {
                setSupportActionBar(toolbar);
                if (getSupportActionBar() != null) {
                    getSupportActionBar().setTitle("⚡ Расчёт параметров двигателя");
                    getSupportActionBar().setDisplayHomeAsUpEnabled(true);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        motorPower = findViewById(R.id.motorPower);
        motorVoltage = findViewById(R.id.motorVoltage);
        motorSpeed = findViewById(R.id.motorSpeed);
        motorFrequency = findViewById(R.id.motorFrequency);
        motorEfficiency = findViewById(R.id.motorEfficiency);
        motorCosPhi = findViewById(R.id.motorCosPhi);
        motorExcitationCurrent = findViewById(R.id.motorExcitationCurrent);
        motorType = findViewById(R.id.motorType);
        noLoadMethod = findViewById(R.id.noLoadMethod);
        motorStartupFactor = findViewById(R.id.motorStartupFactor);
        motorOverloadFactor = findViewById(R.id.motorOverloadFactor);
        motorResult = findViewById(R.id.motorResult);
        motorDetailResult = findViewById(R.id.motorDetailResult);
        motorRecommendation = findViewById(R.id.motorRecommendation);
        btnCalculate = findViewById(R.id.btnMotorCalculate);
        
        frequencyLabel = findViewById(R.id.frequencyLabel);
        cosphiLabel = findViewById(R.id.cosphiLabel);
        excitationLabel = findViewById(R.id.excitationLabel);
    }

    private void setupSpinners() {
        // Настройка спиннера типа двигателя
        ArrayAdapter<String> motorTypeAdapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                motorTypes
        );
        motorTypeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        motorType.setAdapter(motorTypeAdapter);

        motorType.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                selectedMotorType = position;
                if (logger != null) {
                    logger.log("Motor type selected: " + motorTypes[position]);
                }
                updateUIVisibility();
                clearResults();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        // Настройка спиннера метода расчёта тока ХХ
        ArrayAdapter<String> noLoadAdapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                noLoadMethods
        );
        noLoadAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        noLoadMethod.setAdapter(noLoadAdapter);

        noLoadMethod.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                selectedNoLoadMethod = position;
                if (logger != null) {
                    logger.log("No-load method selected: " + noLoadMethods[position]);
                }
                clearResults();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void setupListeners() {
        btnCalculate.setOnClickListener(v -> calculateMotorParameters());
    }

    private void setDefaultValues() {
        motorPower.setText("5.5");
        motorVoltage.setText("380");
        motorSpeed.setText("1500");
        motorFrequency.setText("50");
        motorEfficiency.setText("87");
        motorCosPhi.setText("0.86");
        motorExcitationCurrent.setText("0");
        motorStartupFactor.setText("6.0");
        motorOverloadFactor.setText("1.2");
    }

    private void clearResults() {
        motorResult.setVisibility(View.GONE);
        motorRecommendation.setVisibility(View.GONE);
        motorDetailResult.setText("");
    }

    // ==================== ОБНОВЛЕНИЕ UI ====================
    private void updateUIVisibility() {
        boolean isAC = selectedMotorType < 4; // 0-3: переменный ток
        boolean isDC = selectedMotorType >= 4; // 4-7: постоянный ток
        boolean isThreePhase = selectedMotorType == 0 || selectedMotorType == 2;
        boolean isSinglePhase = selectedMotorType == 1 || selectedMotorType == 3;
        boolean isSynchronous = selectedMotorType == 2 || selectedMotorType == 3;
        boolean isInduction = selectedMotorType == 0 || selectedMotorType == 1;

        // Частота нужна только для переменного тока
        frequencyLabel.setVisibility(isAC ? View.VISIBLE : View.GONE);
        motorFrequency.setVisibility(isAC ? View.VISIBLE : View.GONE);
        
        // cos φ нужен только для переменного тока
        cosphiLabel.setVisibility(isAC ? View.VISIBLE : View.GONE);
        motorCosPhi.setVisibility(isAC ? View.VISIBLE : View.GONE);
        
        // Ток возбуждения нужен для синхронных и DC двигателей
        excitationLabel.setVisibility((isSynchronous || isDC) ? View.VISIBLE : View.GONE);
        motorExcitationCurrent.setVisibility((isSynchronous || isDC) ? View.VISIBLE : View.GONE);

        // Названия полей
        if (isDC) {
            cosphiLabel.setText("⚡ Ток якоря (А):");
        } else {
            cosphiLabel.setText("⚡ Коэффициент мощности (cos φ):");
        }

        if (isSynchronous) {
            frequencyLabel.setText("⚡ Частота сети (Гц):");
        } else if (isAC) {
            frequencyLabel.setText("⚡ Частота сети (Гц):");
        }
    }

    // ==================== ОСНОВНОЙ РАССЧЁТ ====================
    private void calculateMotorParameters() {
        try {
            // Получаем значения
            double power = getDoubleValue(motorPower, 0.1, 10000);
            double voltage = getDoubleValue(motorVoltage, 1, 10000);
            double speed = getDoubleValue(motorSpeed, 1, 100000);
            double frequency = getDoubleValue(motorFrequency, 1, 1000);
            double efficiency = getDoubleValue(motorEfficiency, 1, 100);
            double cosPhi = getDoubleValue(motorCosPhi, 0.1, 1);
            double excitationCurrent = getDoubleValue(motorExcitationCurrent, 0, 1000);
            double startupFactor = getDoubleValue(motorStartupFactor, 1, 15);
            double overloadFactor = getDoubleValue(motorOverloadFactor, 1, 3);

            // Проверка корректности
            if (power <= 0) {
                showError("Мощность должна быть больше 0");
                return;
            }
            if (voltage <= 0) {
                showError("Напряжение должно быть больше 0");
                return;
            }
            if (speed <= 0) {
                showError("Обороты должны быть больше 0");
                return;
            }
            if (efficiency <= 0 || efficiency > 100) {
                showError("КПД должен быть в диапазоне 1-100%");
                return;
            }
            
            boolean isAC = selectedMotorType < 4;
            boolean isDC = selectedMotorType >= 4;
            boolean isThreePhase = selectedMotorType == 0 || selectedMotorType == 2;
            boolean isSinglePhase = selectedMotorType == 1 || selectedMotorType == 3;
            boolean isSynchronous = selectedMotorType == 2 || selectedMotorType == 3;
            boolean isInduction = selectedMotorType == 0 || selectedMotorType == 1;
            
            if (isAC) {
                if (frequency <= 0) {
                    showError("Частота должна быть больше 0");
                    return;
                }
                if (cosPhi <= 0 || cosPhi > 1) {
                    showError("cos φ должен быть в диапазоне 0.1-1.0");
                    return;
                }
            }

            if (startupFactor < 1 || startupFactor > 15) {
                showError("Коэффициент пускового тока должен быть в диапазоне 1-15");
                return;
            }
            if (overloadFactor < 1 || overloadFactor > 3) {
                showError("Коэффициент перегрузки должен быть в диапазоне 1-3");
                return;
            }

            // Переводим КПД из процентов в доли
            double efficiencyDecimal = efficiency / 100.0;

            // ========== РАСЧЁТ НОМИНАЛЬНОГО ТОКА ==========
            double nominalCurrent = 0;
            String motorTypeName = motorTypes[selectedMotorType];
            String formula = "";

            if (isAC && isThreePhase && isInduction) {
                // Асинхронный трёхфазный
                nominalCurrent = power * 1000 / (SQRT3 * voltage * efficiencyDecimal * cosPhi);
                formula = "I = P / (√3 × U × η × cosφ)";
            } else if (isAC && isSinglePhase && isInduction) {
                // Асинхронный однофазный
                nominalCurrent = power * 1000 / (voltage * efficiencyDecimal * cosPhi);
                formula = "I = P / (U × η × cosφ)";
            } else if (isAC && isThreePhase && isSynchronous) {
                // Синхронный трёхфазный
                nominalCurrent = power * 1000 / (SQRT3 * voltage * efficiencyDecimal * cosPhi);
                // Добавляем ток возбуждения
                nominalCurrent += excitationCurrent;
                formula = "I = P / (√3 × U × η × cosφ) + Iв";
            } else if (isAC && isSinglePhase && isSynchronous) {
                // Синхронный однофазный
                nominalCurrent = power * 1000 / (voltage * efficiencyDecimal * cosPhi);
                nominalCurrent += excitationCurrent;
                formula = "I = P / (U × η × cosφ) + Iв";
            } else if (isDC) {
                // Двигатели постоянного тока
                // I = P / (U × η) + Iв (для двигателей с возбуждением)
                double armatureCurrent = power * 1000 / (voltage * efficiencyDecimal);
                nominalCurrent = armatureCurrent + excitationCurrent;
                
                String excitationType = "";
                switch (selectedMotorType) {
                    case 4: excitationType = "независимым"; break;
                    case 5: excitationType = "параллельным"; break;
                    case 6: excitationType = "последовательным"; break;
                    case 7: excitationType = "смешанным"; break;
                }
                formula = "I = P / (U × η) + Iв (с " + excitationType + " возбуждением)";
            }

            // ========== РАСЧЁТ ПАРАМЕТРОВ ==========
            // Количество пар полюсов (только для AC)
            double polePairs = 0;
            int polePairsInt = 0;
            int poles = 0;
            double syncSpeedCalculated = 0;
            double slip = 0;
            
            if (isAC) {
                polePairs = (120 * frequency) / speed;
                polePairsInt = (int) Math.round(polePairs);
                if (polePairsInt < 1) polePairsInt = 1;
                syncSpeedCalculated = (120 * frequency) / polePairsInt;
                poles = polePairsInt * 2;
                slip = (syncSpeedCalculated - speed) / syncSpeedCalculated * 100;
            } else {
                // Для DC двигателей
                polePairsInt = 0;
                poles = 0;
                syncSpeedCalculated = 0;
                slip = 0;
            }

            // ========== РАСЧЁТ КРУТЯЩЕГО МОМЕНТА ==========
            double torque = (9550 * power) / speed;

            // ========== РАСЧЁТ ТОКА ХОЛОСТОГО ХОДА ==========
            double noLoadCurrent = calculateNoLoadCurrent(nominalCurrent, power, voltage, selectedMotorType);

            // Пусковой ток
            double startupCurrent = nominalCurrent * startupFactor;

            // Ток перегрузки
            double overloadCurrent = nominalCurrent * overloadFactor;

            // Рекомендуемый автомат
            double recommendedBreaker = Math.ceil(nominalCurrent / 5) * 5;
            if (recommendedBreaker < 6) recommendedBreaker = 6;

            // Форматируем результат
            DecimalFormat df1 = new DecimalFormat("#.##");
            DecimalFormat df2 = new DecimalFormat("#.00");
            DecimalFormat df0 = new DecimalFormat("#");

            // Строим результат
            String result = "⚡ Параметры двигателя";
            motorResult.setText(result);
            motorResult.setVisibility(View.VISIBLE);

            // Детальный результат
            StringBuilder details = new StringBuilder();
            details.append("📐 ").append(motorTypeName).append("\n");
            details.append("─────────────────────\n");
            details.append("📊 Мощность: ").append(df1.format(power)).append(" кВт\n");
            details.append("⚡ Напряжение: ").append(df1.format(voltage)).append(" В\n");
            details.append("🔄 Обороты: ").append(df0.format(speed)).append(" об/мин\n");
            
            if (isAC) {
                details.append("⚡ Частота: ").append(df0.format(frequency)).append(" Гц\n");
            }
            
            details.append("📈 КПД: ").append(df1.format(efficiency)).append("%\n");
            
            if (isAC) {
                details.append("📐 cos φ: ").append(df2.format(cosPhi)).append("\n");
            }
            
            if (isSynchronous || isDC) {
                details.append("⚡ Ток возбуждения: ").append(df2.format(excitationCurrent)).append(" А\n");
            }
            
            details.append("─────────────────────\n");
            details.append("⚡ Номинальный ток: ").append(df2.format(nominalCurrent)).append(" А\n");
            details.append("🔄 Ток холостого хода: ").append(df2.format(noLoadCurrent)).append(" А\n");
            details.append("⚡ Пусковой ток: ").append(df2.format(startupCurrent)).append(" А\n");
            details.append("⚠️ Ток перегрузки: ").append(df2.format(overloadCurrent)).append(" А\n");
            details.append("─────────────────────\n");
            
            if (isAC) {
                details.append("🔧 Конструктивные параметры:\n");
                details.append("• Число пар полюсов: ").append(polePairsInt).append("\n");
                details.append("• Число полюсов: ").append(poles).append("\n");
                details.append("• Синхронная скорость: ").append(df0.format(syncSpeedCalculated)).append(" об/мин\n");
                details.append("• Скольжение: ").append(df1.format(slip)).append("%\n");
                details.append("─────────────────────\n");
            }
            
            details.append("🔩 Крутящий момент: ").append(df2.format(torque)).append(" Н·м\n");
            details.append("📋 Формула: ").append(formula).append("\n");
            details.append("🔌 Рекомендуемый автомат: ").append(df2.format(recommendedBreaker)).append(" А");

            motorDetailResult.setText(details.toString());

            // Рекомендации
            StringBuilder recommendation = new StringBuilder();
            recommendation.append("💡 Рекомендации:\n");
            recommendation.append("• Номинальный ток: ").append(df2.format(nominalCurrent)).append(" А\n");
            recommendation.append("• Пусковой ток: ").append(df2.format(startupCurrent)).append(" А\n");
            recommendation.append("• Автомат защиты: ").append(df2.format(recommendedBreaker)).append(" А\n");
            recommendation.append("• Крутящий момент: ").append(df2.format(torque)).append(" Н·м\n");
            
            if (isAC) {
                recommendation.append("• Число полюсов: ").append(poles).append(" (").append(polePairsInt).append(" пар)\n");
            }
            
            recommendation.append("• Для плавного пуска используйте УПП или частотный преобразователь");

            if (isAC && startupCurrent > recommendedBreaker * 10) {
                recommendation.append("\n⚠️ Пусковой ток превышает 10-кратный ток автомата!");
            }

            if (isAC && speed > syncSpeedCalculated) {
                recommendation.append("\n⚠️ Обороты превышают синхронную скорость!");
            }

            motorRecommendation.setText(recommendation.toString());
            motorRecommendation.setVisibility(View.VISIBLE);

            if (logger != null) {
                logger.log("Calculation: Type=" + motorTypeName + ", P=" + power + "kW, U=" + voltage +
                        "V, n=" + speed + "rpm, η=" + efficiency + "%, Inom=" + df2.format(nominalCurrent) +
                        "A, Torque=" + df2.format(torque) + "Nm");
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
     * Расчёт тока холостого хода
     */
    private double calculateNoLoadCurrent(double nominalCurrent, double power, double voltage, int motorType) {
        double noLoadCurrent;

        switch (selectedNoLoadMethod) {
            case 0:
                double percent;
                if (power <= 1.5) {
                    percent = 0.40;
                } else if (power <= 5.5) {
                    percent = 0.30;
                } else {
                    percent = 0.25;
                }
                noLoadCurrent = nominalCurrent * percent;
                break;

            case 1:
            default:
                noLoadCurrent = nominalCurrent * 0.3;
                break;
        }

        // Корректировка для разных типов
        boolean isDC = motorType >= 4;
        boolean isSynchronous = motorType == 2 || motorType == 3;
        
        if (isSynchronous) {
            noLoadCurrent = noLoadCurrent * 0.6; // У синхронных ток ХХ меньше
        } else if (isDC) {
            noLoadCurrent = noLoadCurrent * 0.5; // У DC ток ХХ значительно меньше
        }

        if (noLoadCurrent < 0.1) {
            noLoadCurrent = 0.1;
        }

        return noLoadCurrent;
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