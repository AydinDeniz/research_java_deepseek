import javax.servlet.*;
import javax.servlet.annotation.*;
import javax.servlet.http.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

@WebServlet("/upload")
@MultipartConfig(fileSizeThreshold=1024*1024*2, maxFileSize=1024*1024*10)
public class FileUploadServlet extends HttpServlet {
    private static final String BASE_DIR = "/var/uploads/";
    private static final String PUBLIC_URL = "https://example.com/files/";

    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        try {
            String userId = getSanitizedUserId(request);
            Part filePart = getValidFilePart(request);
            String fileName = getSanitizedFileName(filePart);
            
            Path userDir = createUserDirectory(userId);
            Path targetPath = saveFile(filePart, userDir, fileName);
            
            String publicUrl = constructPublicUrl(userId, fileName);
            sendSuccessResponse(response, publicUrl);
            
        } catch (InvalidUserException | InvalidFileException e) {
            sendErrorResponse(response, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (Exception e) {
            sendErrorResponse(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Server error: " + e.getMessage());
        }
    }

    private String getSanitizedUserId(HttpServletRequest request) throws InvalidUserException {
        String userId = request.getParameter("userId");
        if (userId == null || userId.isEmpty()) throw new InvalidUserException("Missing user ID");
        return userId.replaceAll("[^a-zA-Z0-9-_]", "");
    }

    private Part getValidFilePart(HttpServletRequest request) throws InvalidFileException, IOException, ServletException {
        Part filePart = request.getPart("file");
        if (filePart == null || filePart.getSize() == 0) throw new InvalidFileException("No file uploaded");
        return filePart;
    }

    private String getSanitizedFileName(Part part) {
        return Paths.get(part.getSubmittedFileName()).getFileName().toString()
                   .replaceAll("[^a-zA-Z0-9\\._-]", "");
    }

    private Path createUserDirectory(String userId) throws IOException {
        Path userDir = Paths.get(BASE_DIR, userId);
        if (!Files.exists(userDir)) Files.createDirectories(userDir);
        return userDir;
    }

    private Path saveFile(Part filePart, Path userDir, String fileName) throws IOException {
        Path targetPath = userDir.resolve(fileName);
        try (InputStream fileContent = filePart.getInputStream()) {
            Files.copy(fileContent, targetPath, StandardCopyOption.REPLACE_EXISTING);
        }
        return targetPath;
    }

    private String constructPublicUrl(String userId, String fileName) {
        return PUBLIC_URL + userId + "/" + fileName;
    }

    private void sendSuccessResponse(HttpServletResponse response, String url) throws IOException {
        response.getWriter().write("{\"url\":\"" + url + "\"}");
    }

    private void sendErrorResponse(HttpServletResponse response, int code, String message) throws IOException {
        response.sendError(code, "{\"error\":\"" + message + "\"}");
    }

    private static class InvalidUserException extends Exception {
        InvalidUserException(String message) { super(message); }
    }

    private static class InvalidFileException extends Exception {
        InvalidFileException(String message) { super(message); }
    }
}