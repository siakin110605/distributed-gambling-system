package com.gamblingproject;

import java.io.*;
import java.net.*;

/**
 * TCPClient — Επικοινωνία με τον Master μέσω TCP.
 *
 * Χρησιμοποιείται από όλες τις Activities για αποστολή εντολών.
 * Η επικοινωνία γίνεται ΑΣΥΓΧΡΟΝΑ μέσω Thread ώστε το UI
 * να παραμένει διαδραστικό.
 *
 * Χρήση:
 *   TCPClient.sendAsync("SEARCH|player1|any|any|any", response -> {
 *       // ενημέρωση UI με το response
 *   });
 */
public class TCPClient {

    private static final String MASTER_HOST = "10.0.2.2"; // localhost για emulator
    private static final int    MASTER_PORT = 5000;

    /**
     * Interface για callback όταν έρθει η απάντηση.
     */
    public interface ResponseCallback {
        void onResponse(String response);
    }

    /**
     * Στέλνει μήνυμα στον Master ΑΣΥΓΧΡΟΝΑ (σε ξεχωριστό Thread).
     * Καλεί το callback όταν έρθει η απάντηση.
     *
     * @param message  το μήνυμα προς τον Master
     * @param callback καλείται με την απάντηση
     */
    public static void sendAsync(String message, ResponseCallback callback) {
        new Thread(() -> {
            String response = send(message);
            if (callback != null) {
                callback.onResponse(response);
            }
        }).start();
    }

    /**
     * Στέλνει μήνυμα στον Master ΣΥΓΧΡΟΝΑ.
     * ΜΗΝ καλείς αυτό από το UI thread!
     */
    public static String send(String message) {
        try (
                Socket socket = new Socket(MASTER_HOST, MASTER_PORT);
                PrintWriter out = new PrintWriter(
                        new OutputStreamWriter(socket.getOutputStream()), true);
                BufferedReader in = new BufferedReader(
                        new InputStreamReader(socket.getInputStream()))
        ) {
            out.println(message);
            return in.readLine();
        } catch (ConnectException e) {
            return "ERROR|Cannot connect to Master";
        } catch (IOException e) {
            return "ERROR|" + e.getMessage();
        }
    }
}


