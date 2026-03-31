import java.util.*;
import java.util.stream.Collectors;

class User {
    int id;
    String name;
    
    public User(int id, String name) {
        this.id = id;
        this.name = name;
    }
}

class SocialGraph {
    private Map<User, List<User>> adjacencyList = new HashMap<>();
    private Map<String, Integer> connectionWeights = new HashMap<>();
    
    public void addUser(User user) {
        adjacencyList.putIfAbsent(user, new ArrayList<>());
    }
    
    public void addConnection(User a, User b, int weight) {
        adjacencyList.get(a).add(b);
        adjacencyList.get(b).add(a);
        connectionWeights.put(a.id + "-" + b.id, weight);
        connectionWeights.put(b.id + "-" + a.id, weight);
    }
    
    public List<User> bfs(User start) {
        List<User> result = new ArrayList<>();
        Queue<User> queue = new LinkedList<>();
        Set<User> visited = new HashSet<>();
        queue.add(start);
        visited.add(start);
        
        while (!queue.isEmpty()) {
            User current = queue.poll();
            result.add(current);
            for (User neighbor : adjacencyList.get(current)) {
                if (!visited.contains(neighbor)) {
                    visited.add(neighbor);
                    queue.add(neighbor);
                }
            }
        }
        return result;
    }
    
    public List<User> dfs(User start) {
        List<User> result = new ArrayList<>();
        Stack<User> stack = new Stack<>();
        Set<User> visited = new HashSet<>();
        stack.push(start);
        
        while (!stack.isEmpty()) {
            User current = stack.pop();
            if (!visited.contains(current)) {
                visited.add(current);
                result.add(current);
                List<User> neighbors = new ArrayList<>(adjacencyList.get(current));
                Collections.reverse(neighbors);
                for (User neighbor : neighbors) {
                    stack.push(neighbor);
                }
            }
        }
        return result;
    }
    
    public Map<User, Integer> dijkstra(User start) {
        Map<User, Integer> distances = new HashMap<>();
        PriorityQueue<Node> pq = new PriorityQueue<>();
        adjacencyList.keySet().forEach(user -> distances.put(user, Integer.MAX_VALUE));
        distances.put(start, 0);
        pq.add(new Node(start, 0));
        
        while (!pq.isEmpty()) {
            Node current = pq.poll();
            for (User neighbor : adjacencyList.get(current.user)) {
                int weight = connectionWeights.get(current.user.id + "-" + neighbor.id);
                int newDist = current.distance + weight;
                if (newDist < distances.get(neighbor)) {
                    distances.put(neighbor, newDist);
                    pq.add(new Node(neighbor, newDist));
                }
            }
        }
        return distances;
    }
    
    private static class Node implements Comparable<Node> {
        User user;
        int distance;
        
        Node(User user, int distance) {
            this.user = user;
            this.distance = distance;
        }
        
        public int compareTo(Node other) {
            return Integer.compare(this.distance, other.distance);
        }
    }
    
    public double calculateDegreeCentrality(User user) {
        return adjacencyList.get(user).size();
    }
    
    public double calculateClusteringCoefficient(User user) {
        List<User> neighbors = adjacencyList.get(user);
        int k = neighbors.size();
        if (k < 2) return 0.0;
        
        int connectedEdges = 0;
        for (User a : neighbors) {
            for (User b : neighbors) {
                if (adjacencyList.get(a).contains(b)) connectedEdges++;
            }
        }
        return (double) connectedEdges / (k * (k - 1));
    }
}

public class SocialNetworkApp {
    public static void main(String[] args) {
        SocialGraph graph = new SocialGraph();
        User alice = new User(1, "Alice");
        User bob = new User(2, "Bob");
        User charlie = new User(3, "Charlie");
        
        graph.addUser(alice);
        graph.addUser(bob);
        graph.addUser(charlie);
        
        graph.addConnection(alice, bob, 1);
        graph.addConnection(alice, charlie, 2);
        graph.addConnection(bob, charlie, 3);
        
        System.out.println("BFS: " + graph.bfs(alice).stream().map(u -> u.name).collect(Collectors.toList()));
        System.out.println("Dijkstra distances: " + graph.dijkstra(alice));
        System.out.println("Clustering coefficient: " + graph.calculateClusteringCoefficient(alice));
    }
}