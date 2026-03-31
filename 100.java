import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.time.format.*;
import java.util.*;
import java.util.stream.*;

public class LogAnalyzer {
    private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ISO_DATE_TIME;
    
    static class LogEntry {
        LocalDateTime timestamp;
        String serverId;
        String errorType;
        String message;
        
        public LogEntry(String line) {
            String[] parts = line.split(",");
            this.timestamp = LocalDateTime.parse(parts[0], TIMESTAMP_FORMAT);
            this.serverId = parts[1];
            this.errorType = parts[2];
            this.message = parts[3];
        }
    }
    
    static class AggregationKey {
        String errorType;
        LocalDateTime timeWindow;
        
        public AggregationKey(String errorType, LocalDateTime timestamp) {
            this.errorType = errorType;
            this.timeWindow = timestamp.truncatedTo(ChronoUnit.HOURS);
        }
        
        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            AggregationKey that = (AggregationKey) o;
            return errorType.equals(that.errorType) && timeWindow.equals(that.timeWindow);
        }
        
        @Override
        public int hashCode() {
            return Objects.hash(errorType, timeWindow);
        }
    }
    
    public static void main(String[] args) throws IOException {
        Path inputDir = Paths.get(args[0]);
        String outputPrefix = args[1];
        
        Map<AggregationKey, Integer> errorCounts = new HashMap<>();
        
        Files.list(inputDir)
            .filter(p -> p.toString().endsWith(".log"))
            .forEach(logFile -> {
                try (Stream<String> lines = Files.lines(logFile)) {
                    lines.map(LogEntry::new)
                         .forEach(entry -> {
                             AggregationKey key = new AggregationKey(entry.errorType, entry.timestamp);
                             errorCounts.put(key, errorCounts.getOrDefault(key, 0) + 1);
                         });
                } catch (IOException e) {
                    System.err.println("Error reading file: " + logFile);
                }
            });
        
        writeCsvReport(errorCounts, outputPrefix + "_report.csv");
        writeJsonReport(errorCounts, outputPrefix + "_report.json");
    }
    
    private static void writeCsvReport(Map<AggregationKey, Integer> data, String filename) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(Paths.get(filename))) {
            writer.write("ErrorType,TimeWindow,Count\n");
            data.forEach((key, count) -> {
                try {
                    writer.write(String.format("%s,%s,%d\n", 
                        key.errorType, 
                        key.timeWindow.format(DateTimeFormatter.ISO_DATE_TIME),
                        count));
                } catch (IOException e) {
                    System.err.println("Error writing CSV line");
                }
            });
        }
    }
    
    private static void writeJsonReport(Map<AggregationKey, Integer> data, String filename) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(Paths.get(filename))) {
            writer.write("[\n");
            Iterator<Map.Entry<AggregationKey, Integer>> it = data.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<AggregationKey, Integer> entry = it.next();
                AggregationKey key = entry.getKey();
                writer.write(String.format(
                    "  {\n    \"errorType\": \"%s\",\n    \"timeWindow\": \"%s\",\n    \"count\": %d\n  }%s\n",
                    key.errorType,
                    key.timeWindow.format(DateTimeFormatter.ISO_DATE_TIME),
                    entry.getValue(),
                    it.hasNext() ? "," : ""
                ));
            }
            writer.write("]");
        }
    }
}