// Main Application Structure
public class VehicleAnalyticsSystem {
    private final MqttIngestion mqttClient;
    private final TimeseriesDB timeseriesDB;
    private final FailurePredictor predictor;
    private final DashboardServer dashboard;

    public static void main(String[] args) {
        new VehicleAnalyticsSystem().start();
    }

    public void start() {
        mqttClient.connect();
        dashboard.start(8080);
    }
}
public class MqttIngestion implements MqttCallback {
    private final MqttClient client;
    private final DataParser parser;

    public void connect() {
        client.connect(options);
        client.subscribe("vehicles/+/telemetry");
    }

    public void messageArrived(String topic, MqttMessage message) {
        VehicleTelemetry data = parser.parse(message.getPayload());
        timeseriesDB.insert(data);
        predictor.process(data);
    }
}
public class TimeseriesDB {
    private final InfluxDBClient influxClient;
    
    public void insert(VehicleTelemetry data) {
        Point point = Point.measurement("vehicle_metrics")
            .time(data.timestamp(), TimeUnit.MILLISECONDS)
            .tag("vin", data.vin())
            .tag("model", data.model())
            .addField("speed", data.speed())
            .addField("rpm", data.rpm())
            .addField("temp", data.engineTemp())
            .build();
        
        influxClient.writeApi().writePoint(point);
    }
}
public class FailurePredictor {
    private final ComputationGraph model;
    private final AnomalyDetector anomalyDetector;
    
    public void process(VehicleTelemetry data) {
        INDArray features = transformToFeatures(data);
        INDArray prediction = model.output(features);
        
        if (isFailurePredicted(prediction)) {
            alertSystem.triggerAlert(data.vin());
            maintenanceScheduler.schedule(data);
        }
        
        anomalyDetector.check(data);
    }
}
@Controller
@EnableScheduling
public class DashboardController {
    private final SimpMessagingTemplate messaging;
    
    @Scheduled(fixedRate = 1000)
    public void pushUpdates() {
        Map<String, Object> data = Map.of(
            "telemetry", latestTelemetry,
            "alerts", activeAlerts,
            "predictions", currentPredictions
        );
        messaging.convertAndSend("/topic/updates", data);
    }
}
public record VehicleTelemetry(
    String vin,
    String model,
    Instant timestamp,
    double speed,
    double rpm,
    double engineTemp,
    double batteryVoltage,
    Map<String, Double> sensors
) {}
public class AnomalyDetector {
    private final MedianAbsoluteDeviation mad;
    
    public boolean checkAnomaly(VehicleTelemetry data) {
        return mad.calculate(data.rpm()) > threshold ||
               mad.calculate(data.engineTemp()) > threshold;
    }
}
public class MaintenanceScheduler {
    private final PriorityQueue<MaintenanceJob> queue;
    
    public void schedule(VehicleTelemetry data) {
        MaintenanceJob job = new MaintenanceJob(
            data.vin(),
            calculateSeverity(data),
            LocalDateTime.now().plusHours(24)
        );
        queue.add(job);
    }
}
// Live Telemetry Chart
const chart = new Chart(ctx, {
    type: 'line',
    data: {
        datasets: [{
            label: 'Engine Temp',
            data: [],
            borderColor: 'rgb(255, 99, 132)'
        }]
    }
});

// WebSocket Updates
const socket = new SockJS('/updates');
const stomp = Stomp.over(socket);
stomp.connect({}, () => {
    stomp.subscribe('/topic/updates', (data) => {
        const update = JSON.parse(data.body);
        chart.data.datasets[0].data.push(update.telemetry.temp);
        chart.update();
    });
});
@Configuration
@EnableWebSecurity
public class SecurityConfig extends WebSecurityConfigurerAdapter {
    protected void configure(HttpSecurity http) throws Exception {
        http
            .authorizeRequests()
            .antMatchers("/api/**").hasRole("ANALYST")
            .antMatchers("/dashboard").permitAll()
            .and()
            .oauth2Login();
    }
}