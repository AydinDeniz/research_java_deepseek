// MaintenanceController.java
@RestController
@RequestMapping("/api/maintenance")
public class MaintenanceController {
    private final MaintenanceService maintenanceService;

    public MaintenanceController(MaintenanceService maintenanceService) {
        this.maintenanceService = maintenanceService;
    }

    @PostMapping
    public ResponseEntity<MaintenanceResponse> executeTask(
            @Valid @RequestBody MaintenanceRequest request,
            @RequestHeader(name = "X-API-Key", required = false) String apiKey) {
        
        if (!validateApiKey(apiKey)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        try {
            MaintenanceResult result = maintenanceService.executeOperation(
                request.getTask(), 
                request.getParameters()
            );
            return ResponseEntity.ok(new MaintenanceResponse(result));
        } catch (InvalidOperationException e) {
            return ResponseEntity.badRequest().body(
                new MaintenanceResponse(e.getMessage())
            );
        } catch (OperationException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new MaintenanceResponse(e.getMessage()));
        }
    }

    private boolean validateApiKey(String apiKey) {
        // Implement API key validation logic
        return "valid-key".equals(apiKey);
    }
}

// MaintenanceRequest.java
@Data
public class MaintenanceRequest {
    @NotNull(message = "Task is required")
    @Pattern(regexp = "^(clearCache|reindex|runCommand)$", 
             message = "Invalid task name")
    private String task;

    private Map<String, String> parameters;
}

// MaintenanceResponse.java
@Data
@AllArgsConstructor
public class MaintenanceResponse {
    private String task;
    private String status;
    private String output;
    private Instant timestamp;

    public MaintenanceResponse(MaintenanceResult result) {
        this.task = result.getTaskName();
        this.status = result.getStatus().name();
        this.output = result.getOutput();
        this.timestamp = result.getTimestamp();
    }

    public MaintenanceResponse(String error) {
        this.status = "ERROR";
        this.output = error;
        this.timestamp = Instant.now();
    }
}

// MaintenanceService.java
@Service
public class MaintenanceService {
    private final Map<String, MaintenanceOperation> operations;
    private final AuditLogger auditLogger;

    public MaintenanceService(
        List<MaintenanceOperation> operationList,
        AuditLogger auditLogger
    ) {
        this.operations = operationList.stream()
            .collect(Collectors.toMap(
                MaintenanceOperation::getOperationName,
                Function.identity()
            ));
        this.auditLogger = auditLogger;
    }

    public MaintenanceResult executeOperation(String task, Map<String, String> parameters) 
        throws OperationException {
        
        MaintenanceOperation operation = operations.get(task);
        if (operation == null) {
            throw new InvalidOperationException("Invalid task: " + task);
        }

        try {
            String output = operation.execute(parameters);
            auditLogger.logSuccess(task);
            return new MaintenanceResult(task, OperationStatus.SUCCESS, output);
        } catch (Exception e) {
            auditLogger.logFailure(task, e.getMessage());
            throw new OperationException("Operation failed: " + e.getMessage(), e);
        }
    }
}

// MaintenanceOperation.java
public interface MaintenanceOperation {
    String getOperationName();
    String execute(Map<String, String> parameters) throws OperationException;
}

// ClearCacheOperation.java
@Component
public class ClearCacheOperation implements MaintenanceOperation {
    @Override
    public String getOperationName() {
        return "clearCache";
    }

    @Override
    public String execute(Map<String, String> parameters) {
        // Implementation
        return "Cache cleared successfully. Evicted entries: 1234";
    }
}

// ReindexOperation.java
@Component
public class ReindexOperation implements MaintenanceOperation {
    @Override
    public String getOperationName() {
        return "reindex";
    }

    @Override
    public String execute(Map<String, String> parameters) {
        String indexName = parameters.getOrDefault("index", "default");
        // Implementation
        return "Reindex completed for: " + indexName;
    }
}

// RunCommandOperation.java
@Component
public class RunCommandOperation implements MaintenanceOperation {
    @Override
    public String getOperationName() {
        return "runCommand";
    }

    @Override
    public String execute(Map<String, String> parameters) {
        String command = parameters.get("command");
        if (command == null) {
            throw new InvalidParameterException("Command parameter is required");
        }
        
        if (!isAllowedCommand(command)) {
            throw new SecurityException("Command not allowed: " + command);
        }

        try {
            Process process = Runtime.getRuntime().exec(command);
            String output = readOutput(process);
            int exitCode = process.waitFor();
            return "Command executed. Exit code: " + exitCode + "\nOutput:\n" + output;
        } catch (IOException | InterruptedException e) {
            throw new OperationException("Command execution failed: " + e.getMessage());
        }
    }

    private boolean isAllowedCommand(String command) {
        // Implement command whitelisting
        return command.startsWith("safe-");
    }

    private String readOutput(Process process) throws IOException {
        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(process.getInputStream()))) {
            return reader.lines().collect(Collectors.joining("\n"));
        }
    }
}

// MaintenanceResult.java
@Data
@AllArgsConstructor
public class MaintenanceResult {
    private String taskName;
    private OperationStatus status;
    private String output;
    private Instant timestamp = Instant.now();
}

public enum OperationStatus {
    SUCCESS, FAILURE
}

// Exceptions
public class OperationException extends Exception {
    public OperationException(String message) { super(message); }
    public OperationException(String message, Throwable cause) { super(message, cause); }
}

public class InvalidOperationException extends OperationException {
    public InvalidOperationException(String message) { super(message); }
}

public class InvalidParameterException extends OperationException {
    public InvalidParameterException(String message) { super(message); }
}

// AuditLogger.java
@Component
public class AuditLogger {
    private static final Logger logger = LoggerFactory.getLogger(AuditLogger.class);

    public void logSuccess(String task) {
        logger.info("Maintenance task succeeded: {}", task);
    }

    public void logFailure(String task, String error) {
        logger.error("Maintenance task failed: {} - {}", task, error);
    }
}