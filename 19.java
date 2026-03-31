// build.gradle dependencies
dependencies {
    implementation 'org.springframework.boot:spring-boot-starter-web'
    implementation 'org.springframework.boot:spring-boot-starter-data-jpa'
    implementation 'com.graphql-java-kickstart:graphql-spring-boot-starter:11.1.0'
    implementation 'com.graphql-java-kickstart:graphql-java-tools:11.0.1'
    implementation 'com.graphql-java:graphql-java-dataloader:8.2'
    runtimeOnly 'com.h2database:h2'
}

// Product Entity
@Entity
public class Product {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String description;
    private BigDecimal price;

    // Getters and setters
}

// Product Repository
public interface ProductRepository extends JpaRepository<Product, Long> {
    @Query("SELECT p FROM Product p WHERE p.id IN :ids")
    List<Product> findAllByIds(@Param("ids") List<Long> ids);
}

// Product DataLoader
@Component
public class ProductDataLoader implements BatchLoader<Long, Product> {
    private final ProductRepository productRepository;

    public ProductDataLoader(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    @Override
    public CompletionStage<List<Product>> load(List<Long> ids) {
        return CompletableFuture.supplyAsync(() -> 
            productRepository.findAllByIds(ids)
        );
    }
}

// DataLoader Configuration
@Configuration
public class DataLoaderConfig {
    
    @Bean
    public DataLoaderRegistry dataLoaderRegistry(ProductDataLoader productDataLoader) {
        DataLoaderRegistry registry = new DataLoaderRegistry();
        registry.register("product", DataLoaderFactory.newDataLoader(productDataLoader));
        return registry;
    }
}

// GraphQL Resolver
@Component
public class ProductResolver implements GraphQLQueryResolver, GraphQLMutationResolver {
    
    private final ProductRepository productRepository;
    private final DataLoaderRegistry dataLoaderRegistry;

    public ProductResolver(ProductRepository productRepository, 
                          DataLoaderRegistry dataLoaderRegistry) {
        this.productRepository = productRepository;
        this.dataLoaderRegistry = dataLoaderRegistry;
    }

    // Query Methods
    public CompletableFuture<Product> product(Long id) {
        DataLoader<Long, Product> loader = dataLoaderRegistry.getDataLoader("product");
        return loader.load(id);
    }

    public List<Product> products() {
        return productRepository.findAll();
    }

    // Mutation Methods
    public Product createProduct(ProductInput input) {
        Product product = new Product();
        product.setName(input.getName());
        product.setDescription(input.getDescription());
        product.setPrice(input.getPrice());
        return productRepository.save(product);
    }

    public Product updateProduct(Long id, ProductInput input) {
        Product product = productRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Product not found"));
        product.setName(input.getName());
        product.setDescription(input.getDescription());
        product.setPrice(input.getPrice());
        return productRepository.save(product);
    }

    public Boolean deleteProduct(Long id) {
        productRepository.deleteById(id);
        return true;
    }
}

// Input Type
public class ProductInput {
    private String name;
    private String description;
    private BigDecimal price;

    // Getters and setters
}

// GraphQL Schema (src/main/resources/graphql/schema.graphqls)
type Query {
    product(id: ID!): Product
    products: [Product!]!
}

type Mutation {
    createProduct(input: ProductInput!): Product!
    updateProduct(id: ID!, input: ProductInput!): Product!
    deleteProduct(id: ID!): Boolean!
}

type Product {
    id: ID!
    name: String!
    description: String
    price: BigDecimal!
}

input ProductInput {
    name: String!
    description: String
    price: BigDecimal!
}

scalar BigDecimal

// Add to application.properties
spring.jpa.properties.hibernate.jdbc.batch_size=50
spring.jpa.properties.hibernate.order_inserts=true
spring.jpa.properties.hibernate.order_updates=true
spring.jpa.properties.hibernate.query.in_clause_parameter_padding=true

# Create Product
mutation {
  createProduct(input: {
    name: "Laptop",
    description: "High-end gaming laptop",
    price: 1999.99
  }) {
    id
    name
  }
}

# Batch Query
query {
  product1: product(id: 1) { name price }
  product2: product(id: 2) { name price }
  products { id name }
}

# Update Product
mutation {
  updateProduct(id: 1, input: {
    price: 1799.99
  }) {
    id
    price
  }
}
mvn spring-boot:run