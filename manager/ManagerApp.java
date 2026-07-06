package manager;

import java.io.*;
import java.net.*;
import java.util.Scanner;


public class ManagerApp {

    private final String masterHost;
    private final int    masterPort;
    private final Scanner scanner = new Scanner(System.in);

    public ManagerApp(String masterHost, int masterPort) {
        this.masterHost = masterHost;
        this.masterPort = masterPort;
    }

    // ── Main Menu─────────────────────────────────────────────────
    public void start() {
        System.out.println("╔══════════════════════════════════╗");
        System.out.println("║     MANAGER CONSOLE APP          ║");
        System.out.println("║  Connected to: " + masterHost + ":" + masterPort + "         ║");
        System.out.println("╚══════════════════════════════════╝");

        while (true) {
            System.out.println("\n── Μενού ──────────────────────────");
            System.out.println("1. Προσθήκη παιχνιδιού");
            System.out.println("2. Αφαίρεση παιχνιδιού");
            System.out.println("3. Αλλαγή Risk Level");
            System.out.println("4. Στατιστικά ανά Provider");
            System.out.println("5. Στατιστικά ανά Παίκτη");
            System.out.println("0. Έξοδος");
            System.out.print("Επιλογή: ");

            String choice = scanner.nextLine().trim();

            switch (choice) {
                case "1": addGame();         break;
                case "2": removeGame();      break;
                case "3": editRisk();        break;
                case "4": statsProvider();   break;
                case "5": statsPlayer();     break;
                case "0":
                    System.out.println("Αποσύνδεση...");
                    return;
                default:
                    System.out.println("❌ Μη έγκυρη επιλογή.");
            }
        }
    }

    // ── 1. Prosthiiki paixnidiou ──────────────────────────────────────
    private void addGame() {
        System.out.println("\n── Προσθήκη Παιχνιδιού ────────────");
        System.out.print("Δώσε path του JSON αρχείου (ή ENTER για manual εισαγωγή): ");
        String path = scanner.nextLine().trim();

        String json;
        if (!path.isEmpty()) {
            // Diavazoume apo arxeio
            json = readJsonFromFile(path);
            if (json == null) return; // error already printed
        } else {
            // Manual eisagwgh
            json = buildJsonManually();
        }

        String response = sendToMaster("ADD_GAME|" + json);
        System.out.println("Απάντηση Master: " + response);
    }

    // ── 2. Afairesh Paixnidiou ──────────────────────────────────────
    private void removeGame() {
        System.out.println("\n── Αφαίρεση Παιχνιδιού ────────────");
        System.out.print("Όνομα παιχνιδιού: ");
        String gameName = scanner.nextLine().trim();

        if (gameName.isEmpty()) {
            System.out.println("❌ Το όνομα δεν μπορεί να είναι κενό.");
            return;
        }

        String response = sendToMaster("REMOVE_GAME|" + gameName);
        System.out.println("Απάντηση Master: " + response);
    }

    // ── 3. Allagh Risk Level ────────────────────────────────────────
    private void editRisk() {
        System.out.println("\n── Αλλαγή Risk Level ───────────────");
        System.out.print("Όνομα παιχνιδιού: ");
        String gameName = scanner.nextLine().trim();

        System.out.println("Νέο Risk Level:");
        System.out.println("  1. low");
        System.out.println("  2. medium");
        System.out.println("  3. high");
        System.out.print("Επιλογή: ");
        String riskChoice = scanner.nextLine().trim();

        String newRisk;
        switch (riskChoice) {
            case "1": newRisk = "low";    break;
            case "2": newRisk = "medium"; break;
            case "3": newRisk = "high";   break;
            default:
                System.out.println("❌ Μη έγκυρη επιλογή.");
                return;
        }

        String response = sendToMaster("EDIT_RISK|" + gameName + "|" + newRisk);
        System.out.println("Απάντηση Master: " + response);
    }

    // ── 4. Statistika ana Provider ──────────────────────────────────
    private void statsProvider() {
        System.out.println("\n── Στατιστικά Provider ─────────────");
        System.out.print("Όνομα Provider: ");
        String providerName = scanner.nextLine().trim();

        String response = sendToMaster("STATS_PROVIDER|" + providerName);
        System.out.println("\n📊 Αποτελέσματα:");
        printStats(response);
    }

    // ── 5. Statistika ana paikth ────────────────────────────────────
    private void statsPlayer() {
        System.out.println("\n── Στατιστικά Παίκτη ───────────────");
        System.out.print("Player ID: ");
        String playerId = scanner.nextLine().trim();

        String response = sendToMaster("STATS_PLAYER|" + playerId);
        System.out.println("\n📊 Αποτελέσματα:");
        printStats(response);
    }

    // ── Apotolh munhmatos ston Master & lhpsh apanthshs ────────────
    /**
     * Kathe fora anoigoume nea syndesh TCP ston Master,
     * stelnoume to munhma kia diavazoume thn apanthsh
     * H syndesh kleinei automata meta
     */
    private String sendToMaster(String message) {
        try (
            Socket socket = new Socket(masterHost, masterPort);
            PrintWriter out = new PrintWriter(
                new OutputStreamWriter(socket.getOutputStream()), true);
            BufferedReader in = new BufferedReader(
                new InputStreamReader(socket.getInputStream()))
        ) {
            System.out.println("[Manager] Sending: " + message);
            out.println(message);
            return in.readLine();

        } catch (ConnectException e) {
            return "❌ ERROR: Δεν μπόρεσε να συνδεθεί στον Master (" + masterHost + ":" + masterPort + ")";
        } catch (IOException e) {
            return "❌ ERROR: " + e.getMessage();
        }
    }

    // ── Diavazei JSON apo arxeio ────────────────────────────────────
    private String readJsonFromFile(String path) {
        try {
            BufferedReader reader = new BufferedReader(new FileReader(path));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line.trim()); // afairoume newlines gia na taxodevei se mia grammh TCP
            }
            reader.close();
            return sb.toString();
        } catch (FileNotFoundException e) {
            System.out.println("❌ Αρχείο δεν βρέθηκε: " + path);
            return null;
        } catch (IOException e) {
            System.out.println("❌ Σφάλμα ανάγνωσης: " + e.getMessage());
            return null;
        }
    }

    // ── Manual eisagwgh JSON ────────────────────────────────────────
    private String buildJsonManually() {
        System.out.println("(Συμπλήρωσε τα στοιχεία του παιχνιδιού)");

        System.out.print("GameName: ");
        String gameName = scanner.nextLine().trim();

        System.out.print("ProviderName: ");
        String providerName = scanner.nextLine().trim();

        System.out.print("Stars (1-5): ");
        String stars = scanner.nextLine().trim();

        System.out.print("NoOfVotes: ");
        String votes = scanner.nextLine().trim();

        System.out.print("GameLogo path: ");
        String logo = scanner.nextLine().trim();

        System.out.print("MinBet (0.1 / 1 / 5): ");
        String minBet = scanner.nextLine().trim();

        System.out.print("MaxBet: ");
        String maxBet = scanner.nextLine().trim();

        System.out.print("RiskLevel (low/medium/high): ");
        String risk = scanner.nextLine().trim();

        System.out.print("HashKey: ");
        String hashKey = scanner.nextLine().trim();

        // Xtizoume to JSON string xeirokinita
        return "{\"GameName\":\"" + gameName + "\","
             + "\"ProviderName\":\"" + providerName + "\","
             + "\"Stars\":" + stars + ","
             + "\"NoOfVotes\":" + votes + ","
             + "\"GameLogo\":\"" + logo + "\","
             + "\"MinBet\":" + minBet + ","
             + "\"MaxBet\":" + maxBet + ","
             + "\"RiskLevel\":\"" + risk + "\","
             + "\"HashKey\":\"" + hashKey + "\"}";
    }

    // ── Emfanish statistikwn ────────────────────────────────────────
    private void printStats(String response) {
        if (response == null || response.isEmpty()) {
            System.out.println("❌ Δεν ήρθε απάντηση.");
            return;
        }
        // Ta statistika erxontai ws "RESULT|game1:+100, game2:-50, Total:+50 FUN"
        // h "RESULT|Total Profit/Loss: -200 FUN"

        String[] parts = response.split("\\|", 2);
        if (parts.length > 1) {
            String[] entries = parts[1].split(",\\s*");
            for (String entry : entries) {
                if (!entry.trim().isEmpty()) {
                    System.out.println("  • " + entry.trim());
                }
            }
        } else {
            System.out.println("  " + response);
        }
    }

    // ── main ────────────────────────────────────────────────────────
    public static void main(String[] args) {
        String host = args.length > 0 ? args[0] : "localhost";
        int    port = args.length > 1 ? Integer.parseInt(args[1]) : 5000;

        ManagerApp app = new ManagerApp(host, port);
        app.start();
    }
}