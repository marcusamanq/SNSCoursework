package chat;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

public class ChatClient {

    public static void main(String[] args) throws IOException {
        // where the server is, defaults to this computer on 5050
        // for level 4 pass the server laptops ip as the first argument
        String host = args.length > 0 ? args[0] : "localhost";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 5050;
            
        // reads what the user types
        BufferedReader keyboard = new BufferedReader(
            new InputStreamReader(System.in, StandardCharsets.UTF_8));

        // get name before connecting, quit if it's blank
        System.out.print("Enter your name: ");
        String name = keyboard.readLine();
        if (name == null || name.isBlank()) return;
        
        // connect, socket closes automatically when this block ends
        try (Socket socket = createSocket(host, port)) {
            // in and out are never closed directly
            // the reader thread is stuck inside in.readLine() most of the time, closing 'in' from here would deadlock
            // closing the socket at the end of the try is enough to stop it
            BufferedReader in = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            // 'true' = auto-flush, each line is sent as soon as you press enter
            PrintWriter out = new PrintWriter(
                new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);

            // first line sent is the username
            out.println(name.strip());

            // thread 1 prints anything the server sends as soon as it arrives
            Thread reader = new Thread(() -> {
                try {
                    String line;
                    // readLine() waits for the next line, returns null when the server closes the connection
                    while ((line = in.readLine()) != null) {
                        System.out.println(line);
                    }
                } catch (IOException ignored) {
                    // socket got closed, either by /quit or by the server
                }
                System.out.println("Disconnected from server.");
                System.exit(0);   // kills main thread, it might still be waiting for keyboard input
            });
            reader.start();

            // thread 2 sends whatever the user types
            // two threads so messages can come in while you're still typing
            System.out.println("Connected. Type messages, or /quit to leave.");
            String line;
            while ((line = keyboard.readLine()) != null) {
                if (line.equalsIgnoreCase("/quit")) break;   // leaving the loop closes the socket, server sees us leave
                out.println(line);
            }
        }
    }
    // level 2 changes this method
    static Socket createSocket(String host, int port) throws IOException {
    	// old method used by Ryan in level 1 below
//        return new Socket(host, port);
    	// updated
    	SSLSocketFactory sslsf = (SSLSocketFactory) SSLSocketFactory.getDefault();
    	
    	SSLSocket socket = (SSLSocket) sslsf.createSocket(host, port);
    	
    	try {
    		socket.startHandshake();
    		return socket;
    	} catch (IOException e) {
    		socket.close();
    		throw e;
    	}
    		
    }
}
