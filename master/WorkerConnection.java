package master;

import java.io.*;
import java.net.*;

/**
 * Διαχειρίζεται την TCP σύνδεση του Master με έναν Worker.
 *
 * ΣΗΜΑΝΤΙΚΟ για συγχρονισμό:
 * Πολλοί ClientHandler threads μπορεί να θέλουν να μιλήσουν στον ίδιο
 * Worker ταυτόχρονα. Γι' αυτό η μέθοδος sendAndReceive() είναι synchronized.
 */
public class WorkerConnection {

    private final String host;
    private final int    port;
    private Socket           socket;
    private PrintWriter      out;
    private BufferedReader   in;

    public WorkerConnection(String host, int port) throws IOException {
        this.host = host;
        this.port = port;
        connect();
    }

    private void connect() throws IOException {
        socket = new Socket(host, port);
        out    = new PrintWriter(new OutputStreamWriter(socket.getOutputStream()), true);
        in     = new BufferedReader(new InputStreamReader(socket.getInputStream()));
    }

    /**
     * Στέλνει ένα μήνυμα στον Worker και επιστρέφει την απάντησή του.
     *
     * Είναι synchronized ώστε δύο threads να μην "μπλέξουν" τα μηνύματά τους.
     * Αυτό είναι το ίδιο pattern με το synchronized(list) που είδαμε στο φροντιστήριο,
     * απλώς εδώ κλειδώνουμε ολόκληρο το αντικείμενο (this).
     */
    public synchronized String sendAndReceive(String message) throws IOException {
        out.println(message);       // στέλνουμε το μήνυμα
        return in.readLine();       // περιμένουμε την απάντηση
    }

    /**
     * Για MapReduce: στέλνουμε χωρίς να περιμένουμε αμέσως απάντηση.
     * Η απάντηση θα διαβαστεί αργότερα μέσω readLine().
     */
    public synchronized void send(String message) throws IOException {
        out.println(message);
    }

    /**
     * Διαβάζει μια γραμμή από τον Worker (για MapReduce collect φάση).
     */
    public synchronized String receive() throws IOException {
        return in.readLine();
    }

    public String getHost() { return host; }
    public int    getPort() { return port; }

    public void close() {
        try { socket.close(); } catch (IOException ignored) {}
    }
}