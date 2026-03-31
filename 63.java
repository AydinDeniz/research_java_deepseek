import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;

public class GovernanceBlockchain {
    static class Block {
        String hash, prevHash;
        long timestamp;
        List<Transaction> transactions = new ArrayList<>();
        int nonce;
        
        Block(String prevHash) {
            this.prevHash = prevHash;
            this.timestamp = System.currentTimeMillis();
            this.hash = calculateHash();
        }
        
        String calculateHash() {
            return sha256(prevHash + timestamp + transactions.hashCode() + nonce);
        }
        
        void mineBlock(int difficulty) {
            while(!hash.substring(0, difficulty).equals("0".repeat(difficulty))) {
                nonce++;
                hash = calculateHash();
            }
        }
    }

    static class Transaction {
        String sender, recipient;
        byte[] signature;
        String payload;
        
        Transaction(String from, String to, String data, PrivateKey key) {
            sender = from;
            recipient = to;
            payload = data;
            signature = sign(data.getBytes(), key);
        }
        
        static byte[] sign(byte[] data, PrivateKey key) {
            try {
                Signature sig = Signature.getInstance("SHA256withRSA");
                sig.initSign(key);
                sig.update(data);
                return sig.sign();
            } catch (Exception e) { return new byte[0]; }
        }
    }

    static class Blockchain {
        List<Block> chain = new CopyOnWriteArrayList<>();
        Queue<Transaction> pendingTx = new ConcurrentLinkedQueue<>();
        int difficulty = 4;
        
        Blockchain() {
            chain.add(createGenesisBlock());
        }
        
        Block createGenesisBlock() {
            Block genesis = new Block("0");
            genesis.mineBlock(difficulty);
            return genesis;
        }
        
        void addBlock(Block b) {
            if(validBlock(b, getLatestBlock())) {
                b.mineBlock(difficulty);
                chain.add(b);
            }
        }
        
        boolean validBlock(Block newBlock, Block prev) {
            return newBlock.hash.equals(newBlock.calculateHash()) 
                && newBlock.prevHash.equals(prev.hash);
        }
        
        Block getLatestBlock() { return chain.get(chain.size()-1); }
    }

    static class SmartContract {
        String address;
        String code;
        Blockchain chain;
        
        SmartContract(Blockchain bc, String code) {
            this.chain = bc;
            this.code = code;
            this.address = sha256(code + System.nanoTime());
        }
        
        void execute(String trigger) {
            if("VOTE_CAST".equals(trigger)) processVotes();
        }
        
        void processVotes() {
            chain.pendingTx.stream()
                .filter(tx -> tx.recipient.equals(address))
                .forEach(this::countVote);
        }
        
        void countVote(Transaction tx) {
            // Process vote logic
        }
    }

    static class VotingSystem {
        Blockchain chain;
        Map<String, Integer> proposals = new ConcurrentHashMap<>();
        Set<String> voters = ConcurrentHashMap.newKeySet();
        
        VotingSystem(Blockchain bc) { this.chain = bc; }
        
        void createProposal(String id, String desc) {
            proposals.put(id, 0);
            chain.pendingTx.add(new Transaction(
                "0", "GOV", "PROPOSAL:" + id + ":" + desc, null));
        }
        
        void castVote(String proposalId, String voterId, int choice, PrivateKey key) {
            if(voters.add(voterId)) {
                chain.pendingTx.add(new Transaction(
                    voterId, "VOTE_CONTRACT", proposalId + ":" + choice, key));
            }
        }
    }

    static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return bytesToHex(md.digest(input.getBytes()));
        } catch (Exception e) { return ""; }
    }
    
    static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    public static void main(String[] args) throws Exception {
        Blockchain bc = new Blockchain();
        VotingSystem vs = new VotingSystem(bc);
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        
        vs.createProposal("P1", "Tax Reform");
        KeyPair voter1 = kpg.generateKeyPair();
        vs.castVote("P1", "V1", 1, voter1.getPrivate());
        
        new Thread(() -> {
            while(true) {
                if(!bc.pendingTx.isEmpty()) {
                    Block block = new Block(bc.getLatestBlock().hash);
                    block.transactions.addAll(bc.pendingTx);
                    bc.addBlock(block);
                    bc.pendingTx.clear();
                }
            }
        }).start();
    }
}