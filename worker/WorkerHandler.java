package worker;

import java.io.*;
import java.net.*;
import java.util.*;
import shared.Game;

/**
 * WorkerHandler — ένας thread για κάθε σύνδεση από τον Master.
 *
 * Χειρίζεται τα παρακάτω μηνύματα:
 *
 *   ADD_GAME|{json}                        → OK|gameName ή ERROR|msg
 *   REMOVE_GAME|gameName                   → OK|gameName ή ERROR|msg
 *   EDIT_RISK|gameName|newRisk             → OK|gameName ή ERROR|msg
 *   SEARCH|playerId|stars|risk|betCat      → RESULT|game1Json;game2Json;...
 *   PLAY|playerId|gameName|betAmount       → WIN|amount ή LOSS|amount ή ERROR|msg
 *   ADD_BALANCE|playerId|amount            → OK|newBalance
 *   RATE_GAME|playerId|gameName|stars      → OK|newStars ή ERROR|msg
 *   STATS_PROVIDER|providerName            → STATS|game1:+100;game2:-50;
 *   STATS_PLAYER|playerId                  → STATS|total:+200;
 *   REPLICATE_BET|playerId|gameName|bet|winAmount → OK
 *       (εσωτερικό μήνυμα Master→Worker· εφαρμόζει σε αυτόν τον κόμβο
 *        το ήδη αποφασισμένο αποτέλεσμα ενός πονταρίσματος που έπαιξε ο
 *        replica/primary του, ώστε τα στατιστικά να μείνουν συγχρονισμένα)
 */
public class WorkerHandler extends Thread {

    private final Socket      socket;
    private final GameStore   gameStore;
    private final PlayerStore playerStore;
    private final Map<String, SRGClient> srgClients; // gameName → SRGClient
    private final Worker      worker; // για να καλούμε registerSRGClient

    public WorkerHandler(Socket socket, GameStore gameStore,
                         PlayerStore playerStore,
                         Map<String, SRGClient> srgClients,
                         Worker worker) {
        this.socket      = socket;
        this.gameStore   = gameStore;
        this.playerStore = playerStore;
        this.srgClients  = srgClients;
        this.worker      = worker;
    }

    @Override
    public void run() {
        try (
            BufferedReader in  = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            PrintWriter    out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream()), true)
        ) {
            String line;
            while ((line = in.readLine()) != null) {
                System.out.println("[WorkerHandler] Received: " + line);
                String response = handleMessage(line);
                System.out.println("[WorkerHandler] Sending: " + response);
                out.println(response);
            }
        } catch (IOException e) {
            System.err.println("[WorkerHandler] Connection error: " + e.getMessage());
        } finally {
            try { socket.close(); } catch (IOException ignored) {}
        }
    }

    // ── Kentrikos dispatcher ─────────────────────────────────────────
    private String handleMessage(String message) {
        String[] parts = message.split("\\|");
        String command = parts[0].toUpperCase();

        try {
            switch (command) {
                case "ADD_GAME":      return handleAddGame(parts);
                case "REMOVE_GAME":   return handleRemoveGame(parts);
                case "EDIT_RISK":     return handleEditRisk(parts);
                case "SEARCH":        return handleSearch(parts);
                case "PLAY":          return handlePlay(parts);
                case "ADD_BALANCE":   return handleAddBalance(parts);
                case "RATE_GAME":     return handleRateGame(parts);
                case "STATS_PROVIDER":return handleStatsProvider(parts);
                case "STATS_PLAYER":  return handleStatsPlayer(parts);
                case "REPLICATE_BET": return handleReplicateBet(parts);
                default:              return "ERROR|Unknown command: " + command;
            }
        } catch (Exception e) {
            return "ERROR|" + e.getMessage();
        }
    }

    // ── ADD_GAME ─────────────────────────────────────────────────────
    private String handleAddGame(String[] parts) {
        String json = parts[1];
        Game game = GameStore.gameFromJson(json);
        gameStore.addGame(game);

        // Dhmiourgia SRGClient gia auto to paixnidi
        worker.registerSRGClient(game.getGameName(), game.getHashKey());

        System.out.println("[WorkerHandler] Game added: " + game.getGameName()
            + " betCategory=" + game.getBetCategory()
            + " jackpot=" + game.getJackpot());

        return "OK|" + game.getGameName();
    }

    // ── REMOVE_GAME ──────────────────────────────────────────────────
    private String handleRemoveGame(String[] parts) {
        String gameName = parts[1];
        boolean success = gameStore.removeGame(gameName);
        return success ? "OK|" + gameName : "ERROR|Game not found: " + gameName;
    }

    // ── EDIT_RISK ────────────────────────────────────────────────────
    private String handleEditRisk(String[] parts) {
        String gameName = parts[1];
        String newRisk  = parts[2];

        // Επαλήθευση valid risk level
        if (!newRisk.equalsIgnoreCase("low") &&
            !newRisk.equalsIgnoreCase("medium") &&
            !newRisk.equalsIgnoreCase("high")) {
            return "ERROR|Invalid risk level: " + newRisk;
        }

        boolean success = gameStore.editRisk(gameName, newRisk);
        return success ? "OK|" + gameName : "ERROR|Game not found: " + gameName;
    }

    // ── SEARCH ───────────────────────────────────────────────────────
    /**
     * Φιλτράρει τα ενεργά παιχνίδια και επιστρέφει τα αποτελέσματα.
     * Format: SEARCH|playerId|stars|risk|betCategory
     */
    private String handleSearch(String[] parts) {
        // parts: [SEARCH, playerId, stars, risk, betCategory]
        double minStars = (parts[2].equals("any") || parts[2].equals("0")) ? 0 : Double.parseDouble(parts[2]);
        String risk       = parts[3];
        String betCategory = parts[4];

        List<Game> results = gameStore.searchGames(minStars, risk, betCategory);

        // xtizoume to response: game1Json;game2Json;...
        StringBuilder sb = new StringBuilder();
        for (Game game : results) {
            sb.append(GameStore.gameToJson(game)).append(";");
        }

        return "RESULT|" + sb.toString();
    }

    // ── PLAY ─────────────────────────────────────────────────────────
    /**
     * Εκτελεί ποντάρισμα:
     * 1. Ελέγχει αν υπάρχει το παιχνίδι
     * 2. Ελέγχει αν υπάρχει αρκετό balance (atomic!)
     * 3. Παίρνει τυχαίο αριθμό από SRG (μέσω buffer)
     * 4. Υπολογίζει αποτέλεσμα
     * 5. Ενημερώνει balance και στατιστικά
     */
    private String handlePlay(String[] parts) throws InterruptedException {
        if (parts.length < 4) return "ERROR|Invalid PLAY format";

        String playerId  = parts[1];
        String gameName  = parts[2];
        double betAmount = Double.parseDouble(parts[3]);

        // step 1: eyresh paixnidiou
        Game game = gameStore.getGameForPlay(gameName);
        if (game == null) return "ERROR|Game not found: " + gameName;

        // step  2: elenxos bet limits
        if (betAmount < game.getMinBet()) {
            return String.format(Locale.US,
                "ERROR|Bet %.2f is below minimum %.2f", betAmount, game.getMinBet());
        }
        if (betAmount > game.getMaxBet()) {
            return String.format(Locale.US,
                "ERROR|Bet %.2f exceeds maximum %.2f", betAmount, game.getMaxBet());
        }

        // step 3: afairesh balance (atomic check + deduct)
        boolean hasBalance = playerStore.deductBalance(playerId, betAmount);
        if (!hasBalance) {
            return String.format(Locale.US,
                "ERROR|Insufficient balance. Need %.2f FUN", betAmount);
        }

        // step 4: tyxaios arithmos apo SRG buffer
        int randomNumber;
        SRGClient srg = srgClients.get(gameName);
        if (srg != null) {
            randomNumber = srg.getNextRandom();
        } else {
            // Fallback αν δεν υπάρχει SRG (για testing)
            randomNumber = (int)(Math.random() * 10000);
            System.out.println("[WorkerHandler] WARNING: No SRG for " + gameName
                + ", using fallback random=" + randomNumber);
        }

        // step  5: ypologismos apotelesmatos
        BetLogic.BetResult result = BetLogic.calculate(game, betAmount, randomNumber);

        // step 6: enhmerwsh  balance kai statistikwn
        playerStore.recordBet(playerId, gameName, betAmount, result.winAmount);

        System.out.println("[WorkerHandler] PLAY result: player=" + playerId
            + " game=" + gameName + " " + result);

        return BetLogic.toProtocol(result);
    }

    // ── REPLICATE_BET ────────────────────────────────────────────────
    /**
     * Εφαρμόζει σε αυτόν τον κόμβο (replica ή primary) ένα αποτέλεσμα
     * πονταρίσματος που ήδη αποφασίστηκε από τον άλλο κόμβο, ώστε το
     * balance και τα στατιστικά (game/player profit) να μείνουν
     * συγχρονισμένα και στους δύο (bonus: active replication).
     *
     * ΔΕΝ ξαναπαίρνουμε τυχαίο αριθμό από τον SRG — απλά αντιγράφουμε
     * το ήδη υπολογισμένο αποτέλεσμα.
     */
    private String handleReplicateBet(String[] parts) {
        if (parts.length < 5) return "ERROR|Invalid REPLICATE_BET format";

        String playerId  = parts[1];
        String gameName  = parts[2];
        double betAmount = Double.parseDouble(parts[3]);
        double winAmount = Double.parseDouble(parts[4]);

        playerStore.applyReplicatedBet(playerId, gameName, betAmount, winAmount);

        System.out.println("[WorkerHandler] Replicated bet applied: player=" + playerId
            + " game=" + gameName + " bet=" + betAmount + " win=" + winAmount);

        return "OK";
    }

    // ── ADD_BALANCE ──────────────────────────────────────────────────
    private String handleAddBalance(String[] parts) {
        String playerId = parts[1];
        double amount   = Double.parseDouble(parts[2]);
        double newBalance = playerStore.addBalance(playerId, amount);
        return String.format(Locale.US, "OK|%.2f", newBalance);
    }

    // ── RATE_GAME ────────────────────────────────────────────────────
    private String handleRateGame(String[] parts) {
        // RATE_GAME|playerId|gameName|stars
        if (parts.length < 4) return "ERROR|Invalid RATE_GAME format";

        String playerId = parts[1];
        String gameName = parts[2];
        double stars    = Double.parseDouble(parts[3]);

        if (stars < 1 || stars > 5) return "ERROR|Stars must be 1-5";

        Game game = gameStore.getGame(gameName);
        if (game == null) return "ERROR|Game not found: " + gameName;

        playerStore.rateGame(game, stars);
        return String.format(Locale.US, "OK|%.1f", game.getStars());
    }

    // ── STATS_PROVIDER ───────────────────────────────────────────────
    /**
     * Επιστρέφει partial results για τον Reducer.
     * Format: STATS|gameName:+/-amount;gameName:+/-amount;
     *
     * Αν δοθεί συγκεκριμένος provider, φιλτράρει μόνο τα παιχνίδια του.
     */
    private String handleStatsProvider(String[] parts) {
        String providerName = parts[1];

        Map<String, Double> allStats = playerStore.getAllGameStats();
        StringBuilder sb = new StringBuilder();

        for (Game game : gameStore.getAllGames()) {
            // Φιλτράρουμε ανά provider
            if (!game.getProviderName().equals(providerName)) continue;

            double profit = allStats.getOrDefault(game.getGameName(), 0.0);
            sb.append(game.getGameName())
              .append(":")
              .append(profit >= 0 ? "+" : "")
              .append(String.format(Locale.US, "%.2f", profit))
              .append(";");
        }

        return "STATS|" + sb.toString();
    }

    // ── STATS_PLAYER ─────────────────────────────────────────────────
    /**
     * Επιστρέφει partial results για τον Reducer.
     * Format: STATS|total:+/-amount;
     */
    private String handleStatsPlayer(String[] parts) {
        String playerId = parts[1];
        double profit = playerStore.getPlayerProfit(playerId);

        return "STATS|total:"
            + (profit >= 0 ? "+" : "")
            + String.format(Locale.US, "%.2f", profit)
            + ";";
    }
}