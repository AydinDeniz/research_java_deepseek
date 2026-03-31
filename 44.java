// API Gateway (Spring Cloud Gateway)
@Bean
public RouteLocator routes(RouteLocatorBuilder builder) {
    return builder.routes()
        .route("product_service", r -> r.path("/api/products/**")
            .uri("lb://product-service"))
        .route("order_service", r -> r.path("/api/orders/**")
            .uri("lb://order-service"))
        .route("auth_service", r -> r.path("/api/auth/**")
            .uri("lb://auth-service"))
        .route("payment_service", r -> r.path("/api/payments/**")
            .uri("lb://payment-service"))
        .build();
}

// Product Service (Spring Boot)
@RestController
@RequestMapping("/products")
public class ProductController {
    @PostMapping
    public Product createProduct(@RequestBody Product product) {
        return productRepository.save(product);
    }
    
    @GetMapping("/{id}")
    public Product getProduct(@PathVariable String id) {
        return productRepository.findById(id)
            .orElseThrow(() -> new ProductNotFoundException(id));
    }
}

// Order Service (Saga Pattern Implementation)
public class OrderSaga {
    @SagaStart
    public void handle(OrderCreatedEvent event) {
        inventoryClient.reserveItems(event.getItems())
            .thenRun(() -> paymentClient.processPayment(event.getPaymentDetails()))
            .thenRun(() -> shippingClient.scheduleDelivery(event.getAddress()))
            .exceptionally(ex -> sagaCompensate(event));
    }
    
    private void sagaCompensate(OrderCreatedEvent event) {
        inventoryClient.releaseItems(event.getItems());
        paymentClient.cancelPayment(event.getPaymentId());
    }
}

// Authentication Service (JWT/OAuth2)
@Configuration
@EnableAuthorizationServer
public class AuthConfig extends AuthorizationServerConfigurerAdapter {
    @Override
    public void configure(ClientDetailsServiceConfigurer clients) throws Exception {
        clients.inMemory()
            .withClient("web-app")
            .secret(passwordEncoder.encode("secret"))
            .authorizedGrantTypes("password", "refresh_token")
            .scopes("read", "write");
    }
}

// Payment Service (Stripe Integration)
@Service
public class PaymentService {
    @Autowired
    private StripeClient stripe;
    
    public PaymentResult processPayment(PaymentRequest request) {
        Charge charge = stripe.charges().create(
            new ChargeCreateParams.Builder()
                .setAmount(request.getAmount())
                .setCurrency("usd")
                .setSource(request.getToken())
                .build()
        );
        return new PaymentResult(charge.getId(), charge.getStatus());
    }
}

// Service Discovery (Eureka)
@SpringBootApplication
@EnableEurekaServer
public class DiscoveryServer {
    public static void main(String[] args) {
        SpringApplication.run(DiscoveryServer.class, args);
    }
}

// Distributed Tracing (Spring Cloud Sleuth)
@Bean
public Sampler defaultSampler() {
    return Sampler.ALWAYS_SAMPLE;
}

// Product Entity
@Entity
public class Product {
    @Id
    private String id;
    private String name;
    private BigDecimal price;
    private Integer stock;
    private String category;
}

// Inventory Management
public class InventoryService {
    @Transactional
    public void reserveItems(List<OrderItem> items) {
        items.forEach(item -> {
            Product product = productRepository.findById(item.productId())
                .orElseThrow();
            if (product.getStock() < item.quantity()) {
                throw new InsufficientStockException();
            }
            product.setStock(product.getStock() - item.quantity());
        });
    }
}
// Order Processing
public class OrderService {
    @Transactional
    public Order createOrder(OrderRequest request) {
        Order order = new Order(request.getUserId(), request.getItems());
        orderRepository.save(order);
        eventPublisher.publishEvent(new OrderCreatedEvent(order));
        return order;
    }
}

// Event Sourcing
public class OrderEventSourcing {
    @EventHandler
    public void handle(PaymentProcessedEvent event) {
        Order order = orderRepository.findById(event.orderId());
        order.markAsPaid();
    }
}
// JWT Token Generation
public class TokenProvider {
    public String createToken(UserDetails user) {
        return Jwts.builder()
            .setSubject(user.getUsername())
            .setExpiration(new Date(System.currentTimeMillis() + EXPIRATION))
            .signWith(SignatureAlgorithm.HS512, SECRET)
            .compact();
    }
}

// OAuth2 Security
@Configuration
@EnableResourceServer
public class ResourceServerConfig extends ResourceServerConfigurerAdapter {
    @Override
    public void configure(HttpSecurity http) throws Exception {
        http.authorizeRequests()
            .antMatchers("/api/auth/**").permitAll()
            .anyRequest().authenticated();
    }
}
// Payment Gateway Abstraction
public interface PaymentGateway {
    PaymentResult process(PaymentRequest request);
    PaymentResult refund(String paymentId);
}

// Circuit Breaker
@CircuitBreaker(name = "paymentService", fallbackMethod = "fallbackPayment")
public PaymentResult processPayment(PaymentRequest request) {
    return paymentGateway.process(request);
}

private PaymentResult fallbackPayment(PaymentRequest request, Throwable t) {
    return new PaymentResult("error", "Payment service unavailable");
}