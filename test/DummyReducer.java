package test;

import java.io.*;
import java.net.*;

/**
 * DummyReducer — προσωρινός Reducer για testing.
 * Δέχεται partial results από τον Master και επιστρέφει "RESULT|<ό,τι έλαβε>"
 *
 * Χρήση: java test.DummyReducer <port>
 * Παράδειγμα: java test.DummyReducer 7001
 */
public class DummyReducer {

    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 7001;

        ServerSocket serverSocket = new ServerSocket(port);
        System.out.println("[DummyReducer] Listening on port " + port + "...");

        while (true) {
            Socket socket = serverSocket.accept();
            System.out.println("[DummyReducer] Master connected!");

            new Thread(() -> {
                try (
                    BufferedReader in  = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                    PrintWriter    out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream()), true)
                ) {
                    String line;
                    while ((line = in.readLine()) != null) {
                        System.out.println("[DummyReducer] Received: " + line);


                        out.println("RESULT|" + line);
                    }
                } catch (IOException e) {
                    System.out.println("[DummyReducer] Connection closed.");
                }
            }).start();
        }
    }
}