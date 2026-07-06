package master;

import java.io.*;
import java.net.*;

/**
 * Διαχειρίζεται την TCP σύνδεση του Master με τον Reducer.
 * Ίδιο pattern με WorkerConnection — synchronized για thread safety.
 */
public class ReducerConnection {

    private final String host;
    private final int    port;
    private Socket         socket;
    private PrintWriter    out;
    private BufferedReader in;

    public ReducerConnection(String host, int port) throws IOException {
        this.host = host;
        this.port = port;
        connect();
    }

    private void connect() throws IOException {
        socket = new Socket(host, port);
        out    = new PrintWriter(new OutputStreamWriter(socket.getOutputStream()), true);
        in     = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        System.out.println("[Master] Connected to Reducer at " + host + ":" + port);
    }

    /**
     * Στέλνει partial results στον Reducer και περιμένει το τελικό αποτέλεσμα.
     * synchronized — πολλοί ClientHandler threads μπορεί να χρησιμοποιούν
     * τον Reducer ταυτόχρονα.
     */
    public synchronized String reduce(String message) throws IOException {
        out.println(message);
        return in.readLine();
    }

    public void close() {
        try { socket.close(); } catch (IOException ignored) {}
    }

    public String getHost() { return host; }
    public int    getPort() { return port; }
}