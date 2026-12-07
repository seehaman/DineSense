import dinesense.Main;
import dinesense.Menu;
import dinesense.Mode;
import dinesense.PieMenu;
import dinesense.Profile;
import dinesense.SentOrder;
import dinesense.Simulator;
import dinesense.TablePanel;
import dinesense.TableState;
import java.awt.event.InputEvent;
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

    static void press(Main.Keys keys, TableState s, int code, boolean shift, int times) {
        for (int i = 0; i < times; i++) {
            NOW[0] += 120;
            keys.keyPressed(new KeyEvent(SOURCE, KeyEvent.KEY_PRESSED, NOW[0], shift ? InputEvent.SHIFT_DOWN_MASK : 0,
                    code, KeyEvent.CHAR_UNDEFINED));
            s.tick();
        }
    }

    static void press(Main.Keys keys, TableState s, int code) {
        press(keys, s, code, false, 1);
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
        press(keys, s, KeyEvent.VK_H);
        check("H hides the help", !s.view().showHelp);

        press(keys, s, KeyEvent.VK_1);
        check("1 still picks Mona", s.view().profile.name.equals("Mona"));
        press(keys, s, KeyEvent.VK_T);
        press(keys, s, KeyEvent.VK_T);
        check("T still toggles the menu", s.view().mode == Mode.DINNER && s.view().modeManual);

        press(keys, s, KeyEvent.VK_5, true, 1);
        check("Shift+5 places Koshary at 0", s.view().cards.size() == 1 && s.view().order.quantity(5) == 0);
        press(keys, s, KeyEvent.VK_D, false, 4);
        check("D x4 = 60 degrees = 2 Koshary", s.view().order.quantity(5) == 2);
        press(keys, s, KeyEvent.VK_A, false, 2);
        check("A x2 = back to 1", s.view().order.quantity(5) == 1);
        press(keys, s, KeyEvent.VK_W, true, 1);
        check("Shift+W places Rice pudding (11)", s.view().cards.size() == 2 && s.view().order.contains(11));
        press(keys, s, KeyEvent.VK_D, false, 2);
        check("D turns the last placed card", s.view().order.quantity(11) == 1 && s.view().order.quantity(5) == 1);
        press(keys, s, KeyEvent.VK_5, true, 1);
        check("Shift+5 again lifts Koshary, quantity kept", s.view().cards.size() == 1
                && s.view().order.quantity(5) == 1);

        press(keys, s, KeyEvent.VK_N);
        check("N places the navigator", s.view().pie.open && s.view().pie.level == PieMenu.Level.CATEGORIES);
        press(keys, s, KeyEvent.VK_RIGHT, false, 5); // 75 degrees: past the 60 + 5 border of 120-degree slices
        check("arrows turn the navigator: Desserts", s.view().pie.highlight == 1);
        NOW[0] += 600;
        snapshot(panel, "sim-1-pie");
        press(keys, s, KeyEvent.VK_ENTER);
        check("Enter = OK opens the dishes", s.view().pie.level == PieMenu.Level.DISHES);
        press(keys, s, KeyEvent.VK_BACK_SPACE);
        check("Backspace goes back", s.view().pie.level == PieMenu.Level.CATEGORIES);
        press(keys, s, KeyEvent.VK_LEFT, false, 5);
        check("turning back: Main dishes", s.view().pie.highlight == 0);
        press(keys, s, KeyEvent.VK_ENTER);
        press(keys, s, KeyEvent.VK_ENTER);
        check("first dish is Mona's favourite Fattah", s.view().pie.level == PieMenu.Level.QUANTITY
                && s.view().pie.dishMarker == 4);
        press(keys, s, KeyEvent.VK_RIGHT, false, 4);
        check("navigator 60 degrees = 2 Fattah", s.view().order.quantity(4) == 2);
        press(keys, s, KeyEvent.VK_ENTER);
        press(keys, s, KeyEvent.VK_N);
        check("N again lifts the navigator", !s.view().pie.open);

        press(keys, s, KeyEvent.VK_9, true, 1);
        press(keys, s, KeyEvent.VK_D, false, 2);
        press(keys, s, KeyEvent.VK_ENTER);
        check("Kunafa for Mona asks Send anyway", s.view().awaitingSendAnyway && sent.isEmpty());
        NOW[0] += 600;
        snapshot(panel, "sim-2-send-anyway");
        press(keys, s, KeyEvent.VK_ESCAPE);
        press(keys, s, KeyEvent.VK_ESCAPE);
        check("Esc = no, Esc again removes Kunafa", !s.view().order.contains(9));
        press(keys, s, KeyEvent.VK_ENTER);
        check("Enter sends: 1 Koshary, 1 Rice pudding, 2 Fattah", sent.size() == 1 && sent.get(0).lines.size() == 3
                && sent.get(0).total == 65 + 45 + 240);
        press(keys, s, KeyEvent.VK_BACK_SPACE);
        check("Backspace without the pie = previous category", !s.view().category.isEmpty());

        System.out.println(failures == 0 ? "PASS (" + checks + " checks)" : failures + " of " + checks + " FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }

    static void snapshot(TablePanel panel, String name) throws Exception {
        BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
        panel.paint(image.getGraphics());
        ImageIO.write(image, "png", new File("tests/results/" + name + ".png"));
    }
}
