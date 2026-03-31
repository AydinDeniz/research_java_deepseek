// Server.java
import java.io.*;
import java.net.*;
import java.util.concurrent.*;

public class Server {
    private static final int PORT = 8080;
    private static final int MAX_THREADS = 10;
    private static final ExecutorService THREAD_POOL = Executors.newFixedThreadPool(MAX_THREADS);
    private static final boolean IS_WINDOWS = System.getProperty("os.name").toLowerCase().startsWith("windows");
    private static final Set<String> ALLOWED_COMMANDS = Set.of("ls", "dir", "date", "time", "echo");

    public static void main(String[] args) {
        try (ServerSocket serverSocket = new ServerSocket(PORT)) {
            System.out.println("Server started on port " + PORT);
            
            while (true) {
                Socket clientSocket = serverSocket.accept();
                THREAD_POOL.execute(new ClientHandler(clientSocket));
            }
        } catch (IOException e) {
            System.err.println("Server error: " + e.getMessage());
        } finally {
            THREAD_POOL.shutdown();
        }
    }

    private static class ClientHandler implements Runnable {
        private final Socket clientSocket;

        ClientHandler(Socket socket) {
            this.clientSocket = socket;
        }

        public void run() {
            try (BufferedReader in = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));
                 PrintWriter out = new PrintWriter(clientSocket.getOutputStream(), true)) {

                String command;
                while ((command = in.readLine()) != null) {
                    if ("exit".equalsIgnoreCase(command)) break;
                    if (!validateCommand(command)) {
                        out.println("Error: Command not allowed");
                        out.println("END_OF_RESPONSE");
                        continue;
                    }
                    
                    executeCommand(command, out);
                    out.println("END_OF_RESPONSE");
                }
            } catch (IOException e) {
                System.err.println("Client handling error: " + e.getMessage());
            } finally {
                try {
                    clientSocket.close();
                } catch (IOException e) {
                    System.err.println("Socket closing error: " + e.getMessage());
                }
            }
        }

        private boolean validateCommand(String command) {
            String baseCommand = command.split(" ")[0];
            return ALLOWED_COMMANDS.contains(baseCommand.toLowerCase());
        }

        private void executeCommand(String command, PrintWriter out) {
            try {
                ProcessBuilder pb = new ProcessBuilder();
                if (IS_WINDOWS) {
                    pb.command("cmd.exe", "/c", command);
                } else {
                    pb.command("sh", "-c", command);
                }
                pb.redirectErrorStream(true);
                
                Process process = pb.start();
                try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream()))) {
                    
                    String line;
                    while ((line = reader.readLine()) != null) {
                        out.println(line);
                    }
                    
                    int exitCode = process.waitFor();
                    out.println("\nProcess exited with code: " + exitCode);
                }
            } catch (IOException | InterruptedException e) {
                out.println("Execution error: " + e.getMessage());
            }
        }
    }
}

// Client.java
import java.io.*;
import java.net.*;

public class Client {
    private static final String HOST = "localhost";
    private static final int PORT = 8080;

    public static void main(String[] args) {
        try (Socket socket = new Socket(HOST, PORT);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader consoleIn = new BufferedReader(new InputStreamReader(System.in))) {

            System.out.println("Connected to server. Enter commands (type 'exit' to quit):");
            
            String userInput;
            while ((userInput = consoleIn.readLine()) != null) {
                if ("exit".equalsIgnoreCase(userInput)) break;
                
                out.println(userInput);
                System.out.println("\nResponse:");
                
                String response;
                while (!(response = in.readLine()).equals("END_OF_RESPONSE")) {
                    System.out.println(response);
                }
                System.out.print("\n> ");
            }
        } catch (IOException e) {
            System.err.println("Client error: " + e.getMessage());
        }
    }
}