package chat;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLServerSocketFactory;

public class ChatServer {
    static final int DEFAULT_PORT = 5050;
    // level 3: stop message spam, length and frequency
    static final int MAX_MESSAGE_LENGTH = 500;   // characters per message
    static final long MIN_GAP_MS = 500;          // at most 2 messages a second

// display everyone connected, 
// CopyOnArrayWrite works with threads - a client can leave while the list is being broadcast
    private static final List<ClientHandler> clients = new CopyOnWriteArrayList<>();

    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : DEFAULT_PORT;

        try (ServerSocket server = createServerSocket(port)) {
            System.out.println("Chat server listening on port " + port);
            while (true) {
                Socket socket = server.accept();               // waits until a client connects
                new Thread(new ClientHandler(socket)).start(); // one thread per client
            }
        }
    }

    // will change in level 2 probably
    // old code (Ryan)
    static ServerSocket createServerSocket(int port) throws IOException {
//        return new ServerSocket(port);
// new code using Secure Socket setup
    	
    	// creating secure server sockets 
    	SSLServerSocketFactory sslssf = (SSLServerSocketFactory) SSLServerSocketFactory.getDefault();
    	
    	// creating listening socket on default port which is 5050
    	SSLServerSocket serverSocket = (SSLServerSocket) sslssf.createServerSocket(port);
    	
    	return serverSocket;
        
    }
	 // level 3: unique usernames
	 // synchronised in case two people attempt at the same time
	 static synchronized boolean addIfNameFree(ClientHandler newClient) {
	     for (ClientHandler c : clients) {
	         if (c.name.equalsIgnoreCase(newClient.name)) {
	             return false;
	         }
	     }
	     clients.add(newClient);
	     return true;
 }
    
    // send a message to every connected user, send to server
    static void broadcast(String message) {
        System.out.println(message);
        for (ClientHandler client : clients) {
            client.send(message);
        }
    }

    // one thread for each user
    static class ClientHandler implements Runnable {
        private final Socket socket;
        private PrintWriter out;
        private String name;

        ClientHandler(Socket socket) {
            this.socket = socket;
        }

        @Override
        public void run() {
            try {
                // wrap the sockets byte streams so we can read/write lines of UTF-8 text.
                BufferedReader in = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                // 'true' = auto-flush, so each line is sent immediately.
                out = new PrintWriter(
                    new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);

                // first line in is their username
                // we can make names unique but level 3 asks for something like that anyway
                name = in.readLine();
                if (name == null || name.isBlank()) return;   // left without giving a name
                name = name.strip();
                if (name.length() > 20) name = name.substring(0, 20);

                // level 3: refuse username if someone online is already using it
                if (!addIfNameFree(this)) {
                    out.println("*** The username " + name + " is already taken, please try a different one ***");
                    return;
                }
                broadcast("*** " + name + " joined the chat ***");

                String line;
                long lastMessageTime = 0;   // level 3: last message sent, for speed limit
                // every line after a username is sent to all
                // readLine() waits for the next line and returns null when the client disconnects
                // name is added by the server after the fact so the client cant pretend
                while ((line = in.readLine()) != null) {
                    if (line.isBlank()) continue;

                    // lvl 3: block messages that are too long
                    if (line.length() > MAX_MESSAGE_LENGTH) {
                        send("*** Message not sent: max " + MAX_MESSAGE_LENGTH + " characters ***");
                        continue;
                    }

                    // lvl 3: block messages sent too quickly after the last one
                    long now = System.currentTimeMillis();
                    if (now - lastMessageTime < MIN_GAP_MS) {
                        send("*** Message not sent: you are sending too fast ***");
                        continue;
                    }
                    lastMessageTime = now;

                    broadcast("[" + name + "] " + line);
                }
                
            } catch (IOException e) {
                // if client crashes, catch
            } finally {
                // remove() returns true only if they had properly joined, so there's no "left" message for someone who never gave a name.
                if (clients.remove(this)) {
                    broadcast("*** " + name + " left the chat ***");
                }
                try { socket.close(); } catch (IOException ignored) { }
            }
        }

        // sends a line to one user, called via broadcast in client
        void send(String message) {
            out.println(message);
            
            // checkError closes the socket if write fails, above removes client if this happens
            if (out.checkError()) {
                try { socket.close(); } catch (IOException ignored) { }
            }
        }
    }
}