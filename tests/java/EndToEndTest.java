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

            float[] angle = {4.0f}; // radians; the card is put down at any angle
            table.put(1, 5, 0.5f, 0.5f, angle[0]);
            check("menu card through TUIO opens the pie", () -> state.view().pie.open
                    && state.view().category.equals("Breakfast"));
            check("TUIO status on", () -> state.view().tuioAlive);
            turn(table, angle, 60);
            check("turning 60 degrees highlights Main dishes", () -> state.view().pie.highlight == 1);
            command(pyIn, pyOut, "gesture check 0.88");
            check("✓ gesture opens the Main dishes pie", () -> state.view().pie.level == dinesense.PieMenu.Level.DISHES);
            command(pyIn, pyOut, "gesture check 0.88");
            check("✓ on Mona's favourite Fattah: quantity mode", () -> state.view().pie.dishMarker == 4
                    && state.view().pie.level == dinesense.PieMenu.Level.QUANTITY);
            turn(table, angle, 60);
            check("turning 60 degrees = 2 Fattah", () -> state.view().order.quantity(4) == 2);
            snapshot(panel, "1-quantity");
            command(pyIn, pyOut, "gesture check 0.88");
            command(pyIn, pyOut, "gesture swipe_left 0.91");
            check("swipe left reaches the Back slice", () -> state.view().pie.highlight
                    == state.view().pieDishes.size());
            command(pyIn, pyOut, "gesture check 0.88");
            turn(table, angle, 90);
            check("back to categories, turned to Desserts", () -> state.view().category.equals("Desserts"));
            command(pyIn, pyOut, "gesture check 0.88");
            command(pyIn, pyOut, "gesture check 0.88");
            turn(table, angle, 30);
            check("1 Kunafa", () -> state.view().order.quantity(9) == 1);
            command(pyIn, pyOut, "gesture check 0.88");

            table.lift(1);
            check("lifting the card closes the pie, order kept", () -> !state.view().pie.open
                    && state.view().order.quantity(4) == 2);
            command(pyIn, pyOut, "gesture check 0.88");
            check("check with Kunafa asks Send anyway", () -> state.view().awaitingSendAnyway);
            snapshot(panel, "2-send-anyway");
            command(pyIn, pyOut, "gesture cross 0.80");
            check("cross answers no", () -> !state.view().awaitingSendAnyway && sent.isEmpty());
            command(pyIn, pyOut, "gesture cross 0.80");
            check("second cross removes Kunafa", () -> !state.view().order.contains(9));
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

    /** Turns the menu card (session 1, marker 5) clockwise in 10-degree frames, as a hand would. */
    static void turn(FakeReacTIVision table, float[] angleRad, int degrees) throws Exception {
        for (int d = 0; d <= degrees; d += 10) {
            table.put(1, 5, 0.5f, 0.5f, angleRad[0] + (float) Math.toRadians(d));
            Thread.sleep(15);

        }
        angleRad[0] += (float) Math.toRadians(degrees);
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
