// SearchController.java
@RestController
@RequestMapping("/api/products")
public class SearchController {
    private final ProductSearchService searchService;

    public SearchController(ProductSearchService searchService) {
        this.searchService = searchService;
    }

    @GetMapping("/search")
    public ResponseEntity<SearchResponse<Product>> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) List<String> sort,
            @RequestParam(required = false) List<String> filter,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue =10") int size) {
        
        SearchCriteria criteria = new SearchCriteria(q, sort, filter, page, size);
        return ResponseEntity.ok(searchService.searchProducts(criteria));
    }
}

// SearchCriteria.java
@Data
@AllArgsConstructor
public class SearchCriteria {
    private String searchTerm;
    private List<String> sortParams;
    private List<String> filterParams;
    private int page;
    private int size;
}

// ProductSearchService.java
@Service
public class ProductSearchService {
    private final JdbcTemplate jdbcTemplate;
    private static final Set<String> SEARCH_COLUMNS = Set.of("name", "description");
    private static final Set<String> ALLOWED_FILTERS = Set.of("category", "price", "brand", "stock");
    private static final Set<String> ALLOWED_SORTS = Set.of("name", "price", "created_at", "rating");

    public ProductSearchService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public SearchResponse<Product> searchProducts(SearchCriteria criteria) {
        List<Object> whereParams = new ArrayList<>();
        List<String> whereClauses = new ArrayList<>();
        List<String> orderByClauses = new ArrayList<>();

        // Process search term
        if (StringUtils.hasText(criteria.getSearchTerm())) {
            String searchTerm = "%" + criteria.getSearchTerm().toLowerCase() + "%";
            String searchConditions = SEARCH_COLUMNS.stream()
                .map(col -> "LOWER(" + col + ") LIKE ?")
                .collect(Collectors.joining(" OR "));
            whereClauses.add("(" + searchConditions + ")");
            SEARCH_COLUMNS.forEach(col -> whereParams.add(searchTerm));
        }

        // Process filters
        if (criteria.getFilterParams() != null) {
            criteria.getFilterParams().forEach(filter -> {
                String[] parts = filter.split(":", 3);
                if (parts.length != 3) {
                    throw new IllegalArgumentException("Invalid filter format: " + filter);
                }
                String field = parts[0];
                String operator = parts[1];
                String value = parts[2];

                validateField(field, ALLOWED_FILTERS, "filter");
                String sqlOperator = getSqlOperator(operator);
                whereClauses.add(buildCondition(field, sqlOperator));
                whereParams.add(convertValue(field, value, sqlOperator));
            });
        }

        // Process sorting
        if (criteria.getSortParams() != null) {
            criteria.getSortParams().forEach(sort -> {
                String[] parts = sort.split(":");
                String field = parts[0];
                String direction = parts.length > 1 ? parts[1] : "asc";

                validateField(field, ALLOWED_SORTS, "sort");
                if (!Set.of("asc", "desc").contains(direction.toLowerCase())) {
                    throw new IllegalArgumentException("Invalid sort direction: " + direction);
                }
                orderByClauses.add(field + " " + direction.toUpperCase());
            });
        }

        // Build SQL
        String where = whereClauses.isEmpty() ? "" : " WHERE " + String.join(" AND ", whereClauses);
        String orderBy = orderByClauses.isEmpty() ? "" : " ORDER BY " + String.join(", ", orderByClauses);
        String baseQuery = "SELECT * FROM products" + where;
        String paginatedQuery = baseQuery + orderBy + " LIMIT ? OFFSET ?";

        // Calculate pagination
        int offset = criteria.getPage() * criteria.getSize();
        List<Object> queryParams = new ArrayList<>(whereParams);
        queryParams.add(criteria.getSize());
        queryParams.add(offset);

        // Execute queries
        List<Product> products = jdbcTemplate.query(paginatedQuery, queryParams.toArray(), this::mapProduct);
        int total = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM products" + where, whereParams.toArray(), Integer.class);

        return new SearchResponse<>(
            products,
            criteria.getPage(),
            criteria.getSize(),
            total,
            (int) Math.ceil((double) total / criteria.getSize())
        );
    }

    private Product mapProduct(ResultSet rs, int rowNum) throws SQLException {
        return new Product(
            rs.getLong("id"),
            rs.getString("name"),
            rs.getString("description"),
            rs.getBigDecimal("price"),
            rs.getString("category"),
            rs.getInt("stock"),
            rs.getTimestamp("created_at").toLocalDateTime()
        );
    }

    private void validateField(String field, Set<String> allowedFields, String type) {
        if (!allowedFields.contains(field)) {
            throw new IllegalArgumentException("Invalid " + type + " field: " + field);
        }
    }

    private String getSqlOperator(String operator) {
        return switch (operator.toLowerCase()) {
            case "eq" -> "=";
            case "ne" -> "!=";
            case "gt" -> ">";
            case "gte" -> ">=";
            case "lt" -> "<";
            case "lte" -> "<=";
            case "like" -> "LIKE";
            default -> throw new IllegalArgumentException("Invalid operator: " + operator);
        };
    }

    private String buildCondition(String field, String operator) {
        if (operator.equals("LIKE")) {
            return "LOWER(" + field + ") " + operator + " ?";
        }
        return field + " " + operator + " ?";
    }

    private Object convertValue(String field, String value, String operator) {
        if (operator.equals("LIKE")) return "%" + value.toLowerCase() + "%";
        if (Set.of("price").contains(field)) return new BigDecimal(value);
        if (Set.of("stock").contains(field)) return Integer.parseInt(value);
        return value;
    }
}

// SearchResponse.java
@Data
@AllArgsConstructor
public class SearchResponse<T> {
    private List<T> content;
    private int page;
    private int size;
    private long totalElements;
    private int totalPages;
}

// Product.java
@Data
@AllArgsConstructor
public class Product {
    private Long id;
    private String name;
    private String description;
    private BigDecimal price;
    private String category;
    private int stock;
    private LocalDateTime createdAt;
}