import java.util.concurrent.*;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

public class StockTradingSystem {
    private static final int QUEUE_CAPACITY = 100;
    private static final int NUM_PRODUCERS = 3;
    private static final int NUM_CONSUMERS = 2;
    private static final AtomicInteger orderIdCounter = new AtomicInteger(1);

    public static void main(String[] args) {
        BlockingQueue<TradeOrder> orderQueue = new ArrayBlockingQueue<>(QUEUE_CAPACITY);
        
        // Create and start producers
        for (int i = 0; i < NUM_PRODUCERS; i++) {
            new Thread(new OrderProducer(orderQueue, "Producer-" + (i+1))).start();
        }

        // Create and start consumers
        for (int i = 0; i < NUM_CONSUMERS; i++) {
            new Thread(new OrderConsumer(orderQueue, "Consumer-" + (i+1))).start();
        }
    }

    // Trade Order class
    static class TradeOrder {
        private final int orderId;
        private final String symbol;
        private final String orderType;
        private final int quantity;
        private final double price;
        private final long timestamp;

        public TradeOrder(int orderId, String symbol, String orderType, 
                         int quantity, double price) {
            this.orderId = orderId;
            this.symbol = symbol;
            this.orderType = orderType;
            this.quantity = quantity;
            this.price = price;
            this.timestamp = System.currentTimeMillis();
        }

        // Getters
        public int getOrderId() { return orderId; }
        public String getSymbol() { return symbol; }
        public String getOrderType() { return orderType; }
        public int getQuantity() { return quantity; }
        public double getPrice() { return price; }
        public long getTimestamp() { return timestamp; }
    }

    // Producer class
    static class OrderProducer implements Runnable {
        private final BlockingQueue<TradeOrder> queue;
        private final String producerId;
        private final Random random = new Random();
        private final String[] symbols = {"AAPL", "GOOGL", "MSFT", "AMZN", "TSLA"};

        public OrderProducer(BlockingQueue<TradeOrder> queue, String producerId) {
            this.queue = queue;
            this.producerId = producerId;
        }

        @Override
        public void run() {
            try {
                while (true) {
                    TradeOrder order = generateOrder();
                    queue.put(order);
                    System.out.printf("[%s] Produced order %d: %s %s %d @ %.2f%n",
                            producerId, order.getOrderId(), order.getSymbol(),
                            order.getOrderType(), order.getQuantity(), order.getPrice());
                    
                    Thread.sleep(random.nextInt(500)); // Simulate variable production rate
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        private TradeOrder generateOrder() {
            String symbol = symbols[random.nextInt(symbols.length)];
            String type = random.nextBoolean() ? "BUY" : "SELL";
            int quantity = (random.nextInt(10) + 1) * 100;
            double price = 100 + (200 * random.nextDouble());
            
            return new TradeOrder(
                orderIdCounter.getAndIncrement(),
                symbol,
                type,
                quantity,
                price
            );
        }
    }

    // Consumer class
    static class OrderConsumer implements Runnable {
        private final BlockingQueue<TradeOrder> queue;
        private final String consumerId;

        public OrderConsumer(BlockingQueue<TradeOrder> queue, String consumerId) {
            this.queue = queue;
            this.consumerId = consumerId;
        }

        @Override
        public void run() {
            try {
                while (true) {
                    TradeOrder order = queue.take();
                    processOrder(order);
                    Thread.sleep(100); // Simulate processing time
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        private void processOrder(TradeOrder order) {
            // Simulate order processing and logging
            System.out.printf("[%s] Processed order %d: %s %s %d @ %.2f (Latency: %dms)%n",
                    consumerId,
                    order.getOrderId(),
                    order.getSymbol(),
                    order.getOrderType(),
                    order.getQuantity(),
                    order.getPrice(),
                    System.currentTimeMillis() - order.getTimestamp());
        }
    }
}