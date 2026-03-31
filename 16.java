import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.channels.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public class GameServer {
    private static final int PORT = 25565;
    private static final int TICK_RATE = 30;
    private static final int MAX_PLAYERS = 100;
    private final AtomicBoolean running = new AtomicBoolean(true);
    private final ConcurrentHashMap<Integer, Player> players = new ConcurrentHashMap<>();
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    
    class Player {
        final SocketChannel channel;
        final ByteBuffer buffer = ByteBuffer.allocate(1024);
        String username;
        float x, y, z;
        int health = 100;
        int score;
        
        Player(SocketChannel channel) {
            this.channel = channel;
        }
    }

    public static void main(String[] args) throws IOException {
        new GameServer().start();
    }

    void start() throws IOException {
        try (ServerSocketChannel serverChannel = ServerSocketChannel.open()) {
            serverChannel.bind(new InetSocketAddress(PORT));
            serverChannel.configureBlocking(false);
            
            executor.submit(this::gameLoop);
            
            while (running.get()) {
                SocketChannel clientChannel = serverChannel.accept();
                if (clientChannel != null) {
                    clientChannel.configureBlocking(false);
                    executor.submit(() -> handleClient(clientChannel));
                }
            }
        }
    }

    void gameLoop() {
        try {
            while (running.get()) {
                long startTime = System.currentTimeMillis();
                broadcastWorldState();
                checkCollisions();
                Thread.sleep(1000 / TICK_RATE);
            }
        } catch (InterruptedException e) { /* Shutdown */ }
    }

    void handleClient(SocketChannel channel) {
        try (channel) {
            Player player = new Player(channel);
            while (channel.isConnected()) {
                player.buffer.clear();
                if (channel.read(player.buffer) > 0) {
                    player.buffer.flip();
                    processInput(player, player.buffer);
                }
            }
            players.values().remove(player);
        } catch (IOException e) { /* Client disconnected */ }
    }

    void processInput(Player player, ByteBuffer buffer) {
        byte cmd = buffer.get();
        switch (cmd) {
            case 0x01: // Join
                player.username = new String(buffer.array(), 1, buffer.remaining()).trim();
                players.put(player.hashCode(), player);
                break;
            case 0x02: // Movement
                player.x = buffer.getFloat();
                player.y = buffer.getFloat();
                player.z = buffer.getFloat();
                break;
            case 0x03: // Action
                handlePlayerAction(player, buffer);
                break;
        }
    }

    void broadcastWorldState() {
        ByteBuffer stateBuffer = ByteBuffer.allocate(4096);
        stateBuffer.put((byte)0x10); // State update
        players.values().forEach(p -> {
            stateBuffer.putFloat(p.x).putFloat(p.y).putFloat(p.z);
            stateBuffer.putInt(p.health).putInt(p.score);
        });
        stateBuffer.flip();
        
        players.values().forEach(p -> {
            try {
                p.channel.write(stateBuffer.duplicate());
            } catch (IOException e) { /* Client dropped */ }
        });
    }

    void checkCollisions() {
        players.values().forEach(p1 -> players.values().forEach(p2 -> {
            if (p1 != p2 && distance(p1, p2) < 2.0f) {
                p1.health -= 5;
                if (p1.health <= 0) respawnPlayer(p1);
            }
        }));
    }

    void respawnPlayer(Player p) {
        p.x = ThreadLocalRandom.current().nextFloat() * 100;
        p.y = 64;
        p.z = ThreadLocalRandom.current().nextFloat() * 100;
        p.health = 100;
    }

    float distance(Player a, Player b) {
        return (float)Math.sqrt(
            Math.pow(a.x - b.x, 2) + 
            Math.pow(a.y - b.y, 2) + 
            Math.pow(a.z - b.z, 2)
        );
    }

    void handlePlayerAction(Player player, ByteBuffer buffer) {
        byte actionType = buffer.get();
        if (actionType == 0x01) { // Shoot
            players.values().stream()
                .filter(target -> distance(player, target) < 50)
                .forEach(target -> target.health -= 10);
        }
    }
}