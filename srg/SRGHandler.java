package srg;

import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;

/**
 * SRGHandler — thread που εξυπηρετεί έναν Worker.
 *
 * Για κάθε REQUEST που λαμβάνει:
 *  1. Παράγει τυχαίο αριθμό με SecureRandom
 *  2. Υπολογίζει sha256(number + hashKey)
 *  3. Στέλνει: RANDOM|number|hash
 *
 * Πρωτόκολλο:
 *   Worker:  REQUEST|hashKey
 *   SRG:     RANDOM|number|sha256hash
 */
public class SRGHandler extends Thread {

    private final Socket socket;


    private static final SecureRandom secureRandom = new SecureRandom();

    public SRGHandler(Socket socket) {
        this.socket = socket;
    }

    @Override
    public void run() {
        try (
            BufferedReader in  = new BufferedReader(
                new InputStreamReader(socket.getInputStream()));
            PrintWriter    out = new PrintWriter(
                new OutputStreamWriter(socket.getOutputStream()), true)
        ) {
            String line;
            while ((line = in.readLine()) != null) {
                System.out.println("[SRGHandler] Received: " + line);
                String response = handleRequest(line);
                System.out.println("[SRGHandler] Sending: " + response);
                out.println(response);
            }
        } catch (IOException e) {
            System.err.println("[SRGHandler] Connection error: " + e.getMessage());
        } finally {
            try { socket.close(); } catch (IOException ignored) {}
        }
    }

    // ── xeirismos REQUEST ────────────────────────────────────────────
    private String handleRequest(String message) {
        String[] parts = message.split("\\|");

        if (!parts[0].equals("REQUEST") || parts.length < 2) {
            return "ERROR|Invalid request format";
        }

        String hashKey = parts[1];

        // paragwgh tyxaiou arithmou
        int randomNumber = Math.abs(secureRandom.nextInt());

        // ypologismos SHA-256
        String hash = sha256(randomNumber + hashKey);

        System.out.println("[SRGHandler] Generated random=" + randomNumber
            + " for hashKey=" + hashKey);

        return "RANDOM|" + randomNumber + "|" + hash;
    }

    // ── SHA-256 ypologismos ──────────────────────────────────────────
    public static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(input.getBytes());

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
}