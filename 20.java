import javax.swing.*;
import java.awt.*;
import java.lang.management.ManagementFactory;
import java.sql.*;
import java.text.SimpleDateFormat;
import java.util.Date;
import com.sun.management.OperatingSystemMXBean;

public class SystemMonitor extends JFrame {
    private final JLabel cpuLabel = new JLabel("CPU Load: ");
    private final JLabel memoryLabel = new JLabel("Memory Usage: ");
    private final JLabel diskLabel = new JLabel("Disk Usage: ");
    private final JProgressBar cpuProgress = new JProgressBar();
    private final JProgressBar memoryProgress = new JProgressBar();
    private final JProgressBar diskProgress = new JProgressBar();
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
    private Connection connection;

    public SystemMonitor() {
        setupUI();
        setupDatabase();
        startMonitoring();
    }

    private void setupUI() {
        setTitle("System Monitor Dashboard");
        setSize(400, 300);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLayout(new GridLayout(3, 2, 5, 5));

        add(cpuLabel);
        add(cpuProgress);
        add(memoryLabel);
        add(memoryProgress);
        add(diskLabel);
        add(diskProgress);

        cpuProgress.setStringPainted(true);
        memoryProgress.setStringPainted(true);
        diskProgress.setStringPainted(true);
    }

    private void setupDatabase() {
        try {
            Class.forName("org.sqlite.JDBC");
            connection = DriverManager.getConnection("jdbc:sqlite:metrics.db");
            Statement stmt = connection.createStatement();
            stmt.execute("CREATE TABLE IF NOT EXISTS system_metrics (" +
                    "timestamp TEXT PRIMARY KEY," +
                    "cpu_load REAL," +
                    "memory_used INTEGER," +
                    "memory_total INTEGER," +
                    "disk_used INTEGER," +
                    "disk_total INTEGER)");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void startMonitoring() {
        Timer timer = new Timer(2000, e -> updateMetrics());
        timer.start();
    }

    private void updateMetrics() {
        OperatingSystemMXBean osBean = ManagementFactory.getPlatformMXBean(
                OperatingSystemMXBean.class);

        // CPU Load
        double cpuLoad = osBean.getSystemCpuLoad() * 100;
        cpuLabel.setText(String.format("CPU Load: %.1f%%", cpuLoad));
        cpuProgress.setValue((int) cpuLoad);

        // Memory Usage
        long totalMemory = osBean.getTotalPhysicalMemorySize();
        long freeMemory = osBean.getFreePhysicalMemorySize();
        long usedMemory = totalMemory - freeMemory;
        double memoryUsage = (usedMemory * 100.0) / totalMemory;
        memoryLabel.setText(String.format("Memory: %.1f%% of %d GB", 
                memoryUsage, bytesToGB(totalMemory)));
        memoryProgress.setValue((int) memoryUsage);

        // Disk Usage
        File root = new File("/");
        long totalDisk = root.getTotalSpace();
        long freeDisk = root.getFreeSpace();
        long usedDisk = totalDisk - freeDisk;
        double diskUsage = (usedDisk * 100.0) / totalDisk;
        diskLabel.setText(String.format("Disk: %.1f%% of %d GB", 
                diskUsage, bytesToGB(totalDisk)));
        diskProgress.setValue((int) diskUsage);

        storeMetrics(cpuLoad, usedMemory, totalMemory, usedDisk, totalDisk);
    }

    private void storeMetrics(double cpuLoad, long usedMemory, long totalMemory, 
                             long usedDisk, long totalDisk) {
        try (PreparedStatement pstmt = connection.prepareStatement(
                "INSERT INTO system_metrics VALUES (?, ?, ?, ?, ?, ?)")) {
            
            pstmt.setString(1, dateFormat.format(new Date()));
            pstmt.setDouble(2, cpuLoad);
            pstmt.setLong(3, usedMemory);
            pstmt.setLong(4, totalMemory);
            pstmt.setLong(5, usedDisk);
            pstmt.setLong(6, totalDisk);
            
            pstmt.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    private long bytesToGB(long bytes) {
        return bytes / (1024 * 1024 * 1024);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new SystemMonitor().setVisible(true));
    }

    @Override
    public void dispose() {
        try {
            if (connection != null) connection.close();
        } catch (SQLException e) {
            e.printStackTrace();
        }
        super.dispose();
    }
}
public class MetricsAnalyzer {
    public Map<String, Double> getDailyAverages(Connection conn) throws SQLException {
        String sql = "SELECT strftime('%Y-%m-%d', timestamp) as day, " +
                     "AVG(cpu_load) as avg_cpu, " +
                     "AVG(memory_used * 100.0 / memory_total) as avg_mem " +
                     "FROM system_metrics GROUP BY day";
        
        Map<String, Double> averages = new HashMap<>();
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                String day = rs.getString("day");
                double cpu = rs.getDouble("avg_cpu");
                double mem = rs.getDouble("avg_mem");
                averages.put(day, (cpu + mem) / 2);
            }
        }
        return averages;
    }
}
// Batch inserts for better database performance
public void storeMetricsBatch(List<Metric> metrics) {
    try (PreparedStatement pstmt = connection.prepareStatement(
            "INSERT INTO system_metrics VALUES (?, ?, ?, ?, ?, ?)")) {
        
        for (Metric metric : metrics) {
            pstmt.setString(1, metric.timestamp());
            pstmt.setDouble(2, metric.cpuLoad());
            // ... set other parameters
            pstmt.addBatch();
        }
        
        pstmt.executeBatch();
    } catch (SQLException e) {
        e.printStackTrace();
    }
}
public class AlertManager {
    private static final double CPU_THRESHOLD = 90.0;
    private static final double MEMORY_THRESHOLD = 85.0;

    public void checkAlerts(double cpuLoad, double memoryUsage) {
        if (cpuLoad > CPU_THRESHOLD) {
            sendAlert("High CPU Usage: " + cpuLoad + "%");
        }
        if (memoryUsage > MEMORY_THRESHOLD) {
            sendAlert("High Memory Usage: " + memoryUsage + "%");
        }
    }

    private void sendAlert(String message) {
        // Implement alerting logic (email, SMS, etc.)
    }
}