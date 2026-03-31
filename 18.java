// Security Configuration
@Configuration
@EnableWebSecurity
public class SecurityConfig extends WebSecurityConfigurerAdapter {
    
    @Autowired
    private UserDetailsService userDetailsService;
    
    @Override
    protected void configure(HttpSecurity http) throws Exception {
        http.csrf().disable()
            .authorizeRequests()
            .antMatchers("/api/auth/**").permitAll()
            .anyRequest().authenticated()
            .and()
            .addFilterBefore(jwtAuthenticationFilter(), UsernamePasswordAuthenticationFilter.class);
    }
    
    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter() {
        return new JwtAuthenticationFilter();
    }
    
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}

// JWT Authentication
@Component
public class JwtUtil {
    private String secret = System.getenv("JWT_SECRET");
    private int expiration = 86400000;

    public String generateToken(UserDetails userDetails) {
        return Jwts.builder()
                .setSubject(userDetails.getUsername())
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + expiration))
                .signWith(SignatureAlgorithm.HS512, secret)
                .compact();
    }

    public boolean validateToken(String token) {
        try {
            Jwts.parser().setSigningKey(secret).parseClaimsJws(token);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}

// File Encryption Service
@Service
public class EncryptionService {
    private static final String ALGORITHM = "AES/CBC/PKCS5Padding";
    private SecretKeySpec secretKey;

    public EncryptionService() {
        String encryptionKey = System.getenv("ENCRYPTION_KEY");
        secretKey = new SecretKeySpec(encryptionKey.getBytes(), "AES");
    }

    public EncryptedFile encryptFile(MultipartFile file) throws Exception {
        byte[] ivBytes = new byte[16];
        SecureRandom.getInstanceStrong().nextBytes(ivBytes);
        IvParameterSpec iv = new IvParameterSpec(ivBytes);
        
        Cipher cipher = Cipher.getInstance(ALGORITHM);
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, iv);
        
        byte[] encryptedBytes = cipher.doFinal(file.getBytes());
        return new EncryptedFile(encryptedBytes, ivBytes);
    }

    public byte[] decryptFile(byte[] encryptedData, byte[] iv) throws Exception {
        IvParameterSpec ivSpec = new IvParameterSpec(iv);
        Cipher cipher = Cipher.getInstance(ALGORITHM);
        cipher.init(Cipher.DECRYPT_MODE, secretKey, ivSpec);
        return cipher.doFinal(encryptedData);
    }
}

// File Storage Service
@Service
public class FileStorageService {
    @Autowired
    private FileRepository fileRepository;
    
    @Autowired
    private EncryptionService encryptionService;
    
    @Value("${storage.path}")
    private String storagePath;

    public FileMetadata storeFile(MultipartFile file, User user) throws Exception {
        EncryptedFile encryptedFile = encryptionService.encryptFile(file);
        String fileId = UUID.randomUUID().toString();
        Path path = Paths.get(storagePath, fileId);
        
        Files.write(path, encryptedFile.getData());
        
        FileMetadata metadata = new FileMetadata();
        metadata.setId(fileId);
        metadata.setOriginalName(file.getOriginalFilename());
        metadata.setOwner(user);
        metadata.setIv(encryptedFile.getIv());
        return fileRepository.save(metadata);
    }

    public Resource loadFile(String fileId, User user) throws Exception {
        FileMetadata metadata = fileRepository.findByIdAndOwner(fileId, user)
            .orElseThrow(() -> new FileNotFoundException());
        
        Path path = Paths.get(storagePath, fileId);
        byte[] encryptedData = Files.readAllBytes(path);
        byte[] decryptedData = encryptionService.decryptFile(encryptedData, metadata.getIv());
        
        return new ByteArrayResource(decryptedData);
    }

    public void deleteFile(String fileId, User user) {
        FileMetadata metadata = fileRepository.findByIdAndOwner(fileId, user)
            .orElseThrow(() -> new FileNotFoundException());
        
        try {
            Files.deleteIfExists(Paths.get(storagePath, fileId));
            fileRepository.delete(metadata);
        } catch (IOException e) {
            throw new StorageException("Failed to delete file");
        }
    }
}

// API Controllers
@RestController
@RequestMapping("/api/files")
public class FileController {
    
    @Autowired
    private FileStorageService storageService;

    @PostMapping
    public ResponseEntity<FileMetadata> uploadFile(
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal User user) {
        FileMetadata metadata = storageService.storeFile(file, user);
        return ResponseEntity.ok(metadata);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Resource> downloadFile(
            @PathVariable String id,
            @AuthenticationPrincipal User user) {
        Resource resource = storageService.loadFile(id, user);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, 
                   "attachment; filename=\"" + resource.getFilename() + "\"")
            .body(resource);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteFile(
            @PathVariable String id,
            @AuthenticationPrincipal User user) {
        storageService.deleteFile(id, user);
        return ResponseEntity.noContent().build();
    }
}

// Database Entities
@Entity
public class FileMetadata {
    @Id
    private String id;
    private String originalName;
    private LocalDateTime uploadedAt;
    @Lob
    private byte[] iv;
    
    @ManyToOne
    private User owner;
}

@Entity
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String username;
    private String password;
}
public class EncryptedFile {
    private byte[] data;
    private byte[] iv;
    
    public EncryptedFile(byte[] data, byte[] iv) {
        this.data = data;
        this.iv = iv;
    }
}

// Encryption process:
// 1. Generate random IV
// 2. Encrypt file with AES-256-CBC
// 3. Store IV with encrypted data

// Implement cloud storage adapter
public interface CloudStorage {
    void store(String id, byte[] data);
    byte[] retrieve(String id);
    void delete(String id);
}

// AWS S3 implementation
public class S3Storage implements CloudStorage {
    private AmazonS3 s3Client;
    private String bucketName;
    
    public void store(String id, byte[] data) {
        s3Client.putObject(bucketName, id, new ByteArrayInputStream(data), null);
    }
}