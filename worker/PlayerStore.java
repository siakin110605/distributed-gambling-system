package worker;

import java.util.*;

/**
 * PlayerStore — in-memory αποθήκευση για:
 *   1. Balance κάθε παίκτη (FUN tokens)
 *   2. Στατιστικά κερδών/ζημιών κάθε παίκτη
 *
 * ΣΥΓΧΡΟΝΙΣΜΟΣ:
 * Πολλοί παίκτες μπορεί να παίζουν ταυτόχρονα.
 * Χρησιμοποιούμε synchronized σε κάθε μέθοδο.
 *
 * ΠΡΟΣΟΧΗ στο ποντάρισμα:
 * Το check balance + το αφαίρεση πρέπει να γίνουν ΑΤΟΜΙΚΑ
 * (μέσα στο ίδιο synchronized block) αλλιώς δύο threads
 * μπορεί να δουν το ίδιο balance και να παίξουν και οι δύο
 * ενώ δεν υπάρχουν αρκετά tokens. (Race condition!)
 */
public class PlayerStore {

    // Map: playerId → balance (FUN tokens)
    private final Map<String, Double> balances = new HashMap<>();

    // Map: playerId → synoliko kerdos/zhmia
    private final Map<String, Double> playerStats = new HashMap<>();

    // Map: gameName → synoliko kerdos/zhmia tou systhmatos apo auto to paixnidi

    private final Map<String, Double> gameStats = new HashMap<>();

    // ── ADD BALANCE ──────────────────────────────────────────────────
    /**
     * Προσθέτει tokens στο balance του παίκτη.
     * Αν ο παίκτης δεν υπάρχει, δημιουργείται με 0 balance.
     * Επιστρέφει το νέο balance.
     */
    public synchronized double addBalance(String playerId, double amount) {
        double current = balances.getOrDefault(playerId, 0.0);
        double newBalance = current + amount;
        balances.put(playerId, newBalance);
        System.out.println("[PlayerStore] Player " + playerId
            + " balance: " + current + " + " + amount + " = " + newBalance);
        return newBalance;
    }

    // ── GET BALANCE ──────────────────────────────────────────────────
    public synchronized double getBalance(String playerId) {
        return balances.getOrDefault(playerId, 0.0);
    }

    // ── DEDUCT BALANCE  ─────────────────────────────
    /**
     * Αφαιρεί το ποντάρισμα από το balance.
     * Επιστρέφει true αν υπάρχει αρκετό balance, false αλλιώς.
     *
     * ΚΡΙΣΙΜΟ: Το check + deduct γίνεται ΑΤΟΜΙΚΑ στο ίδιο
     * synchronized block για να αποφύγουμε race conditions!
     */
    public synchronized boolean deductBalance(String playerId, double amount) {
        double current = balances.getOrDefault(playerId, 0.0);
        if (current < amount) {
            System.out.println("[PlayerStore] Player " + playerId
                + " insufficient balance: " + current + " < " + amount);
            return false;
        }
        balances.put(playerId, current - amount);
        System.out.println("[PlayerStore] Player " + playerId
            + " balance: " + current + " - " + amount + " = " + (current - amount));
        return true;
    }

    // ── ADD WINNINGS ───────────────────────────
    /**
     * Προσθέτει κέρδη στο balance του παίκτη.
     * Καταγράφει επίσης τα στατιστικά.
     *
     * @param playerId  ο παίκτης
     * @param gameName  το παιχνίδι
     * @param betAmount το ποντάρισμα
     * @param winAmount το ποσό που κέρδισε (0 αν έχασε)
     */
    public synchronized void recordBet(String playerId, String gameName,
                                        double betAmount, double winAmount) {

        if (winAmount > 0) {
            double current = balances.getOrDefault(playerId, 0.0);
            balances.put(playerId, current + winAmount);
        }

        //  kerdos =winAmount - betAmount
        double playerProfit = winAmount - betAmount;
        double currentPlayerStat = playerStats.getOrDefault(playerId, 0.0);
        playerStats.put(playerId, currentPlayerStat + playerProfit);

        // kerdos systhmatos = -κέρδος παίκτη
        double systemProfit = -playerProfit;
        double currentGameStat = gameStats.getOrDefault(gameName, 0.0);
        gameStats.put(gameName, currentGameStat + systemProfit);

        System.out.println("[PlayerStore] Bet recorded: player=" + playerId
            + " game=" + gameName + " bet=" + betAmount
            + " win=" + winAmount + " profit=" + playerProfit);
    }

    // ── REPLICATE BET (bonus: active replication) ────────────────────
    /**
     * Εφαρμόζει ένα ήδη αποφασισμένο αποτέλεσμα πονταρίσματος (που έπαιξε
     * ο άλλος κόμβος — primary ή replica) σε αυτόν εδώ τον κόμβο, ώστε
     * balance/game-stats/player-stats να μείνουν απολύτως συγχρονισμένα.
     * Ίδιος υπολογισμός με deductBalance()+recordBet() μαζί, χωρίς όμως
     * να ξαναγίνει έλεγχος επαρκούς balance (το ποντάρισμα έχει ήδη
     * εγκριθεί και εκτελεστεί στον κόμβο που το εξυπηρέτησε).
     */
    public synchronized void applyReplicatedBet(String playerId, String gameName,
                                                 double betAmount, double winAmount) {
        double current = balances.getOrDefault(playerId, 0.0);
        balances.put(playerId, current - betAmount + winAmount);

        double playerProfit = winAmount - betAmount;
        double currentPlayerStat = playerStats.getOrDefault(playerId, 0.0);
        playerStats.put(playerId, currentPlayerStat + playerProfit);

        double systemProfit = -playerProfit;
        double currentGameStat = gameStats.getOrDefault(gameName, 0.0);
        gameStats.put(gameName, currentGameStat + systemProfit);

        System.out.println("[PlayerStore] Replicated bet applied: player=" + playerId
            + " game=" + gameName + " bet=" + betAmount + " win=" + winAmount);
    }

    // ── statistika paikth ────────────────────────────────────────────
    /**
     * Επιστρέφει το συνολικό κέρδος/ζημιά του παίκτη.
     * Χρησιμοποιείται από τον Manager για STATS_PLAYER.
     */
    public synchronized double getPlayerProfit(String playerId) {
        return playerStats.getOrDefault(playerId, 0.0);
    }

    // ── statistika paixnidiou───────────────────────────────────────
    /**
     * Επιστρέφει το συνολικό κέρδος/ζημιά του συστήματος από ένα παιχνίδι.
     * Χρησιμοποιείται από τον Manager για STATS_PROVIDER.
     */
    public synchronized double getGameProfit(String gameName) {
        return gameStats.getOrDefault(gameName, 0.0);
    }

    // ── statistika olwn twn paiktwn─────────────────────────────
    /**
     * Επιστρέφει Map με κέρδη/ζημιές για όλα τα παιχνίδια.
     * Χρησιμοποιείται για STATS_PROVIDER (partial results για Reducer).
     */
    public synchronized Map<String, Double> getAllGameStats() {
        return new HashMap<>(gameStats);
    }

    // ── statistika olwn twn paiktwn ─────────────────────────────────
    /**
     * Επιστρέφει Map με κέρδη/ζημιές για όλους τους παίκτες.
     * Χρησιμοποιείται για STATS_PLAYER (partial results για Reducer).
     */
    public synchronized Map<String, Double> getAllPlayerStats() {
        return new HashMap<>(playerStats);
    }

    // ── RATE GAME ──────────────────────────────────────
    /**
     * Ενημερώνει τα αστέρια ενός παιχνιδιού με weighted average.
     * Νέα βαθμολογία = (παλιά * votes + νέα) / (votes + 1)
     */
    public synchronized void rateGame(shared.Game game, double newRating) {
        int votes = game.getNoOfVotes();
        double currentStars = game.getStars();
        double newStars = (currentStars * votes + newRating) / (votes + 1);

        game.setStars(Math.round(newStars * 10.0) / 10.0);
        game.setNoOfVotes(votes + 1);

        System.out.println("[PlayerStore] Game " + game.getGameName()
            + " rated " + newRating + " -> new stars: " + game.getStars()
            + " (" + game.getNoOfVotes() + " votes)");
    }
}