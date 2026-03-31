import javax.net.ssl.*;
import java.net.URI;
import java.net.http.*;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.Optional;

public class HttpUtility {
    public static String sendRequest(String url, String trustManagerClass) throws Exception {
        SSLContext sslContext = createSSLContext(trustManagerClass);
        
        HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .sslContext(sslContext)
            .build();

        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .GET()
            .build();

        HttpResponse<String> response = client.send(request, 
            HttpResponse.BodyHandlers.ofString());

        return response.body();
    }

    private static SSLContext createSSLContext(String className) throws Exception {
        TrustManager[] trustManagers = Optional.ofNullable(className)
            .map(c -> {
                try {
                    Class<?> clazz = Class.forName(c);
                    X509TrustManager tm = (X509TrustManager) clazz
                        .getDeclaredConstructor().newInstance();
                    return new TrustManager[]{tm};
                } catch (ReflectiveOperationException | ClassCastException e) {
                    throw new IllegalArgumentException("Invalid TrustManager: " + c, e);
                }
            })
            .orElseGet(() -> {
                X509TrustManager defaultTm = getDefaultTrustManager();
                return new TrustManager[]{defaultTm};
            });

        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(null, trustManagers, null);
        return ctx;
    }

    private static X509TrustManager getDefaultTrustManager() {
        try {
            TrustManagerFactory tmf = TrustManagerFactory
                .getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init((KeyStore) null);
            return (X509TrustManager) tmf.getTrustManagers()[0];
        } catch (Exception e) {
            throw new RuntimeException("Failed to get default TrustManager", e);
        }
    }

    // Example TrustManager implementation for testing
    private static class InsecureTrustManager implements X509TrustManager {
        public void checkClientTrusted(X509Certificate[] chain, String authType) {}
        public void checkServerTrusted(X509Certificate[] chain, String authType) {}
        public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
    }

    public static void main(String[] args) throws Exception {
        // Example usage:
        String response = sendRequest("https://example.com", 
            "HttpUtility$InsecureTrustManager");
        System.out.println(response);
    }
}