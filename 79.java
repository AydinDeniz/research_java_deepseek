import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import org.bson.Document;
import org.mindrot.jbcrypt.BCrypt;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class AuthService {
    private final MongoCollection<Document> usersCollection;
    private final Map<String, LoginAttempt> failedAttempts = new ConcurrentHashMap<>();
    private static final int MAX_ATTEMPTS = 5;
    private static final int LOCK_DURATION_MINUTES = 15;

    public AuthService(MongoClient mongoClient, String dbName) {
        this.usersCollection = mongoClient.getDatabase(dbName).getCollection("users");
    }

    public AuthResult authenticate(String username, String password) {
        // Check existing lock status
        LoginAttempt attempt = failedAttempts.get(username);
        if (attempt != null && attempt.isLocked()) {
            return new AuthResult(false, "Account locked. Try again after " + 
                attempt.getLockRemainingTime() + " minutes");
        }

        Document userDoc = usersCollection.find(Filters.eq("username", username)).first();
        
        if (userDoc == null) {
            recordFailedAttempt(username);
            return new AuthResult(false, "Invalid credentials");
        }

        String storedHash = userDoc.getString("password");
        if (!BCrypt.checkpw(password, storedHash)) {
            recordFailedAttempt(username);
            return new AuthResult(false, "Invalid credentials");
        }

        // Successful authentication - reset attempts
        failedAttempts.remove(username);
        return new AuthResult(true, "Authentication successful");
    }

    private void recordFailedAttempt(String username) {
        failedAttempts.compute(username, (key, existing) -> {
            if (existing == null) {
                return new LoginAttempt(1);
            }
            
            int newCount = existing.getAttemptCount() + 1;
            if (newCount >= MAX_ATTEMPTS) {
                return new LoginAttempt(newCount, Instant.now().plusSeconds(
                    LOCK_DURATION_MINUTES * 60L));
            }
            return new LoginAttempt(newCount);
        });
    }

    // Helper classes
    private static class LoginAttempt {
        private final int attemptCount;
        private final Instant lockUntil;

        LoginAttempt(int attemptCount) {
            this(attemptCount, null);
        }

        LoginAttempt(int attemptCount, Instant lockUntil) {
            this.attemptCount = attemptCount;
            this.lockUntil = lockUntil;
        }

        boolean isLocked() {
            return lockUntil != null && Instant.now().isBefore(lockUntil);
        }

        int getAttemptCount() { return attemptCount; }
        
        long getLockRemainingTime() {
            return lockUntil != null ? 
                (lockUntil.getEpochSecond() - Instant.now().getEpochSecond()) / 60 : 0;
        }
    }

    public static class AuthResult {
        private final boolean success;
        private final String message;

        AuthResult(boolean success, String message) {
            this.success = success;
            this.message = message;
        }

        public boolean isSuccess() { return success; }
        public String getMessage() { return message; }
    }

    // User registration method
    public void registerUser(String username, String password) {
        if (usersCollection.find(Filters.eq("username", username)).first() != null) {
            throw new IllegalArgumentException("Username already exists");
        }

        String hashedPassword = BCrypt.hashpw(password, BCrypt.gensalt());
        Document newUser = new Document()
            .append("username", username)
            .append("password", hashedPassword)
            .append("createdAt", Instant.now());
        
        usersCollection.insertOne(newUser);
    }
}
