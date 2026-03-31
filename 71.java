// pom.xml dependencies
/*
<dependencies>
    <dependency>
        <groupId>org.glassfish.jersey.containers</groupId>
        <artifactId>jersey-container-servlet</artifactId>
        <version>3.1.0</version>
    </dependency>
    <dependency>
        <groupId>org.glassfish.jersey.inject</groupId>
        <artifactId>jersey-hk2</artifactId>
        <version>3.1.0</version>
    </dependency>
    <dependency>
        <groupId>org.glassfish.jersey.media</groupId>
        <artifactId>jersey-media-json-binding</artifactId>
        <version>3.1.0</version>
    </dependency>
    <dependency>
        <groupId>io.jsonwebtoken</groupId>
        <artifactId>jjwt-api</artifactId>
        <version>0.11.5</version>
    </dependency>
    <dependency>
        <groupId>io.jsonwebtoken</groupId>
        <artifactId>jjwt-impl</artifactId>
        <version>0.11.5</version>
        <scope>runtime</scope>
    </dependency>
    <dependency>
        <groupId>io.jsonwebtoken</groupId>
        <artifactId>jjwt-jackson</artifactId>
        <version>0.11.5</version>
        <scope>runtime</scope>
    </dependency>
    <dependency>
        <groupId>org.mindrot</groupId>
        <artifactId>jbcrypt</artifactId>
        <version>0.4</version>
    </dependency>
</dependencies>
*/

// User Entity
public class User {
    private String username;
    private String email;
    private String passwordHash;
    
    // Constructors, getters, setters
}

// JWT Configuration
public class JwtConfig {
    public static final String SECRET_KEY = "your-256-bit-secret";
    public static final Duration TOKEN_VALIDITY = Duration.ofHours(1);
    public static final String ISSUER = "your-app";
}

// Authentication Service
@Singleton
public class AuthService {
    private final UserDao userDao = new UserDao();
    
    public User registerUser(UserRegistrationRequest request) {
        if (userDao.findByUsername(request.getUsername()) != null) {
            throw new WebApplicationException("Username already exists", Status.CONFLICT);
        }
        
        User user = new User();
        user.setUsername(request.getUsername());
        user.setEmail(request.getEmail());
        user.setPasswordHash(BCrypt.hashpw(request.getPassword(), BCrypt.gensalt()));
        
        return userDao.save(user);
    }

    public String authenticateUser(LoginRequest request) {
        User user = userDao.findByUsername(request.getUsername());
        if (user == null || !BCrypt.checkpw(request.getPassword(), user.getPasswordHash())) {
            throw new WebApplicationException("Invalid credentials", Status.UNAUTHORIZED);
        }
        
        return Jwts.builder()
                .setSubject(user.getUsername())
                .setIssuer(JwtConfig.ISSUER)
                .setIssuedAt(new Date())
                .setExpiration(Date.from(Instant.now().plus(JwtConfig.TOKEN_VALIDITY)))
                .signWith(Keys.hmacShaKeyFor(JwtConfig.SECRET_KEY.getBytes()))
                .compact();
    }
}

// REST Resources
@Path("/auth")
public class AuthResource {
    @Inject
    private AuthService authService;

    @POST
    @Path("/register")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response register(UserRegistrationRequest request) {
        User user = authService.registerUser(request);
        return Response.status(Status.CREATED)
                .entity(Map.of("message", "User registered successfully", "username", user.getUsername()))
                .build();
    }

    @POST
    @Path("/login")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response login(LoginRequest request) {
        String token = authService.authenticateUser(request);
        return Response.ok()
                .entity(Map.of("token", token, "expires_in", JwtConfig.TOKEN_VALIDITY.getSeconds()))
                .build();
    }
}

// JWT Filter
@Provider
@Priority(Priorities.AUTHENTICATION)
public class JwtFilter implements ContainerRequestFilter {
    @Override
    public void filter(ContainerRequestContext requestContext) {
        String authHeader = requestContext.getHeaderString(HttpHeaders.AUTHORIZATION);
        
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            throw new WebApplicationException("Missing or invalid Authorization header", Status.UNAUTHORIZED);
        }

        String token = authHeader.substring("Bearer".length()).trim();
        
        try {
            Jws<Claims> claims = Jwts.parserBuilder()
                .setSigningKey(Keys.hmacShaKeyFor(JwtConfig.SECRET_KEY.getBytes()))
                .build()
                .parseClaimsJws(token);
            
            requestContext.setSecurityContext(new SecurityContext() {
                @Override
                public Principal getUserPrincipal() {
                    return () -> claims.getBody().getSubject();
                }
                // Other SecurityContext methods
            });
        } catch (JwtException e) {
            requestContext.abortWith(Response.status(Status.UNAUTHORIZED).build());
        }
    }
}

// DTO Classes
public class UserRegistrationRequest {
    @NotBlank private String username;
    @Email private String email;
    @Size(min = 8) private String password;
    // Getters and setters
}

public class LoginRequest {
    @NotBlank private String username;
    @NotBlank private String password;
    // Getters and setters
}

// Database Configuration (Example with H2)
public class UserDao {
    private final Jdbi jdbi = Jdbi.create("jdbc:h2:mem:test");
    
    public User findByUsername(String username) {
        return jdbi.withHandle(handle -> 
            handle.createQuery("SELECT * FROM users WHERE username = ?")
                .bind(0, username)
                .mapToBean(User.class)
                .findOne()
                .orElse(null)
        );
    }
    
    public User save(User user) {
        jdbi.useHandle(handle -> 
            handle.createUpdate("INSERT INTO users (username, email, password_hash) VALUES (?, ?, ?)")
                .bind(0, user.getUsername())
                .bind(1, user.getEmail())
                .bind(2, user.getPasswordHash())
                .execute()
        );
        return user;
    }
}