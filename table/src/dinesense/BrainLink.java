package dinesense;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Lab 2 socket client: connects to the Python brain and turns its lines into TableState calls.
 * Reconnects every few seconds, so Python and Java can be started in any order.
 *   PROFILE|Mona            GESTURE|check|0.87            HELP|gesture
 *   FACE|Mona|0.62          EXPR|happy|0.71               SEEN|person=2;cup=1;cell phone=0
 * Java -> Python (same socket):  PRIVACY|face=off  /  PRIVACY|face=on
 */
public final class BrainLink extends Thread {
    public static final String HOST = "localhost";
    public static final int PORT = 65434;
    private static final int RETRY_MILLIS = 2000;
    private static final int CONNECT_TIMEOUT_MILLIS = 1000;

    private final TableState state;
    private final Runnable repaint;
    private final int port;
    private volatile java.io.Writer out; // the open connection, for lines back to Python
    private volatile GazeController gaze; // GAZE| lines go here (Lab 8)

    public BrainLink(TableState state, Runnable repaint, int port) {
        super("brain-link");
        setDaemon(true);
        this.state = state;
        this.repaint = repaint;
        this.port = port;
    }

    @Override
    public void run() {
        while (!isInterrupted()) {
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress(HOST, port), CONNECT_TIMEOUT_MILLIS);
                BufferedReader in = new BufferedReader(
                        new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                out = new java.io.OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8);
                state.setBrainConnected(true);
                repaint.run();
                System.out.println("Connected to the Python brain on " + HOST + ":" + port);
                String line;
                while ((line = in.readLine()) != null) {
                    handle(line);
                }
            } catch (IOException e) {
                // brain not running yet, or it stopped: try again shortly
            }
            out = null;
            state.setBrainConnected(false);
            repaint.run();
            try {
                Thread.sleep(RETRY_MILLIS);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    /** Applies one message. Malformed lines are ignored, so a bad message cannot crash the table. */
    public static void apply(TableState state, String line) {
        String[] parts = line.trim().split("\\|", -1);
        if (parts.length == 2 && parts[0].equals("PROFILE")) {
            state.brainProfile(parts[1]);
        } else if (parts.length == 3 && parts[0].equals("GESTURE")) {
            try {
                state.gesture(parts[1], Float.parseFloat(parts[2]));
            } catch (NumberFormatException e) {
                System.err.println("Ignoring bad gesture message: " + line);
            }
        } else if (parts.length == 2 && parts[0].equals("HELP")) {
            state.requestHelp(HelpDesk.Trigger.GESTURE);
        } else if (parts.length == 3 && parts[0].equals("FACE")) {
            try {
                state.faceSeen(parts[1], Float.parseFloat(parts[2]));
            } catch (NumberFormatException e) {
                System.err.println("Ignoring bad face message: " + line);
            }
        } else if (parts.length >= 2 && parts[0].equals("EXPR")) {
            state.expression(parts[1]);
        } else if (parts.length == 2 && parts[0].equals("SEEN")) {
            state.seen(Scene.parse(parts[1]));
        } else if (!line.isBlank()) {
            System.err.println("Ignoring unknown message: " + line);
        }
    }

    public void setGaze(GazeController g) {
        gaze = g;
    }

    /** A line back to Python; dropped quietly when it is not connected. */
    public void send(String line) {
        java.io.Writer w = out;
        if (w == null) {
            return;
        }
        try {
            synchronized (this) {
                w.write(line + "\n");
                w.flush();
            }
        } catch (IOException e) {
            out = null;
        }
    }

    private void handle(String line) {
        GazeController g = gaze;
        if (g != null && line.startsWith("GAZE|")) {
            g.line(line.trim().split("\\|", -1));
            return;
        }
        apply(state, line);
        repaint.run();
    }
}
