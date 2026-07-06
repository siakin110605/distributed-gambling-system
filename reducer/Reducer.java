package reducer;

import java.io.*;
import java.net.*;

/**
 * Reducer TCP Server
 *
 * Χρήση: java reducer.Reducer <port>
 * Παράδειγμα: java reducer.Reducer 7001
 *
 * Ο Reducer:
 *  1. Ακούει για συνδέσεις από τον Master
 *  2. Για κάθε σύνδεση δημιουργεί ένα ReduceHandler thread
 *  3. Ο ReduceHandler συγχωνεύει τα partial results και επιστρέφει το τελικό
 */
public class Reducer {

    private final int port;

    public Reducer(int port) {
        this.port = port;
    }

    public void start() throws IOException {
        ServerSocket serverSocket = new ServerSocket(port);
        System.out.println("[Reducer] Listening on port " + port + "...");

        while (true) {
            Socket clientSocket = serverSocket.accept();
            System.out.println("[Reducer] Master connected from " + clientSocket.getInetAddress());

            // Ένας νέος thread για κάθε σύνδεση — ίδιο pattern με Master
            ReduceHandler handler = new ReduceHandler(clientSocket);
            handler.start();
        }
    }

    public static void main(String[] args) {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 7001;

        Reducer reducer = new Reducer(port);
        try {
            reducer.start();
        } catch (IOException e) {
            System.err.println("[Reducer] Fatal error: " + e.getMessage());
        }
    }
}