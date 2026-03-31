import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.core.config.Configurator;
import java.util.concurrent.*;
import java.nio.file.*;
import java.util.*;

public class TaskScheduler {
    private static final Logger logger = LogManager.getLogger(TaskScheduler.class);
    private static final ScheduledExecutorService executor = Executors.newScheduledThreadPool(4);

    public static void main(String[] args) {
        try {
            // Configure rotating logger
            Configurator.initialize(null, "log4j2.xml");
            
            // Parse command line arguments
            if (args.length != 1) {
                System.err.println("Usage: java TaskScheduler <config-file>");
                System.exit(1);
            }
            
            // Read and parse config
            Config config = readConfig(Paths.get(args[0]));
            
            // Schedule tasks
            for (TaskConfig task : config.getTasks()) {
                scheduleTask(task);
            }
            
            // Add shutdown hook
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                executor.shutdown();
                try {
                    if (!executor.awaitTermination(30, TimeUnit.SECONDS)) {
                        System.err.println("Tasks did not terminate in time");
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
            
        } catch (Exception e) {
            logger.fatal("Initialization failed", e);
            System.exit(2);
        }
    }

    private static Config readConfig(Path configPath) throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        return mapper.readValue(Files.readAllBytes(configPath), new TypeReference<Config>() {});
    }

    private static void scheduleTask(TaskConfig task) {
        Runnable taskRunner = createTaskRunner(task);
        executor.scheduleAtFixedRate(
            taskRunner,
            task.getInitialDelay(),
            task.getInterval(),
            TimeUnit.SECONDS
        );
        logger.info("Scheduled task: {} (Interval: {}s)", task.getName(), task.getInterval());
    }

    private static Runnable createTaskRunner(TaskConfig task) {
        return () -> {
            long start = System.currentTimeMillis();
            boolean success = false;
            try {
                switch (task.getType()) {
                    case "http-check":
                        success = runHttpCheck(task);
                        break;
                    case "file-cleanup":
                        success = runFileCleanup(task);
                        break;
                    case "custom-command":
                        success = runCustomCommand(task);
                        break;
                    default:
                        logger.error("Unknown task type: {}", task.getType());
                }
            } catch (Exception e) {
                logger.error("Task {} failed: {}", task.getName(), e.getMessage());
            }
            long duration = System.currentTimeMillis() - start;
            logger.info("Task {} completed in {}ms. Success: {}", 
                       task.getName(), duration, success);
        };
    }

    private static boolean runHttpCheck(TaskConfig task) {
        // Implementation for HTTP check
        return true;
    }

    private static boolean runFileCleanup(TaskConfig task) {
        // Implementation for file cleanup
        return true;
    }

    private static boolean runCustomCommand(TaskConfig task) {
        // Implementation for custom commands
        return true;
    }

    // Configuration classes
    public static class Config {
        private List<TaskConfig> tasks;
        
        public List<TaskConfig> getTasks() { return tasks; }
        public void setTasks(List<TaskConfig> tasks) { this.tasks = tasks; }
    }

    public static class TaskConfig {
        private String name;
        private String type;
        private int interval;
        private int initialDelay;
        private Map<String, Object> params;
        
        // Getters and setters
        public String getName() { return name; }
        public String getType() { return type; }
        public int getInterval() { return interval; }
        public int getInitialDelay() { return initialDelay; }
        public Map<String, Object> getParams() { return params; }
        // Setters omitted for brevity
    }
}