@WebServlet("/upload")
@MultipartConfig(
    fileSizeThreshold = 1024 * 1024,    // 1MB
    maxFileSize = 1024 * 1024 * 10,     // 10MB
    maxRequestSize = 1024 * 1024 * 50   // 50MB
)
public class FileUploadServlet extends HttpServlet {
    private static final String UPLOAD_DIR = "uploads";
    private static final String DB_URL = "jdbc:postgresql://localhost:5432/filedb";
    private static final String DB_USER = "dbuser";
    private static final String DB_PASSWORD = "dbpassword";

    protected void doPost(HttpServletRequest request, HttpServletResponse response) 
            throws ServletException, IOException {
        
        String userId = request.getParameter("userId");
        if (userId == null || userId.isEmpty()) {
            sendError(response, "User ID is required");
            return;
        }

        String appPath = request.getServletContext().getRealPath("");
        String uploadPath = appPath + File.separator + UPLOAD_DIR + File.separator + userId;
        
        File uploadDir = new File(uploadPath);
        if (!uploadDir.exists()) {
            uploadDir.mkdirs();
        }

        List<FileMetadata> uploadedFiles = new ArrayList<>();
        
        try {
            for (Part part : request.getParts()) {
                String fileName = getFileName(part);
                if (fileName != null && !fileName.isEmpty()) {
                    String safeFileName = sanitizeFileName(fileName);
                    String filePath = uploadPath + File.separator + safeFileName;
                    
                    part.write(filePath);
                    long fileSize = part.getSize();
                    String contentType = part.getContentType();

                    FileMetadata metadata = saveFileMetadata(userId, safeFileName, 
                            filePath, fileSize, contentType);
                    uploadedFiles.add(metadata);
                }
            }
            
            sendSuccess(response, uploadedFiles);
        } catch (Exception e) {
            sendError(response, "Upload failed: " + e.getMessage());
        }
    }

    private FileMetadata saveFileMetadata(String userId, String fileName, 
            String filePath, long fileSize, String contentType) throws SQLException {
        
        String sql = "INSERT INTO file_metadata (user_id, file_name, file_size, " +
                     "content_type, file_path) VALUES (?, ?, ?, ?, ?)";
        
        try (Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
             PreparedStatement pstmt = conn.prepareStatement(sql, 
                     Statement.RETURN_GENERATED_KEYS)) {
            
            pstmt.setString(1, userId);
            pstmt.setString(2, fileName);
            pstmt.setLong(3, fileSize);
            pstmt.setString(4, contentType);
            pstmt.setString(5, filePath);
            
            pstmt.executeUpdate();
            
            try (ResultSet rs = pstmt.getGeneratedKeys()) {
                if (rs.next()) {
                    return new FileMetadata(
                        rs.getInt(1),
                        userId,
                        fileName,
                        fileSize,
                        contentType,
                        new Date(),
                        filePath
                    );
                }
            }
        }
        return null;
    }

    private String getFileName(Part part) {
        String contentDisp = part.getHeader("content-disposition");
        for (String token : contentDisp.split(";")) {
            if (token.trim().startsWith("filename")) {
                return token.substring(token.indexOf('=') + 1).trim().replace("\"", "");
            }
        }
        return null;
    }

    private String sanitizeFileName(String fileName) {
        return fileName.replaceAll("[^a-zA-Z0-9.-]", "_");
    }

    private void sendSuccess(HttpServletResponse response, List<FileMetadata> files) 
            throws IOException {
        response.setContentType("application/json");
        PrintWriter out = response.getWriter();
        out.print("{\"status\":\"success\", \"files\":");
        out.print(new Gson().toJson(files));
        out.print("}");
    }

    private void sendError(HttpServletResponse response, String message) 
            throws IOException {
        response.setContentType("application/json");
        response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
        PrintWriter out = response.getWriter();
        out.print("{\"status\":\"error\", \"message\":\"" + message + "\"}");
    }

    public static class FileMetadata {
        private int id;
        private String userId;
        private String fileName;
        private long fileSize;
        private String contentType;
        private Date uploadTime;
        private String filePath;

        // Constructor, getters, and setters
    }
}