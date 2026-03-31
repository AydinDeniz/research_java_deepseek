// Blockchain Core
public class Block {
    private String hash;
    private String previousHash;
    private long timestamp;
    private List<VoteTransaction> transactions;
    private int nonce;

    public Block(String previousHash) {
        this.previousHash = previousHash;
        this.timestamp = System.currentTimeMillis();
        this.transactions = new ArrayList<>();
    }

    public String calculateHash() {
        return CryptoUtil.sha256(
            previousHash + 
            timestamp + 
            nonce + 
            transactions.stream()
                .map(VoteTransaction::toString)
                .collect(Collectors.joining())
        );
    }

    public void mineBlock(int difficulty) {
        String target = new String(new char[difficulty]).replace('\0', '0');
        while (!hash.substring(0, difficulty).equals(target)) {
            nonce++;
            hash = calculateHash();
        }
    }
}

public class Blockchain {
    private List<Block> chain = new ArrayList<>();
    private int difficulty = 4;
    private List<VoteTransaction> pendingTransactions = new ArrayList<>();

    public Blockchain() {
        chain.add(createGenesisBlock());
    }

    private Block createGenesisBlock() {
        Block genesis = new Block("0");
        genesis.mineBlock(difficulty);
        return genesis;
    }

    public synchronized void addVote(VoteTransaction vote) {
        if (isValidVote(vote)) {
            pendingTransactions.add(vote);
            if (pendingTransactions.size() >= 10) {
                minePendingTransactions();
            }
        }
    }

    private boolean isValidVote(VoteTransaction vote) {
        return vote.verifySignature() &&
               !chain.stream()
                    .flatMap(b -> b.getTransactions().stream())
                    .anyMatch(t -> t.getVoterId().equals(vote.getVoterId()));
    }
}

// Cryptography
public class CryptoUtil {
    public static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return bytesToHex(hash);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public static KeyPair generateKeyPair() {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    public static String sign(String data, PrivateKey privateKey) {
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(privateKey);
        signature.update(data.getBytes());
        return Base64.getEncoder().encodeToString(signature.sign());
    }

    public static boolean verify(String data, String signature, PublicKey publicKey) {
        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initVerify(publicKey);
        sig.update(data.getBytes());
        return sig.verify(Base64.getDecoder().decode(signature));
    }
}

// Vote Transaction
public class VoteTransaction {
    private String voterId;
    private String encryptedVote;
    private String signature;
    private PublicKey publicKey;

    public VoteTransaction(String voterId, String candidateId, PrivateKey privateKey) {
        this.voterId = CryptoUtil.sha256(voterId);
        this.encryptedVote = encryptVote(candidateId, privateKey);
        this.signature = CryptoUtil.sign(this.voterId + this.encryptedVote, privateKey);
        this.publicKey = privateKey.getPublic();
    }

    private String encryptVote(String candidateId, PrivateKey key) {
        // Implement hybrid encryption (RSA + AES)
    }

    public boolean verifySignature() {
        return CryptoUtil.verify(voterId + encryptedVote, signature, publicKey);
    }
}

// Web Interface (Spring Boot)
@RestController
@RequestMapping("/api/vote")
public class VotingController {
    private final Blockchain blockchain;
    private final VoterRegistry registry;

    @PostMapping
    public ResponseEntity<String> castVote(@RequestBody VoteRequest request) {
        if (!registry.isEligible(request.getVoterId())) {
            return ResponseEntity.badRequest().build();
        }

        KeyPair keyPair = registry.getKeyPair(request.getVoterId());
        VoteTransaction transaction = new VoteTransaction(
            request.getVoterId(), 
            request.getCandidateId(),
            keyPair.getPrivate()
        );

        blockchain.addVote(transaction);
        return ResponseEntity.ok("Vote recorded");
    }

    @GetMapping("/results")
    public Map<String, Long> getResults() {
        return blockchain.getChain().stream()
            .flatMap(b -> b.getTransactions().stream())
            .collect(Collectors.groupingBy(
                VoteTransaction::getCandidateId,
                Collectors.counting()
            ));
    }
}

// UI Components (React)
function VotingApp() {
  const [candidates, setCandidates] = useState([]);
  const [selectedCandidate, setSelectedCandidate] = useState('');

  const handleVote = async () => {
    const response = await fetch('/api/vote', {
      method: 'POST',
      headers: {'Content-Type': 'application/json'},
      body: JSON.stringify({
        voterId: auth.user.id,
        candidateId: selectedCandidate
      })
    });
    // Update UI
  };

  return (
    <div>
      <h2>Select Candidate</h2>
      <select onChange={(e) => setSelectedCandidate(e.target.value)}>
        {candidates.map(c => (
          <option key={c.id} value={c.id}>{c.name}</option>
        ))}
      </select>
      <button onClick={handleVote}>Submit Vote</button>
    </div>
  );
}