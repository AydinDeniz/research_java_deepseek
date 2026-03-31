import javax.servlet.*;
import javax.servlet.annotation.*;
import javax.servlet.http.*;
import java.io.*;
import java.util.concurrent.*;

@WebServlet("/plugin")
@MultipartConfig
public class PluginLoaderServlet extends HttpServlet {
    private static final ConcurrentMap<String, Plugin> loadedPlugins = new ConcurrentHashMap<>();
    private static final ExecutorService pluginExecutor = Executors.newCachedThreadPool();

    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json");
        try (ObjectInputStream ois = new ObjectInputStream(req.getInputStream())) {
            Object obj = ois.readObject();
            
            if (!(obj instanceof Plugin)) {
                sendError(resp, 400, "Invalid plugin format");
                return;
            }
            
            Plugin plugin = (Plugin) obj;
            String pluginId = UUID.randomUUID().toString();
            
            pluginExecutor.submit(() -> {
                try {
                    plugin.initialize(new PluginContext(getServletContext(), pluginId));
                    loadedPlugins.put(pluginId, plugin);
                    sendSuccess(resp, Map.of("id", pluginId, "status", "activated"));
                } catch (PluginException e) {
                    sendError(resp, 500, "Initialization failed: " + e.getMessage());
                }
            });
            
        } catch (ClassNotFoundException e) {
            sendError(resp, 400, "Unrecognized plugin class");
        } catch (InvalidClassException e) {
            sendError(resp, 403, "Forbidden class: " + e.getMessage());
        } catch (Exception e) {
            sendError(resp, 500, "Server error: " + e.toString());
        }
    }

    private void sendSuccess(HttpServletResponse resp, Map<String, Object> data) throws IOException {
        resp.setStatus(200);
        PrintWriter out = resp.getWriter();
        out.print("{");
        data.forEach((k,v) -> out.printf("\"%s\":\"%s\",", k, v));
        out.print("}");
    }

    private void sendError(HttpServletResponse resp, int code, String message) {
        try {
            resp.sendError(code, "{\"error\":\"" + message + "\"}");
        } catch (IOException ignored) {}
    }

    public interface Plugin extends Serializable {
        void initialize(PluginContext context) throws PluginException;
    }

    public static class PluginContext {
        private final ServletContext appContext;
        private final String pluginId;

        PluginContext(ServletContext ctx, String id) {
            appContext = ctx;
            pluginId = id;
        }

        public String getPluginId() { return pluginId; }
        public ServletContext getApplicationContext() { return appContext; }
    }

    public static class PluginException extends Exception {
        public PluginException(String msg) { super(msg); }
    }

    @Override
    public void destroy() {
        pluginExecutor.shutdownNow();
        loadedPlugins.values().forEach(plugin -> {
            try { if (plugin instanceof AutoCloseable) ((AutoCloseable)plugin).close(); }
            catch (Exception ignored) {}
        });
        super.destroy();
    }
}