package master;

import java.io.*;
import java.net.*;
import java.util.*;


public class Master {

    // Lista me tis syndesei pros tous Workers (dhmiourgountai sthn ekkinhsh)
    private final List<WorkerConnection> workers = new ArrayList<>();

    // Syndesh pros ton Reducer
    private ReducerConnection reducer;

    // Port pou akouei o Master
    private final int port;

    public Master(int port, List<String[]> workerAddresses, String reducerHost, int reducerPort) {
        this.port = port;

        // syndesh me kathe Worker kata to initialization
        System.out.println("[Master] Connecting to " + workerAddresses.size() + " workers...");
        for (String[] addr : workerAddresses) {
            String host = addr[0];
            int wPort   = Integer.parseInt(addr[1]);
            try {
                WorkerConnection wc = new WorkerConnection(host, wPort);
                workers.add(wc);
                System.out.println("[Master] Connected to worker at " + host + ":" + wPort);
            } catch (IOException e) {
                System.err.println("[Master] WARNING: Could not connect to worker " + host + ":" + wPort);
            }
        }

        // Syndesh me ton Reducer
        try {
            reducer = new ReducerConnection(reducerHost, reducerPort);
        } catch (IOException e) {
            System.err.println("[Master] WARNING: Could not connect to Reducer at "
                + reducerHost + ":" + reducerPort + " — stats/search will be limited.");
        }

        System.out.println("[Master] Ready with " + workers.size() + " workers.");
    }

    public ReducerConnection getReducer() { return reducer; }

    /**
     * Κύρια λειτουργία: ανοίγει ServerSocket και δέχεται συνδέσεις.
     * Κάθε σύνδεση εξυπηρετείται από ξεχωριστό thread (ClientHandler).
     */
    public void start() throws IOException {
        ServerSocket serverSocket = new ServerSocket(port);
        System.out.println("[Master] Listening on port " + port + "...");

        while (true) {
            Socket clientSocket = serverSocket.accept();
            System.out.println("[Master] New connection from " + clientSocket.getInetAddress());

            // Ένας νέος thread για κάθε client — ακριβώς όπως στο φροντιστήριο
            ClientHandler handler = new ClientHandler(clientSocket, workers, reducer);
            handler.start();
        }
    }

    /**
     * Hash routing: epilegei Worker me bash to GameName.
     * NodeId = |H(gameName)| mod numberOfWorkers
     * einai static wste na to xrhsimopoiei kai o ClientHandler.
     */
    public static int getWorkerIndex(String gameName, int numberOfWorkers) {
        return Math.abs(gameName.hashCode()) % numberOfWorkers;
    }
    public static int getReplicaIndex(String gameName, int numberOfWorkers) {
    // Ο replica είναι ο επόμενος Worker από τον primary
    // π.χ. αν primary=0 → replica=1, αν primary=2 → replica=0
    if (numberOfWorkers < 2) return 0; // δεν υπάρχει replica
    return (getWorkerIndex(gameName, numberOfWorkers) + 1) % numberOfWorkers;
}

    // ── main ────────────────────────────────────────────────────────
    public static void main(String[] args) {
        if (args.length < 3) {
            System.out.println("Usage: java master.Master <port> <reducerHost:port> <workerHost1:port1> ...");
            System.out.println("Example: java master.Master 5000 localhost:7001 localhost:6001 localhost:6002");
            return;
        }

        int masterPort = Integer.parseInt(args[0]);

        // Dieuthinsh Reducer
        String[] reducerParts = args[1].split(":");
        String reducerHost = reducerParts[0];
        int    reducerPort = Integer.parseInt(reducerParts[1]);

        // Dieuthinseis Workers
        List<String[]> workerAddresses = new ArrayList<>();
        for (int i = 2; i < args.length; i++) {
            String[] parts = args[i].split(":");
            if (parts.length != 2) {
                System.err.println("Invalid worker address: " + args[i] + " (expected host:port)");
                return;
            }
            workerAddresses.add(parts);
        }

        Master master = new Master(masterPort, workerAddresses, reducerHost, reducerPort);
        try {
            master.start();
        } catch (IOException e) {
            System.err.println("[Master] Fatal error: " + e.getMessage());
        }
    }
}