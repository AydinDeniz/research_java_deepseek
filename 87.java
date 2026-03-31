// OrderController.java
@RestController
@RequestMapping("/api/orders")
@Validated
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> processOrder(
            @Valid @RequestBody OrderRequest orderRequest) {
        OrderResponse response = orderService.processOrder(orderRequest);
        return ResponseEntity.ok(response);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationExceptions(
            MethodArgumentNotValidException ex) {
        List<String> errors = ex.getBindingResult()
            .getFieldErrors()
            .stream()
            .map(error -> error.getField() + ": " + error.getDefaultMessage())
            .collect(Collectors.toList());
        
        return ResponseEntity.badRequest()
            .body(new ErrorResponse("Validation failed", errors));
    }
}

// OrderRequest.java
@Data
public class OrderRequest {
    @NotNull(message = "Customer information is required")
    @Valid
    private Customer customer;

    @NotEmpty(message = "Order must contain at least one item")
    @Valid
    private List<OrderItem> items;
}

// Customer.java
@Data
public class Customer {
    @NotBlank(message = "Customer name is required")
    private String name;

    @Pattern(regexp = "^(BASIC|PREMIUM)$", 
             message = "Invalid customer type. Allowed values: BASIC, PREMIUM")
    private String tier = "BASIC";
}

// OrderItem.java
@Data
public class OrderItem {
    @NotNull(message = "Product information is required")
    @Valid
    private Product product;

    @Min(value = 1, message = "Quantity must be at least 1")
    private int quantity;
}

// Product.java
@Data
public class Product {
    @NotBlank(message = "Product name is required")
    private String name;

    @DecimalMin(value = "0.01", message = "Price must be greater than 0")
    private BigDecimal price;
}

// OrderService.java
@Service
public class OrderService {

    private static final BigDecimal PREMIUM_DISCOUNT = new BigDecimal("0.10");

    public OrderResponse processOrder(OrderRequest orderRequest) {
        BigDecimal subtotal = calculateSubtotal(orderRequest.getItems());
        BigDecimal discount = calculateDiscount(subtotal, orderRequest.getCustomer().getTier());
        BigDecimal total = subtotal.subtract(discount);

        return new OrderResponse(
            orderRequest.getCustomer().getName(),
            subtotal,
            discount,
            total,
            generateItemDetails(orderRequest.getItems())
        );
    }

    private BigDecimal calculateSubtotal(List<OrderItem> items) {
        return items.stream()
            .map(item -> item.getProduct().getPrice()
                .multiply(BigDecimal.valueOf(item.getQuantity())))
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal calculateDiscount(BigDecimal subtotal, String tier) {
        return "PREMIUM".equalsIgnoreCase(tier) 
            ? subtotal.multiply(PREMIUM_DISCOUNT)
            : BigDecimal.ZERO;
    }

    private List<ItemDetail> generateItemDetails(List<OrderItem> items) {
        return items.stream()
            .map(item -> new ItemDetail(
                item.getProduct().getName(),
                item.getProduct().getPrice(),
                item.getQuantity(),
                item.getProduct().getPrice()
                    .multiply(BigDecimal.valueOf(item.getQuantity()))
            ))
            .collect(Collectors.toList());
    }
}

// OrderResponse.java
@Data
@AllArgsConstructor
public class OrderResponse {
    private String customerName;
    private BigDecimal subtotal;
    private BigDecimal discount;
    private BigDecimal total;
    private List<ItemDetail> items;
}

// ItemDetail.java
@Data
@AllArgsConstructor
public class ItemDetail {
    private String productName;
    private BigDecimal unitPrice;
    private int quantity;
    private BigDecimal lineTotal;
}

// ErrorResponse.java
@Data
@AllArgsConstructor
public class ErrorResponse {
    private String message;
    private List<String> details;
}