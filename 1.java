import java.security.*;
import java.util.*;
import java.util.stream.Collectors;

class Block {
    public int index;
    public long timestamp;
    public List<Transaction> transactions;
    public String previousHash;
    public int nonce;
    public String hash;

    public Block(int index, String previousHash, List<Transaction> transactions) {
        this.index = index;
        this.previousHash = previousHash;
        this.transactions = transactions;
        this.timestamp = new Date().getTime();
        this.nonce = 0;
        this.hash = calculateHash();
    }

    public String calculateHash() {
        try {
            String data = index + previousHash + timestamp + transactionsToString() + nonce;
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(data.getBytes());
            return bytesToHex(hashBytes);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }

    private String transactionsToString() {
        return transactions.stream()
                .map(Transaction::toString)
                .collect(Collectors.joining());
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder result = new StringBuilder();
        for (byte b : bytes) {
            result.append(String.format("%02x", b));
        }
        return result.toString();
    }
}

class Transaction {
    public String sender;
    public String receiver;
    public double amount;

    public Transaction(String sender, String receiver, double amount) {
        this.sender = sender;
        this.receiver = receiver;
        this.amount = amount;
    }

    @Override
    public String toString() {
        return sender + receiver + amount;
    }
}

class Blockchain {
    public List<Block> chain;
    public List<Transaction> pendingTransactions;
    public List<NetworkNode> nodes;
    public int difficulty;

    public Blockchain() {
        this.chain = new ArrayList<>();
        this.pendingTransactions = new ArrayList<>();
        this.nodes = new ArrayList<>();
        this.difficulty = 4;
        createGenesisBlock();
    }

    private void createGenesisBlock() {
        chain.add(new Block(0, "0", new ArrayList<>()));
    }

    public void createTransaction(Transaction transaction) {
        pendingTransactions.add(transaction);
    }

    public void mineBlock() {
        Block latestBlock = getLatestBlock();
        List<Transaction> blockTransactions = new ArrayList<>(pendingTransactions);
        Block newBlock = new Block(latestBlock.index + 1, latestBlock.hash, blockTransactions);
        
        while (!newBlock.hash.substring(0, difficulty).equals("0".repeat(difficulty))) {
            newBlock.nonce++;
            newBlock.hash = newBlock.calculateHash();
        }
        
        chain.add(newBlock);
        pendingTransactions.clear();
    }

    public boolean validateChain() {
        for (int i = 1; i < chain.size(); i++) {
            Block current = chain.get(i);
            Block previous = chain.get(i - 1);
            
            if (!current.hash.equals(current.calculateHash())) return false;
            if (!current.previousHash.equals(previous.hash)) return false;
            if (!current.hash.substring(0, difficulty).equals("0".repeat(difficulty))) return false;
        }
        return true;
    }

    private Block getLatestBlock() {
        return chain.get(chain.size() - 1);
    }
}

class NetworkNode {
    public String address;
    public Blockchain blockchain;

    public NetworkNode(String address, Blockchain blockchain) {
        this.address = address;
        this.blockchain = blockchain;
    }
}

public class BlockchainExample {
    public static void main(String[] args) {
        Blockchain blockchain = new Blockchain();
        blockchain.createTransaction(new Transaction("Alice", "Bob", 1.5));
        blockchain.createTransaction(new Transaction("Bob", "Charlie", 0.5));
        blockchain.mineBlock();
        
        blockchain.createTransaction(new Transaction("Charlie", "Alice", 2.0));
        blockchain.mineBlock();
        
        System.out.println("Chain valid: " + blockchain.validateChain());
        new NetworkNode("node1", blockchain);
    }
}