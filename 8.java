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