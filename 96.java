import org.apache.kafka.clients.*;
import org.apache.kafka.common.serialization.*;
import org.yaml.snakeyaml.Yaml;
import java.util.*;
import java.util.concurrent.*;
import java.io.*;
import java.util.stream.*;

public class KafkaTransformer {
    private static final String CONFIG_FILE = "transformations.yaml";
    private static final String INPUT_TOPIC = "input-topic";
    private static final String OUTPUT_TOPIC = "output-topic";
    
    public static void main(String[] args) {
        TransformationConfig config = loadConfig();
        runProcessor(config);
    }

    private static TransformationConfig loadConfig() {
        try (InputStream in = KafkaTransformer.class.getClassLoader().getResourceAsStream(CONFIG_FILE)) {
            return new Yaml().loadAs(in, TransformationConfig.class);
        } catch (Exception e) {
            throw new RuntimeException("Config load failed", e);
        }
    }

    private static void runProcessor(TransformationConfig config) {
        Properties consumerProps = new Properties();
        consumerProps.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, "localhost:9092");
        consumerProps.put(ConsumerConfig.GROUP_ID_CONFIG, "transformer-group");
        consumerProps.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        consumerProps.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);

        Properties producerProps = new Properties();
        producerProps.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, "localhost:9092");
        producerProps.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        producerProps.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);

        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(consumerProps);
             KafkaProducer<String, String> producer = new KafkaProducer<>(producerProps)) {
            
            consumer.subscribe(Collections.singleton(INPUT_TOPIC));
            while (true) {
                consumer.poll(Duration.ofMillis(100)).forEach(record -> {
                    String transformed = applyTransformations(record.value(), config);
                    producer.send(new ProducerRecord<>(OUTPUT_TOPIC, record.key(), transformed));
                });
                consumer.commitSync();
            }
        }
    }

    private static String applyTransformations(String payload, TransformationConfig config) {
        Map<String, Object> data = parseJson(payload);
        config.rules.forEach(rule -> {
            switch (rule.type) {
                case "fieldRename":
                    renameField(data, rule.sourceField, rule.targetField);
                    break;
                case "valueReplace":
                    replaceValue(data, rule.field, rule.oldValue, rule.newValue);
                    break;
                case "fieldDrop":
                    data.remove(rule.field);
                    break;
            }
        });
        return serializeJson(data);
    }

    private static Map<String, Object> parseJson(String json) {
        // Simplified JSON parsing
        return Arrays.stream(json.split(","))
            .map(p -> p.split(":"))
            .collect(Collectors.toMap(
                p -> p[0].replaceAll("\"", "").trim(),
                p -> p[1].replaceAll("\"", "").trim()
            ));
    }

    private static String serializeJson(Map<String, Object> data) {
        return data.entrySet().stream()
            .map(e -> "\"" + e.getKey() + "\":\"" + e.getValue() + "\"")
            .collect(Collectors.joining(",", "{", "}"));
    }

    private static void renameField(Map<String, Object> data, String from, String to) {
        if (data.containsKey(from)) {
            data.put(to, data.remove(from));
        }
    }

    private static void replaceValue(Map<String, Object> data, String field, String oldVal, String newVal) {
        if (data.getOrDefault(field, "").equals(oldVal)) {
            data.put(field, newVal);
        }
    }

    static class TransformationConfig {
        public List<TransformationRule> rules;
    }

    static class TransformationRule {
        public String type;
        public String sourceField;
        public String targetField;
        public String field;
        public String oldValue;
        public String newValue;
    }
}