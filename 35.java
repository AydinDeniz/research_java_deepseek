// Main Hub Application
@SpringBootApplication
@EnableScheduling
public class SmartHomeHub {
    private static final String MQTT_BROKER = "tcp://localhost:1883";
    
    public static void main(String[] args) {
        SpringApplication.run(SmartHomeHub.class, args);
    }

    @Bean
    public MqttAsyncClient mqttClient() throws MqttException {
        MqttAsyncClient client = new MqttAsyncClient(MQTT_BROKER, "hub");
        client.connect().waitForCompletion();
        return client;
    }
}

// Device Management
@Service
public class DeviceManager {
    private final Map<String, Device> devices = new ConcurrentHashMap<>();
    private final MqttAsyncClient mqttClient;
    
    @PostConstruct
    public void init() throws MqttException {
        mqttClient.subscribe("devices/+/data", 1, this::handleDeviceData);
        mqttClient.subscribe("devices/+/status", 1, this::handleStatusUpdate);
    }
    
    private void handleDeviceData(String topic, MqttMessage message) {
        DeviceData data = parseData(message.getPayload());
        updateDeviceState(data.getDeviceId(), data);
    }
    
    public void sendCommand(String deviceId, String command) {
        String topic = "devices/" + deviceId + "/command";
        mqttClient.publish(topic, new MqttMessage(command.getBytes()));
    }
}

// Automation Engine
@Service
@EnableScheduling
public class AutomationEngine {
    private final List<AutomationRule> rules = new CopyOnWriteArrayList<>();
    
    @Scheduled(fixedRate = 5000)
    public void evaluateRules() {
        rules.stream()
            .filter(this::checkConditions)
            .forEach(this::executeActions);
    }
    
    private boolean checkConditions(AutomationRule rule) {
        return rule.getConditions().stream()
            .allMatch(this::evaluateCondition);
    }
    
    private void executeActions(AutomationRule rule) {
        rule.getActions().forEach(action -> 
            deviceManager.sendCommand(action.getDeviceId(), action.getCommand()));
    }
}

// REST API for Mobile Interface
@RestController
@RequestMapping("/api")
public class HomeController {
    
    @GetMapping("/devices")
    public ResponseEntity<List<Device>> getDevices() {
        return ResponseEntity.ok(deviceManager.getConnectedDevices());
    }
    
    @PostMapping("/automations")
    public ResponseEntity<AutomationRule> createAutomation(@RequestBody AutomationRule rule) {
        automationEngine.addRule(rule);
        return ResponseEntity.created(URI.create("/automations/" + rule.getId())).body(rule);
    }
    
    @PostMapping("/control")
    public ResponseEntity<?> controlDevice(@RequestBody DeviceCommand command) {
        deviceManager.sendCommand(command.getDeviceId(), command.getAction());
        return ResponseEntity.accepted().build();
    }
}

// Security Configuration
@Configuration
@EnableWebSecurity
public class SecurityConfig extends WebSecurityConfigurerAdapter {
    
    @Override
    protected void configure(HttpSecurity http) throws Exception {
        http
            .authorizeRequests()
                .antMatchers("/api/**").authenticated()
                .and()
            .oauth2ResourceServer()
                .jwt()
                .jwtAuthenticationConverter(jwtConverter());
    }
    
    @Bean
    public JwtDecoder jwtDecoder() {
        return NimbusJwtDecoder.withJwkSetUri("https://auth-server/.well-known/jwks.json").build();
    }
}

// Mobile Push Notifications
@Service
public class NotificationService {
    private final FirebaseMessaging firebaseMessaging;
    
    public void sendPushNotification(String userId, String message) {
        Message msg = Message.builder()
            .setToken(getUserDeviceToken(userId))
            .putData("type", "alert")
            .putData("message", message)
            .build();
        
        firebaseMessaging.sendAsync(msg);
    }
}

// Device Simulation
public class ThermostatDevice {
    public static void main(String[] args) throws MqttException {
        MqttClient client = new MqttClient("tcp://localhost:1883", "thermostat-1");
        client.connect();
        
        client.subscribe("devices/thermostat-1/command", (topic, msg) -> {
            handleCommand(new String(msg.getPayload()));
        });
        
        while (true) {
            double temp = readTemperature();
            client.publish("devices/thermostat-1/data", 
                new MqttMessage(String.valueOf(temp).getBytes()));
            Thread.sleep(5000);
        }
    }
}
public class DeviceProtocolHandler {
    public void handleZigbeeMessage(byte[] payload) {
        // Parse Zigbee-specific protocol
    }
    
    public void handleZWaveMessage(byte[] payload) {
        // Parse Z-Wave protocol
    }
}
public class AutomationRule {
    private List<Condition> conditions;
    private List<Action> actions;
    private Schedule schedule;
    
    public enum ConditionType {
        TEMPERATURE_ABOVE,
        MOTION_DETECTED,
        TIME_OF_DAY,
        DEVICE_STATE
    }
    
    public enum ActionType {
        TURN_ON_DEVICE,
        ADJUST_TEMPERATURE,
        SEND_NOTIFICATION,
        TRIGGER_SCENE
    }
}
public class EnergyMonitor {
    public Map<String, Double> calculateEnergyUsage() {
        return deviceManager.getDevices().stream()
            .collect(Collectors.toMap(
                Device::getId,
                device -> calculatePowerConsumption(device)
            ));
    }
}
public class MobileUI {
    // React Native example components
    public View renderDashboard() {
        return <View>
            <StatusOverview />
            <QuickControls />
            <EnergyUsageChart />
            <AutomationList />
        </View>;
    }
    
    public View renderAutomationCreator() {
        return <AutomationWizard 
            conditions={[TEMPERATURE, MOTION, TIME]}
            actions={[DEVICE_CONTROL, NOTIFICATION]}
        />;
    }
}