package srg;

import java.io.*;
import java.net.*;

/**
 * SRGServer — Secure Random Generator TCP Server
 *
 * Χρήση: java srg.SRGServer <port>
 * Παράδειγμα: java srg.SRGServer 8001
 *
 * Ο SRGServer:
 *  1. Ανοίγει ServerSocket και περιμένει συνδέσεις από Workers
 *  2. Για κάθε σύνδεση δημιουργεί ένα SRGHandler thread
 *  3. Κάθε SRGHandler παράγει τυχαίους αριθμούς με SHA-256 επαλήθευση
 */
public class SRGServer {

    private final int port;

    public SRGServer(int port) {
        this.port = port;
    }

    public void start() throws IOException {
        ServerSocket serverSocket = new ServerSocket(port);
        System.out.println("[SRGServer] Listening on port " + port + "...");

        while (true) {
            Socket clientSocket = serverSocket.accept();
            System.out.println("[SRGServer] Worker connected from "
                + clientSocket.getInetAddress());

            // Ένας νέος thread για κάθε Worker — ίδιο pattern με Master/Worker
            SRGHandler handler = new SRGHandler(clientSocket);
            handler.start();
        }
    }

    public static void main(String[] args) {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8001;

        SRGServer server = new SRGServer(port);
        try {
            server.start();
        } catch (IOException e) {
            System.err.println("[SRGServer] Fatal error: " + e.getMessage());
        }
    }
}