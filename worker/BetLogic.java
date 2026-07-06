package worker;

import shared.Game;
import java.util.Locale;

/**
 * BetLogic — υπολογισμός αποτελέσματος πονταρίσματος.
 *
 * Αλγόριθμος (από εκφώνηση):
 *   1. Λαμβάνουμε τυχαίο αριθμό από τον SRG
 *   2. Αν randomNumber % 100 == 0 → JACKPOT
 *   3. Αλλιώς: index = randomNumber % 10
 *              multiplier = riskTable[index]
 *              winAmount = betAmount * multiplier
 *
 * Πίνακες πολλαπλασιαστών:
 *   Low:    [0.0, 0.0, 0.0, 0.1, 0.5, 1.0, 1.1, 1.3, 2.0, 2.5] Jackpot: 10
 *   Medium: [0.0, 0.0, 0.0, 0.0, 0.0, 0.5, 1.0, 1.5, 2.5, 3.5] Jackpot: 20
 *   High:   [0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 2.0, 6.5] Jackpot: 40
 */
public class BetLogic {

    /**
     * Αποτέλεσμα πονταρίσματος.
     * Περιέχει το ποσό που κερδίζει ο παίκτης και αν είναι jackpot.
     */
    public static class BetResult {
        public final double winAmount;   // ποσό που πληρώνεται στον παίκτη (0 αν έχασε)
        public final double profit;      // κέρδος παίκτη = winAmount - betAmount
        public final boolean isJackpot;
        public final boolean isWin;      // true αν winAmount > 0

        public BetResult(double betAmount, double winAmount, boolean isJackpot) {
            this.winAmount  = winAmount;
            this.profit     = winAmount - betAmount;
            this.isJackpot  = isJackpot;
            this.isWin      = winAmount > 0;
        }

        @Override
        public String toString() {
            if (isJackpot) {
                return String.format(Locale.US, "JACKPOT WIN! +%.2f FUN", winAmount);
            } else if (isWin) {
                return String.format(Locale.US, "WIN +%.2f FUN", winAmount);
            } else {
                return String.format(Locale.US, "LOSS -%.2f FUN", Math.abs(profit));
            }
        }
    }

    /**
     * Κύρια μέθοδος υπολογισμού αποτελέσματος.
     *
     * @param game        το παιχνίδι
     * @param betAmount   το ποσό που ποντάρισε ο παίκτης
     * @param randomNumber τυχαίος αριθμός από τον SRG
     * @return BetResult  το αποτέλεσμα
     */
    public static BetResult calculate(Game game, double betAmount, int randomNumber) {
        // step 1: elenxos gia Jackpot
        if (randomNumber % 100 == 0) {
            double jackpotWin = betAmount * game.getJackpot();
            System.out.println("[BetLogic] JACKPOT! random=" + randomNumber
                + " jackpot=" + game.getJackpot() + " win=" + jackpotWin);
            return new BetResult(betAmount, jackpotWin, true);
        }

        // step 2: ypologismos index apo ton pinaka riskou
        int index = Math.abs(randomNumber) % 10;
        double[] multipliers = game.getMultipliers();
        double multiplier = multipliers[index];

        // step 3: ypologismos kerdous
        double winAmount = betAmount * multiplier;

        System.out.println("[BetLogic] random=" + randomNumber
            + " index=" + index + " multiplier=" + multiplier
            + " bet=" + betAmount + " win=" + winAmount);

        return new BetResult(betAmount, winAmount, false);
    }

    /**
     * Μετατροπή BetResult σε πρωτόκολλο TCP για αποστολή στον Master.
     * Format: WIN|amount ή LOSS|amount
     */
    public static String toProtocol(BetResult result) {
        if (result.isWin) {
            return String.format(Locale.US, "WIN|%.2f", result.winAmount);
        } else {
            return String.format(Locale.US, "LOSS|%.2f", Math.abs(result.profit));
        }
    }
}