// Main Application
@SpringBootApplication
@EnableCaching
public class WeatherApplication {
    public static void main(String[] args) {
        SpringApplication.run(WeatherApplication.class, args);
    }
}

// Configuration
@Configuration
public class AppConfig {
    
    @Value("${openweather.api.key}")
    private String apiKey;
    
    @Value("${redis.host}")
    private String redisHost;

    @Bean
    public WebClient weatherApiClient() {
        return WebClient.builder()
            .baseUrl("https://api.openweathermap.org/data/2.5/weather")
            .defaultHeader("Accept", "application/json")
            .build();
    }

    @Bean
    public RedisConnectionFactory redisConnectionFactory() {
        RedisStandaloneConfiguration config = new RedisStandaloneConfiguration();
        config.setHostName(redisHost);
        return new LettuceConnectionFactory(config);
    }

    @Bean
    public RedisTemplate<String, WeatherData> redisTemplate() {
        RedisTemplate<String, WeatherData> template = new RedisTemplate<>();
        template.setConnectionFactory(redisConnectionFactory());
        template.setValueSerializer(new Jackson2JsonRedisSerializer<>(WeatherData.class));
        return template;
    }
}

// Controller
@RestController
@RequestMapping("/weather")
public class WeatherController {
    private final WeatherService weatherService;
    private final SseEmitterService sseService;

    @GetMapping(value = "/{city}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<WeatherData> getWeather(@PathVariable String city) {
        return ResponseEntity.ok(weatherService.getWeatherData(city));
    }

    @GetMapping(value = "/stream/{city}", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamWeather(@PathVariable String city) {
        return sseService.createEmitter(city);
    }
}

// Service
@Service
public class WeatherService {
    private final WebClient webClient;
    private final RedisTemplate<String, WeatherData> redisTemplate;
    private final SseEmitterService sseService;

    @Cacheable(value = "weather", key = "#city", unless = "#result == null")
    public WeatherData getWeatherData(String city) {
        WeatherData data = fetchFromApi(city);
        scheduleCacheRefresh(city);
        return data;
    }

    private WeatherData fetchFromApi(String city) {
        return webClient.get()
            .uri("?q={city}&appid={key}&units=metric", city, apiKey)
            .retrieve()
            .bodyToMono(WeatherData.class)
            .block();
    }

    private void scheduleCacheRefresh(String city) {
        Executors.newSingleThreadScheduledExecutor()
            .schedule(() -> {
                WeatherData newData = fetchFromApi(city);
                redisTemplate.opsForValue().set(city, newData, 5, TimeUnit.MINUTES);
                sseService.sendUpdate(city, newData);
            }, 5, TimeUnit.MINUTES);
    }
}

// SSE Service
@Service
public class SseEmitterService {
    private final ConcurrentMap<String, SseEmitter> emitters = new ConcurrentHashMap<>();

    public SseEmitter createEmitter(String city) {
        SseEmitter emitter = new SseEmitter(30_000L);
        emitters.put(city, emitter);
        
        emitter.onCompletion(() -> emitters.remove(city));
        emitter.onTimeout(() -> emitters.remove(city));
        
        return emitter;
    }

    public void sendUpdate(String city, WeatherData data) {
        SseEmitter emitter = emitters.get(city);
        if (emitter != null) {
            try {
                emitter.send(SseEmitter.event()
                    .data(data)
                    .id(UUID.randomUUID().toString())
                    .name("weather-update"));
            } catch (IOException e) {
                emitters.remove(city);
            }
        }
    }
}

// DTO
@Data
@AllArgsConstructor
@NoArgsConstructor
public class WeatherData {
    private String city;
    private double temperature;
    private String description;
    private int humidity;
    private double windSpeed;
}