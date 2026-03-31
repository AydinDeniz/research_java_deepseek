import org.ehcache.Cache;
import org.ehcache.CacheManager;
import org.ehcache.config.builders.CacheConfigurationBuilder;
import org.ehcache.config.builders.CacheManagerBuilder;
import org.ehcache.config.builders.ExpiryPolicyBuilder;
import org.ehcache.config.builders.ResourcePoolsBuilder;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;

public class SessionManager {
    private static final int TOKEN_LENGTH = 64;
    private static final Duration SESSION_TIMEOUT = Duration.ofMinutes(30);
    private static final String CACHE_NAME = "sessionCache";
    
    private static CacheManager cacheManager;
    private static Cache<String, UserSession> sessionCache;
    private static final SecureRandom secureRandom = new SecureRandom();
    
    static {
        initializeCache();
    }

    private static void initializeCache() {
        cacheManager = CacheManagerBuilder.newCacheManagerBuilder().build();
        cacheManager.init();
        
        sessionCache = cacheManager.createCache(CACHE_NAME,
            CacheConfigurationBuilder.newCacheConfigurationBuilder(
                String.class, 
                UserSession.class,
                ResourcePoolsBuilder.heap(1000))
            .withExpiry(ExpiryPolicyBuilder.timeToLiveExpiration(SESSION_TIMEOUT))
            .build());
    }

    public static String generateSessionToken(String userId) {
        byte[] randomBytes = new byte[TOKEN_LENGTH];
        secureRandom.nextBytes(randomBytes);
        
        String token = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(randomBytes);
        
        UserSession session = new UserSession(userId);
        sessionCache.put(token, session);
        
        return token;
    }

    public static boolean validateSessionToken(String token) {
        if (token == null || token.isEmpty()) {
            return false;
        }
        
        UserSession session = sessionCache.get(token);
        if (session == null) {
            return false;
        }
        
        // Update last access time
        session.updateLastAccess();
        sessionCache.put(token, session);
        
        return true;
    }

    public static String getUserIdFromToken(String token) {
        UserSession session = sessionCache.get(token);
        return (session != null) ? session.getUserId() : null;
    }

    public static void invalidateSession(String token) {
        sessionCache.remove(token);
    }

    public static void shutdown() {
        cacheManager.close();
    }

    private static class UserSession {
        private final String userId;
        private long lastAccessTime;

        public UserSession(String userId) {
            this.userId = userId;
            this.lastAccessTime = System.currentTimeMillis();
        }

        public String getUserId() {
            return userId;
        }

        public void updateLastAccess() {
            this.lastAccessTime = System.currentTimeMillis();
        }
    }
}