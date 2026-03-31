import java.net.URI;
import java.net.http.*;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.*;

public class ApiClient {
    private final HttpClient httpClient;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final Duration cacheTtl;
    private final Map<String, Boolean> refreshLocks = new ConcurrentHashMap<>();

    public ApiClient(Duration cacheTtl) {
        this.httpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_2)
            .connectTimeout(Duration.ofSeconds(10))
            .build();
        this.cacheTtl = cacheTtl;
    }

    public CompletableFuture<String> get(String url) {
        return CompletableFuture.supplyAsync(() -> {
            CacheEntry entry = cache.get(url);
            
            if (entry != null && !isExpired(entry)) {
                return entry.data();
            }
            
            if (entry == null) {
                return fetchAndCache(url).data();
            }
            
            if (shouldRefresh(entry)) {
                scheduleRefresh(url);
            }
            
            return entry.data();
        }, executor);
    }

    private CacheEntry fetchAndCache(String url) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .GET()
                .build();

            HttpResponse<String> response = httpClient.send(request, BodyHandlers.ofString());
            
            if (response.statusCode() == 200) {
                CacheEntry entry = new CacheEntry(response.body(), Instant.now());
                cache.put(url, entry);
                return entry;
            }
        } catch (Exception e) {
            System.err.println("API request failed: " + e.getMessage());
        }
        return null;
    }

    private void scheduleRefresh(String url) {
        if (refreshLocks.putIfAbsent(url, true) == null) {
            executor.submit(() -> {
                try {
                    fetchAndCache(url);
                } finally {
                    refreshLocks.remove(url);
                }
            });
        }
    }

    private boolean isExpired(CacheEntry entry) {
        return Duration.between(entry.timestamp(), Instant.now()).compareTo(cacheTtl) > 0;
    }

    private boolean shouldRefresh(CacheEntry entry) {
        return Duration.between(entry.timestamp(), Instant.now())
            .compareTo(cacheTtl.dividedBy(2)) > 0;
    }

    public void shutdown() {
        executor.shutdown();
    }

    private record CacheEntry(String data, Instant timestamp) {}
}
public static void main(String[] args) throws Exception {
    ApiClient client = new ApiClient(Duration.ofMinutes(5));
    
    // Example API endpoint
    String apiUrl = "https://jsonplaceholder.typicode.com/posts/1";
    
    client.get(apiUrl)
        .thenAccept(response -> System.out.println("Response: " + response))
        .exceptionally(e -> {
            System.err.println("Error: " + e.getMessage());
            return null;
        });
    
    // Keep application running to see async refresh
    Thread.sleep(30000);
    client.shutdown();
}