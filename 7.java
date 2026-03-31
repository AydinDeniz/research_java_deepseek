import java.util.*;
import java.util.stream.*;

class City {
    final int x;
    final int y;
    
    public City(int x, int y) {
        this.x = x;
        this.y = y;
    }
    
    public double distanceTo(City other) {
        int xDist = Math.abs(this.x - other.x);
        int yDist = Math.abs(this.y - other.y);
        return Math.sqrt(xDist*xDist + yDist*yDist);
    }
}

class Route {
    private final City[] cities;
    private double distance = -1;
    private double fitness = -1;
    
    public Route(List<City> cities) {
        this.cities = cities.toArray(new City[0]);
        Collections.shuffle(Arrays.asList(this.cities));
    }
    
    public Route(City[] cities) {
        this.cities = Arrays.copyOf(cities, cities.length);
    }
    
    public double getDistance() {
        if (distance == -1) {
            distance = 0;
            for (int i = 0; i < cities.length; i++) {
                City from = cities[i];
                City to = cities[(i+1)%cities.length];
                distance += from.distanceTo(to);
            }
        }
        return distance;
    }
    
    public double getFitness() {
        if (fitness == -1) {
            fitness = 1 / getDistance();
        }
        return fitness;
    }
    
    public City[] getCities() {
        return Arrays.copyOf(cities, cities.length);
    }
}

class Population {
    private final Route[] routes;
    
    public Population(int size, List<City> cities) {
        routes = new Route[size];
        for (int i = 0; i < size; i++) {
            routes[i] = new Route(cities);
        }
        Arrays.sort(routes, Comparator.comparingDouble(Route::getFitness).reversed());
    }
    
    public Route[] getRoutes() {
        return routes;
    }
    
    public Route getFittest() {
        return routes[0];
    }
}

class GeneticAlgorithm {
    private final double mutationRate;
    private final int tournamentSize;
    private final boolean elitism;
    
    public GeneticAlgorithm(double mutationRate, int tournamentSize, boolean elitism) {
        this.mutationRate = mutationRate;
        this.tournamentSize = tournamentSize;
        this.elitism = elitism;
    }
    
    public Population evolve(Population population) {
        Route[] newRoutes = new Route[population.getRoutes().length];
        int eliteOffset = 0;
        
        if (elitism) {
            newRoutes[0] = population.getFittest();
            eliteOffset = 1;
        }
        
        for (int i = eliteOffset; i < newRoutes.length; i++) {
            Route parent1 = tournamentSelection(population);
            Route parent2 = tournamentSelection(population);
            Route child = crossover(parent1, parent2);
            mutate(child);
            newRoutes[i] = child;
        }
        
        Arrays.sort(newRoutes, Comparator.comparingDouble(Route::getFitness).reversed());
        return new Population(newRoutes);
    }
    
    private Route tournamentSelection(Population population) {
        Route[] candidates = new Route[tournamentSize];
        for (int i = 0; i < tournamentSize; i++) {
            candidates[i] = population.getRoutes()[
                (int)(Math.random() * population.getRoutes().length)
            ];
        }
        Arrays.sort(candidates, Comparator.comparingDouble(Route::getFitness).reversed());
        return candidates[0];
    }
    
    private Route crossover(Route parent1, Route parent2) {
        City[] childCities = new City[parent1.getCities().length];
        int start = (int)(Math.random() * parent1.getCities().length);
        int end = (int)(Math.random() * parent1.getCities().length);
        
        if (start > end) {
            int temp = start;
            start = end;
            end = temp;
        }
        
        Set<City> usedCities = new HashSet<>();
        for (int i = start; i < end; i++) {
            childCities[i] = parent1.getCities()[i];
            usedCities.add(childCities[i]);
        }
        
        int currentIndex = 0;
        for (City city : parent2.getCities()) {
            if (!usedCities.contains(city)) {
                for (int j = 0; j < childCities.length; j++) {
                    if (childCities[j] == null) {
                        childCities[j] = city;
                        break;
                    }
                }
            }
        }
        return new Route(childCities);
    }
    
    private void mutate(Route route) {
        if (Math.random() < mutationRate) {
            int index1 = (int)(route.getCities().length * Math.random());
            int index2 = (int)(route.getCities().length * Math.random());
            
            City[] cities = route.getCities();
            City temp = cities[index1];
            cities[index1] = cities[index2];
            cities[index2] = temp;
        }
    }
}

public class TSPGeneticAlgorithm {
    public static void main(String[] args) {
        List<City> cities = IntStream.range(0, 25)
            .mapToObj(i -> new City((int)(Math.random()*100), (int)(Math.random()*100)))
            .collect(Collectors.toList());
        
        Population population = new Population(50, cities);
        GeneticAlgorithm ga = new GeneticAlgorithm(0.01, 5, true);
        
        for (int i = 0; i < 100; i++) {
            population = ga.evolve(population);
            System.out.printf("Generation %d: Best distance = %.2f%n", 
                i+1, population.getFittest().getDistance());
        }
        
        System.out.println("Final route: " + Arrays.toString(population.getFittest().getCities()));
    }
}
import java.util.*;
import java.time.*;
import java.nio.charset.StandardCharsets;

abstract class FileSystemNode {
    protected String name;
    protected Directory parent;
    protected LocalDateTime created;
    protected LocalDateTime modified;
    protected boolean readable = true;
    protected boolean writable = true;
    protected boolean executable = false;

    public FileSystemNode(String name, Directory parent) {
        this.name = name;
        this.parent = parent;
        this.created = LocalDateTime.now();
        this.modified = created;
    }

    public String getPath() {
        if (parent == null) return name;
        return parent.getPath() + "/" + name;
    }

    public abstract boolean isDirectory();

    // Getters and setters for permissions
    public void setPermissions(boolean read, boolean write, boolean exec) {
        this.readable = read;
        this.writable = write;
        this.executable = exec;
    }

    protected void updateModified() {
        this.modified = LocalDateTime.now();
    }
}

class Directory extends FileSystemNode {
    private Map<String, FileSystemNode> children = new HashMap<>();

    public Directory(String name, Directory parent) {
        super(name, parent);
    }

    @Override
    public boolean isDirectory() { return true; }

    public void addChild(FileSystemNode node) {
        if (!writable) throw new SecurityException("Write permission denied");
        children.put(node.name, node);
        updateModified();
    }

    public FileSystemNode getChild(String name) {
        if (!readable) throw new SecurityException("Read permission denied");
        return children.get(name);
    }

    public void removeChild(String name) {
        if (!writable) throw new SecurityException("Write permission denied");
        children.remove(name);
        updateModified();
    }

    public List<FileSystemNode> listChildren() {
        if (!readable) throw new SecurityException("Read permission denied");
        return new ArrayList<>(children.values());
    }
}

class File extends FileSystemNode {
    private byte[] content = new byte[0];

    public File(String name, Directory parent) {
        super(name, parent);
    }

    @Override
    public boolean isDirectory() { return false; }

    public void writeContent(String content) {
        if (!writable) throw new SecurityException("Write permission denied");
        this.content = content.getBytes(StandardCharsets.UTF_8);
        updateModified();
    }

    public String readContent() {
        if (!readable) throw new SecurityException("Read permission denied");
        return new String(content, StandardCharsets.UTF_8);
    }

    public void appendContent(String content) {
        if (!writable) throw new SecurityException("Write permission denied");
        byte[] newContent = new byte[this.content.length + content.getBytes().length];
        System.arraycopy(this.content, 0, newContent, 0, this.content.length);
        System.arraycopy(content.getBytes(), 0, newContent, this.content.length, content.getBytes().length);
        this.content = newContent;
        updateModified();
    }
}

class VirtualFileSystem {
    private Directory root = new Directory("", null);
    private Directory currentDirectory = root;

    public VirtualFileSystem() {
        // Create basic directory structure
        root.addChild(new Directory("home", root));
    }

    public void mkdir(String path) {
        Directory target = resolveDirectory(path);
        String[] parts = normalizePath(path).split("/");
        String dirName = parts[parts.length-1];
        
        if (target.getChild(dirName) != null) {
            throw new IllegalArgumentException("Directory already exists");
        }
        
        Directory newDir = new Directory(dirName, target);
        target.addChild(newDir);
    }

    public void touch(String path) {
        Directory target = resolveDirectory(path);
        String[] parts = normalizePath(path).split("/");
        String fileName = parts[parts.length-1];
        
        if (target.getChild(fileName) != null) {
            throw new IllegalArgumentException("File already exists");
        }
        
        File newFile = new File(fileName, target);
        target.addChild(newFile);
    }

    public void writeFile(String path, String content) {
        File file = resolveFile(path);
        file.writeContent(content);
    }

    public String readFile(String path) {
        File file = resolveFile(path);
        return file.readContent();
    }

    public void mv(String sourcePath, String destPath) {
        FileSystemNode node = resolveNode(sourcePath);
        Directory newParent = resolveDirectory(destPath);
        String newName = getLastPathComponent(destPath);

        // Remove from old parent
        node.parent.removeChild(node.name);
        
        // Add to new parent
        node.name = newName;
        node.parent = newParent;
        newParent.addChild(node);
    }

    private Directory resolveDirectory(String path) {
        FileSystemNode node = resolveNode(path);
        if (!node.isDirectory()) {
            throw new IllegalArgumentException("Path is not a directory");
        }
        return (Directory) node;
    }

    private File resolveFile(String path) {
        FileSystemNode node = resolveNode(path);
        if (node.isDirectory()) {
            throw new IllegalArgumentException("Path is a directory");
        }
        return (File) node;
    }

    private FileSystemNode resolveNode(String path) {
        String normalized = normalizePath(path);
        Directory current = path.startsWith("/") ? root : currentDirectory;
        
        for (String part : normalized.split("/")) {
            if (part.isEmpty()) continue;
            FileSystemNode next = current.getChild(part);
            if (next == null) throw new IllegalArgumentException("Path not found");
            if (!next.isDirectory()) {
                if (part.equals(normalized.split("/")[normalized.split("/").length-1])) {
                    return next;
                }
                throw new IllegalArgumentException("Invalid path");
            }
            current = (Directory) next;
        }
        return current;
    }

    private String normalizePath(String path) {
        if (path.startsWith("/")) {
            return path.substring(1);
        }
        return path;
    }

    private String getLastPathComponent(String path) {
        String[] parts = path.split("/");
        return parts[parts.length-1];
    }
}

// Example usage
public class FileSystemDemo {
    public static void main(String[] args) {
        VirtualFileSystem vfs = new VirtualFileSystem();
        
        vfs.mkdir("/home/user");
        vfs.touch("/home/user/document.txt");
        vfs.writeFile("/home/user/document.txt", "Hello Virtual File System!");
        
        System.out.println(vfs.readFile("/home/user/document.txt"));  // Hello Virtual File System!
        
        vfs.mv("/home/user/document.txt", "/home/user/renamed.txt");
        vfs.mkdir("/home/user/documents");
        vfs.mv("/home/user/renamed.txt", "/home/user/documents/renamed.txt");
    }
}