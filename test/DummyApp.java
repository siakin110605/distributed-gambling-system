package test;

import java.io.*;
import java.net.*;
import java.util.Scanner;

/**
 * DummyApp — Προσομοιώνει το Android App για το Παραδοτέο Α.
 *
 * Χρήση: java test.DummyApp <masterHost> <masterPort>
 * Παράδειγμα: java test.DummyApp localhost 5000
 *
 * Αυτό το app χρησιμοποιείται ως οδηγός από το Μέλος 3
 * για την υλοποίηση του Android app στο Παραδοτέο Β.
 *
 * Πρωτόκολλο επικοινωνίας με Master:
 *   ADD_BALANCE|playerId|amount     → OK|newBalance
 *   SEARCH|playerId|stars|risk|bet  → RESULT|game1Json;game2Json;...
 *   PLAY|playerId|gameName|amount   → WIN|amount ή LOSS|amount
 */
public class DummyApp {

    private final String masterHost;
    private final int    masterPort;
    private final Scanner scanner = new Scanner(System.in);

    // ID tou paikth— sto Android tha bainei mesw login
    private String playerId = "player1";

    public DummyApp(String masterHost, int masterPort) {
        this.masterHost = masterHost;
        this.masterPort = masterPort;
    }

    public void start() {
        System.out.println("╔══════════════════════════════════╗");
        System.out.println("║        DUMMY PLAYER APP          ║");
        System.out.println("║  Connected to: " + masterHost + ":" + masterPort + "         ║");
        System.out.println("╚══════════════════════════════════╝");

        System.out.print("Δώσε Player ID: ");
        playerId = scanner.nextLine().trim();
        System.out.println("Καλώς ήρθες, " + playerId + "!");

        while (true) {
            System.out.println("\n── Μενού ──────────────────────────");
            System.out.println("1. Προσθήκη υπολοίπου (Add Balance)");
            System.out.println("2. Αναζήτηση παιχνιδιών (Search)");
            System.out.println("3. Ποντάρισμα (Play)");
            System.out.println("0. Έξοδος");
            System.out.print("Επιλογή: ");

            String choice = scanner.nextLine().trim();
            switch (choice) {
                case "1": addBalance(); break;
                case "2": search();     break;
                case "3": play();       break;
                case "0":
                    System.out.println("Αποσύνδεση...");
                    return;
                default:
                    System.out.println("Μη έγκυρη επιλογή.");
            }
        }
    }

    // ── ADD_BALANCE ──────────────────────────────────────────────────
    private void addBalance() {
        System.out.println("\n── Προσθήκη Υπολοίπου ─────────────");
        System.out.print("Ποσό (FUN tokens): ");
        String amount = scanner.nextLine().trim();

        String response = sendToMaster("ADD_BALANCE|" + playerId + "|" + amount);
        System.out.println("Αποτέλεσμα: " + response);
    }

    // ── SEARCH ──────────────────────────────────────────────────────
    /**
     * Στέλνει φίλτρα στον Master ασύγχρονα (σε ξεχωριστό thread)
     * ώστε η εφαρμογή να παραμένει διαδραστική.
     * Στο Android αυτό θα γίνεται με AsyncTask ή Thread.
     */
    private void search() {
        System.out.println("\n── Αναζήτηση Παιχνιδιών ────────────");

        System.out.println("Φίλτρο αστεριών (1-5 ή 0 για όλα): ");
        String stars = scanner.nextLine().trim();
        if (stars.equals("0")) stars = "any";

        System.out.println("Επίπεδο ρίσκου (low/medium/high ή any): ");
        String risk = scanner.nextLine().trim();
        if (risk.isEmpty()) risk = "any";

        System.out.println("Κατηγορία πονταρίσματος ($/$$/$$$  ή any): ");
        String bet = scanner.nextLine().trim();
        if (bet.isEmpty()) bet = "any";

        final String message = "SEARCH|" + playerId + "|" + stars + "|" + risk + "|" + bet;

        System.out.println("Αναζήτηση... (ασύγχρονα)");


        Thread searchThread = new Thread(() -> {
            String response = sendToMaster(message);

            System.out.println("\n── Αποτελέσματα Αναζήτησης ────────");
            displaySearchResults(response);
            System.out.print("\nΕπιλογή: "); // re-prompt
        });
        searchThread.start();


        try { searchThread.join(); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    // ── PLAY ─────────────────────────────────────────────────────────
    private void play() {
        System.out.println("\n── Ποντάρισμα ──────────────────────");
        System.out.print("Όνομα παιχνιδιού: ");
        String gameName = scanner.nextLine().trim();

        System.out.print("Ποσό πονταρίσματος (FUN): ");
        String amount = scanner.nextLine().trim();

        System.out.println("Παίζουμε...");

        String response = sendToMaster("PLAY|" + playerId + "|" + gameName + "|" + amount);
        displayPlayResult(response, amount);
    }


    private void displaySearchResults(String response) {
        if (response == null || response.isEmpty()) {
            System.out.println("Δεν ήρθε απάντηση από τον server.");
            return;
        }

        // Format: RESULT|game1Json;game2Json;...
        if (!response.startsWith("RESULT|")) {
            System.out.println("Απάντηση: " + response);
            return;
        }

        String data = response.substring("RESULT|".length());
        if (data.isEmpty()) {
            System.out.println("Δεν βρέθηκαν παιχνίδια με αυτά τα φίλτρα.");
            return;
        }

        String[] games = data.split(";");
        int count = 0;
        for (String game : games) {
            if (game.trim().isEmpty()) continue;
            count++;
            System.out.println("\n  Παιχνίδι #" + count + ":");
            displayGameInfo(game);
        }

        if (count == 0) {
            System.out.println("Δεν βρέθηκαν παιχνίδια.");
        } else {
            System.out.println("\nΣύνολο: " + count + " παιχνίδια");
        }
    }


    private void displayGameInfo(String gameJson) {
        System.out.println("  Όνομα:    " + extractField(gameJson, "GameName"));
        System.out.println("  Provider: " + extractField(gameJson, "ProviderName"));
        System.out.println("  Stars:    " + extractField(gameJson, "Stars"));
        System.out.println("  Risk:     " + extractField(gameJson, "RiskLevel"));
        System.out.println("  MinBet:   " + extractField(gameJson, "MinBet") + " FUN");
        System.out.println("  MaxBet:   " + extractField(gameJson, "MaxBet") + " FUN");
    }


    private void displayPlayResult(String response, String betAmount) {
        if (response == null) {
            System.out.println("Δεν ήρθε απάντηση.");
            return;
        }

        if (response.startsWith("WIN|")) {
            double amount = Double.parseDouble(response.split("\\|")[1]);
            System.out.println("╔══════════════════════════╗");
            System.out.println("║  ΚΕΡΔΙΣΕΣ! +" + amount + " FUN   ║");
            System.out.println("╚══════════════════════════╝");
        } else if (response.startsWith("LOSS|")) {
            System.out.println("╔══════════════════════════╗");
            System.out.println("║  ΕΧΑΣΕΣ  -" + betAmount + " FUN   ║");
            System.out.println("╚══════════════════════════╝");
        } else {
            System.out.println("Αποτέλεσμα: " + response);
        }
    }


    private String sendToMaster(String message) {
        try (
            Socket socket = new Socket(masterHost, masterPort);
            PrintWriter out = new PrintWriter(
                new OutputStreamWriter(socket.getOutputStream()), true);
            BufferedReader in = new BufferedReader(
                new InputStreamReader(socket.getInputStream()))
        ) {
            System.out.println("[App] Sending: " + message);
            out.println(message);
            return in.readLine();
        } catch (ConnectException e) {
            return "ERROR|Cannot connect to Master at " + masterHost + ":" + masterPort;
        } catch (IOException e) {
            return "ERROR|" + e.getMessage();
        }
    }


    private String extractField(String json, String fieldName) {
        String key = "\"" + fieldName + "\"";
        int idx = json.indexOf(key);
        if (idx == -1) return "N/A";

        int colon = json.indexOf(":", idx + key.length());
        if (colon == -1) return "N/A";

        int start = colon + 1;
        while (start < json.length() && json.charAt(start) == ' ') start++;

        if (start < json.length() && json.charAt(start) == '"') {
            int end = json.indexOf('"', start + 1);
            return json.substring(start + 1, end);
        } else {
            int end = start;
            while (end < json.length() && json.charAt(end) != ',' && json.charAt(end) != '}') end++;
            return json.substring(start, end).trim();
        }
    }

    // ── main ─────────────────────────────────────────────────────────
    public static void main(String[] args) {
        String host = args.length > 0 ? args[0] : "localhost";
        int    port = args.length > 1 ? Integer.parseInt(args[1]) : 5000;

        DummyApp app = new DummyApp(host, port);
        app.start();
    }
}