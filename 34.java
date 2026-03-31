import javax.crypto.*;
import javax.crypto.spec.*;
import java.net.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;

public class P2PChat {
    private static final int UDP_PORT = 5555;
    private static final int TCP_PORT = 5556;
    private static final String BROADCAST_ADDRESS = "255.255.255.255";
    private static final int MAX_PEERS = 10;
    
    private final Map<InetAddress, PeerSession> peers = new ConcurrentHashMap<>();
    private final KeyPair dhKeyPair;
    private final ExecutorService executor = Executors.newCachedThreadPool();
    
    public P2PChat() throws Exception {
        KeyPairGenerator keyGen = KeyPairGenerator.getInstance("DH");
        keyGen.initialize(2048);
        this.dhKeyPair = keyGen.generateKeyPair();
        
        startDiscoveryService();
        startTCPServer();
        broadcastPresence();
    }
    
    private void startDiscoveryService() {
        executor.execute(() -> {
            try (DatagramSocket socket = new DatagramSocket(UDP_PORT)) {
                byte[] buffer = new byte[1024];
                while (true) {
                    DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                    socket.receive(packet);
                    InetAddress address = packet.getAddress();
                    if (!peers.containsKey(address)) {
                        connectToPeer(address);
                    }
                }
            } catch (Exception e) { /* Handle error */ }
        });
    }
    
    private void startTCPServer() {
        executor.execute(() -> {
            try (ServerSocket serverSocket = new ServerSocket(TCP_PORT)) {
                while (true) {
                    Socket clientSocket = serverSocket.accept();
                    handleNewConnection(clientSocket);
                }
            } catch (Exception e) { /* Handle error */ }
        });
    }
    
    private void broadcastPresence() {
        executor.execute(() -> {
            try (DatagramSocket socket = new DatagramSocket()) {
                socket.setBroadcast(true);
                byte[] data = "DISCOVERY".getBytes();
                DatagramPacket packet = new DatagramPacket(
                    data, data.length, 
                    InetAddress.getByName(BROADCAST_ADDRESS), UDP_PORT
                );
                while (true) {
                    socket.send(packet);
                    Thread.sleep(5000);
                }
            } catch (Exception e) { /* Handle error */ }
        });
    }
    
    private void connectToPeer(InetAddress address) {
        try {
            Socket socket = new Socket(address, TCP_PORT);
            handleNewConnection(socket);
        } catch (Exception e) { /* Handle error */ }
    }
    
    private void handleNewConnection(Socket socket) {
        executor.execute(() -> {
            try {
                PeerSession session = new PeerSession(socket, dhKeyPair);
                peers.put(socket.getInetAddress(), session);
                session.startCommunication();
            } catch (Exception e) { /* Handle error */ }
        });
    }
    
    private class PeerSession {
        private final Socket socket;
        private final SecretKey aesKey;
        private final DataInputStream input;
        private final DataOutputStream output;
        
        public PeerSession(Socket socket, KeyPair dhKeyPair) throws Exception {
            this.socket = socket;
            
            // Perform Diffie-Hellman key exchange
            KeyAgreement keyAgreement = KeyAgreement.getInstance("DH");
            keyAgreement.init(dhKeyPair.getPrivate());
            
            // Exchange public keys
            DataInputStream dis = new DataInputStream(socket.getInputStream());
            DataOutputStream dos = new DataOutputStream(socket.getOutputStream());
            
            byte[] theirPublicKeyBytes = new byte[dis.readInt()];
            dis.readFully(theirPublicKeyBytes);
            
            KeyFactory keyFactory = KeyFactory.getInstance("DH");
            X509EncodedKeySpec keySpec = new X509EncodedKeySpec(theirPublicKeyBytes);
            PublicKey theirPublicKey = keyFactory.generatePublic(keySpec);
            
            // Send our public key
            byte[] ourPublicKeyBytes = dhKeyPair.getPublic().getEncoded();
            dos.writeInt(ourPublicKeyBytes.length);
            dos.write(ourPublicKeyBytes);
            
            keyAgreement.doPhase(theirPublicKey, true);
            byte[] sharedSecret = keyAgreement.generateSecret();
            
            // Derive AES key
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            aesKey = new SecretKeySpec(hash.digest(sharedSecret), "AES");
            
            this.input = dis;
            this.output = dos;
        }
        
        public void startCommunication() {
            executor.execute(() -> {
                try {
                    while (true) {
                        String encryptedMessage = input.readUTF();
                        String decrypted = decrypt(encryptedMessage);
                        System.out.println("Received: " + decrypted);
                        broadcastMessage(decrypted, socket.getInetAddress());
                    }
                } catch (Exception e) { /* Handle error */ }
            });
        }
        
        public void sendMessage(String message) throws Exception {
            String encrypted = encrypt(message);
            output.writeUTF(encrypted);
        }
        
        private String encrypt(String plaintext) throws Exception {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, aesKey);
            byte[] iv = cipher.getIV();
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes());
            return Base64.getEncoder().encodeToString(iv) + ":" + 
                   Base64.getEncoder().encodeToString(ciphertext);
        }
        
        private String decrypt(String encrypted) throws Exception {
            String[] parts = encrypted.split(":");
            byte[] iv = Base64.getDecoder().decode(parts[0]);
            byte[] ciphertext = Base64.getDecoder().decode(parts[1]);
            
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, aesKey, new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(ciphertext));
        }
    }
    
    private void broadcastMessage(String message, InetAddress sender) {
        peers.forEach((address, session) -> {
            if (!address.equals(sender)) {
                try {
                    session.sendMessage(message);
                } catch (Exception e) { /* Handle error */ }
            }
        });
    }
    
    public static void main(String[] args) throws Exception {
        P2PChat chat = new P2PChat();
        Scanner scanner = new Scanner(System.in);
        
        while (true) {
            String message = scanner.nextLine();
            chat.broadcastMessage(message, null);
        }
    }
}
private class DiscoveryHandler implements Runnable {
    public void run() {
        try (MulticastSocket socket = new MulticastSocket(UDP_PORT)) {
            InetAddress group = InetAddress.getByName("230.0.0.0");
            socket.joinGroup(group);
            
            while (true) {
                byte[] buffer = new byte[1024];
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.receive(packet);
                String message = new String(packet.getData(), 0, packet.getLength());
                if (message.startsWith("DISCOVER")) {
                    // Respond with presence
                }
            }
        }
    }
}
private void handleNATTraversal() {
    try (Socket s = new Socket("stun.l.google.com", 19302)) {
        // Get public IP and port
    } catch (Exception e) { /* Fallback to local address */ }
}
private class MessageStore {
    private final Map<String, String> messages = new ConcurrentHashMap<>();
    
    public void addMessage(String id, String message) {
        messages.putIfAbsent(id, message);
    }
    
    public List<String> getMessagesSince(long timestamp) {
        return messages.values().stream()
            .filter(msg -> parseTimestamp(msg) > timestamp)
            .collect(Collectors.toList());
    }
}