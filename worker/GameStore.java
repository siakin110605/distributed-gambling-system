package worker;

import shared.Game;
import java.util.*;

/**
 * GameStore — in-memory αποθήκευση παιχνιδιών για έναν Worker.
 *
 * ΣΗΜΑΝΤΙΚΟ για συγχρονισμό:
 * Πολλοί threads μπορεί να διαβάζουν/γράφουν ταυτόχρονα.
 * Όλες οι μέθοδοι είναι synchronized για ασφάλεια.
 *
 * Χρησιμοποιεί δύο Maps:
 *   - games: όλα τα παιχνίδια (ακόμα και τα αφαιρεμένα)
 *   - activeGames: μόνο τα ενεργά (εμφανίζονται στον παίκτη)
 *
 * Τα αφαιρεμένα παιχνίδια παραμένουν στο games για τα στατιστικά
 * αλλά δεν εμφανίζονται στον παίκτη (δεν υπάρχουν στο activeGames).
 */
public class GameStore {

    // ola ta paixnidia (energa kai mh) — gia statistika
    private final Map<String, Game> games = new HashMap<>();

    // mono energa apixnidia - gia anazhthsh paixtwn
    private final Map<String, Game> activeGames = new HashMap<>();

    // ── prosthikh paixnidiou ─────────────────────────────────────────
    /**
     * Προσθέτει παιχνίδι και στα δύο maps.
     * Αν υπάρχει ήδη παιχνίδι με το ίδιο όνομα, το αντικαθιστά.
     */
    public synchronized void addGame(Game game) {
        games.put(game.getGameName(), game);
        activeGames.put(game.getGameName(), game);
        System.out.println("[GameStore] Added game: " + game.getGameName());
    }

    // ── afairesh paixnidiou ─────────────────────────────────────────
    /**
     * Αφαιρεί παιχνίδι από το activeGames (δεν εμφανίζεται στον παίκτη)
     * αλλά το κρατάει στο games για τα στατιστικά.
     */
    public synchronized boolean removeGame(String gameName) {
        if (!games.containsKey(gameName)) {
            System.out.println("[GameStore] Game not found: " + gameName);
            return false;
        }
        activeGames.remove(gameName);
        System.out.println("[GameStore] Removed game: " + gameName);
        return true;
    }

    // ── allagh Risk Level ────────────────────────────────────────────
    public synchronized boolean editRisk(String gameName, String newRisk) {
        Game game = games.get(gameName);
        if (game == null) {
            System.out.println("[GameStore] Game not found: " + gameName);
            return false;
        }
        game.setRiskLevel(newRisk);
        System.out.println("[GameStore] Updated risk for " + gameName + " to " + newRisk);
        return true;
    }

    // ── eyresh paixnidiou (mono gia energa) ────────────────────────────
    public synchronized Game getGame(String gameName) {
        return activeGames.get(gameName);
    }

    // ── eyresh paixnidiou ──────────────────
    public synchronized Game getGameForPlay(String gameName) {
        return games.get(gameName);
    }

    // ──anazhthsh me filtra ─────────────────────────────────────────
    /**
     * Επιστρέφει λίστα ενεργών παιχνιδιών που πληρούν τα κριτήρια.
     *
     * @param minStars    ελάχιστα αστέρια (0 = όλα)
     * @param risk        επίπεδο ρίσκου ("any" = όλα)
     * @param betCategory κατηγορία πονταρίσματος ("any" = όλα)
     */
    public synchronized List<Game> searchGames(double minStars, String risk, String betCategory) {
        List<Game> results = new ArrayList<>();

        for (Game game : activeGames.values()) {
            // filter stars
            if (minStars > 0 && game.getStars() < minStars) continue;

            //  risk level
            if (!risk.equalsIgnoreCase("any") &&
                !game.getRiskLevel().equalsIgnoreCase(risk)) continue;

            //  betCategory
            if (!betCategory.equalsIgnoreCase("any") &&
                !game.getBetCategory().equals(betCategory)) continue;

            results.add(game);
        }

        System.out.println("[GameStore] Search found " + results.size() + " games");
        return results;
    }


    // epistrefei ola ta paixnidia akoma kai ta afairmena
    public synchronized Collection<Game> getAllGames() {
        return new ArrayList<>(games.values());
    }

    // ── epistrofh energwn paixnidiwn ────────────────────────────────
    public synchronized Collection<Game> getActiveGames() {
        return new ArrayList<>(activeGames.values());
    }

    // ── voithitiki: metatroph Game se JSON string ────────────────────
    /**
     * Χτίζουμε το JSON χειροκίνητα χωρίς βιβλιοθήκη
     * (όπως ορίζει η εκφώνηση).
     */
    public static String gameToJson(Game game) {
        return "{\"GameName\":\"" + game.getGameName() + "\","
             + "\"ProviderName\":\"" + game.getProviderName() + "\","
             + "\"Stars\":" + game.getStars() + ","
             + "\"NoOfVotes\":" + game.getNoOfVotes() + ","
             + "\"GameLogo\":\"" + game.getGameLogo() + "\","
             + "\"MinBet\":" + game.getMinBet() + ","
             + "\"MaxBet\":" + game.getMaxBet() + ","
             + "\"RiskLevel\":\"" + game.getRiskLevel() + "\","
             + "\"BetCategory\":\"" + game.getBetCategory() + "\","
             + "\"Jackpot\":" + game.getJackpot() + "}";
    }

    // ── voithitiki: dhmiourgia Game apo JSON string ───────────────────
    public static Game gameFromJson(String json) {
        String gameName     = extractField(json, "GameName");
        String providerName = extractField(json, "ProviderName");
        double stars        = Double.parseDouble(extractField(json, "Stars"));
        int    noOfVotes    = Integer.parseInt(extractField(json, "NoOfVotes"));
        String gameLogo     = extractField(json, "GameLogo");
        double minBet       = Double.parseDouble(extractField(json, "MinBet"));
        double maxBet       = Double.parseDouble(extractField(json, "MaxBet"));
        String riskLevel    = extractField(json, "RiskLevel");
        String hashKey      = extractField(json, "HashKey");

        return new Game(gameName, providerName, stars, noOfVotes,
                        gameLogo, minBet, maxBet, riskLevel, hashKey);
    }


    private static String extractField(String json, String fieldName) {
        String key = "\"" + fieldName + "\"";
        int idx = json.indexOf(key);
        if (idx == -1) return "";

        int colon = json.indexOf(":", idx + key.length());
        if (colon == -1) return "";

        int start = colon + 1;
        while (start < json.length() && json.charAt(start) == ' ') start++;

        if (json.charAt(start) == '"') {
            int end = json.indexOf('"', start + 1);
            return json.substring(start + 1, end);
        } else {
            int end = start;
            while (end < json.length()
                   && json.charAt(end) != ','
                   && json.charAt(end) != '}') end++;
            return json.substring(start, end).trim();
        }
    }
}