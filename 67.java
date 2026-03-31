import java.util.*;
import java.util.concurrent.*;
import java.time.*;

public class PrecisionAgricultureSystem {
    private final ScheduledExecutorService farmExecutor = Executors.newScheduledThreadPool(4);
    private final Map<String, Sensor> sensors = new ConcurrentHashMap<>();
    private final List<Drone> droneFleet = new CopyOnWriteArrayList<>();
    private final DataAnalyzer analyzer = new DataAnalyzer();
    private final MLModel cropModel = new MLModel();

    class Sensor implements Runnable {
        String id;
        String type;
        double value;
        Instant lastUpdated;

        Sensor(String id, String type) {
            this.id = id;
            this.type = type;
            farmExecutor.scheduleAtFixedRate(this, 0, 5, TimeUnit.SECONDS);
        }

        public void run() {
            value = new Random().nextDouble() * 100;
            lastUpdated = Instant.now();
            analyzer.processReading(type, value);
        }
    }

    class Drone {
        String id;
        Queue<String> tasks = new ConcurrentLinkedQueue<>();
        boolean inFlight;

        Drone(String id) {
            this.id = id;
            farmExecutor.execute(this::operate);
        }

        void operate() {
            while(true) {
                if(!tasks.isEmpty()) {
                    inFlight = true;
                    String task = tasks.poll();
                    performTask(task);
                    inFlight = false;
                }
            }
        }

        void performTask(String task) {
            System.out.println("Drone " + id + " executing: " + task);
        }
    }

    class DataAnalyzer {
        private final Map<String, Deque<Double>> sensorHistory = new ConcurrentHashMap<>();

        void processReading(String sensorType, double value) {
            sensorHistory.computeIfAbsent(sensorType, k -> new ArrayDeque<>())
                        .addLast(value);
            if(sensorHistory.get(sensorType).size() > 100) sensorHistory.get(sensorType).removeFirst();
            
            detectAnomalies(sensorType, value);
        }

        void detectAnomalies(String type, double val) {
            double avg = sensorHistory.get(type).stream().mapToDouble(d -> d).average().orElse(0);
            if(Math.abs(val - avg) > avg * 0.3) {
                droneFleet.get(0).tasks.add("Investigate " + type + " anomaly");
            }
        }
    }

    class MLModel {
        private final Map<String, Double> predictions = new ConcurrentHashMap<>();

        MLModel() {
            farmExecutor.scheduleAtFixedRate(this::retrainModel, 1, 1, TimeUnit.HOURS);
        }

        void retrainModel() {
            predictions.put("irrigation", new Random().nextDouble());
            predictions.put("harvest", new Random().nextDouble());
        }

        double getPrediction(String key) {
            return predictions.getOrDefault(key, 0.0);
        }
    }

    public PrecisionAgricultureSystem() {
        initializeSensors();
        initializeDrones();
        startMonitoring();
    }

    void initializeSensors() {
        Arrays.asList("soil_moisture", "temperature", "humidity", "nitrogen")
             .forEach(type -> sensors.put(type, new Sensor(UUID.randomUUID().toString(), type)));
    }

    void initializeDrones() {
        IntStream.range(1, 4).forEach(i -> droneFleet.add(new Drone("DRN-" + i)));
    }

    void startMonitoring() {
        farmExecutor.scheduleAtFixedRate(() -> {
            double irrigationScore = cropModel.getPrediction("irrigation");
            if(irrigationScore > 0.8) {
                droneFleet.forEach(d -> d.tasks.add("Precision irrigation"));
            }
        }, 0, 15, TimeUnit.MINUTES);
    }

    public static void main(String[] args) {
        new PrecisionAgricultureSystem();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("System shutdown initiated");
        }));
    }
}