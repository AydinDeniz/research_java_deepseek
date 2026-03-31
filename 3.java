import java.io.*;
import java.lang.reflect.*;
import java.net.*;
import java.util.*;

interface Plugin {
    String getName();
    void execute();
}

class PluginManager {
    private List<Plugin> plugins = new ArrayList<>();
    private static final String PLUGIN_DIR = "plugins";

    public void loadPlugins() throws Exception {
        File dir = new File(PLUGIN_DIR);
        for (File jar : Objects.requireNonNull(dir.listFiles(f -> f.getName().endsWith(".jar")))) {
            URLClassLoader loader = new URLClassLoader(new URL[]{jar.toURI().toURL()});
            Enumeration<URL> resources = loader.getResources("META-INF/plugin-info.txt");
            
            while (resources.hasMoreElements()) {
                URL resource = resources.nextElement();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(resource.openStream()))) {
                    String className = reader.readLine();
                    Class<?> clazz = loader.loadClass(className);
                    if (Plugin.class.isAssignableFrom(clazz)) {
                        Plugin plugin = (Plugin) clazz.getDeclaredConstructor().newInstance();
                        plugins.add(plugin);
                    }
                }
            }
        }
    }

    public void executePlugins() {
        plugins.forEach(Plugin::execute);
    }

    public List<Plugin> getLoadedPlugins() {
        return Collections.unmodifiableList(plugins);
    }
}

public class PluggableApp {
    public static void main(String[] args) {
        PluginManager manager = new PluginManager();
        try {
            manager.loadPlugins();
            System.out.println("Loaded plugins: " + manager.getLoadedPlugins().size());
            manager.executePlugins();
        } catch (Exception e) {
            System.err.println("Plugin loading failed: " + e.getMessage());
        }
    }
}

// Example plugin implementation (would be in separate JAR)
/*
public class HelloPlugin implements Plugin {
    public String getName() { return "Hello Plugin"; }
    public void execute() { System.out.println("Hello from plugin!"); }
}

public class CalculatorPlugin implements Plugin {
    public String getName() { return "Calculator Plugin"; }
    public void execute() { System.out.println("2 + 2 = " + (2+2)); }
}
*/