package com.example.scientificcalculator;

/**
 * Evaluates a mathematical expression string following BODMAS:
 *   Brackets -> Orders (powers, roots) -> Division/Multiplication/Modulus -> Addition/Subtraction
 *
 * Grammar (lowest to highest precedence):
 *   expression := term (('+' | '-') term)*
 *   term       := unary (('×' | '÷' | '%' | implicit multiplication) unary)*
 *   unary      := ('-' | '+') unary | power
 *   power      := postfix ('^' unary)?          (right-associative)
 *   postfix    := primary ('²')*
 *   primary    := number | π | e | '(' expression ')' | function argument
 */
public class ExpressionEvaluator {

    /** Thrown for any mathematical or syntax error; the message is shown to the user. */
    public static class CalcException extends Exception {
        public CalcException(String message) {
            super(message);
        }
    }

    private String input;
    private int pos;
    private boolean degrees;

    public double evaluate(String expression, boolean degreeMode) throws CalcException {
        if (expression == null || expression.trim().isEmpty()) {
            throw new CalcException("Please enter an expression first");
        }
        this.input = expression.replace(" ", "");
        this.pos = 0;
        this.degrees = degreeMode;

        // Auto-close any brackets the user left open, e.g. "sin(30" -> "sin(30)"
        int open = 0;
        for (int i = 0; i < input.length(); i++) {
            if (input.charAt(i) == '(') open++;
            else if (input.charAt(i) == ')') open--;
        }
        StringBuilder sb = new StringBuilder(input);
        for (int i = 0; i < open; i++) sb.append(')');
        input = sb.toString();

        double result = parseExpression();
        if (pos < input.length()) {
            throw new CalcException("Invalid expression");
        }
        if (Double.isNaN(result) || Double.isInfinite(result)) {
            throw new CalcException("Result is undefined or too large");
        }
        return result;
    }

    // ---------------------------------------------------------------- parsing

    private char peek() {
        return pos < input.length() ? input.charAt(pos) : '\0';
    }

    private double parseExpression() throws CalcException {
        double value = parseTerm();
        while (true) {
            char c = peek();
            if (c == '+') {
                pos++;
                value += parseTerm();
            } else if (c == '-' || c == '−') {
                pos++;
                value -= parseTerm();
            } else {
                return value;
            }
        }
    }

    private double parseTerm() throws CalcException {
        double value = parseUnary();
        while (true) {
            char c = peek();
            if (c == '×' || c == '*') {
                pos++;
                value *= parseUnary();
            } else if (c == '÷' || c == '/') {
                pos++;
                double divisor = parseUnary();
                if (divisor == 0) throw new CalcException("Cannot divide by zero");
                value /= divisor;
            } else if (c == '%') {
                pos++;
                double divisor = parseUnary();
                if (divisor == 0) throw new CalcException("Modulus by zero is undefined");
                value %= divisor;
            } else if (startsPrimary(c)) {
                // implicit multiplication: 2π, 3(4+5), (1+2)(3+4), 2sin(30)
                value *= parseUnary();
            } else {
                return value;
            }
        }
    }

    private double parseUnary() throws CalcException {
        char c = peek();
        if (c == '-' || c == '−') {
            pos++;
            return -parseUnary();
        }
        if (c == '+') {
            pos++;
            return parseUnary();
        }
        return parsePower();
    }

    private double parsePower() throws CalcException {
        double base = parsePostfix();
        if (peek() == '^') {
            pos++;
            double exponent = parseUnary();           // right-associative
            if (base == 0 && exponent < 0) throw new CalcException("Cannot divide by zero");
            double result = Math.pow(base, exponent);
            if (Double.isNaN(result)) throw new CalcException("Invalid power (negative base with fractional exponent)");
            return result;
        }
        return base;
    }

    private double parsePostfix() throws CalcException {
        double value = parsePrimary();
        while (peek() == '²') {
            pos++;
            value = value * value;
        }
        return value;
    }

    private double parsePrimary() throws CalcException {
        char c = peek();

        if (c == '(') {
            pos++;
            double value = parseExpression();
            if (peek() != ')') throw new CalcException("Invalid expression: missing )");
            pos++;
            return value;
        }
        if (c == 'π') {
            pos++;
            return Math.PI;
        }
        if (c == 'e') {
            pos++;
            return Math.E;
        }
        if (c == '√') {
            pos++;
            double x = parseArgument();
            if (x < 0) throw new CalcException("Cannot take the square root of a negative number");
            return Math.sqrt(x);
        }
        if (input.startsWith("sin", pos)) {
            pos += 3;
            double x = parseArgument();
            return clean(Math.sin(angle(x)));
        }
        if (input.startsWith("cos", pos)) {
            pos += 3;
            double x = parseArgument();
            return clean(Math.cos(angle(x)));
        }
        if (input.startsWith("tan", pos)) {
            pos += 3;
            double x = parseArgument();
            if (Math.abs(Math.cos(angle(x))) < 1e-12) {
                throw new CalcException("tan is undefined for this angle");
            }
            return clean(Math.tan(angle(x)));
        }
        if (input.startsWith("log", pos)) {
            pos += 3;
            double x = parseArgument();
            if (x <= 0) throw new CalcException("Logarithm needs a number greater than zero");
            return Math.log10(x);
        }
        if (input.startsWith("ln", pos)) {
            pos += 2;
            double x = parseArgument();
            if (x <= 0) throw new CalcException("Logarithm needs a number greater than zero");
            return Math.log(x);
        }
        if (Character.isDigit(c) || c == '.') {
            return parseNumber();
        }
        throw new CalcException("Invalid expression");
    }

    /** Argument of a function: either (...) or a single value such as √25 or sin30. */
    private double parseArgument() throws CalcException {
        char c = peek();
        if (c == '-' || c == '−') {
            pos++;
            return -parsePrimary();
        }
        return parsePrimary();
    }

    private double parseNumber() throws CalcException {
        int start = pos;
        int dots = 0;
        while (pos < input.length()
                && (Character.isDigit(input.charAt(pos)) || input.charAt(pos) == '.')) {
            if (input.charAt(pos) == '.') dots++;
            pos++;
        }
        String text = input.substring(start, pos);
        if (dots > 1 || text.equals(".")) throw new CalcException("Invalid number");
        return Double.parseDouble(text);
    }

    // ---------------------------------------------------------------- helpers

    private boolean startsPrimary(char c) {
        return Character.isDigit(c) || c == '.' || c == '(' || c == 'π' || c == 'e'
                || c == '√' || c == 's' || c == 'c' || c == 't' || c == 'l';
    }

    private double angle(double x) {
        return degrees ? Math.toRadians(x) : x;
    }

    /** Removes floating-point noise such as sin(180°) = 1.2e-16. */
    private double clean(double v) {
        return Math.abs(v) < 1e-12 ? 0 : v;
    }
}
