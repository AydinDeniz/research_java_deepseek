// Main Application
@SpringBootApplication
@EnableAsync
@EnableJpaAuditing
@EnableSwagger2
public class UserServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(UserServiceApplication.class, args);
    }
}
@Entity
@Table(name = "users")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @NotBlank
    private String firstName;
    
    @NotBlank
    private String lastName;
    
    @Email
    @Column(unique = true)
    private String email;
    
    @CreationTimestamp
    private LocalDateTime createdAt;
    
    @UpdateTimestamp
    private LocalDateTime updatedAt;
    
    // Getters and setters
}
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;
    
    @GetMapping
    public ResponseEntity<Page<UserDto>> getAllUsers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(required = false) String firstName,
            @RequestParam(required = false) String lastName) {
        
        Specification<User> spec = Specification.where(
            UserSpecifications.hasFirstName(firstName)
            .and(UserSpecifications.hasLastName(lastName))
        );
        
        Pageable pageable = PageRequest.of(page, size, Sort.by(sortBy));
        return ResponseEntity.ok(userService.getAllUsers(spec, pageable));
    }

    @PostMapping
    public ResponseEntity<UserDto> createUser(@Valid @RequestBody UserDto userDto) {
        UserDto createdUser = userService.createUser(userDto);
        return ResponseEntity.created(URI.create("/api/users/" + createdUser.getId()))
               .body(createdUser);
    }

    @PutMapping("/{id}")
    public ResponseEntity<UserDto> updateUser(
            @PathVariable Long id, 
            @Valid @RequestBody UserDto userDto) {
        return ResponseEntity.ok(userService.updateUser(id, userDto));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteUser(@PathVariable Long id) {
        userService.deleteUser(id);
        return ResponseEntity.noContent().build();
    }
}
@Service
public class UserService {

    private final UserRepository userRepository;
    private final RemoteUserSyncService remoteSyncService;
    
    @Transactional
    public UserDto createUser(UserDto userDto) {
        User user = mapToEntity(userDto);
        user = userRepository.save(user);
        remoteSyncService.syncUser(user, SyncOperation.CREATE);
        return mapToDto(user);
    }

    @Transactional
    public UserDto updateUser(Long id, UserDto userDto) {
        User user = userRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        // Update fields
        user.setFirstName(userDto.getFirstName());
        user.setLastName(userDto.getLastName());
        user.setEmail(userDto.getEmail());
        user = userRepository.save(user);
        remoteSyncService.syncUser(user, SyncOperation.UPDATE);
        return mapToDto(user);
    }

    @Transactional
    public void deleteUser(Long id) {
        User user = userRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        userRepository.delete(user);
        remoteSyncService.syncUser(user, SyncOperation.DELETE);
    }
}
@Service
public class RemoteUserSyncService {

    private static final String REMOTE_API_URL = "https://remote-api.example.com/users";
    
    @Async("syncTaskExecutor")
    public void syncUser(User user, SyncOperation operation) {
        RestTemplate restTemplate = new RestTemplate();
        
        try {
            switch (operation) {
                case CREATE:
                    restTemplate.postForEntity(REMOTE_API_URL, mapToRemoteUser(user), Void.class);
                    break;
                case UPDATE:
                    restTemplate.put(REMOTE_API_URL + "/" + user.getId(), 
                                  mapToRemoteUser(user));
                    break;
                case DELETE:
                    restTemplate.delete(REMOTE_API_URL + "/" + user.getId());
                    break;
            }
        } catch (RestClientException e) {
            // Handle retry logic or log error
            log.error("Failed to sync user {}: {}", user.getId(), e.getMessage());
        }
    }
}
public class UserSpecifications {

    public static Specification<User> hasFirstName(String firstName) {
        return (root, query, cb) -> 
            firstName != null ? 
            cb.equal(root.get("firstName"), firstName) : 
            null;
    }

    public static Specification<User> hasLastName(String lastName) {
        return (root, query, cb) -> 
            lastName != null ? 
            cb.equal(root.get("lastName"), lastName) : 
            null;
    }
}
public class PageDto<T> {
    private List<T> content;
    private int currentPage;
    private int totalPages;
    private long totalItems;
    
    public PageDto(Page<T> page) {
        this.content = page.getContent();
        this.currentPage = page.getNumber();
        this.totalPages = page.getTotalPages();
        this.totalItems = page.getTotalElements();
    }
}
@Configuration
@EnableAsync
public class AsyncConfig {

    @Bean(name = "syncTaskExecutor")
    public Executor taskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(5);
        executor.setMaxPoolSize(10);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("SyncThread-");
        executor.initialize();
        return executor;
    }
}
@Configuration
@EnableWebSecurity
@EnableGlobalMethodSecurity(prePostEnabled = true)
public class SecurityConfig extends WebSecurityConfigurerAdapter {

    @Override
    protected void configure(HttpSecurity http) throws Exception {
        http
            .csrf().disable()
            .authorizeRequests()
            .antMatchers("/api/**").authenticated()
            .and()
            .oauth2ResourceServer()
            .jwt()
            .jwtAuthenticationConverter(jwtAuthenticationConverter());
    }

    private Converter<Jwt, ? extends AbstractAuthenticationToken> jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new KeycloakRealmRoleConverter());
        return converter;
    }
}
@ControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleResourceNotFound(
            ResourceNotFoundException ex) {
        ErrorResponse response = new ErrorResponse(
            HttpStatus.NOT_FOUND.value(),
            ex.getMessage()
        );
        return new ResponseEntity<>(response, HttpStatus.NOT_FOUND);
    }
}