package worker;

import java.io.*;
import java.net.*;
import java.util.*;

/**
 * Worker TCP Server
 *
 * Χρήση: java worker.Worker <port> <srgHost:srgPort>
 * Παράδειγμα: java worker.Worker 6001 localhost:8001
 *
 * Ο Worker:
 *  1. Ανοίγει ServerSocket και περιμένει συνδέσεις από τον Master
 *  2. Για κάθε σύνδεση δημιουργεί ένα WorkerHandler thread
 *  3. Διαχειρίζεται GameStore και PlayerStore στη μνήμη
 *  4. Για κάθε παιχνίδι που προστίθεται, δημιουργεί SRGClient
 */
public class Worker {

    private final int    port;
    private final String srgHost;
    private final int    srgPort;

    // koines domes dedomenwn — shared metaxy olwn twn WorkerHandler threads
    private final GameStore   gameStore   = new GameStore();
    private final PlayerStore playerStore = new PlayerStore();

    // Map: gameName → SRGClient
    private final Map<String, SRGClient> srgClients = new HashMap<>();

    public Worker(int port, String srgHost, int srgPort) {
        this.port    = port;
        this.srgHost = srgHost;
        this.srgPort = srgPort;
    }

    // ── kyria leitourgia────────────────────────────────────────────
    public void start() throws IOException {
        ServerSocket serverSocket = new ServerSocket(port);
        System.out.println("[Worker] Listening on port " + port + "...");
        System.out.println("[Worker] SRG at " + srgHost + ":" + srgPort);

        while (true) {
            Socket clientSocket = serverSocket.accept();
            System.out.println("[Worker] Master connected from "
                + clientSocket.getInetAddress());

            // enas neos thread gia kathe syndesh apo ton Master
            WorkerHandler handler = new WorkerHandler(
                clientSocket, gameStore, playerStore, srgClients, this
            );
            handler.start();
        }
    }

    // ── dhmiourgia SRGClient gia neo paixnidi ───────────────────────
    /**
     * Καλείται όταν προστίθεται νέο παιχνίδι.
     * Δημιουργεί και ξεκινά τον SRGClient (producer thread) για αυτό.
     *
     * ΠΡΟΣΟΧΗ: synchronized γιατί πολλά threads μπορεί να προσθέτουν
     * παιχνίδια ταυτόχρονα.
     */
    public synchronized void registerSRGClient(String gameName, String hashKey) {
        if (srgClients.containsKey(gameName)) return; // hdh yparxei

        SRGClient srg = new SRGClient(srgHost, srgPort, hashKey, gameName);
        srg.start(); // xekina ton producer thread
        srgClients.put(gameName, srg);
        System.out.println("[Worker] SRGClient started for game: " + gameName);
    }

    // ── main ────────────────────────────────────────────────────────
    public static void main(String[] args) {
        if (args.length < 2) {
            System.out.println("Usage: java worker.Worker <port> <srgHost:srgPort>");
            System.out.println("Example: java worker.Worker 6001 localhost:8001");
            return;
        }

        int port = Integer.parseInt(args[0]);

        String[] srgParts = args[1].split(":");
        String srgHost = srgParts[0];
        int    srgPort = Integer.parseInt(srgParts[1]);

        Worker worker = new Worker(port, srgHost, srgPort);
        try {
            worker.start();
        } catch (IOException e) {
            System.err.println("[Worker] Fatal error: " + e.getMessage());
        }
    }
}