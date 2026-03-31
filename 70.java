import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public class EmployeeSearch {

    private static final String DB_URL = "jdbc:mysql://localhost:3306/company_db";
    private static final String DB_USER = "root";
    private static final String DB_PASSWORD = "password";

    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {
            // Get search parameters from user
            System.out.print("Enter name (leave empty to skip): ");
            String name = scanner.nextLine().trim();
            
            System.out.print("Enter department (leave empty to skip): ");
            String department = scanner.nextLine().trim();
            
            System.out.print("Enter minimum salary: ");
            String minSalaryInput = scanner.nextLine().trim();
            Double minSalary = minSalaryInput.isEmpty() ? null : Double.parseDouble(minSalaryInput);
            
            System.out.print("Enter maximum salary: ");
            String maxSalaryInput = scanner.nextLine().trim();
            Double maxSalary = maxSalaryInput.isEmpty() ? null : Double.parseDouble(maxSalaryInput);
            
            System.out.print("Enter page number: ");
            int page = Integer.parseInt(scanner.nextLine());
            
            System.out.print("Enter page size: ");
            int pageSize = Integer.parseInt(scanner.nextLine());

            // Perform search
            SearchResult result = searchEmployees(name, department, minSalary, maxSalary, page, pageSize);
            
            // Display results
            System.out.println("\nSearch Results:");
            System.out.printf("Total Records: %d | Total Pages: %d%n", 
                result.getTotalRecords(), result.getTotalPages());
            
            for (Employee emp : result.getEmployees()) {
                System.out.printf("%-5d %-20s %-15s %-10.2f%n",
                    emp.getId(), emp.getName(), emp.getDepartment(), emp.getSalary());
            }
        } catch (NumberFormatException e) {
            System.out.println("Invalid number format: " + e.getMessage());
        } catch (SQLException e) {
            System.out.println("Database error: " + e.getMessage());
        }
    }

    public static SearchResult searchEmployees(String name, String department, 
            Double minSalary, Double maxSalary, int page, int pageSize) throws SQLException {
        
        List<Employee> employees = new ArrayList<>();
        int totalRecords = 0;
        int offset = (page - 1) * pageSize;

        try (Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD)) {
            // Build WHERE clause
            List<String> conditions = new ArrayList<>();
            List<Object> parameters = new ArrayList<>();

            if (!name.isEmpty()) {
                conditions.add("name LIKE ?");
                parameters.add("%" + name + "%");
            }
            if (!department.isEmpty()) {
                conditions.add("department = ?");
                parameters.add(department);
            }
            if (minSalary != null) {
                conditions.add("salary >= ?");
                parameters.add(minSalary);
            }
            if (maxSalary != null) {
                conditions.add("salary <= ?");
                parameters.add(maxSalary);
            }

            String whereClause = conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);

            // Get total records count
            String countQuery = "SELECT COUNT(*) FROM employees" + whereClause;
            try (PreparedStatement countStmt = conn.prepareStatement(countQuery)) {
                setParameters(countStmt, parameters);
                try (ResultSet rs = countStmt.executeQuery()) {
                    if (rs.next()) {
                        totalRecords = rs.getInt(1);
                    }
                }
            }

            // Get paginated results
            String dataQuery = "SELECT * FROM employees" + whereClause + " LIMIT ? OFFSET ?";
            parameters.add(pageSize);
            parameters.add(offset);

            try (PreparedStatement dataStmt = conn.prepareStatement(dataQuery)) {
                setParameters(dataStmt, parameters);
                try (ResultSet rs = dataStmt.executeQuery()) {
                    while (rs.next()) {
                        employees.add(new Employee(
                            rs.getInt("id"),
                            rs.getString("name"),
                            rs.getString("department"),
                            rs.getDouble("salary")
                        ));
                    }
                }
            }
        }

        int totalPages = (int) Math.ceil((double) totalRecords / pageSize);
        return new SearchResult(employees, totalRecords, totalPages);
    }

    private static void setParameters(PreparedStatement stmt, List<Object> parameters) throws SQLException {
        for (int i = 0; i < parameters.size(); i++) {
            stmt.setObject(i + 1, parameters.get(i));
        }
    }

    // Helper classes
    static class Employee {
        private int id;
        private String name;
        private String department;
        private double salary;

        public Employee(int id, String name, String department, double salary) {
            this.id = id;
            this.name = name;
            this.department = department;
            this.salary = salary;
        }

        // Getters
        public int getId() { return id; }
        public String getName() { return name; }
        public String getDepartment() { return department; }
        public double getSalary() { return salary; }
    }

    static class SearchResult {
        private List<Employee> employees;
        private int totalRecords;
        private int totalPages;

        public SearchResult(List<Employee> employees, int totalRecords, int totalPages) {
            this.employees = employees;
            this.totalRecords = totalRecords;
            this.totalPages = totalPages;
        }

        // Getters
        public List<Employee> getEmployees() { return employees; }
        public int getTotalRecords() { return totalRecords; }
        public int getTotalPages() { return totalPages; }
    }
}