import java.util.*;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Predicate;
import java.util.stream.Collectors;

class InMemoryDB {
    private final Map<String, Table> tables = new HashMap<>();
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
    private final TransactionManager transactionManager = new TransactionManager();

    public void execute(String query) {
        transactionManager.executeInTransaction(() -> {
            SQLParser.parse(query).execute(this);
            return null;
        });
    }

    public Table getTable(String name) {
        lock.readLock().lock();
        try {
            return tables.get(name.toLowerCase());
        } finally {
            lock.readLock().unlock();
        }
    }

    private void createTable(CreateTableCommand cmd) {
        lock.writeLock().lock();
        try {
            tables.put(cmd.tableName().toLowerCase(), new Table(cmd));
        } finally {
            lock.writeLock().unlock();
        }
    }

    // Supported SQL operations
    private interface SQLOperation {
        void execute(InMemoryDB db);
    }

    private static class SQLParser {
        public static SQLOperation parse(String query) {
            String[] tokens = query.split("\\s+");
            return switch (tokens[0].toUpperCase()) {
                case "CREATE" -> parseCreateTable(query);
                case "INSERT" -> parseInsert(query);
                case "SELECT" -> parseSelect(query);
                case "UPDATE" -> parseUpdate(query);
                case "DELETE" -> parseDelete(query);
                default -> throw new UnsupportedOperationException("Invalid query");
            };
        }

        // Parsing implementations omitted for brevity
    }

    private static class Table {
        private final List<Row> rows = new ArrayList<>();
        private final Map<String, Integer> columnIndex;
        private final Map<Object, Row> primaryKeyIndex = new HashMap<>();
        private final String primaryKey;

        public Table(CreateTableCommand cmd) {
            this.primaryKey = cmd.primaryKey();
            this.columnIndex = new HashMap<>();
            List<String> columns = cmd.columns().stream()
                .map(ColumnDefinition::name)
                .collect(Collectors.toList());
            
            for (int i = 0; i < columns.size(); i++) {
                columnIndex.put(columns.get(i).toLowerCase(), i);
            }
        }

        public void insert(Row row) {
            if (primaryKey != null) {
                Object key = row.get(columnIndex.get(primaryKey.toLowerCase()));
                if (primaryKeyIndex.containsKey(key)) {
                    throw new RuntimeException("Duplicate primary key");
                }
                primaryKeyIndex.put(key, row);
            }
            rows.add(row);
        }

        public List<Row> select(Predicate<Row> where) {
            return rows.stream()
                .filter(where)
                .collect(Collectors.toList());
        }

        public void update(Predicate<Row> where, Map<Integer, Object> updates) {
            for (Row row : rows) {
                if (where.test(row)) {
                    for (Map.Entry<Integer, Object> entry : updates.entrySet()) {
                        row.set(entry.getKey(), entry.getValue());
                    }
                }
            }
        }

        public void delete(Predicate<Row> where) {
            rows.removeIf(where);
        }
    }

    private static class Row {
        private final Object[] data;
        
        public Row(int columns) {
            this.data = new Object[columns];
        }

        public Object get(int index) {
            return data[index];
        }

        public void set(int index, Object value) {
            data[index] = value;
        }
    }

    private static class TransactionManager {
        private final ThreadLocal<Transaction> currentTransaction = new ThreadLocal<>();

        public <T> T executeInTransaction(TransactionalOperation<T> operation) {
            boolean newTransaction = false;
            if (currentTransaction.get() == null) {
                currentTransaction.set(new Transaction());
                newTransaction = true;
            }

            try {
                T result = operation.execute();
                if (newTransaction) {
                    currentTransaction.get().commit();
                }
                return result;
            } catch (Exception e) {
                if (newTransaction) {
                    currentTransaction.get().rollback();
                }
                throw e;
            } finally {
                if (newTransaction) {
                    currentTransaction.remove();
                }
            }
        }
    }

    private static class Transaction {
        private final List<Runnable> undoStack = new ArrayList<>();

        public void addUndoAction(Runnable action) {
            undoStack.add(action);
        }

        public void commit() {
            undoStack.clear();
        }

        public void rollback() {
            for (int i = undoStack.size() - 1; i >= 0; i--) {
                undoStack.get(i).run();
            }
            undoStack.clear();
        }
    }

    // DTOs for table structure
    private record CreateTableCommand(
        String tableName,
        List<ColumnDefinition> columns,
        String primaryKey
    ) {}

    private record ColumnDefinition(String name, String type) {}
    
    @FunctionalInterface
    private interface TransactionalOperation<T> {
        T execute();
    }
}
// Table structure with primary key indexing
Table users = new Table(
    new CreateTableCommand("users", 
        List.of(
            new ColumnDefinition("id", "INT"),
            new ColumnDefinition("name", "STRING")
        ),
        "id"
    )
);

// Row storage with array-based data
Row row = new Row(2);
row.set(0, 1);      // id
row.set(1, "Alice");// name
// Primary key index for O(1) lookups
Map<Object, Row> primaryKeyIndex = new HashMap<>();

// Query optimization example
public List<Row> getById(Object id) {
    if (primaryKey != null) {
        Row row = primaryKeyIndex.get(id);
        return row != null ? List.of(row) : Collections.emptyList();
    }
    return Collections.emptyList();
}
// Primary key index for O(1) lookups
Map<Object, Row> primaryKeyIndex = new HashMap<>();

// Query optimization example
public List<Row> getById(Object id) {
    if (primaryKey != null) {
        Row row = primaryKeyIndex.get(id);
        return row != null ? List.of(row) : Collections.emptyList();
    }
    return Collections.emptyList();
}
// Supported operations
db.execute("CREATE TABLE users (id INT, name STRING) PRIMARY KEY id");
db.execute("INSERT INTO users VALUES (1, 'Alice')");
db.execute("SELECT * FROM users WHERE id = 1");
db.execute("UPDATE users SET name = 'Bob' WHERE id = 1");
db.execute("DELETE FROM users WHERE id = 1");
// Read-write lock implementation
private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();

public Table getTable(String name) {
    lock.readLock().lock();
    try {
        return tables.get(name.toLowerCase());
    } finally {
        lock.readLock().unlock();
    }
}