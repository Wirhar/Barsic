package com.my.rnbarsic;

import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import java.text.DecimalFormat;

public class MAS_CalculatorActivity extends AppCompatActivity {

    // ==================== ПОЛЯ ====================
    private TextView displayText;
    private TextView expressionText;
    private HorizontalScrollView displayScrollView;
    private LinearLayout standardLayout;
    private LinearLayout scientificLayout;
    
    private String currentInput = "";
    private String currentOperation = "";
    private double firstNumber = 0;
    private boolean isNewInput = true;
    private boolean isScientificMode = false;
    private ParserLogger logger;
    
    // Память
    private double memoryValue = 0;
    private boolean hasMemory = false;
    
    // Константы
    private static final double PI = Math.PI;
    private static final double E = Math.E;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            setContentView(R.layout.activity_calculator);
        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(this, "Ошибка загрузки калькулятора: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        try {
            logger = new ParserLogger(this, "MAS_CalculatorActivity");
            logger.log("Calculator activity created");
        } catch (Exception e) {
            e.printStackTrace();
        }

        initViews();
        setupListeners();
        updateMode();

        if (displayText != null) {
            displayText.setText("0");
        }
    }

    // ==================== ИНИЦИАЛИЗАЦИЯ ====================
    private void initViews() {
        try {
            Toolbar toolbar = findViewById(R.id.toolbar);
            if (toolbar != null) {
                setSupportActionBar(toolbar);
                if (getSupportActionBar() != null) {
                    getSupportActionBar().setTitle("🧮 Калькулятор");
                    getSupportActionBar().setDisplayHomeAsUpEnabled(true);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        displayText = findViewById(R.id.calcDisplay);
        expressionText = findViewById(R.id.calcExpression);
        displayScrollView = findViewById(R.id.displayScrollView);
        standardLayout = findViewById(R.id.standardLayout);
        scientificLayout = findViewById(R.id.scientificLayout);
        
        // Включаем выделение текста
        if (displayText != null) {
            displayText.setTextIsSelectable(true);
        }
    }

    private void setupListeners() {
        // ========== СТАНДАРТНЫЙ КАЛЬКУЛЯТОР ==========
        // Цифры
        int[] numberIds = {
            R.id.btn0, R.id.btn1, R.id.btn2, R.id.btn3, R.id.btn4,
            R.id.btn5, R.id.btn6, R.id.btn7, R.id.btn8, R.id.btn9
        };
        
        for (int id : numberIds) {
            Button btn = findViewById(id);
            if (btn != null) {
                btn.setOnClickListener(v -> {
                    Button b = (Button) v;
                    appendNumber(b.getText().toString());
                    if (logger != null) logger.log("Number pressed: " + b.getText().toString());
                });
            }
        }

        // Операции
        Button btnAdd = findViewById(R.id.btnAdd);
        Button btnSubtract = findViewById(R.id.btnSubtract);
        Button btnMultiply = findViewById(R.id.btnMultiply);
        Button btnDivide = findViewById(R.id.btnDivide);
        Button btnEquals = findViewById(R.id.btnEquals);
        Button btnClear = findViewById(R.id.btnClear);
        Button btnDelete = findViewById(R.id.btnDelete);
        Button btnDecimal = findViewById(R.id.btnDecimal);
        Button btnPercent = findViewById(R.id.btnPercent);
        Button btnSign = findViewById(R.id.btnSign);

        if (btnAdd != null) btnAdd.setOnClickListener(v -> performOperation("+"));
        if (btnSubtract != null) btnSubtract.setOnClickListener(v -> performOperation("-"));
        if (btnMultiply != null) btnMultiply.setOnClickListener(v -> performOperation("*"));
        if (btnDivide != null) btnDivide.setOnClickListener(v -> performOperation("/"));
        if (btnEquals != null) btnEquals.setOnClickListener(v -> calculateResult());
        if (btnClear != null) btnClear.setOnClickListener(v -> clearAll());
        if (btnDelete != null) btnDelete.setOnClickListener(v -> deleteLastChar());
        if (btnDecimal != null) btnDecimal.setOnClickListener(v -> addDecimal());
        if (btnPercent != null) btnPercent.setOnClickListener(v -> calculatePercent());
        if (btnSign != null) btnSign.setOnClickListener(v -> toggleSign());

        // ========== ИНЖЕНЕРНЫЙ КАЛЬКУЛЯТОР (уникальные ID) ==========
        // Тригонометрические функции
        Button btnSin = findViewById(R.id.btnSin);
        Button btnCos = findViewById(R.id.btnCos);
        Button btnTan = findViewById(R.id.btnTan);
        Button btnAsin = findViewById(R.id.btnAsin);
        Button btnAcos = findViewById(R.id.btnAcos);
        Button btnAtan = findViewById(R.id.btnAtan);
        
        if (btnSin != null) btnSin.setOnClickListener(v -> calculateTrigonometric("sin"));
        if (btnCos != null) btnCos.setOnClickListener(v -> calculateTrigonometric("cos"));
        if (btnTan != null) btnTan.setOnClickListener(v -> calculateTrigonometric("tan"));
        if (btnAsin != null) btnAsin.setOnClickListener(v -> calculateTrigonometric("asin"));
        if (btnAcos != null) btnAcos.setOnClickListener(v -> calculateTrigonometric("acos"));
        if (btnAtan != null) btnAtan.setOnClickListener(v -> calculateTrigonometric("atan"));

        // Логарифмы
        Button btnLog = findViewById(R.id.btnLog);
        Button btnLn = findViewById(R.id.btnLn);
        Button btnLog2 = findViewById(R.id.btnLog2);
        
        if (btnLog != null) btnLog.setOnClickListener(v -> calculateLogarithm("log"));
        if (btnLn != null) btnLn.setOnClickListener(v -> calculateLogarithm("ln"));
        if (btnLog2 != null) btnLog2.setOnClickListener(v -> calculateLogarithm("log2"));

        // Степени и корни
        Button btnSquare = findViewById(R.id.btnSquare);
        Button btnCube = findViewById(R.id.btnCube);
        Button btnSqrt = findViewById(R.id.btnSqrt);
        Button btnCbrt = findViewById(R.id.btnCbrt);
        Button btnExp = findViewById(R.id.btnExp);
        Button btnTenPower = findViewById(R.id.btnTenPower);
        Button btnPowerY = findViewById(R.id.btnPowerY);
        Button btnSquareRoot = findViewById(R.id.btnSquareRoot);
        
        if (btnSquare != null) btnSquare.setOnClickListener(v -> calculatePower("square"));
        if (btnCube != null) btnCube.setOnClickListener(v -> calculatePower("cube"));
        if (btnSqrt != null) btnSqrt.setOnClickListener(v -> calculateRoot("sqrt"));
        if (btnCbrt != null) btnCbrt.setOnClickListener(v -> calculateRoot("cbrt"));
        if (btnExp != null) btnExp.setOnClickListener(v -> calculatePower("exp"));
        if (btnTenPower != null) btnTenPower.setOnClickListener(v -> calculatePower("tenpower"));
        if (btnPowerY != null) btnPowerY.setOnClickListener(v -> performOperation("^"));
        if (btnSquareRoot != null) btnSquareRoot.setOnClickListener(v -> calculateRoot("sqrt"));

        // Константы
        Button btnPi = findViewById(R.id.btnPi);
        Button btnE = findViewById(R.id.btnE);
        
        if (btnPi != null) btnPi.setOnClickListener(v -> insertConstant("π"));
        if (btnE != null) btnE.setOnClickListener(v -> insertConstant("e"));

        // Факториал и обратное
        Button btnFactorial = findViewById(R.id.btnFactorial);
        Button btnInverse = findViewById(R.id.btnInverse);
        
        if (btnFactorial != null) btnFactorial.setOnClickListener(v -> calculateFactorial());
        if (btnInverse != null) btnInverse.setOnClickListener(v -> calculateInverse());

        // Скобки
        Button btnLeftParen = findViewById(R.id.btnLeftParen);
        Button btnRightParen = findViewById(R.id.btnRightParen);
        
        if (btnLeftParen != null) btnLeftParen.setOnClickListener(v -> insertParenthesis("("));
        if (btnRightParen != null) btnRightParen.setOnClickListener(v -> insertParenthesis(")"));

        // Память
        Button btnMC = findViewById(R.id.btnMC);
        Button btnMR = findViewById(R.id.btnMR);
        Button btnMS = findViewById(R.id.btnMS);
        Button btnMPlus = findViewById(R.id.btnMPlus);
        Button btnMMinus = findViewById(R.id.btnMMinus);
        
        if (btnMC != null) btnMC.setOnClickListener(v -> memoryClear());
        if (btnMR != null) btnMR.setOnClickListener(v -> memoryRecall());
        if (btnMS != null) btnMS.setOnClickListener(v -> memoryStore());
        if (btnMPlus != null) btnMPlus.setOnClickListener(v -> memoryAdd());
        if (btnMMinus != null) btnMMinus.setOnClickListener(v -> memorySubtract());

        // Дополнительные кнопки инженерного режима с уникальными ID
        Button btnClearSci = findViewById(R.id.btnClearSci);
        Button btnDeleteSci = findViewById(R.id.btnDeleteSci);
        Button btnPercentSci = findViewById(R.id.btnPercentSci);
        Button btnDivideSci = findViewById(R.id.btnDivideSci);
        Button btnMultiplySci = findViewById(R.id.btnMultiplySci);
        Button btnSubtractSci = findViewById(R.id.btnSubtractSci);
        Button btnAddSci = findViewById(R.id.btnAddSci);
        Button btnEqualsSci = findViewById(R.id.btnEqualsSci);
        Button btnSignSci = findViewById(R.id.btnSignSci);
        Button btn7Sci = findViewById(R.id.btn7Sci);
        Button btn8Sci = findViewById(R.id.btn8Sci);
        Button btn9Sci = findViewById(R.id.btn9Sci);
        Button btn0Sci = findViewById(R.id.btn0Sci);
        Button btnDecimalSci = findViewById(R.id.btnDecimalSci);
        Button btn1Sci = findViewById(R.id.btn1Sci);
        Button btn2Sci = findViewById(R.id.btn2Sci);
        Button btn3Sci = findViewById(R.id.btn3Sci);
        Button btn4Sci = findViewById(R.id.btn4Sci);
        Button btn5Sci = findViewById(R.id.btn5Sci);
        Button btn6Sci = findViewById(R.id.btn6Sci);

        if (btnClearSci != null) btnClearSci.setOnClickListener(v -> clearAll());
        if (btnDeleteSci != null) btnDeleteSci.setOnClickListener(v -> deleteLastChar());
        if (btnPercentSci != null) btnPercentSci.setOnClickListener(v -> calculatePercent());
        if (btnDivideSci != null) btnDivideSci.setOnClickListener(v -> performOperation("/"));
        if (btnMultiplySci != null) btnMultiplySci.setOnClickListener(v -> performOperation("*"));
        if (btnSubtractSci != null) btnSubtractSci.setOnClickListener(v -> performOperation("-"));
        if (btnAddSci != null) btnAddSci.setOnClickListener(v -> performOperation("+"));
        if (btnEqualsSci != null) btnEqualsSci.setOnClickListener(v -> calculateResult());
        if (btnSignSci != null) btnSignSci.setOnClickListener(v -> toggleSign());
        
        if (btn7Sci != null) btn7Sci.setOnClickListener(v -> appendNumber("7"));
        if (btn8Sci != null) btn8Sci.setOnClickListener(v -> appendNumber("8"));
        if (btn9Sci != null) btn9Sci.setOnClickListener(v -> appendNumber("9"));
        if (btn0Sci != null) btn0Sci.setOnClickListener(v -> appendNumber("0"));
        if (btnDecimalSci != null) btnDecimalSci.setOnClickListener(v -> addDecimal());
        
        if (btn1Sci != null) btn1Sci.setOnClickListener(v -> appendNumber("1"));
        if (btn2Sci != null) btn2Sci.setOnClickListener(v -> appendNumber("2"));
        if (btn3Sci != null) btn3Sci.setOnClickListener(v -> appendNumber("3"));
        if (btn4Sci != null) btn4Sci.setOnClickListener(v -> appendNumber("4"));
        if (btn5Sci != null) btn5Sci.setOnClickListener(v -> appendNumber("5"));
        if (btn6Sci != null) btn6Sci.setOnClickListener(v -> appendNumber("6"));
    }

    // ==================== ОСНОВНАЯ ЛОГИКА ====================
    private void appendNumber(String number) {
        if (isNewInput) {
            currentInput = "";
            isNewInput = false;
        }
        
        if (currentInput.length() < 15) {
            currentInput += number;
            updateDisplay();
            updateExpression();
            scrollToEnd();
        }
    }

    private void addDecimal() {
        if (isNewInput) {
            currentInput = "0.";
            isNewInput = false;
            updateDisplay();
            updateExpression();
            scrollToEnd();
            return;
        }
        
        if (!currentInput.contains(".")) {
            currentInput += ".";
            updateDisplay();
            updateExpression();
            scrollToEnd();
        }
    }

    private void performOperation(String operation) {
        try {
            if (!currentInput.isEmpty()) {
                firstNumber = Double.parseDouble(currentInput);
                currentOperation = operation;
                isNewInput = true;
                updateExpression();
                if (logger != null) logger.log("Operation: " + operation + " with value: " + firstNumber);
            }
        } catch (NumberFormatException e) {
            if (logger != null) logger.log("Error parsing number: " + e.getMessage());
            clearAll();
        }
    }

    private void calculateResult() {
        try {
            if (currentOperation.isEmpty() || currentInput.isEmpty()) {
                return;
            }

            double secondNumber = Double.parseDouble(currentInput);
            double result = 0;
            String operationSymbol = getOperationSymbol(currentOperation);

            switch (currentOperation) {
                case "+":
                    result = firstNumber + secondNumber;
                    break;
                case "-":
                    result = firstNumber - secondNumber;
                    break;
                case "*":
                    result = firstNumber * secondNumber;
                    break;
                case "/":
                    if (secondNumber == 0) {
                        displayText.setText("Error");
                        if (logger != null) logger.log("Division by zero error");
                        clearAll();
                        return;
                    }
                    result = firstNumber / secondNumber;
                    break;
                case "^":
                    result = Math.pow(firstNumber, secondNumber);
                    break;
            }

            if (logger != null) {
                logger.log("Calculation: " + firstNumber + " " + operationSymbol + " " + secondNumber + " = " + result);
            }

            String formattedResult = formatResult(result);
            currentInput = formattedResult;
            currentOperation = "";
            isNewInput = true;
            updateDisplay();
            updateExpression();
            scrollToEnd();

        } catch (NumberFormatException e) {
            if (logger != null) logger.log("Error calculating: " + e.getMessage());
            displayText.setText("Error");
            clearAll();
        }
    }

    private void calculatePercent() {
        try {
            if (!currentInput.isEmpty()) {
                double value = Double.parseDouble(currentInput);
                double result = value / 100.0;
                currentInput = String.valueOf(result);
                isNewInput = true;
                updateDisplay();
                updateExpression();
                scrollToEnd();
                if (logger != null) logger.log("Percent calculation: " + value + " / 100 = " + result);
            }
        } catch (NumberFormatException e) {
            if (logger != null) logger.log("Error calculating percent: " + e.getMessage());
        }
    }

    private void toggleSign() {
        try {
            if (!currentInput.isEmpty() && !currentInput.equals("0")) {
                if (currentInput.startsWith("-")) {
                    currentInput = currentInput.substring(1);
                } else {
                    currentInput = "-" + currentInput;
                }
                updateDisplay();
                updateExpression();
                scrollToEnd();
                if (logger != null) logger.log("Sign toggled: " + currentInput);
            }
        } catch (Exception e) {
            if (logger != null) logger.log("Error toggling sign: " + e.getMessage());
        }
    }

    private void deleteLastChar() {
        if (!currentInput.isEmpty() && !isNewInput) {
            currentInput = currentInput.substring(0, currentInput.length() - 1);
            if (currentInput.isEmpty()) {
                currentInput = "0";
                isNewInput = true;
            }
            updateDisplay();
            updateExpression();
            scrollToEnd();
            if (logger != null) logger.log("Delete last char: " + currentInput);
        }
    }

    private void clearAll() {
        currentInput = "";
        currentOperation = "";
        firstNumber = 0;
        isNewInput = true;
        updateDisplay();
        if (expressionText != null) {
            expressionText.setText("");
        }
        if (logger != null) logger.log("Calculator cleared");
    }

    // ==================== ПРОКРУТКА ====================
    
    private void scrollToEnd() {
        if (displayScrollView != null) {
            displayScrollView.post(() -> {
                displayScrollView.fullScroll(HorizontalScrollView.FOCUS_RIGHT);
            });
        }
    }

    // ==================== ИНЖЕНЕРНЫЙ КАЛЬКУЛЯТОР ====================
    
    private void calculateTrigonometric(String func) {
        try {
            double value = getCurrentValue();
            double result = 0;
            String displayFunc = func;
            
            switch (func) {
                case "sin":
                    result = Math.sin(Math.toRadians(value));
                    displayFunc = "sin(";
                    break;
                case "cos":
                    result = Math.cos(Math.toRadians(value));
                    displayFunc = "cos(";
                    break;
                case "tan":
                    if (Math.abs(Math.cos(Math.toRadians(value))) < 1e-10) {
                        displayText.setText("Error");
                        return;
                    }
                    result = Math.tan(Math.toRadians(value));
                    displayFunc = "tan(";
                    break;
                case "asin":
                    if (value < -1 || value > 1) {
                        displayText.setText("Error");
                        return;
                    }
                    result = Math.toDegrees(Math.asin(value));
                    displayFunc = "asin(";
                    break;
                case "acos":
                    if (value < -1 || value > 1) {
                        displayText.setText("Error");
                        return;
                    }
                    result = Math.toDegrees(Math.acos(value));
                    displayFunc = "acos(";
                    break;
                case "atan":
                    result = Math.toDegrees(Math.atan(value));
                    displayFunc = "atan(";
                    break;
            }
            
            String formattedResult = formatResult(result);
            currentInput = formattedResult;
            isNewInput = true;
            updateDisplay();
            scrollToEnd();
            
            if (expressionText != null) {
                expressionText.setText(displayFunc + value + ") = " + formattedResult);
            }
            
            if (logger != null) logger.log("Trigonometric " + func + "(" + value + ") = " + result);
            
        } catch (Exception e) {
            if (logger != null) logger.logError("Error in trigonometric function", e);
            displayText.setText("Error");
        }
    }

    private void calculateLogarithm(String func) {
        try {
            double value = getCurrentValue();
            double result = 0;
            String displayFunc = func;
            
            if (value <= 0) {
                displayText.setText("Error");
                return;
            }
            
            switch (func) {
                case "log":
                    result = Math.log10(value);
                    displayFunc = "log10(";
                    break;
                case "ln":
                    result = Math.log(value);
                    displayFunc = "ln(";
                    break;
                case "log2":
                    result = Math.log(value) / Math.log(2);
                    displayFunc = "log2(";
                    break;
            }
            
            String formattedResult = formatResult(result);
            currentInput = formattedResult;
            isNewInput = true;
            updateDisplay();
            scrollToEnd();
            
            if (expressionText != null) {
                expressionText.setText(displayFunc + value + ") = " + formattedResult);
            }
            
            if (logger != null) logger.log("Logarithm " + func + "(" + value + ") = " + result);
            
        } catch (Exception e) {
            if (logger != null) logger.logError("Error in logarithm function", e);
            displayText.setText("Error");
        }
    }

    private void calculatePower(String func) {
        try {
            double value = getCurrentValue();
            double result = 0;
            String displayFunc = func;
            
            switch (func) {
                case "square":
                    result = value * value;
                    displayFunc = "sqr(";
                    break;
                case "cube":
                    result = value * value * value;
                    displayFunc = "cube(";
                    break;
                case "exp":
                    result = Math.exp(value);
                    displayFunc = "e^(";
                    break;
                case "tenpower":
                    result = Math.pow(10, value);
                    displayFunc = "10^(";
                    break;
            }
            
            String formattedResult = formatResult(result);
            currentInput = formattedResult;
            isNewInput = true;
            updateDisplay();
            scrollToEnd();
            
            if (expressionText != null) {
                expressionText.setText(displayFunc + value + ") = " + formattedResult);
            }
            
            if (logger != null) logger.log("Power " + func + "(" + value + ") = " + result);
            
        } catch (Exception e) {
            if (logger != null) logger.logError("Error in power function", e);
            displayText.setText("Error");
        }
    }

    private void calculateRoot(String func) {
        try {
            double value = getCurrentValue();
            double result = 0;
            String displayFunc = func;
            
            if (value < 0) {
                displayText.setText("Error");
                return;
            }
            
            switch (func) {
                case "sqrt":
                    result = Math.sqrt(value);
                    displayFunc = "√(";
                    break;
                case "cbrt":
                    result = Math.cbrt(value);
                    displayFunc = "∛(";
                    break;
            }
            
            String formattedResult = formatResult(result);
            currentInput = formattedResult;
            isNewInput = true;
            updateDisplay();
            scrollToEnd();
            
            if (expressionText != null) {
                expressionText.setText(displayFunc + value + ") = " + formattedResult);
            }
            
            if (logger != null) logger.log("Root " + func + "(" + value + ") = " + result);
            
        } catch (Exception e) {
            if (logger != null) logger.logError("Error in root function", e);
            displayText.setText("Error");
        }
    }

    private void calculateInverse() {
        try {
            double value = getCurrentValue();
            if (value == 0) {
                displayText.setText("Error");
                return;
            }
            double result = 1 / value;
            String formattedResult = formatResult(result);
            currentInput = formattedResult;
            isNewInput = true;
            updateDisplay();
            scrollToEnd();
            
            if (expressionText != null) {
                expressionText.setText("1/(" + value + ") = " + formattedResult);
            }
            
            if (logger != null) logger.log("Inverse: 1/" + value + " = " + result);
            
        } catch (Exception e) {
            if (logger != null) logger.logError("Error in inverse", e);
            displayText.setText("Error");
        }
    }

    private void calculateFactorial() {
        try {
            double value = getCurrentValue();
            if (value < 0 || value > 170 || value != Math.floor(value)) {
                displayText.setText("Error");
                return;
            }
            
            long n = (long) value;
            long result = 1;
            for (long i = 2; i <= n; i++) {
                result *= i;
            }
            
            String formattedResult = String.valueOf(result);
            currentInput = formattedResult;
            isNewInput = true;
            updateDisplay();
            scrollToEnd();
            
            if (expressionText != null) {
                expressionText.setText(n + "! = " + formattedResult);
            }
            
            if (logger != null) logger.log("Factorial: " + n + "! = " + result);
            
        } catch (Exception e) {
            if (logger != null) logger.logError("Error in factorial", e);
            displayText.setText("Error");
        }
    }

    private void insertConstant(String constant) {
        try {
            double value = 0;
            String display = constant;
            
            switch (constant) {
                case "π":
                    value = PI;
                    display = "π";
                    break;
                case "e":
                    value = E;
                    display = "e";
                    break;
            }
            
            currentInput = formatResult(value);
            isNewInput = true;
            updateDisplay();
            scrollToEnd();
            
            if (expressionText != null) {
                expressionText.setText(display + " = " + currentInput);
            }
            
            if (logger != null) logger.log("Insert constant: " + display + " = " + value);
            
        } catch (Exception e) {
            if (logger != null) logger.logError("Error inserting constant", e);
            displayText.setText("Error");
        }
    }

    private void insertParenthesis(String paren) {
        if (paren.equals("(")) {
            currentInput += "(";
            updateDisplay();
            scrollToEnd();
        } else if (paren.equals(")")) {
            currentInput += ")";
            updateDisplay();
            scrollToEnd();
        }
    }

    // ==================== ПАМЯТЬ ====================
    
    private void memoryClear() {
        hasMemory = false;
        memoryValue = 0;
        Toast.makeText(this, "Память очищена", Toast.LENGTH_SHORT).show();
        if (logger != null) logger.log("Memory cleared");
    }

    private void memoryRecall() {
        if (hasMemory) {
            currentInput = formatResult(memoryValue);
            isNewInput = true;
            updateDisplay();
            scrollToEnd();
            if (logger != null) logger.log("Memory recalled: " + memoryValue);
        } else {
            Toast.makeText(this, "Память пуста", Toast.LENGTH_SHORT).show();
        }
    }

    private void memoryStore() {
        try {
            memoryValue = getCurrentValue();
            hasMemory = true;
            if (logger != null) logger.log("Memory stored: " + memoryValue);
            Toast.makeText(this, "M=" + formatResult(memoryValue), Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Ошибка сохранения в память", Toast.LENGTH_SHORT).show();
        }
    }

    private void memoryAdd() {
        try {
            memoryValue += getCurrentValue();
            hasMemory = true;
            if (logger != null) logger.log("Memory add: +" + getCurrentValue() + " = " + memoryValue);
        } catch (Exception e) {
            Toast.makeText(this, "Ошибка добавления в память", Toast.LENGTH_SHORT).show();
        }
    }

    private void memorySubtract() {
        try {
            memoryValue -= getCurrentValue();
            hasMemory = true;
            if (logger != null) logger.log("Memory subtract: -" + getCurrentValue() + " = " + memoryValue);
        } catch (Exception e) {
            Toast.makeText(this, "Ошибка вычитания из памяти", Toast.LENGTH_SHORT).show();
        }
    }

    // ==================== ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ ====================
    
    private double getCurrentValue() {
        if (currentInput.isEmpty()) {
            return 0;
        }
        try {
            String cleanInput = currentInput.replaceAll("[^0-9.\\-]", "");
            if (cleanInput.isEmpty()) return 0;
            return Double.parseDouble(cleanInput);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private String formatResult(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return "Error";
        }
        
        DecimalFormat df = new DecimalFormat("#.########");
        String formatted = df.format(value);
        
        if (formatted.endsWith(".0")) {
            formatted = formatted.substring(0, formatted.length() - 2);
        }
        
        return formatted;
    }

    private String getOperationSymbol(String operation) {
        switch (operation) {
            case "+": return "+";
            case "-": return "-";
            case "*": return "×";
            case "/": return "÷";
            case "^": return "^";
            default: return operation;
        }
    }

    private void updateDisplay() {
        if (displayText != null) {
            String display = currentInput.isEmpty() ? "0" : currentInput;
            displayText.setText(display);
        }
    }

    private void updateExpression() {
        if (expressionText != null) {
            if (!currentOperation.isEmpty() && !currentInput.isEmpty()) {
                String symbol = getOperationSymbol(currentOperation);
                expressionText.setText(firstNumber + " " + symbol);
            } else {
                expressionText.setText("");
            }
        }
    }

    // ==================== ПЕРЕКЛЮЧЕНИЕ РЕЖИМОВ ====================
    
    private void updateMode() {
        if (scientificLayout != null && standardLayout != null) {
            if (isScientificMode) {
                standardLayout.setVisibility(View.GONE);
                scientificLayout.setVisibility(View.VISIBLE);
                if (getSupportActionBar() != null) {
                    getSupportActionBar().setTitle("🧮 Инженерный калькулятор");
                }
            } else {
                standardLayout.setVisibility(View.VISIBLE);
                scientificLayout.setVisibility(View.GONE);
                if (getSupportActionBar() != null) {
                    getSupportActionBar().setTitle("🧮 Калькулятор");
                }
            }
        }
    }

    private void toggleMode() {
        isScientificMode = !isScientificMode;
        updateMode();
        clearAll();
        if (logger != null) logger.log("Mode toggled to: " + (isScientificMode ? "Scientific" : "Standard"));
    }

    // ==================== МЕНЮ ====================
    
    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_calculator, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        MenuItem modeItem = menu.findItem(R.id.action_toggle_mode);
        if (modeItem != null) {
            modeItem.setTitle(isScientificMode ? "📐 Стандартный" : "🔬 Инженерный");
        }
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        
        if (id == android.R.id.home) {
            finish();
            return true;
        } else if (id == R.id.action_toggle_mode) {
            toggleMode();
            return true;
        } else if (id == R.id.action_clear_memory) {
            memoryClear();
            return true;
        }
        
        return super.onOptionsItemSelected(item);
    }

    // ==================== ЖИЗНЕННЫЙ ЦИКЛ ====================
    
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