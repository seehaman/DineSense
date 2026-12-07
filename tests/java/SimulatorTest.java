import dinesense.Main;
import dinesense.Menu;
import dinesense.Mode;
import dinesense.PieMenu;
import dinesense.Profile;
import dinesense.SentOrder;
import dinesense.Simulator;
import dinesense.TablePanel;
import dinesense.TableState;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.JPanel;

/** The whole demo with the keyboard only (--sim), through Main.Keys exactly as the window receives keys. */
public final class SimulatorTest {
    private static int checks;
    private static int failures;
    static final long[] NOW = {5_000_000};
    static final JPanel SOURCE = new JPanel();

    static void check(String name, boolean ok) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + name);
        }
    }

    static void press(Main.Keys keys, TableState s, int code, int times) {
        for (int i = 0; i < times; i++) {
            NOW[0] += 120;
            keys.keyPressed(new KeyEvent(SOURCE, KeyEvent.KEY_PRESSED, NOW[0], 0, code, KeyEvent.CHAR_UNDEFINED));
            s.tick();
        }
    }

    static void press(Main.Keys keys, TableState s, int code) {
        press(keys, s, code, 1);
    }

    public static void main(String[] args) throws Exception {
        Menu menu = Menu.load(Paths.get("menu.csv"));
        List<SentOrder> sent = new ArrayList<>();
        TableState s = new TableState(menu, Profile.load(Paths.get("profiles.csv")), Mode.DINNER, () -> NOW[0],
                sent::add);
        s.setSimulated(true);
        Main.Keys keys = new Main.Keys(s, () -> { }, new Simulator(s));
        TablePanel panel = new TablePanel(s);
        panel.setSize(1440, 900);
        new File("tests/results").mkdirs();

        check("simulator starts with the key help", s.view().showHelp && s.view().simulated);
        snapshot(panel, "sim-0-help");
        press(keys, s, KeyEvent.VK_K);
        check("K hides the key list", !s.view().showHelp);
        press(keys, s, KeyEvent.VK_1);
        check("1 picks Mona", s.view().profile.name.equals("Mona"));

        press(keys, s, KeyEvent.VK_N);
        check("N puts the menu card down", s.view().pie.open && s.view().category.equals("Breakfast"));
        press(keys, s, KeyEvent.VK_RIGHT, 4); // 60 degrees: past the 45 + 5 border of 90-degree slices
        check("arrows turn the card: Main dishes", s.view().pie.highlight == 1);
        press(keys, s, KeyEvent.VK_ENTER);
        check("Enter = ✓ opens the dishes", s.view().pie.level == PieMenu.Level.DISHES);
        press(keys, s, KeyEvent.VK_ENTER);
        check("first dish is Mona's favourite Fattah", s.view().pie.level == PieMenu.Level.QUANTITY
                && s.view().pie.dishMarker == 4);
        press(keys, s, KeyEvent.VK_RIGHT, 4);
        check("60 degrees = 2 Fattah", s.view().order.quantity(4) == 2);
        press(keys, s, KeyEvent.VK_ENTER);
        press(keys, s, KeyEvent.VK_BACK_SPACE);
        check("Backspace back to categories", s.view().pie.level == PieMenu.Level.CATEGORIES);
        press(keys, s, KeyEvent.VK_RIGHT, 6); // 90 more: Desserts
        press(keys, s, KeyEvent.VK_ENTER);
        check("Desserts opened", s.view().pie.category.equals("Desserts"));
        press(keys, s, KeyEvent.VK_ENTER); // Kunafa
        press(keys, s, KeyEvent.VK_RIGHT, 2);
        press(keys, s, KeyEvent.VK_ENTER);
        check("1 Kunafa", s.view().order.quantity(9) == 1);
        press(keys, s, KeyEvent.VK_N);
        check("N again lifts the card", !s.view().pie.open);

        press(keys, s, KeyEvent.VK_ENTER);
        check("Kunafa for Mona asks Send anyway", s.view().awaitingSendAnyway && sent.isEmpty());
        NOW[0] += 600;
        snapshot(panel, "sim-1-send-anyway");
        press(keys, s, KeyEvent.VK_ESCAPE);
        press(keys, s, KeyEvent.VK_ESCAPE);
        check("Esc = no, Esc again removes Kunafa", !s.view().order.contains(9));
        press(keys, s, KeyEvent.VK_ENTER);
        check("Enter sends 2 Fattah", sent.size() == 1 && sent.get(0).lines.size() == 1
                && sent.get(0).total == 240);
        press(keys, s, KeyEvent.VK_RIGHT);
        check("without the card, arrows change the category", !s.view().category.isEmpty());

        // Phase 2 keys: the whole demo without cameras
        press(keys, s, KeyEvent.VK_H);
        check("H calls for assistance", s.view().help.phase == dinesense.HelpDesk.Phase.CHOOSING);
        press(keys, s, KeyEvent.VK_ENTER);
        check("Enter sends 'Something else'", s.view().help.phase == dinesense.HelpDesk.Phase.SENT);
        press(keys, s, KeyEvent.VK_0); // the 1 key earlier picked Mona by hand, which blocks face matches
        press(keys, s, KeyEvent.VK_F);
        check("F fakes a face match: consent first", s.view().askFaceConsent);
        press(keys, s, KeyEvent.VK_ENTER);
        check("Enter allows; face profile applied", s.view().source == TableState.Source.FACE
                && s.view().profile.name.equals("Mona"));
        press(keys, s, KeyEvent.VK_P);
        press(keys, s, KeyEvent.VK_P);
        check("P cycles the party size", s.view().party == 2);
        press(keys, s, KeyEvent.VK_S);
        check("S marks food served", s.view().scene.foodServed);
        press(keys, s, KeyEvent.VK_E);
        check("E fakes an expression reading: camera-on indicator", s.view().sensing);
        press(keys, s, KeyEvent.VK_Q);
        check("Q opens the SUS questionnaire", s.view().sus != null);
        snapshot(panel, "sim-2-sus");
        for (int i = 0; i < 10; i++) {
            press(keys, s, KeyEvent.VK_4);
            press(keys, s, KeyEvent.VK_ENTER);
        }
        check("10 answers close it", s.view().sus == null);

        System.out.println(failures == 0 ? "PASS (" + checks + " checks)" : failures + " of " + checks + " FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }

    static void snapshot(TablePanel panel, String name) throws Exception {
        BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
        panel.paint(image.getGraphics());
        ImageIO.write(image, "png", new File("tests/results/" + name + ".png"));
    }
}
