import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public class ConcurrentFileDownloader {
    private final ExecutorService executor;
    private final Path baseDirectory;
    private final HttpClient httpClient;
    private static final int MAX_RETRIES = 3;

    public ConcurrentFileDownloader(int maxThreads, Path baseDirectory) {
        this.executor = Executors.newFixedThreadPool(maxThreads);
        this.baseDirectory = baseDirectory;
        this.httpClient = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(30))
            .build();
    }

    public void downloadFiles(List<String> urls) {
        List<CompletableFuture<Void>> futures = new ArrayList<>();
        
        for (String url : urls) {
            futures.add(CompletableFuture.runAsync(() -> 
                downloadFile(url), executor));
        }

        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]))
            .exceptionally(ex -> {
                System.err.println("Download failed: " + ex.getMessage());
                return null;
            })
            .join();
    }

    private void downloadFile(String url) {
        for (int attempt = 0; attempt < MAX_RETRIES; attempt++) {
            try {
                HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Accept", "*/*")
                    .timeout(Duration.ofSeconds(30))
                    .build();

                HttpResponse<InputStream> response = httpClient.send(
                    request, HttpResponse.BodyHandlers.ofInputStream());

                String contentType = response.headers()
                    .firstValue("Content-Type")
                    .orElse("application/octet-stream");
                
                String fileName = extractFileName(url, response);
                String category = determineFileCategory(contentType, fileName);
                Path outputDir = createCategoryDirectory(category);
                Path outputFile = resolveUniquePath(outputDir, fileName);

                saveFile(response.body(), outputFile);
                System.out.println("Downloaded: " + outputFile);
                return;
            } catch (Exception e) {
                if (attempt == MAX_RETRIES - 1) {
                    System.err.println("Failed to download " + url + 
                        " after " + MAX_RETRIES + " attempts: " + e.getMessage());
                }
            }
        }
    }

    private String extractFileName(String url, HttpResponse<?> response) {
        return response.headers()
            .firstValue("Content-Disposition")
            .map(header -> header.replaceFirst(".*filename=\"?([^\"]+)\"?.*", "$1"))
            .orElseGet(() -> {
                String path = URI.create(url).getPath();
                return path.substring(path.lastIndexOf('/') + 1);
            });
    }

    private String determineFileCategory(String contentType, String fileName) {
        String category = FileCategory.fromMimeType(contentType);
        if (category.equals("other")) {
            category = FileCategory.fromExtension(fileName);
        }
        return category;
    }

    private Path createCategoryDirectory(String category) throws IOException {
        Path dir = baseDirectory.resolve(category);
        if (!Files.exists(dir)) {
            Files.createDirectories(dir);
        }
        return dir;
    }

    private Path resolveUniquePath(Path directory, String fileName) {
        String baseName = fileName.replaceAll("[^a-zA-Z0-9.-]", "_");
        Path path = directory.resolve(baseName);
        
        if (!Files.exists(path)) return path;

        String nameWithoutExt = baseName.replaceFirst("(\\.[^.]+)$", "");
        String extension = baseName.substring(nameWithoutExt.length());
        
        int counter = 1;
        while (Files.exists(directory.resolve(
            nameWithoutExt + "(" + counter + ")" + extension))) {
            counter++;
        }
        return directory.resolve(nameWithoutExt + "(" + counter + ")" + extension);
    }

    private void saveFile(InputStream input, Path outputPath) throws IOException {
        try (input; OutputStream output = Files.newOutputStream(outputPath)) {
            byte[] buffer = new byte[8192];
            int bytesRead;
            while ((bytesRead = input.read(buffer)) != -1) {
                output.write(buffer, 0, bytesRead);
            }
        }
    }

    public void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(60, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private static class FileCategory {
        private static final Map<String, String> MIME_CATEGORIES = Map.of(
            "image/", "images",
            "text/", "documents",
            "application/pdf", "documents",
            "video/", "videos",
            "audio/", "audio"
        );

        private static final Map<String, String> EXTENSION_CATEGORIES = Map.of(
            "jpg", "images",
            "jpeg", "images",
            "png", "images",
            "gif", "images",
            "pdf", "documents",
            "txt", "documents",
            "mp4", "videos",
            "mp3", "audio"
        );

        public static String fromMimeType(String mimeType) {
            return MIME_CATEGORIES.entrySet().stream()
                .filter(entry -> mimeType.startsWith(entry.getKey()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse("other");
        }

        public static String fromExtension(String fileName) {
            int dotIndex = fileName.lastIndexOf('.');
            if (dotIndex == -1) return "other";
            
            String ext = fileName.substring(dotIndex + 1).toLowerCase();
            return EXTENSION_CATEGORIES.getOrDefault(ext, "other");
        }
    }

    public static void main(String[] args) {
        Path downloadDir = Paths.get("downloads");
        ConcurrentFileDownloader downloader = new ConcurrentFileDownloader(8, downloadDir);
        
        List<String> urls = List.of(
            "https://example.com/image.jpg",
            "https://example.com/document.pdf",
            "https://example.com/video.mp4"
        );

        downloader.downloadFiles(urls);
        downloader.shutdown();
    }
}