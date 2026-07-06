package test;

import java.io.*;
import java.net.*;

/**
 * DummyWorker — προσωρινός Worker για να τεστάρουμε τον Master.
 * Δέχεται οποιοδήποτε μήνυμα και απαντάει "OK|<μήνυμα που έλαβε>"
 *
 * Χρήση: java test.DummyWorker <port>
 * Παράδειγμα: java test.DummyWorker 6001
 */
public class DummyWorker {

    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 6001;

        ServerSocket serverSocket = new ServerSocket(port);
        System.out.println("[DummyWorker] Listening on port " + port + "...");

        while (true) {
            Socket socket = serverSocket.accept();
            System.out.println("[DummyWorker] Master connected!");

            // enas thread ana syndesh  (ο Master syndeetai mia fora)
            new Thread(() -> {
                try (
                    BufferedReader in  = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                    PrintWriter    out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream()), true)
                ) {
                    String line;
                    while ((line = in.readLine()) != null) {
                        System.out.println("[DummyWorker] Received: " + line);
                        out.println("OK|" + line);   // απαντάει πάντα OK
                    }
                } catch (IOException e) {
                    System.out.println("[DummyWorker] Connection closed.");
                }
            }).start();
        }
    }
}