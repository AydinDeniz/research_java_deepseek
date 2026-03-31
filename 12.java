import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

class DistributedConsensus {
    static final int ELECTION_TIMEOUT = 1500;
    static final int HEARTBEAT_INTERVAL = 500;

    enum NodeState { FOLLOWER, CANDIDATE, LEADER }

    static class RaftNode implements Runnable {
        final int id;
        final List<RaftNode> cluster;
        final AtomicInteger currentTerm = new AtomicInteger(0);
        final AtomicReference<NodeState> state = new AtomicReference<>(NodeState.FOLLOWER);
        final AtomicInteger votedFor = new AtomicInteger(-1);
        final List<LogEntry> log = new CopyOnWriteArrayList<>();
        final AtomicInteger commitIndex = new AtomicInteger(-1);
        final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);
        final Map<Integer, AtomicInteger> nextIndex = new ConcurrentHashMap<>();
        final Map<Integer, AtomicInteger> matchIndex = new ConcurrentHashMap<>();

        volatile int leaderId = -1;
        volatile long lastHeartbeat = System.currentTimeMillis();

        public RaftNode(int id, List<RaftNode> cluster) {
            this.id = id;
            this.cluster = cluster;
        }

        @Override
        public void run() {
            scheduler.scheduleAtFixedRate(this::checkElectionTimeout, 0, 100, TimeUnit.MILLISECONDS);
            scheduler.scheduleAtFixedRate(this::leaderHeartbeat, 0, 100, TimeUnit.MILLISECONDS);
        }

        void checkElectionTimeout() {
            if (state.get() != NodeState.LEADER && 
                System.currentTimeMillis() - lastHeartbeat > ELECTION_TIMEOUT) {
                startElection();
            }
        }

        void startElection() {
            state.set(NodeState.CANDIDATE);
            currentTerm.incrementAndGet();
            votedFor.set(id);
            
            List<Future<Boolean>> futures = new ArrayList<>();
            int votes = 1; // Vote for self
            
            for (RaftNode node : cluster) {
                if (node.id != id) {
                    futures.add(node.requestVote(currentTerm.get(), id, 
                        log.size() - 1, log.isEmpty() ? 0 : log.get(log.size()-1).term));
                }
            }

            for (Future<Boolean> future : futures) {
                try {
                    if (future.get()) votes++;
                } catch (Exception e) {}
            }

            if (votes > cluster.size() / 2) {
                becomeLeader();
            } else {
                state.set(NodeState.FOLLOWER);
            }
        }

        synchronized Future<Boolean> requestVote(int term, int candidateId, 
                                               int lastLogIndex, int lastLogTerm) {
            if (term > currentTerm.get()) {
                currentTerm.set(term);
                votedFor.set(-1);
            }
            
            boolean voteGranted = (votedFor.get() == -1 || votedFor.get() == candidateId) &&
                    isLogUpToDate(lastLogIndex, lastLogTerm);
            
            if (voteGranted) {
                votedFor.set(candidateId);
                lastHeartbeat = System.currentTimeMillis();
            }
            
            return CompletableFuture.completedFuture(voteGranted);
        }

        boolean isLogUpToDate(int lastLogIndex, int lastLogTerm) {
            if (log.isEmpty()) return true;
            int ourLastTerm = log.get(log.size()-1).term;
            return lastLogTerm > ourLastTerm || 
                  (lastLogTerm == ourLastTerm && lastLogIndex >= log.size()-1);
        }

        void becomeLeader() {
            state.set(NodeState.LEADER);
            leaderId = id;
            cluster.forEach(node -> {
                nextIndex.put(node.id, new AtomicInteger(log.size()));
                matchIndex.put(node.id, new AtomicInteger(-1));
            });
            replicateLog();
        }

        void leaderHeartbeat() {
            if (state.get() == NodeState.LEADER) {
                replicateLog();
            }
        }

        void replicateLog() {
            for (RaftNode node : cluster) {
                if (node.id != id) {
                    int nextIdx = nextIndex.get(node.id).get();
                    List<LogEntry> entries = log.subList(nextIdx, log.size());
                    node.appendEntries(currentTerm.get(), id, 
                        nextIdx - 1, 
                        nextIdx > 0 ? log.get(nextIdx-1).term : 0,
                        entries, 
                        commitIndex.get());
                }
            }
        }

        synchronized Future<Boolean> appendEntries(int term, int leaderId, 
                                                 int prevLogIndex, int prevLogTerm,
                                                 List<LogEntry> entries, int leaderCommit) {
            if (term < currentTerm.get()) {
                return CompletableFuture.completedFuture(false);
            }

            lastHeartbeat = System.currentTimeMillis();
            state.set(NodeState.FOLLOWER);
            this.leaderId = leaderId;

            // Check log consistency
            if (prevLogIndex >= 0 && (log.size() <= prevLogIndex || 
                log.get(prevLogIndex).term != prevLogTerm)) {
                return CompletableFuture.completedFuture(false);
            }

            // Append new entries
            int i = 0;
            for (; i < entries.size(); i++) {
                int logIndex = prevLogIndex + 1 + i;
                if (logIndex < log.size()) {
                    if (log.get(logIndex).term != entries.get(i).term) {
                        log.subList(logIndex, log.size()).clear();
                    }
                }
                if (logIndex >= log.size()) {
                    log.add(entries.get(i));
                }
            }

            // Update commit index
            if (leaderCommit > commitIndex.get()) {
                commitIndex.set(Math.min(leaderCommit, log.size()-1));
            }

            return CompletableFuture.completedFuture(true);
        }

        public void propose(String value) {
            if (state.get() == NodeState.LEADER) {
                LogEntry entry = new LogEntry(currentTerm.get(), value);
                log.add(entry);
                replicateLog();
            }
        }

        public String getCommittedValue() {
            return commitIndex.get() >= 0 ? log.get(commitIndex.get()).value : null;
        }
    }

    static class LogEntry {
        final int term;
        final String value;
        
        public LogEntry(int term, String value) {
            this.term = term;
            this.value = value;
        }
    }

    public static void main(String[] args) throws InterruptedException {
        // Create cluster of 5 nodes
        List<RaftNode> cluster = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            cluster.add(new RaftNode(i, cluster));
        }

        // Start all nodes
        ExecutorService executor = Executors.newFixedThreadPool(5);
        cluster.forEach(executor::submit);

        // Simulate client requests
        TimeUnit.SECONDS.sleep(2);
        cluster.get(0).propose("First Value");
        
        // Simulate leader failure
        TimeUnit.SECONDS.sleep(1);
        System.out.println("Simulating leader failure...");
        RaftNode leader = cluster.stream()
            .filter(n -> n.state.get() == NodeState.LEADER)
            .findFirst()
            .get();
        leader.scheduler.shutdown();
        
        // New leader should be elected
        TimeUnit.SECONDS.sleep(2);
        RaftNode newLeader = cluster.stream()
            .filter(n -> n.state.get() == NodeState.LEADER)
            .findFirst()
            .get();
        newLeader.propose("Recovery Value");
        
        // Verify consensus
        TimeUnit.SECONDS.sleep(1);
        System.out.println("Committed values:");
        cluster.forEach(n -> System.out.println("Node " + n.id + ": " + n.getCommittedValue()));
        
        executor.shutdown();
    }
}
Configuration config = new Configuration();
config.setAcousticModelPath(ACOUSTIC_MODEL);
config.setDictionaryPath(DICTIONARY_PATH);
config.setLanguageModelPath(LANGUAGE_MODEL);
LiveSpeechRecognizer recognizer = new LiveSpeechRecognizer(config);
// Named Entity Recognition
String[] tokens = tokenizer.tokenize("Set alarm at 7 PM");
Span[] spans = nameFinder.find(tokens);
// Detects "7 PM" as TIME entity

// Intent Detection
public Intent detectIntent(String text) {
    if (text.contains("alarm")) return Intent.SET_ALARM;
    // ...
}
// Named Entity Recognition
String[] tokens = tokenizer.tokenize("Set alarm at 7 PM");
Span[] spans = nameFinder.find(tokens);
// Detects "7 PM" as TIME entity

// Intent Detection
public Intent detectIntent(String text) {
    if (text.contains("alarm")) return Intent.SET_ALARM;
    // ...
}