import javax.ws.rs.*;
import javax.ws.rs.container.AsyncResponse;
import javax.ws.rs.container.Suspended;
import javax.ws.rs.core.MediaType;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.*;
import java.util.concurrent.*;
import java.net.URI;
import javax.imageio.ImageIO;
import java.awt.Graphics2D;

@Path("/images")
@Produces(MediaType.APPLICATION_JSON)
public class ImageProcessorResource {
    private static final ExecutorService EXECUTOR = Executors.newWorkStealingPool();
    private static final HttpClient CLIENT = HttpClient.newHttpClient();
    private static final int TARGET_WIDTH = 800;
    private static final int TARGET_HEIGHT = 600;

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public void processImages(List<String> urls, @Suspended AsyncResponse async) {
        CompletableFuture<?>[] futures = urls.stream()
            .map(url -> CompletableFuture.supplyAsync(() -> processImage(url), EXECUTOR))
            .toArray(CompletableFuture[]::new);

        CompletableFuture.allOf(futures).whenComplete((res, ex) -> {
            List<ImageProcessResult> results = Arrays.stream(futures)
                .map(f -> (ImageProcessResult)f.join())
                .toList();
            async.resume(results);
        });
    }

    private ImageProcessResult processImage(String url) {
        try {
            byte[] original = downloadImage(url);
            byte[] resized = resizeImage(original);
            String storageUrl = uploadToCloud(resized);
            return new ImageProcessResult(url, "SUCCESS", storageUrl);
        } catch (Exception e) {
            return new ImageProcessResult(url, "FAILED", e.getMessage());
        }
    }

    private byte[] downloadImage(String url) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .GET()
            .build();
        return CLIENT.send(request, HttpResponse.BodyHandlers.ofByteArray()).body();
    }

    private byte[] resizeImage(byte[] imageData) throws Exception {
        BufferedImage src = ImageIO.read(new ByteArrayInputStream(imageData));
        BufferedImage dest = new BufferedImage(TARGET_WIDTH, TARGET_HEIGHT, src.getType());
        Graphics2D g = dest.createGraphics();
        g.drawImage(src, 0, 0, TARGET_WIDTH, TARGET_HEIGHT, null);
        g.dispose();
        
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(dest, "jpg", baos);
        return baos.toByteArray();
    }

    private String uploadToCloud(byte[] image) {
        // Simulated cloud storage upload
        String uuid = UUID.randomUUID().toString();
        return "https://storage.example.com/images/" + uuid + ".jpg";
    }

    private static class ImageProcessResult {
        public String originalUrl;
        public String status;
        public String message;

        public ImageProcessResult(String url, String stat, String msg) {
            originalUrl = url;
            status = stat;
            message = msg;
        }
    }

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            EXECUTOR.shutdownNow();
            try { EXECUTOR.awaitTermination(5, TimeUnit.SECONDS); } 
            catch (InterruptedException ignored) {}
        }));
    }
}