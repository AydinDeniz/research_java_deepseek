import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.Scanner;
import net.objecthunter.exp4j.Expression;
import net.objecthunter.exp4j.ExpressionBuilder;

public class MathEvaluator {
    private static final String LOG_FILE = "calculations.log";
    private static final DateTimeFormatter TIMESTAMP_FORMAT = 
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final Map<String, Double> variables = new HashMap<>();

    public static void main(String[] args) {
        MathEvaluator evaluator = new MathEvaluator();
        evaluator.startRepl();
    }

    private void startRepl() {
        try (Scanner scanner = new Scanner(System.in)) {
            System.out.println("Math Evaluator (type 'exit' to quit)");
            
            while (true) {
                System.out.print("> ");
                String input = scanner.nextLine().trim();
                
                if (input.equalsIgnoreCase("exit")) {
                    break;
                }
                
                if (input.isEmpty()) {
                    continue;
                }
                
                processInput(input);
            }
        }
    }

    private void processInput(String input) {
        try {
            if (input.contains("=")) {
                handleVariableAssignment(input);
            } else {
                double result = evaluateExpression(input);
                System.out.println("Result: " + result);
                logSuccess(input, result);
            }
        } catch (Exception e) {
            String errorMsg = "Error: " + e.getMessage();
            System.out.println(errorMsg);
            logError(input, errorMsg);
        }
    }

    private void handleVariableAssignment(String input) {
        String[] parts = input.split("=");
        if (parts.length != 2) {
            throw new IllegalArgumentException("Invalid assignment format");
        }
        
        String varName = parts[0].trim();
        String valueStr = parts[1].trim();
        
        if (!varName.matches("[a-zA-Z]+")) {
            throw new IllegalArgumentException("Invalid variable name");
        }
        
        double value = evaluateExpression(valueStr);
        variables.put(varName, value);
        System.out.println("Set " + varName + " = " + value);
        logVariableAssignment(varName, value);
    }

    private double evaluateExpression(String expression) {
        ExpressionBuilder builder = new ExpressionBuilder(expression);
        
        // Add variables to the expression
        for (String var : variables.keySet()) {
            if (expression.contains(var)) {
                builder.variable(var);
            }
        }
        
        Expression exp = builder.build();
        
        // Set variable values
        variables.forEach(exp::setVariable);
        
        return exp.evaluate();
    }

    private void logSuccess(String expression, double result) {
        String logEntry = String.format("[%s] SUCCESS: %s = %.4f (Variables: %s)%n",
            LocalDateTime.now().format(TIMESTAMP_FORMAT),
            expression,
            result,
            variables.toString());
        
        writeLog(logEntry);
    }

    private void logError(String expression, String errorMsg) {
        String logEntry = String.format("[%s] ERROR: %s | Input: \"%s\" | Variables: %s%n",
            LocalDateTime.now().format(TIMESTAMP_FORMAT),
            errorMsg,
            expression,
            variables.toString());
        
        writeLog(logEntry);
    }

    private void logVariableAssignment(String varName, double value) {
        String logEntry = String.format("[%s] VARIABLE SET: %s = %.4f%n",
            LocalDateTime.now().format(TIMESTAMP_FORMAT),
            varName,
            value);
        
        writeLog(logEntry);
    }

    private synchronized void writeLog(String entry) {
        try {
            Files.write(Paths.get(LOG_FILE),
                entry.getBytes(),
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND);
        } catch (IOException e) {
            System.err.println("Failed to write to log file: " + e.getMessage());
        }
    }
}