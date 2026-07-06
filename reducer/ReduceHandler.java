package reducer;

import java.io.*;
import java.net.*;
import java.util.*;

/**
 * ReduceHandler — ένας thread για κάθε σύνδεση από τον Master.
 *
 * Χειρίζεται 3 τύπους μηνυμάτων:
 *
 *  REDUCE_SEARCH|game1Json;game2Json;game3Json
 *      → Συνενώνει όλα τα παιχνίδια από όλους τους Workers
 *      → Επιστρέφει: RESULT|game1Json;game2Json;game3Json
 *
 *  REDUCE_STATS|STATS_PROVIDER|providerName|game1:+100;game2:-50;game1:-30;
 *      → Αθροίζει κέρδη/ζημιές ανά παιχνίδι + συνολικό Total
 *      → Επιστρέφει: RESULT|game1:+70,game2:-50,Total:+20 FUN
 *
 *  REDUCE_STATS|STATS_PLAYER|playerId|total:+100;total:-200;
 *      → Αθροίζει συνολικά κέρδη/ζημιές παίκτη
 *      → Επιστρέφει: RESULT|Total Profit/Loss: -100 FUN
 */
public class ReduceHandler extends Thread {

    private final Socket socket;

    public ReduceHandler(Socket socket) {
        this.socket = socket;
    }

    @Override
    public void run() {
        try (
            BufferedReader in  = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            PrintWriter    out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream()), true)
        ) {
            String line;
            while ((line = in.readLine()) != null) {
                System.out.println("[Reducer] Received: " + line);
                String result = reduce(line);
                System.out.println("[Reducer] Sending: " + result);
                out.println(result);
            }
        } catch (IOException e) {
            System.err.println("[Reducer] Connection error: " + e.getMessage());
        } finally {
            try { socket.close(); } catch (IOException ignored) {}
        }
    }

    // ── Kentrikos dispatcher ─────────────────────────────────────────
    private String reduce(String message) {
        String[] parts = message.split("\\|");
        String command = parts[0].toUpperCase();

        switch (command) {
            case "REDUCE_SEARCH":
                return reduceSearch(parts);
            case "REDUCE_STATS":
                return reduceStats(parts);
            default:
                return "ERROR|Unknown reduce command: " + command;
        }
    }

    // ── REDUCE_SEARCH ────────────────────────────────────────────────
    /**
     * Είσοδος:  REDUCE_SEARCH|game1Json;game2Json;game3Json;
     * Έξοδος:   RESULT|game1Json;game2Json;game3Json
     *
     * Απλή συνένωση — αφαιρούμε διπλότυπα με βάση το GameName
     */
    private String reduceSearch(String[] parts) {
        if (parts.length < 2 || parts[1].isEmpty()) {
            return "RESULT|";
        }

        // Τα partial results einai xwrismena me  ";"
        String allPartials = parts[1];
        String[] games = allPartials.split(";");

        // Afairesh diplotypwn me LinkedHashMap (diathrhsh seiras)
        // Key = GameName, Value = plhres JSON
        Map<String, String> uniqueGames = new LinkedHashMap<>();
        for (String game : games) {
            if (game.trim().isEmpty()) continue;
            String gameName = extractGameName(game);
            if (gameName != null && !uniqueGames.containsKey(gameName)) {
                uniqueGames.put(gameName, game);
            }
        }

        // Synenwsh apotelesmatwn
        StringBuilder result = new StringBuilder();
        for (String gameJson : uniqueGames.values()) {
            result.append(gameJson).append(";");
        }

        return "RESULT|" + result.toString();
    }

    // ── REDUCE_STATS ─────────────────────────────────────────────────
    /**
     * Δύο υποπεριπτώσεις:
     *
     * REDUCE_STATS|STATS_PROVIDER|providerName|game1:+100;game2:-50;game1:+200;
     *   → RESULT|game1:+300, game2:-50, Total:+250 FUN
     *
     * REDUCE_STATS|STATS_PLAYER|playerId|total:+100;total:-300;
     *   → RESULT|Total Profit/Loss: -200 FUN
     */
    private String reduceStats(String[] parts) {
        if (parts.length < 3) return "ERROR|Invalid REDUCE_STATS format";

        String statsType = parts[1].toUpperCase(); // STATS_PROVIDER ή STATS_PLAYER

        // Τα partial results briskontai sto teleutaio meros
        String partials = parts[parts.length - 1];

        if (statsType.equals("STATS_PROVIDER")) {
            return reduceProviderStats(partials);
        } else if (statsType.equals("STATS_PLAYER")) {
            return reducePlayerStats(partials);
        } else {
            return "ERROR|Unknown stats type: " + statsType;
        }
    }

    // ── STATS_PROVIDER: athroisma kerdwn/zhmiwn ana paixnidi─────────
    /**
     * Κάθε Worker στέλνει: "GameName:+/-amount"
     * Πρέπει να αθροίσουμε για παιχνίδια που εμφανίζονται σε πολλούς Workers
     *
     * Παράδειγμα:
     *   Είσοδος: "Game1:+100;Game2:-50;Game1:+200;"
     *   Έξοδος:  "RESULT|Game1:+300, Game2:-50, Total:+250 FUN"
     */
    private String reduceProviderStats(String partials) {
        // Map: GameName → συνολικό κέρδος/ζημιά
        Map<String, Double> gameTotals = new LinkedHashMap<>();
        double grandTotal = 0.0;

        String[] entries = partials.split(";");
        for (String entry : entries) {
            if (entry.trim().isEmpty()) continue;


            if (!entry.contains(":")) continue;

            String[] kv = entry.split(":", 2);
            if (kv.length != 2) continue;

            String gameName = kv[0].trim();
            String valueStr = kv[1].trim();


            valueStr = valueStr.replace("+", "");

            try {
                double value = Double.parseDouble(valueStr);
                gameTotals.merge(gameName, value, Double::sum);
                grandTotal += value;
            } catch (NumberFormatException e) {

            }
        }

        // Xtizoume to apotelesma
        StringBuilder result = new StringBuilder();
        for (Map.Entry<String, Double> entry : gameTotals.entrySet()) {
            double val = entry.getValue();
            result.append(entry.getKey())
                  .append(":")
                  .append(val >= 0 ? "+" : "")
                  .append(String.format(Locale.US, "%.2f", val))
                  .append(", ");
        }

        // Prosthetoume to Total
        result.append("Total:")
              .append(grandTotal >= 0 ? "+" : "")
              .append(String.format(Locale.US, "%.2f", grandTotal))
              .append(" FUN");

        return "RESULT|" + result.toString();
    }

    // ── STATS_PLAYER: synolika kerdh/zhmies paikth ──────────────────
    /**
     * Κάθε Worker στέλνει: "total:+/-amount"
     * Αθροίζουμε όλα τα totals
     *
     * Παράδειγμα:
     *   Είσοδος: "total:+100;total:-300;"
     *   Έξοδος:  "RESULT|Total Profit/Loss: -200 FUN"
     */
    private String reducePlayerStats(String partials) {
        double grandTotal = 0.0;

        String[] entries = partials.split(";");
        for (String entry : entries) {
            if (entry.trim().isEmpty()) continue;
            if (!entry.contains(":")) continue;

            String[] kv = entry.split(":", 2);
            if (kv.length != 2) continue;

            String valueStr = kv[1].trim().replace("+", "");
            try {
                grandTotal += Double.parseDouble(valueStr);
            } catch (NumberFormatException e) {

            }
        }

        String sign = grandTotal >= 0 ? "+" : "";
        return "RESULT|Total Profit/Loss: " + sign + String.format(Locale.US, "%.2f", grandTotal) + " FUN";
    }

    // ── Voithitikh: exagwgh GameName apo JSON string ─────────────────
    private String extractGameName(String json) {
        String key = "\"GameName\"";
        int idx = json.indexOf(key);
        if (idx == -1) return null;

        int colonIdx = json.indexOf(":", idx + key.length());
        if (colonIdx == -1) return null;

        int start = json.indexOf("\"", colonIdx) + 1;
        int end   = json.indexOf("\"", start);
        if (start <= 0 || end <= 0) return null;

        return json.substring(start, end);
    }
}