import java.sql.*;
import java.util.*;

public class SQLRunner {
    private static final String PROMPT = "sql> ";
    private static final String EXIT_CMD = "exit";
    private static final int MAX_ROWS = 1000;

    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {
            Connection conn = setupConnection(scanner);
            if (conn == null) return;

            try (Statement stmt = conn.createStatement()) {
                System.out.println("Connected to database. Enter SQL commands:");
                runRepl(stmt, scanner);
            }
            conn.close();
        } catch (SQLException e) {
            System.err.println("Database error: " + e.getMessage());
        }
    }

    private static Connection setupConnection(Scanner scanner) {
        try {
            System.out.print("JDBC URL: ");
            String url = scanner.nextLine().trim();
            System.out.print("Username: ");
            String user = scanner.nextLine().trim();
            System.out.print("Password: ");
            String pass = scanner.nextLine().trim();
            
            return DriverManager.getConnection(url, user, pass);
        } catch (SQLException e) {
            System.err.println("Connection failed: " + e.getMessage());
            System.err.println("Ensure the JDBC driver is in classpath");
            return null;
        }
    }

    private static void runRepl(Statement stmt, Scanner scanner) {
        StringBuilder query = new StringBuilder();
        while (true) {
            System.out.print(PROMPT);
            String line = scanner.nextLine().trim();
            
            if (line.equalsIgnoreCase(EXIT_CMD)) break;
            if (line.endsWith(";")) {
                query.append(line, 0, line.length() - 1);
                executeQuery(stmt, query.toString());
                query.setLength(0);
            } else {
                query.append(line).append(" ");
            }
        }
    }

    private static void executeQuery(Statement stmt, String sql) {
        try {
            boolean hasResult = stmt.execute(sql);
            
            if (hasResult) {
                try (ResultSet rs = stmt.getResultSet()) {
                    printResultSet(rs);
                }
            } else {
                int count = stmt.getUpdateCount();
                System.out.println("Query OK, " + count + " rows affected");
            }
        } catch (SQLException e) {
            System.err.println("Error executing query: " + e.getMessage());
        }
    }

    private static void printResultSet(ResultSet rs) throws SQLException {
        ResultSetMetaData meta = rs.getMetaData();
        int cols = meta.getColumnCount();
        List<String> headers = new ArrayList<>();
        List<Integer> colWidths = new ArrayList<>();

        // Get headers and initial widths
        for (int i = 1; i <= cols; i++) {
            String name = meta.getColumnName(i);
            headers.add(name);
            colWidths.add(name.length());
        }

        // Process rows and calculate max widths
        List<List<String>> rows = new ArrayList<>();
        while (rs.next() && rows.size() < MAX_ROWS) {
            List<String> row = new ArrayList<>();
            for (int i = 1; i <= cols; i++) {
                String val = rs.getString(i) != null ? rs.getString(i) : "NULL";
                row.add(val);
                if (val.length() > colWidths.get(i-1)) {
                    colWidths.set(i-1, val.length());
                }
            }
            rows.add(row);
        }

        // Print table
        printSeparator(colWidths);
        printRow(headers, colWidths);
        printSeparator(colWidths);
        
        for (List<String> row : rows) {
            printRow(row, colWidths);
        }
        
        printSeparator(colWidths);
        System.out.println(rows.size() + " row(s) returned");
    }

    private static void printRow(List<String> row, List<Integer> widths) {
        StringBuilder sb = new StringBuilder("|");
        for (int i = 0; i < row.size(); i++) {
            sb.append(" ")
              .append(String.format("%-" + widths.get(i) + "s", row.get(i)))
              .append(" |");
        }
        System.out.println(sb);
    }

    private static void printSeparator(List<Integer> widths) {
        StringBuilder sb = new StringBuilder("+");
        for (int width : widths) {
            sb.append("-".repeat(width + 2)).append("+");
        }
        System.out.println(sb);
    }
}