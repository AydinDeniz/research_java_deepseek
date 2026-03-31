import org.hibernate.SessionFactory;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.cfg.Environment;
import org.yaml.snakeyaml.Yaml;
import com.zaxxer.hikari.HikariDataSource;
import java.io.InputStream;
import java.util.Map;
import java.util.Properties;

public class SecureHibernateConfig {
    private static final String CONFIG_FILE = "config.yml";
    private static SessionFactory sessionFactory;

    public static synchronized SessionFactory getSessionFactory() {
        if (sessionFactory == null) {
            Map<String, Object> config = loadConfiguration();
            configureHibernate(config);
        }
        return sessionFactory;
    }

    private static Map<String, Object> loadConfiguration() {
        Yaml yaml = new Yaml();
        
        // Load base configuration from YAML
        Map<String, Object> config;
        try (InputStream in = SecureHibernateConfig.class.getClassLoader()
                .getResourceAsStream(CONFIG_FILE)) {
            config = yaml.load(in);
        } catch (Exception e) {
            throw new RuntimeException("Failed to load configuration", e);
        }

        // Merge with environment variables
        overrideWithEnvironment(config, "database");
        overrideWithEnvironment(config, "hibernate");
        overrideWithEnvironment(config, "hikari");

        return config;
    }

    private static void overrideWithEnvironment(Map<String, Object> config, String prefix) {
        String envPrefix = prefix.toUpperCase().replace('.', '_') + "_";
        System.getenv().forEach((key, value) -> {
            if (key.startsWith(envPrefix)) {
                String configKey = key.substring(envPrefix.length())
                                    .toLowerCase().replace('_', '.');
                setNestedProperty(config, prefix + "." + configKey, value);
            }
        });
    }

    private static void setNestedProperty(Map<String, Object> config, String key, Object value) {
        String[] parts = key.split("\\.");
        Map<String, Object> current = config;
        for (int i = 0; i < parts.length - 1; i++) {
            current = (Map<String, Object>) current.computeIfAbsent(parts[i], k -> Map.of());
        }
        current.put(parts[parts.length - 1], value);
    }

    private static void configureHibernate(Map<String, Object> config) {
        Properties props = new Properties();
        
        // Database configuration
        Map<String, Object> dbConfig = (Map<String, Object>) config.get("database");
        props.put(Environment.DRIVER, dbConfig.get("driver"));
        props.put(Environment.URL, dbConfig.get("url"));
        props.put(Environment.USER, dbConfig.get("username"));
        props.put(Environment.PASS, dbConfig.get("password"));

        // Hibernate settings
        Map<String, Object> hibernateConfig = (Map<String, Object>) config.get("hibernate");
        hibernateConfig.forEach((k, v) -> props.put("hibernate." + k, v));

        // HikariCP configuration
        Map<String, Object> hikariConfig = (Map<String, Object>) config.get("hikari");
        props.put(Environment.CONNECTION_PROVIDER, "com.zaxxer.hikari.hibernate.HikariConnectionProvider");
        hikariConfig.forEach((k, v) -> props.put("hibernate.hikari." + k, v));

        // Configure Hibernate
        StandardServiceRegistry registry = new StandardServiceRegistryBuilder()
                .applySettings(props)
                .build();

        sessionFactory = new org.hibernate.boot.MetadataSources(registry)
                .buildMetadata()
                .buildSessionFactory();
    }

    public static void shutdown() {
        if (sessionFactory != null) {
            sessionFactory.close();
            HikariDataSource ds = (HikariDataSource) sessionFactory
                .getProperties().get(Environment.DATASOURCE);
            if (ds != null) ds.close();
        }
    }
}