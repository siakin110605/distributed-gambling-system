package shared;

import java.io.Serializable;

/**
 * Αντιπροσωπεύει ένα παιχνίδι στην πλατφόρμα.
 * Χρησιμοποιείται από Master, Workers και Manager.
 *
 * Τα πεδία GameName, ProviderName, Stars, NoOfVotes, GameLogo,
 * MinBet, MaxBet, RiskLevel, HashKey προέρχονται από το JSON.
 * Τα πεδία betCategory και jackpot υπολογίζονται αυτόματα.
 */
public class Game implements Serializable {

    // ── pedia apo to JSON ────────────────────────────────────────────
    private String gameName;
    private String providerName;
    private double stars;       // 1.0 – 5.0
    private int    noOfVotes;
    private String gameLogo;    // path στο αρχείο λογότυπου
    private double minBet;
    private double maxBet;
    private String riskLevel;   // "low" | "medium" | "high"
    private String hashKey;     // κοινό secret με τον SRG

    // ── pedia pou ypologizei automata to systhma ───────────────────
    private String betCategory; // "$" | "$$" | "$$$"
    private double jackpot;     // 10 | 20 | 40

    // ── pinakes pollaplasiastwn ana epipedo riskou ─────────────────
    public static final double[] LOW_MULTIPLIERS    = {0.0,0.0,0.0,0.1,0.5,1.0,1.1,1.3,2.0,2.5};
    public static final double[] MEDIUM_MULTIPLIERS = {0.0,0.0,0.0,0.0,0.0,0.5,1.0,1.5,2.5,3.5};
    public static final double[] HIGH_MULTIPLIERS   = {0.0,0.0,0.0,0.0,0.0,0.0,0.0,1.0,2.0,6.5};

    public static final double LOW_JACKPOT    = 10;
    public static final double MEDIUM_JACKPOT = 20;
    public static final double HIGH_JACKPOT   = 40;

    // ── Constructor ─────────────────────────────────────────────────
    public Game(String gameName, String providerName, double stars,
                int noOfVotes, String gameLogo, double minBet,
                double maxBet, String riskLevel, String hashKey) {

        this.gameName     = gameName;
        this.providerName = providerName;
        this.stars        = stars;
        this.noOfVotes    = noOfVotes;
        this.gameLogo     = gameLogo;
        this.minBet       = minBet;
        this.maxBet       = maxBet;
        this.riskLevel    = riskLevel;
        this.hashKey      = hashKey;

        // automatos ypologismos betCategory kai jackpot
        this.betCategory = computeBetCategory(minBet);
        this.jackpot     = computeJackpot(riskLevel);
    }

    // ── ypologismos betCategory apo minBet ──────────────────────────

    public static String computeBetCategory(double minBet) {
        if (minBet >= 5.0) return "$$$";
        if (minBet >= 1.0) return "$$";
        return "$";
    }

    // ── ypologismos jackpot apo riskLevel ───────────────────────────
    public static double computeJackpot(String riskLevel) {
        switch (riskLevel.toLowerCase()) {
            case "high":   return HIGH_JACKPOT;
            case "medium": return MEDIUM_JACKPOT;
            default:       return LOW_JACKPOT;   // "low"
        }
    }

    // ── epistrofh pinaka pollaplasiastwn gia auto to paixnidi ──────
    public double[] getMultipliers() {
        switch (riskLevel.toLowerCase()) {
            case "high":   return HIGH_MULTIPLIERS;
            case "medium": return MEDIUM_MULTIPLIERS;
            default:       return LOW_MULTIPLIERS;
        }
    }

    // ── Getters ─────────────────────────────────────────────────────
    public String getGameName()     { return gameName; }
    public String getProviderName() { return providerName; }
    public double getStars()        { return stars; }
    public int    getNoOfVotes()    { return noOfVotes; }
    public String getGameLogo()     { return gameLogo; }
    public double getMinBet()       { return minBet; }
    public double getMaxBet()       { return maxBet; }
    public String getRiskLevel()    { return riskLevel; }
    public String getHashKey()      { return hashKey; }
    public String getBetCategory()  { return betCategory; }
    public double getJackpot()      { return jackpot; }

    // ── Setters (για edit από manager) ──────────────────────────────
    public void setRiskLevel(String riskLevel) {
        this.riskLevel  = riskLevel;
        this.jackpot    = computeJackpot(riskLevel);  // ενημέρωση jackpot
    }

    public void setStars(double stars)         { this.stars = stars; }
    public void setNoOfVotes(int noOfVotes)    { this.noOfVotes = noOfVotes; }

    // ── toString gia eykolo debug ────────────────────────
    @Override
    public String toString() {
        return String.format(
            "[%s] Provider: %s | Stars: %.1f (%d votes) | Bet: %.1f-%.1f (%s) | Risk: %s | Jackpot: %.0f",
            gameName, providerName, stars, noOfVotes,
            minBet, maxBet, betCategory, riskLevel, jackpot
        );
    }
}
