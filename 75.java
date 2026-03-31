import javax.servlet.*;
import javax.servlet.http.*;
import javax.sql.DataSource;
import java.io.IOException;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.regex.Pattern;
import com.zaxxer.hikari.HikariDataSource;

@WebServlet("/comment")
public class CommentServlet extends HttpServlet {
    private static final Pattern INVALID_WORDS = Pattern.compile(
        "\\b(damn|shit|asshole|fuck|bastard)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern EMAIL_REGEX = Pattern.compile(
        "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$");
    private DataSource dataSource;

    @Override
    public void init() throws ServletException {
        this.dataSource = createDataSource();
        initializeDatabase();
    }

    protected void doPost(HttpServletRequest request, HttpServletResponse response) 
            throws ServletException, IOException {
        
        String username = request.getParameter("username");
        String email = request.getParameter("email");
        String commentText = request.getParameter("comment");

        try {
            validateInput(username, email, commentText);
            String filteredComment = filterContent(commentText);
            
            storeComment(username, email, filteredComment);
            
            response.sendRedirect("success.html");
        } catch (InvalidInputException e) {
            request.setAttribute("error", e.getMessage());
            request.getRequestDispatcher("error.jsp").forward(request, response);
        }
    }

    private void validateInput(String username, String email, String comment) 
            throws InvalidInputException {
        
        if (username == null || username.trim().isEmpty()) {
            throw new InvalidInputException("Username is required");
        }
        if (email == null || !EMAIL_REGEX.matcher(email).matches()) {
            throw new InvalidInputException("Invalid email format");
        }
        if (comment == null || comment.trim().isEmpty()) {
            throw new InvalidInputException("Comment cannot be empty");
        }
        if (comment.length() > 500) {
            throw new InvalidInputException("Comment exceeds 500 characters");
        }
    }

    private String filterContent(String comment) {
        String filtered = INVALID_WORDS.matcher(comment).replaceAll("***");
        
        // Additional security sanitization
        filtered = filtered.replaceAll("<", "&lt;")
                          .replaceAll(">", "&gt;");
        return filtered;
    }

    private void storeComment(String username, String email, String comment) 
            throws InvalidInputException {
        
        String sql = "INSERT INTO comments (username, email, comment, created_at) " +
                     "VALUES (?, ?, ?, ?)";

        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            
            stmt.setString(1, username);
            stmt.setString(2, email);
            stmt.setString(3, comment);
            stmt.setTimestamp(4, Timestamp.valueOf(LocalDateTime.now()));
            
            stmt.executeUpdate();
        } catch (SQLException e) {
            throw new InvalidInputException("Failed to save comment: " + e.getMessage());
        }
    }

    private DataSource createDataSource() {
        HikariDataSource ds = new HikariDataSource();
        ds.setJdbcUrl("jdbc:mysql://localhost:3306/comments_db");
        ds.setUsername("db_user");
        ds.setPassword("secure_password");
        ds.setMaximumPoolSize(10);
        ds.setConnectionTimeout(30000);
        return ds;
    }

    private void initializeDatabase() {
        String ddl = "CREATE TABLE IF NOT EXISTS comments (" +
            "id INT AUTO_INCREMENT PRIMARY KEY," +
            "username VARCHAR(50) NOT NULL," +
            "email VARCHAR(100) NOT NULL," +
            "comment TEXT NOT NULL," +
            "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP" +
            ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4";

        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(ddl);
        } catch (SQLException e) {
            throw new ServletException("Database initialization failed", e);
        }
    }

    private static class InvalidInputException extends Exception {
        public InvalidInputException(String message) {
            super(message);
        }
    }
}