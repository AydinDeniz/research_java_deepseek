import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;

public class P2PNode implements Runnable {
    private final int tcpPort;
    private final int udpPort;
    private final Set<InetSocketAddress> neighbors = ConcurrentHashMap.newKeySet();
    private final Map<String, File> sharedFiles = new ConcurrentHashMap<>();
    private final File sharedDir;
    private volatile boolean running = true;

    public P2PNode(int tcpPort, int udpPort, File sharedDir, InetSocketAddress bootstrapNode) {
        this.tcpPort = tcpPort;
        this.udpPort = udpPort;
        this.sharedDir = sharedDir;
        if (bootstrapNode != null) joinNetwork(bootstrapNode);
    }

    private void joinNetwork(InetSocketAddress bootstrapNode) {
        try (Socket socket = new Socket(bootstrapNode.getAddress(), bootstrapNode.getPort());
             ObjectOutputStream oos = new ObjectOutputStream(socket.getOutputStream());
             ObjectInputStream ois = new ObjectInputStream(socket.getInputStream())) {
            oos.writeObject("JOIN");
            oos.writeObject(new InetSocketAddress(InetAddress.getLocalHost(), tcpPort));
            neighbors.addAll((Set<InetSocketAddress>) ois.readObject());
        } catch (Exception e) { System.err.println("Bootstrap failed"); }
    }

    public void run() {
        new Thread(this::udpListener).start();
        new Thread(this::tcpListener).start();
        new Thread(this::heartbeat).start();
        loadSharedFiles();
    }

    private void loadSharedFiles() {
        try {
            Files.walk(sharedDir.toPath()).filter(Files::isRegularFile).forEach(path -> 
                sharedFiles.put(path.getFileName().toString(), path.toFile()));
        } catch (IOException e) { e.printStackTrace(); }
    }

    private void udpListener() {
        try (DatagramSocket socket = new DatagramSocket(udpPort)) {
            byte[] buffer = new byte[1024];
            while (running) {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.receive(packet);
                new Thread(() -> processUdpPacket(packet)).start();
            }
        } catch (IOException e) { e.printStackTrace(); }
    }

    private void processUdpPacket(DatagramPacket packet) {
        String message = new String(packet.getData(), 0, packet.getLength());
        if (message.startsWith("SEARCH")) handleSearchRequest(packet);
        else if (message.equals("PING")) sendUdpResponse(packet.getAddress(), packet.getPort());
    }

    private void handleSearchRequest(DatagramPacket packet) {
        String[] parts = new String(packet.getData()).split(":", 3);
        String searchId = parts[1];
        String filename = parts[2];
        if (sharedFiles.containsKey(filename)) {
            sendUdpResponse(packet.getAddress(), packet.getPort(), "FOUND:" + searchId + ":" + tcpPort);
        }
    }

    private void tcpListener() {
        try (ServerSocket serverSocket = new ServerSocket(tcpPort)) {
            while (running) {
                Socket clientSocket = serverSocket.accept();
                new Thread(() -> handleTcpConnection(clientSocket)).start();
            }
        } catch (IOException e) { e.printStackTrace(); }
    }

    private void handleTcpConnection(Socket socket) {
        try (ObjectInputStream ois = new ObjectInputStream(socket.getInputStream());
             ObjectOutputStream oos = new ObjectOutputStream(socket.getOutputStream())) {
            String command = (String) ois.readObject();
            if ("DOWNLOAD".equals(command)) handleFileTransfer(oos, (String) ois.readObject());
        } catch (Exception e) { e.printStackTrace(); }
    }

    private void handleFileTransfer(ObjectOutputStream oos, String filename) throws Exception {
        File file = sharedFiles.get(filename);
        if (file != null) {
            oos.writeObject("OK");
            Files.copy(file.toPath(), oos);
        } else oos.writeObject("ERROR");
    }

    private void heartbeat() {
        while (running) {
            neighbors.removeIf(neighbor -> !sendHeartbeat(neighbor));
            try { Thread.sleep(5000); } catch (InterruptedException e) { break; }
        }
    }

    private boolean sendHeartbeat(InetSocketAddress neighbor) {
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.send(new DatagramPacket("PING".getBytes(), 4, neighbor.getAddress(), neighbor.getPort()));
            socket.setSoTimeout(1000);
            byte[] buffer = new byte[4];
            socket.receive(new DatagramPacket(buffer, 4));
            return true;
        } catch (Exception e) { return false; }
    }

    public static void main(String[] args) throws Exception {
        File sharedDir = new File(args[0]);
        int nodePort = Integer.parseInt(args[1]);
        InetSocketAddress bootstrap = args.length > 2 ? 
            new InetSocketAddress(args[2], Integer.parseInt(args[3])) : null;
        new P2PNode(nodePort, nodePort + 1, sharedDir, bootstrap).run();
    }
}