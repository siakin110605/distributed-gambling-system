package master;

import java.io.*;
import java.net.*;
import java.util.*;

/**
 * ClientHandler — ένας thread για κάθε client που συνδέεται στον Master.
 *
 * Πρωτόκολλο:
 *   ADD_GAME|<json>                          → OK ή ERROR
 *   REMOVE_GAME|<gameName>                   → OK ή ERROR
 *   EDIT_RISK|<gameName>|<newRisk>           → OK ή ERROR
 *   SEARCH|<playerId>|<stars>|<risk>|<bet>   → RESULT|game1Json;game2Json;...
 *   PLAY|<playerId>|<gameName>|<betAmount>   → WIN|amount ή LOSS|amount
 *   ADD_BALANCE|<playerId>|<amount>          → OK|newBalance
 *   STATS_PROVIDER|<providerName>            → RESULT|game1:+100,...,Total:+X FUN
 *   STATS_PLAYER|<playerId>                  → RESULT|Total Profit/Loss: X FUN
 */
public class ClientHandler extends Thread {

    private final Socket clientSocket;
    private final List<WorkerConnection> workers;
    private final ReducerConnection reducer;

    public ClientHandler(Socket clientSocket, List<WorkerConnection> workers, ReducerConnection reducer) {
        this.clientSocket = clientSocket;
        this.workers = workers;
        this.reducer = reducer;
    }

    @Override
    public void run() {
        try (
            BufferedReader in  = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));
            PrintWriter    out = new PrintWriter(new OutputStreamWriter(clientSocket.getOutputStream()), true)
        ) {
            String line;
            while ((line = in.readLine()) != null) {
                System.out.println("[Master] Received: " + line);
                String response = handleMessage(line);
                out.println(response);
            }
        } catch (IOException e) {
            System.err.println("[Master] Client disconnected: " + e.getMessage());
        } finally {
            try { clientSocket.close(); } catch (IOException ignored) {}
        }
    }

    private String handleMessage(String message) {
        String[] parts = message.split("\\|");
        String command = parts[0].toUpperCase();

        try {
            switch (command) {
                case "ADD_GAME":        return handleAddGame(parts);
                case "REMOVE_GAME":     return handleRemoveGame(parts);
                case "EDIT_RISK":       return handleEditRisk(parts);
                case "SEARCH":          return handleSearch(parts);
                case "PLAY":            return handlePlay(parts);
                case "ADD_BALANCE":     return handleAddBalance(parts);
                case "STATS_PROVIDER":  return handleStatsProvider(parts);
                case "STATS_PLAYER":    return handleStatsPlayer(parts);
                case "RATE_GAME":       return handleRateGame(parts);
                default:                return "ERROR|Unknown command: " + command;
            }
        } catch (Exception e) {
            return "ERROR|" + e.getMessage();
        }
    }

    private String handleAddGame(String[] parts) throws IOException {
    String json = parts[1];
    String gameName = extractJsonField(json, "GameName");
    if (gameName == null) return "ERROR|Missing GameName in JSON";

    int primaryIdx = Master.getWorkerIndex(gameName, workers.size());
    int replicaIdx = Master.getReplicaIndex(gameName, workers.size());

    // Στέλνουμε στον primary
    System.out.println("[Master] Routing game '" + gameName 
        + "' to primary=" + primaryIdx + " replica=" + replicaIdx);
    String result = workers.get(primaryIdx).sendAndReceive("ADD_GAME|" + json);

    // Στέλνουμε και στον replica (αν υπάρχει δεύτερος Worker)
    if (workers.size() > 1 && replicaIdx != primaryIdx) {
        workers.get(replicaIdx).sendAndReceive("ADD_GAME|" + json);
        System.out.println("[Master] Replicated game '" + gameName 
            + "' to replica=" + replicaIdx);
    }

    return result;
}

    private String handleRemoveGame(String[] parts) throws IOException {
    String gameName = parts[1];
    int primaryIdx = Master.getWorkerIndex(gameName, workers.size());
    int replicaIdx = Master.getReplicaIndex(gameName, workers.size());

    String result = workers.get(primaryIdx).sendAndReceive("REMOVE_GAME|" + gameName);

    if (workers.size() > 1 && replicaIdx != primaryIdx) {
        workers.get(replicaIdx).sendAndReceive("REMOVE_GAME|" + gameName);
    }
    return result;
}
    private String handleEditRisk(String[] parts) throws IOException {
    String gameName = parts[1];
    String newRisk  = parts[2];
    int primaryIdx = Master.getWorkerIndex(gameName, workers.size());
    int replicaIdx = Master.getReplicaIndex(gameName, workers.size());

    String result = workers.get(primaryIdx)
        .sendAndReceive("EDIT_RISK|" + gameName + "|" + newRisk);

    if (workers.size() > 1 && replicaIdx != primaryIdx) {
        workers.get(replicaIdx)
            .sendAndReceive("EDIT_RISK|" + gameName + "|" + newRisk);
    }
    return result;
}
    private String handlePlay(String[] parts) throws IOException {
    if (parts.length < 4) return "ERROR|Invalid PLAY format";

    String playerId  = parts[1];
    String gameName  = parts[2];
    String betAmount = parts[3];

    try {
        double bet = Double.parseDouble(betAmount);
        if (bet <= 0) return "ERROR|Bet must be positive";
    } catch (NumberFormatException e) {
        return "ERROR|Invalid bet amount: " + betAmount;
    }

    int primaryIdx = Master.getWorkerIndex(gameName, workers.size());
    int replicaIdx = Master.getReplicaIndex(gameName, workers.size());

    String response;
    int servedBy;

    // Δοκιμάζουμε πρώτα τον primary
    try {
        System.out.println("[Master] PLAY: player=" + playerId
            + " game=" + gameName + " -> primary=" + primaryIdx);
        response = workers.get(primaryIdx)
            .sendAndReceive("PLAY|" + playerId + "|" + gameName + "|" + betAmount);
        servedBy = primaryIdx;
        System.out.println("[Master] PLAY result: " + response);
    } catch (IOException e) {
        // Primary έπεσε → failover στον replica
        System.out.println("[Master] Primary worker " + primaryIdx
            + " failed! Failing over to replica=" + replicaIdx);
        response = workers.get(replicaIdx)
            .sendAndReceive("PLAY|" + playerId + "|" + gameName + "|" + betAmount);
        servedBy = replicaIdx;
        System.out.println("[Master] PLAY result from replica: " + response);
    }

    // Active replication: ο κόμβος που ΔΕΝ εξυπηρέτησε το ποντάρισμα πρέπει
    // να μάθει το αποτέλεσμα, αλλιώς τα στατιστικά του (game/player profit)
    // μένουν εκτός συγχρονισμού και χάνονται αν πέσει ο κόμβος που τα έχει.
    if (workers.size() > 1 && replicaIdx != primaryIdx
            && response != null && (response.startsWith("WIN|") || response.startsWith("LOSS|"))) {
        int otherIdx = (servedBy == primaryIdx) ? replicaIdx : primaryIdx;
        replicateBetOutcome(otherIdx, playerId, gameName, betAmount, response);
    }

    return response;
}

    // ── replicateBetOutcome: sygxronismos apotelesmatos se ton allo komvo ──
    private void replicateBetOutcome(int workerIdx, String playerId, String gameName,
                                      String betAmount, String playResponse) {
        double winAmount = playResponse.startsWith("WIN|")
            ? Double.parseDouble(playResponse.substring("WIN|".length()))
            : 0.0;
        try {
            workers.get(workerIdx).sendAndReceive(
                "REPLICATE_BET|" + playerId + "|" + gameName + "|" + betAmount + "|" + winAmount);
            System.out.println("[Master] Replicated bet outcome to worker " + workerIdx);
        } catch (IOException e) {
            System.out.println("[Master] Could not replicate bet outcome to worker "
                + workerIdx + ": " + e.getMessage());
        }
    }

    // ── ADD_BALANCE: broadcast σε ΟΛΟΥΣ τους Workers παράλληλα ──────
    // Όλοι οι Workers πρέπει να γνωρίζουν το balance για να επαληθεύουν πονταρίσματα
    private String handleAddBalance(String[] parts) throws IOException {
        if (parts.length < 3) return "ERROR|Invalid ADD_BALANCE format";

        String playerId = parts[1];
        String amount   = parts[2];

        try {
            double amt = Double.parseDouble(amount);
            if (amt <= 0) return "ERROR|Amount must be positive";
        } catch (NumberFormatException e) {
            return "ERROR|Invalid amount: " + amount;
        }

        // Broadcast σε όλους παράλληλα (ίδιο pattern με MapReduce)
        List<MapThread> threads = new ArrayList<>();
        for (WorkerConnection wc : workers) {
            MapThread t = new MapThread(wc, "ADD_BALANCE|" + playerId + "|" + amount);
            threads.add(t);
            t.start();
        }

        for (MapThread t : threads) {
            try { t.join(); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }

        System.out.println("[Master] ADD_BALANCE: player=" + playerId + " amount=" + amount);
        String resp = threads.isEmpty() ? null : threads.get(0).getResult();
        return resp != null ? resp : "OK|" + amount;
    }

    // ── SEARCH: MapReduce → Reducer → RESULT ────────────────────────
    private String handleSearch(String[] parts) throws IOException {
        String filterMsg = String.join("|", parts);

        // MAP: κάθε Worker επεξεργάζεται τα φίλτρα παράλληλα
        List<MapThread> mapThreads = new ArrayList<>();
        for (WorkerConnection wc : workers) {
            MapThread t = new MapThread(wc, filterMsg);
            mapThreads.add(t);
            t.start();
        }

        // COLLECT: περιμένουμε όλους (join)
        StringBuilder partialResults = new StringBuilder();
        for (MapThread t : mapThreads) {
            try {
                t.join();
                if (t.getResult() != null && !t.getResult().isEmpty()) {
                    String result = t.getResult();
                    // Αφαιρούμε το RESULT| prefix που προσθέτει ο Worker
                    if (result.startsWith("RESULT|")) {
                        result = result.substring("RESULT|".length());
                    }
                    if (!result.isEmpty()) {
                        partialResults.append(result);
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        // REDUCE: στέλνουμε στον Reducer
        if (reducer != null) {
            return reducer.reduce("REDUCE_SEARCH|" + partialResults.toString());
        }
        return "RESULT|" + partialResults.toString();
    }

    // ── STATS_PROVIDER / STATS_PLAYER: MapReduce → Reducer ──────────
    private String handleStatsProvider(String[] parts) throws IOException {
        return mapReduceStats("STATS_PROVIDER|" + parts[1]);
    }

    private String handleStatsPlayer(String[] parts) throws IOException {
        return mapReduceStats("STATS_PLAYER|" + parts[1]);
    }

    // ── RATE_GAME: routing στον primary + replication στον replica ──────
private String handleRateGame(String[] parts) throws IOException {
    if (parts.length < 4) return "ERROR|Invalid RATE_GAME format";
    String playerId = parts[1];
    String gameName = parts[2];
    String stars    = parts[3];

    int primaryIdx = Master.getWorkerIndex(gameName, workers.size());
    int replicaIdx = Master.getReplicaIndex(gameName, workers.size());

    String result = workers.get(primaryIdx).sendAndReceive(
        "RATE_GAME|" + playerId + "|" + gameName + "|" + stars);

    // Το ίδιο rating πρέπει να εφαρμοστεί και στον replica ώστε τα
    // αστέρια του παιχνιδιού να μείνουν συγχρονισμένα στους δύο κόμβους.
    if (workers.size() > 1 && replicaIdx != primaryIdx) {
        try {
            workers.get(replicaIdx).sendAndReceive(
                "RATE_GAME|" + playerId + "|" + gameName + "|" + stars);
        } catch (IOException e) {
            System.out.println("[Master] Could not replicate rating to worker "
                + replicaIdx + ": " + e.getMessage());
        }
    }

    return result;
}

    private String mapReduceStats(String query) throws IOException {
        // MAP
        List<MapThread> mapThreads = new ArrayList<>();
        for (WorkerConnection wc : workers) {
            MapThread t = new MapThread(wc, query);
            mapThreads.add(t);
            t.start();
        }

        // COLLECT
        StringBuilder partialResults = new StringBuilder();
        for (MapThread t : mapThreads) {
            try {
                t.join();
                if (t.getResult() != null && !t.getResult().isEmpty()) {
                    String result = t.getResult();
                    // Αφαιρούμε το STATS| prefix που προσθέτει ο Worker — αλλιώς
                    // το "|" του μπερδεύεται με το "|" του REDUCE_STATS| μηνύματος
                    // παρακάτω και χάνονται όλα τα partials εκτός του τελευταίου.
                    if (result.startsWith("STATS|")) {
                        result = result.substring("STATS|".length());
                    }
                    if (!result.isEmpty()) {
                        partialResults.append(result);
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        // REDUCE
        if (reducer != null) {
            return reducer.reduce("REDUCE_STATS|" + query.split("\\|")[0] + "|" + partialResults.toString());
        }
        return "STATS|" + partialResults.toString();
    }

    // ── MapThread: thread για παράλληλη αποστολή σε Worker ──────────
    // Ίδιο pattern με ArrayAdd.java από το φροντιστήριο
    private static class MapThread extends Thread {
        private final WorkerConnection worker;
        private final String message;
        private String result;

        public MapThread(WorkerConnection worker, String message) {
            this.worker  = worker;
            this.message = message;
        }

        @Override
        public void run() {
            try {
                result = worker.sendAndReceive(message);
            } catch (IOException e) {
                System.err.println("[MapThread] Worker error: " + e.getMessage());
                result = "";
            }
        }

        public String getResult() { return result; }
    }

    // ── Βοηθητική: εξαγωγή πεδίου από JSON string ──────────────────
    private String extractJsonField(String json, String fieldName) {
        String search = "\"" + fieldName + "\"";
        int idx = json.indexOf(search);
        if (idx == -1) return null;

        int colonIdx = json.indexOf(":", idx + search.length());
        if (colonIdx == -1) return null;

        int start = colonIdx + 1;
        while (start < json.length() && json.charAt(start) == ' ') start++;

        if (json.charAt(start) == '"') {
            int end = json.indexOf('"', start + 1);
            return json.substring(start + 1, end);
        } else {
            int end = start;
            while (end < json.length() && json.charAt(end) != ',' && json.charAt(end) != '}') end++;
            return json.substring(start, end).trim();
        }
    }
}