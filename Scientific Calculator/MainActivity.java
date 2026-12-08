package com.example.scientificcalculator;

import android.graphics.Color;
import android.os.Bundle;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;

public class MainActivity extends AppCompatActivity implements View.OnClickListener {

    private static final String[] FUNCTION_TOKENS = {"sin(", "cos(", "tan(", "log(", "ln(", "√("};

    private TextView tvExpression, tvResult, tvMode, tvMemory;

    private final StringBuilder expression = new StringBuilder();
    private final ExpressionEvaluator evaluator = new ExpressionEvaluator();

    /** Each entry: {expression, result}. Newest first. */
    private final ArrayList<String[]> history = new ArrayList<>();

    private double memory = 0;
    private double lastResult = Double.NaN;
    private boolean justEvaluated = false;
    private boolean degreeMode = true;

    // ------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvExpression = findViewById(R.id.tvExpression);
        tvResult = findViewById(R.id.tvResult);
        tvMode = findViewById(R.id.tvMode);
        tvMemory = findViewById(R.id.tvMemory);

        // Title: second word in yellow, like the reference design
        TextView tvTitle = findViewById(R.id.tvTitle);
        SpannableString title = new SpannableString("SCIENTIFIC CALCULATOR");
        title.setSpan(new ForegroundColorSpan(Color.parseColor("#FFE23B")),
                11, title.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        tvTitle.setText(title);

        // Gear: toggle degrees / radians for sin, cos, tan
        tvMode.setOnClickListener(v -> {
            degreeMode = !degreeMode;
            tvMode.setText(degreeMode ? "⚙ DEG" : "⚙ RAD");
            Toast.makeText(this, degreeMode ? "Angles in degrees" : "Angles in radians",
                    Toast.LENGTH_SHORT).show();
        });

        bindButtons(findViewById(R.id.root));
    }

    /** Attaches this click listener to every button that has a tag. */
    private void bindButtons(ViewGroup parent) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child instanceof ViewGroup) {
                bindButtons((ViewGroup) child);
            } else if (child instanceof android.widget.Button && child.getTag() != null) {
                child.setOnClickListener(this);
            }
        }
    }

    @Override
    public void onClick(View v) {
        String tag = (String) v.getTag();
        if (tag == null) return;
        if (tag.startsWith("cmd:")) {
            handleCommand(tag.substring(4));
        } else {
            appendToken(tag);
        }
    }

    // ------------------------------------------------------------ commands

    private void handleCommand(String cmd) {
        switch (cmd) {
            case "AC":
                expression.setLength(0);
                lastResult = Double.NaN;
                justEvaluated = false;
                tvResult.setText("0");
                tvResult.setTextColor(getColor(R.color.text_dark));
                updateExpression();
                break;
            case "CLEAR":
                expression.setLength(0);
                justEvaluated = false;
                updateExpression();
                break;
            case "DEL":
                deleteLast();
                break;
            case "EQ":
                calculate();
                break;
            case "MC":
                memory = 0;
                updateMemoryIndicator();
                Toast.makeText(this, "Memory cleared", Toast.LENGTH_SHORT).show();
                break;
            case "MR":
                appendToken(memory < 0 ? "(" + formatNumber(memory) + ")" : formatNumber(memory));
                break;
            case "MPLUS":
                if (hasDisplayedResult()) {
                    memory += lastResult;
                    updateMemoryIndicator();
                    Toast.makeText(this, "Memory: " + formatNumber(memory), Toast.LENGTH_SHORT).show();
                }
                break;
            case "MMINUS":
                if (hasDisplayedResult()) {
                    memory -= lastResult;
                    updateMemoryIndicator();
                    Toast.makeText(this, "Memory: " + formatNumber(memory), Toast.LENGTH_SHORT).show();
                }
                break;
            case "MS":
                if (hasDisplayedResult()) {
                    memory = lastResult;
                    updateMemoryIndicator();
                    Toast.makeText(this, "Stored " + formatNumber(memory), Toast.LENGTH_SHORT).show();
                }
                break;
            case "HIST":
                showHistory();
                break;
        }
    }

    /** True if a result is on screen; evaluates a pending expression first. */
    private boolean hasDisplayedResult() {
        if (!justEvaluated && expression.length() > 0) {
            calculate();
        }
        if (justEvaluated && !Double.isNaN(lastResult)) {
            return true;
        }
        Toast.makeText(this, "No result available", Toast.LENGTH_SHORT).show();
        return false;
    }

    private void deleteLast() {
        justEvaluated = false;
        if (expression.length() == 0) return;
        String current = expression.toString();
        for (String fn : FUNCTION_TOKENS) {           // delete "sin(" etc. in one go
            if (current.endsWith(fn)) {
                expression.setLength(expression.length() - fn.length());
                updateExpression();
                return;
            }
        }
        expression.deleteCharAt(expression.length() - 1);
        updateExpression();
    }

    // ------------------------------------------------------------ input

    private void appendToken(String token) {
        if (justEvaluated) {
            justEvaluated = false;
            boolean continues = (isBinaryOperator(token) || token.equals("²"))
                    && !Double.isNaN(lastResult);
            expression.setLength(0);
            if (continues) expression.append(formatNumber(lastResult));  // keep working with the answer
            tvResult.setText("0");
            tvResult.setTextColor(getColor(R.color.text_dark));
        }

        String current = expression.toString();
        char last = current.isEmpty() ? '\0' : current.charAt(current.length() - 1);

        if (isBinaryOperator(token)) {
            if (current.isEmpty() || last == '(') {
                if (!token.equals("−")) {              // only a minus sign may start an expression
                    showMessage("Expression cannot start with " + token);
                    return;
                }
            } else if (isBinaryOperator(String.valueOf(last))) {
                expression.setCharAt(expression.length() - 1, token.charAt(0));  // replace operator
                updateExpression();
                return;
            }
        } else if (token.equals(".")) {
            int i = current.length() - 1;               // block a second '.' in the same number
            while (i >= 0 && (Character.isDigit(current.charAt(i)) || current.charAt(i) == '.')) {
                if (current.charAt(i) == '.') return;
                i--;
            }
        } else if (token.equals("²")) {
            if (!(Character.isDigit(last) || last == ')' || last == 'π' || last == 'e' || last == '²')) {
                showMessage("Enter a number before x²");
                return;
            }
        } else if (token.equals(")")) {
            if (countChar(current, '(') <= countChar(current, ')') || last == '(') {
                return;                                  // nothing to close
            }
        }

        expression.append(token);
        updateExpression();
    }

    private boolean isBinaryOperator(String t) {
        return t.equals("+") || t.equals("−") || t.equals("×") || t.equals("÷")
                || t.equals("%") || t.equals("^");
    }

    private int countChar(String s, char c) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == c) n++;
        return n;
    }

    // ------------------------------------------------------------ calculation

    private void calculate() {
        String expr = expression.toString().trim();
        if (expr.isEmpty()) {                            // Task D.5
            showError("Please enter an expression first");
            return;
        }
        try {
            double value = evaluator.evaluate(expr, degreeMode);
            String text = formatNumber(value);
            lastResult = value;
            tvResult.setText(text);
            tvResult.setTextColor(getColor(R.color.text_dark));
            history.add(0, new String[]{expr, text});
            justEvaluated = true;
        } catch (ExpressionEvaluator.CalcException e) {   // Tasks D.1 - D.4
            showError(e.getMessage());
        } catch (Exception | StackOverflowError e) {
            showError("Invalid expression");
        }
    }

    private void showError(String message) {
        justEvaluated = false;
        tvResult.setText(message);
        tvResult.setTextColor(getColor(R.color.error_red));
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void showMessage(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------ history

    private void showHistory() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this).setTitle("Calculation History");

        if (history.isEmpty()) {
            builder.setMessage("No calculations yet.");
        } else {
            String[] items = new String[history.size()];
            for (int i = 0; i < items.length; i++) {
                items[i] = history.get(i)[0] + " = " + history.get(i)[1];
            }
            builder.setItems(items, (dialog, which) -> {   // reuse a previous calculation
                expression.setLength(0);
                expression.append(history.get(which)[0]);
                justEvaluated = false;
                updateExpression();
            });
            builder.setNeutralButton("Clear history", (d, w) -> history.clear());
        }
        builder.setNegativeButton("Close", null).show();
    }

    // ------------------------------------------------------------ display

    private void updateExpression() {
        tvExpression.setText(expression.toString());
    }

    private void updateMemoryIndicator() {
        tvMemory.setVisibility(memory != 0 ? View.VISIBLE : View.INVISIBLE);
    }

    /** 12 significant digits, no trailing zeros, no floating-point noise (0.1 + 0.2 -> 0.3). */
    static String formatNumber(double v) {
        if (v == 0) return "0";
        BigDecimal bd = new BigDecimal(v).round(new MathContext(12)).stripTrailingZeros();
        double abs = Math.abs(v);
        if (abs >= 1e12 || abs < 1e-6) return bd.toString();
        return bd.toPlainString();
    }
}
