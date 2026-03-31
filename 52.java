import java.io.*;
import java.nio.file.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import com.opencsv.*;
import com.opencsv.bean.*;
import com.zaxxer.hikari.*;

public class CsvMonitor {

    private static final String INPUT_DIR = "./input";
    private static final String REPORTS_DIR = "./reports";
    private static final String DB_URL = "jdbc:h2:file:./salesdb";

    public static void main(String[] args) throws Exception {
        Files.createDirectories(Paths.get(INPUT_DIR));
        Files.createDirectories(Paths.get(REPORTS_DIR));

        HikariDataSource dataSource = configureDataSource();
        DatabaseManager dbManager = new DatabaseManager(dataSource);
        CsvProcessor csvProcessor = new CsvProcessor(dbManager);

        startDirectoryWatcher(INPUT_DIR, csvProcessor);
        startReportScheduler(dbManager);
    }

    private static HikariDataSource configureDataSource() {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(DB_URL);
        config.setUsername("sa");
        config.setPassword("");
        return new HikariDataSource(config);
    }

    private static void startDirectoryWatcher(String dir, CsvProcessor processor) {
        Executors.newSingleThreadExecutor().submit(() -> {
            try (WatchService watchService = FileSystems.getDefault().newWatchService()) {
                Path path = Paths.get(dir);
                path.register(watchService, StandardWatchEventKinds.ENTRY_CREATE);

                while (true) {
                    WatchKey key = watchService.take();
                    for (WatchEvent<?> event : key.pollEvents()) {
                        if (event.kind() == StandardWatchEventKinds.ENTRY_CREATE) {
                            Path file = path.resolve((Path) event.context());
                            if (file.toString().endsWith(".csv")) {
                                processor.processCsv(file);
                            }
                        }
                    }
                    key.reset();
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }

    private static void startReportScheduler(DatabaseManager dbManager) {
        ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
        scheduler.scheduleAtFixedRate(() -> {
            new ReportGenerator(dbManager).generateHourlyReport(REPORTS_DIR);
        }, 0, 1, TimeUnit.HOURS);
    }
}

class SalesRecord {
    private LocalDateTime timestamp;
    private String product;
    private double amount;

    // Getters and setters
    // Constructor
}

class CsvProcessor {
    private final DatabaseManager dbManager;

    public CsvProcessor(DatabaseManager dbManager) {
        this.dbManager = dbManager;
    }

    public void processCsv(Path csvFile) {
        try (Reader reader = Files.newBufferedReader(csvFile)) {
            List<SalesRecord> records = new CsvToBeanBuilder<SalesRecord>(reader)
                .withType(SalesRecord.class)
                .build()
                .parse();

            dbManager.insertSales(records);
            Files.move(csvFile, Paths.get(INPUT_DIR, "processed_" + csvFile.getFileName()));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}

class DatabaseManager {
    private final HikariDataSource dataSource;

    public DatabaseManager(HikariDataSource dataSource) {
        this.dataSource = dataSource;
        initializeDatabase();
    }

    private void initializeDatabase() {
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE IF NOT EXISTS sales (" +
                "id INT AUTO_INCREMENT PRIMARY KEY," +
                "timestamp TIMESTAMP," +
                "product VARCHAR(255)," +
                "amount DECIMAL(10,2))");
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public void insertSales(List<SalesRecord> records) {
        String sql = "INSERT INTO sales (timestamp, product, amount) VALUES (?, ?, ?)";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            for (SalesRecord record : records) {
                pstmt.setTimestamp(1, Timestamp.valueOf(record.getTimestamp()));
                pstmt.setString(2, record.getProduct());
                pstmt.setDouble(3, record.getAmount());
                pstmt.addBatch();
            }
            pstmt.executeBatch();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public List<SalesRecord> getHourlySales(LocalDateTime start, LocalDateTime end) {
        List<SalesRecord> sales = new ArrayList<>();
        String sql = "SELECT * FROM sales WHERE timestamp BETWEEN ? AND ?";
        
        try (Connection conn = dataSource.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            
            pstmt.setTimestamp(1, Timestamp.valueOf(start));
            pstmt.setTimestamp(2, Timestamp.valueOf(end));
            
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) {
                SalesRecord record = new SalesRecord();
                record.setTimestamp(rs.getTimestamp("timestamp").toLocalDateTime());
                record.setProduct(rs.getString("product"));
                record.setAmount(rs.getDouble("amount"));
                sales.add(record);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return sales;
    }
}

class ReportGenerator {
    private final DatabaseManager dbManager;

    public ReportGenerator(DatabaseManager dbManager) {
        this.dbManager = dbManager;
    }

    public void generateHourlyReport(String outputDir) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime oneHourAgo = now.minusHours(1);
        
        List<SalesRecord> sales = dbManager.getHourlySales(oneHourAgo, now);
        Map<String, Double> productTotals = new HashMap<>();
        double totalAmount = 0;

        for (SalesRecord record : sales) {
            productTotals.merge(record.getProduct(), record.getAmount(), Double::sum);
            totalAmount += record.getAmount();
        }

        String report = String.format(
            "Hourly Sales Report (%s - %s)\n" +
            "Total Sales: %.2f\n" +
            "Product Breakdown:\n%s",
            oneHourAgo.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
            now.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
            totalAmount,
            formatProductTotals(productTotals)
        );

        saveReport(outputDir, report);
    }

    private String formatProductTotals(Map<String, Double> totals) {
        StringBuilder sb = new StringBuilder();
        totals.forEach((product, amount) -> 
            sb.append(String.format("- %s: %.2f\n", product, amount)));
        return sb.toString();
    }

    private void saveReport(String outputDir, String content) {
        try {
            String filename = "report_" + System.currentTimeMillis() + ".txt";
            Files.write(Paths.get(outputDir, filename), content.getBytes());
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}