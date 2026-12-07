import TUIO.TuioClient;
import dinesense.BrainLink;
import dinesense.Menu;
import dinesense.Mode;
import dinesense.Profile;
import dinesense.SentOrder;
import dinesense.TablePanel;
import dinesense.TableState;
import dinesense.TuioBridge;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;
import javax.imageio.ImageIO;

/**
 * Whole system without cameras: the real Python socket code (tests/e2e/python_side.py), reacTIVision-style
 * UDP bundles into the real TuioClient, the real BrainLink, TableState and drawing. Saves screenshots.
 */
public final class EndToEndTest {
    static final int TUIO_PORT = 3399;   // not 3333, so a running reacTIVision does not interfere
    static final int BRAIN_PORT = 65499; // not 65434, so a running brain does not interfere
    static final long WAIT_MILLIS = 5000;
    static int checks;
    static int failures;

    static void check(String name, BooleanSupplier condition) throws InterruptedException {
        checks++;
        long deadline = System.currentTimeMillis() + WAIT_MILLIS;
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > deadline) {
                failures++;
                System.out.println("FAIL: " + name);
                return;
            }
            Thread.sleep(20);
        }
    }

    public static void main(String[] args) throws Exception {
        new File("tests/results").mkdirs();
        Process python = new ProcessBuilder(".venv/bin/python", "-m", "tests.e2e.python_side",
                String.valueOf(BRAIN_PORT)).redirectErrorStream(true).start();
        BufferedReader pyOut = new BufferedReader(new InputStreamReader(python.getInputStream(), StandardCharsets.UTF_8));
        PrintWriter pyIn = new PrintWriter(python.getOutputStream(), true, StandardCharsets.UTF_8);
        if (!"ready".equals(pyOut.readLine())) {
            throw new IllegalStateException("Python side did not start");
        }

        List<SentOrder> sent = Collections.synchronizedList(new ArrayList<>());
        TableState state = new TableState(Menu.load(Paths.get("menu.csv")), Profile.load(Paths.get("profiles.csv")),
                Mode.DINNER, System::currentTimeMillis, sent::add);
        TuioClient tuio = new TuioClient(TUIO_PORT);
        tuio.addTuioListener(new TuioBridge(state, () -> { }));
        tuio.connect();
        new BrainLink(state, () -> { }, BRAIN_PORT).start();
        TablePanel panel = new TablePanel(state);
        panel.setSize(1440, 900);

        try (FakeReacTIVision table = new FakeReacTIVision(TUIO_PORT)) {
            check("Java connects to the Python brain", () -> state.view().brainConnected);
            command(pyIn, pyOut, "profile Mona");
            check("Bluetooth profile arrives over the socket", () -> state.view().profile.name.equals("Mona"));

            table.put(1, 4, 0.35f, 0.4f, 4.0f);  // placed at any angle
            table.put(2, 9, 0.65f, 0.6f, 1.0f);
            check("two cards seen through TUIO", () -> state.view().cards.size() == 2);
            check("TUIO status on", () -> state.view().tuioAlive);
            check("placed dishes start at 0", () -> state.view().order.contains(4)
                    && state.view().order.quantity(4) == 0);
            turn(table, 1, 4, 0.35f, 0.4f, 4.0f, 60);   // Fattah: 60 degrees clockwise -> 2
            turn(table, 2, 9, 0.65f, 0.6f, 1.0f, 30);   // Kunafa: 30 degrees -> 1
            check("turning the cards sets 2 Fattah and 1 Kunafa", () -> state.view().order.quantity(4) == 2
                    && state.view().order.quantity(9) == 1);
            snapshot(panel, "1-cards-on-table");

            String before = state.view().category;
            command(pyIn, pyOut, "gesture swipe_right 0.91");
            check("swipe gesture changes the category", () -> !state.view().category.equals(before));
            command(pyIn, pyOut, "gesture check 0.88");
            check("check with Kunafa asks Send anyway", () -> state.view().awaitingSendAnyway);
            snapshot(panel, "2-send-anyway");
            command(pyIn, pyOut, "gesture cross 0.80");
            check("cross answers no", () -> !state.view().awaitingSendAnyway && sent.isEmpty());
            command(pyIn, pyOut, "gesture cross 0.80");
            check("second cross removes Kunafa", () -> !state.view().order.contains(9));

            table.put(3, dinesense.PieMenu.NAVIGATOR_MARKER_ID, 0.5f, 0.5f, 0f);
            check("navigator card through TUIO opens the pie", () -> state.view().pie.open
                    && state.view().cards.size() == 2);
            table.lift(3);
            check("lifting the navigator closes the pie", () -> !state.view().pie.open);
            table.lift(1);
            table.lift(2);
            check("cards lifted, Fattah stays ordered", () -> state.view().cards.isEmpty()
                    && state.view().order.quantity(4) == 2);
            command(pyIn, pyOut, "gesture check 0.90");
            check("order reaches the waiter", () -> sent.size() == 1
                    && sent.get(0).lines.get(0).startsWith("2 x Chicken Fattah") && sent.get(0).customer.equals("Mona"));
            snapshot(panel, "3-order-sent");
        } finally {
            pyIn.println("quit");
            python.waitFor();
            tuio.disconnect();
        }
        System.out.println(failures == 0 ? "E2E PASS (" + checks + " checks)" : failures + " of " + checks + " FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }

    /** Turns a card in 10-degree frames, as a hand would, starting from its current angle (radians). */
    static void turn(FakeReacTIVision table, int session, int marker, float x, float y, float fromRad, int degrees)
            throws Exception {
        for (int d = 0; d <= degrees; d += 10) {
            table.put(session, marker, x, y, fromRad + (float) Math.toRadians(d));
            Thread.sleep(15);
        }
    }

    static void command(PrintWriter in, BufferedReader out, String line) throws Exception {
        in.println(line);
        String reply = out.readLine();
        if (reply == null || !reply.startsWith("done")) {
            throw new IllegalStateException("Python side: " + reply);
        }
    }

    static void snapshot(TablePanel panel, String name) throws Exception {
        Thread.sleep(dinesense.Theme.ANIM_MILLIS + 50); // let the appear/slide animations finish
        BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
        panel.paint(image.getGraphics());
        ImageIO.write(image, "png", new File("tests/results/e2e-" + name + ".png"));
    }
}
