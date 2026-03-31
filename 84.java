// LoggingApplication.java
@SpringBootApplication
@EnableScheduling
public class LoggingApplication {
    public static void main(String[] args) {
        SpringApplication.run(LoggingApplication.class, args);
    }
}

// LogController.java
@RestController
@RequestMapping("/api/logs")
@RequiredArgsConstructor
public class LogController {
    private final LogService logService;

    @GetMapping
    public ResponseEntity<List<String>> getLogsByDate(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ResponseEntity.ok(logService.getLogsByDate(date));
    }
}

// LogService.java
@Service
public class LogService {
    private static final Logger logger = LoggerFactory.getLogger(LogService.class);
    private static final String LOG_DIR = "logs";
    private static final String LOG_PATTERN = "app-%d{yyyy-MM-dd}.log";

    public List<String> getLogsByDate(LocalDate date) {
        Path logPath = Paths.get(LOG_DIR, String.format("app-%s.log", date));
        try {
            if (Files.exists(logPath)) {
                return Files.readAllLines(logPath);
            }
            return List.of("No logs found for this date");
        } catch (IOException e) {
            logger.error("Error reading log file", e);
            return List.of("Error retrieving logs");
        }
    }
}

// SystemEventLogger.java
@Component
public class SystemEventLogger {
    private static final Logger logger = LoggerFactory.getLogger(SystemEventLogger.class);

    @PostConstruct
    public void logStartup() {
        logger.info("Application started");
    }

    @PreDestroy
    public void logShutdown() {
        logger.info("Application shutting down");
    }
}

// UserInteractionLogger.java
@Aspect
@Component
public class UserInteractionLogger {
    private static final Logger logger = LoggerFactory.getLogger(UserInteractionLogger.class);

    @Around("@annotation(org.springframework.web.bind.annotation.RequestMapping)")
    public Object logRequest(ProceedingJoinPoint joinPoint) throws Throwable {
        HttpServletRequest request = 
            ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes())
            .getRequest();

        String query = request.getQueryString() != null ? 
            "?" + request.getQueryString() : "";
        
        logger.info("Request: {} {}{} from {}",
            request.getMethod(),
            request.getRequestURI(),
            query,
            request.getRemoteAddr());

        long start = System.currentTimeMillis();
        Object result = joinPoint.proceed();
        long duration = System.currentTimeMillis() - start;

        logger.info("Response: {}ms - {}", duration, 
            request.getMethod() + " " + request.getRequestURI());
        return result;
    }
}

// ErrorHandler.java
@ControllerAdvice
public class ErrorHandler {
    private static final Logger logger = LoggerFactory.getLogger(ErrorHandler.class);

    @ExceptionHandler(Exception.class)
    public ResponseEntity<String> handleException(Exception ex) {
        logger.error("Unhandled exception occurred", ex);
        return ResponseEntity.status(500)
            .body("Internal Server Error: " + ex.getMessage());
    }
}