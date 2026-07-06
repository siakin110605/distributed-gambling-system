package worker;

import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * SRGClient — TCP Client που συνδέεται με τον Secure Random Generator.
 *
 * Πρωτόκολλο SRG:
 *   Worker στέλνει:  REQUEST|hashKey
 *   SRG απαντάει:    RANDOM|number|sha256hash
 *
 * Ασφάλεια (από εκφώνηση):
 *   Ο SRG στέλνει μαζί με τον αριθμό το sha256(number + secret).
 *   Ο Worker επαναϋπολογίζει το hash και συγκρίνει.
 *   Αν δεν ταιριάζουν → ο αριθμός απορρίπτεται.
 *
 * Producer-Consumer:
 *   Ο SRGClient διατηρεί έναν buffer (Queue) με προ-φορτωμένους
 *   τυχαίους αριθμούς. Ένας producer thread γεμίζει συνεχώς
 *   τον buffer, και ο Worker παίρνει αριθμούς από αυτόν (consumer).
 *   Αυτό αποφεύγει την καθυστέρηση TCP σε κάθε ποντάρισμα.
 */
public class SRGClient {

    private final String srgHost;
    private final int    srgPort;
    private final String hashKey;
    private final String gameName;

    // Producer-Consumer buffer
    private final int[] buffer;
    private int count = 0;
    private static final int BUFFER_SIZE = 10;

    // Producer thread — trexei synexws sto paraskhnio
    private Thread producerThread;
    private boolean running = false;

    public SRGClient(String srgHost, int srgPort, String hashKey, String gameName) {
        this.srgHost  = srgHost;
        this.srgPort  = srgPort;
        this.hashKey  = hashKey;
        this.gameName = gameName;
        this.buffer   = new int[BUFFER_SIZE];
    }

    // ── ekkinhsh Producer Thread ─────────────────────────────────────
    /**
     * Ξεκινά τον producer thread που γεμίζει τον buffer.
     * Καλείται κατά την εκκίνηση του Worker.
     */
    public void start() {
        running = true;
        producerThread = new Thread(() -> {
            System.out.println("[SRGClient:" + gameName + "] Producer started.");
            while (running) {
                try {
                    //  an o buffer einai gematos perimenoume
                    synchronized (this) {
                        while (count == BUFFER_SIZE && running) {
                            System.out.println("[SRGClient:" + gameName
                                + "] Buffer full, waiting...");
                            wait();
                        }
                        if (!running) break;
                    }

                    // pairnoume arithmo apo ton SRG
                    int randomNumber = fetchFromSRG();

                    // vazoume ston buffer
                    synchronized (this) {
                        buffer[count] = randomNumber;
                        count++;
                        System.out.println("[SRGClient:" + gameName
                            + "] Added to buffer. Count=" + count);
                        notifyAll(); // ειδοποιούμε consumer που περιμένει
                    }

                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (IOException e) {
                    System.err.println("[SRGClient:" + gameName
                        + "] SRG connection error: " + e.getMessage());

                    try { Thread.sleep(5000); }
                    catch (InterruptedException ie) { break; }
                }
            }
            System.out.println("[SRGClient:" + gameName + "] Producer stopped.");
        });
        producerThread.setDaemon(true);
        producerThread.start();
    }

    // ── Consumer: pairnei arithmo apo ton buffer ──────────────────────
    /**
     * Επιστρέφει τον επόμενο τυχαίο αριθμό από τον buffer.
     * Αν ο buffer είναι άδειος, περιμένει τον producer (wait).
     *
     * Αυτό είναι το CONSUMER μέρος του producer-consumer pattern.
     */
    public synchronized int getNextRandom() throws InterruptedException {
    // perimenoume max 3sec gia ton SRG
    long deadline = System.currentTimeMillis() + 3000;
    while (count == 0) {
        long remaining = deadline - System.currentTimeMillis();
        if (remaining <= 0) {
            // Timeout — xrhsimopoioume fallback random
            System.out.println("[SRGClient:" + gameName
                + "] SRG timeout! Using fallback random.");
            return (int)(Math.random() * 10000);
        }
        System.out.println("[SRGClient:" + gameName
            + "] Buffer empty, waiting for producer...");
        wait(remaining);
    }

        // pairnoume ton prwto (FIFO)
        int randomNumber = buffer[0];

        // metakinoume tous ypoloipous
        for (int i = 0; i < count - 1; i++) {
            buffer[i] = buffer[i + 1];
        }
        count--;

        System.out.println("[SRGClient:" + gameName
            + "] Consumed random=" + randomNumber + " Buffer count=" + count);

        notifyAll();
        return randomNumber;
    }

    // ── syndesh me SRG kai lhpsh arithmou ─────────────────────────────
    /**
     * Ανοίγει TCP σύνδεση με τον SRG, στέλνει request
     * και επιστρέφει τον επαληθευμένο τυχαίο αριθμό.
     */
    private int fetchFromSRG() throws IOException {
        try (
            Socket socket = new Socket(srgHost, srgPort);
            PrintWriter out = new PrintWriter(
                new OutputStreamWriter(socket.getOutputStream()), true);
            BufferedReader in = new BufferedReader(
                new InputStreamReader(socket.getInputStream()))
        ) {
            // Stelnoume request me to hashKey
            out.println("REQUEST|" + hashKey);

            // Lambnoume: RANDOM|number|sha256hash
            String response = in.readLine();
            if (response == null) throw new IOException("SRG closed connection");

            String[] parts = response.split("\\|");
            if (parts.length != 3 || !parts[0].equals("RANDOM")) {
                throw new IOException("Invalid SRG response: " + response);
            }

            int randomNumber  = Integer.parseInt(parts[1]);
            String receivedHash = parts[2];

            // epalitheush SHA-256
            String expectedHash = sha256(randomNumber + hashKey);
            if (!expectedHash.equals(receivedHash)) {
                throw new IOException("SHA-256 verification FAILED for game " + gameName);
            }

            System.out.println("[SRGClient:" + gameName
                + "] Verified random=" + randomNumber);
            return randomNumber;
        }
    }

    // ── SHA-256 ypologismos──────────────────────────────────────────
    /**
     * Υπολογίζει SHA-256 hash ενός string.
     * Χρησιμοποιείται για επαλήθευση τυχαίων αριθμών.
     */
    public static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(input.getBytes());

            // metatroph bytes σε hex string
            StringBuilder hexString = new StringBuilder();
            for (byte b : hashBytes) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) hexString.append('0');
                hexString.append(hex);
            }
            return hexString.toString();

        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }

    // ── diakoph Producer ─────────────────────────────────────────────
    public synchronized void stop() {
        running = false;
        notifyAll();
    }
}