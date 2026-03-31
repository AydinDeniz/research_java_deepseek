import javax.servlet.*;
import javax.servlet.annotation.*;
import javax.servlet.http.*;
import java.io.*;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.regex.*;

@WebServlet("/upload")
@MultipartConfig
public class ImageUploadServlet extends HttpServlet {
    private static final String UPLOAD_DIR = System.getProperty("user.home") + "/uploads";
    private static final Pattern SAFE_FILENAME = Pattern.compile("[^a-zA-Z0-9\\._-]");

    static {
        new File(UPLOAD_DIR).mkdirs();
        initDatabase();
    }

    protected void doPost(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        res.setContentType("application/json");
        try {
            Part filePart = req.getPart("file");
            String fileName = sanitize(filePart.getSubmittedFileName());
            String contentType = filePart.getContentType();
            
            Path dest = Paths.get(UPLOAD_DIR, fileName);
            Files.copy(filePart.getInputStream(), dest, StandardCopyOption.REPLACE_EXISTING);
            
            int id = saveToDatabase(fileName, contentType);
            res.getWriter().write("{\"id\":" + id + ",\"url\":\"/image/" + id + "\"}");
        } catch (Exception e) {
            res.sendError(500, "{\"error\":\"" + e.getMessage() + "\"}");
        }
    }

    private String sanitize(String name) {
        return SAFE_FILENAME.matcher(name).replaceAll("");
    }

    private static void initDatabase() {
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE IF NOT EXISTS images (" +
                         "id INT AUTO_INCREMENT PRIMARY KEY," +
                         "filename VARCHAR(255)," +
                         "content_type VARCHAR(255)," +
                         "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
        } catch (SQLException e) { throw new RuntimeException(e); }
    }

    private static int saveToDatabase(String name, String type) throws SQLException {
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(
                 "INSERT INTO images (filename, content_type) VALUES (?,?)",
                 Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            ps.setString(2, type);
            ps.executeUpdate();
            ResultSet rs = ps.getGeneratedKeys();
            return rs.next() ? rs.getInt(1) : -1;
        }
    }

    private static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(
            "jdbc:h2:mem:images;DB_CLOSE_DELAY=-1", "sa", "");
    }
}

@WebServlet("/image/*")
class ImageServeServlet extends HttpServlet {
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
        try {
            int id = Integer.parseInt(req.getPathInfo().substring(1));
            Map<String,String> meta = getImageMeta(id);
            
            Path path = Paths.get(ImageUploadServlet.UPLOAD_DIR, meta.get("filename"));
            res.setContentType(meta.get("content_type"));
            Files.copy(path, res.getOutputStream());
        } catch (Exception e) {
            res.sendError(404, "{\"error\":\"Image not found\"}");
        }
    }

    private Map<String,String> getImageMeta(int id) throws SQLException {
        try (Connection conn = ImageUploadServlet.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                 "SELECT filename, content_type FROM images WHERE id=?")) {
            ps.setInt(1, id);
            ResultSet rs = ps.executeQuery();
            if (!rs.next()) throw new SQLException("No record");
            Map<String,String> result = new HashMap<>();
            result.put("filename", rs.getString(1));
            result.put("content_type", rs.getString(2));
            return result;
        }
    }
}