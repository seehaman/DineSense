import dinesense.Menu;
import dinesense.Mode;
import dinesense.PieMenu;
import dinesense.Profile;
import dinesense.SentOrder;
import dinesense.TablePanel;
import dinesense.TableState;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/** The navigator card's pie menu: turning, hysteresis, dwell, OK, levels, Back, swipes, lifting. */
public final class PieMenuTest {
    private static int checks;
    private static int failures;
    static final long[] NOW = {1_000_000};
    static final int NAV = 77; // TUIO session of the navigator

    static void check(String name, boolean ok) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + name);
        }
    }

    /** Turn the navigator from one angle to another in 10-degree frames, 30 ms apart. */
    static void turn(TableState s, float from, float to) {
        float step = to > from ? 10 : -10;
        for (float a = from; step > 0 ? a <= to : a >= to; a += step) {
            NOW[0] += 30;
            s.moveCard(NAV, 0.5f, 0.5f, ((a % 360) + 360) % 360);
            s.tick();
        }
    }

    static void wait(TableState s, long millis) {
        for (long t = 0; t < millis; t += 33) {
            NOW[0] += 33;
            s.tick();
        }
    }

    public static void main(String[] args) throws Exception {
        Menu menu = Menu.load(Paths.get("menu.csv"));
        List<Profile> profiles = Profile.load(Paths.get("profiles.csv"));
        List<SentOrder> sent = new ArrayList<>();
        TableState s = new TableState(menu, profiles, Mode.DINNER, () -> NOW[0], sent::add);
        TablePanel panel = new TablePanel(s);
        panel.setSize(1440, 900);
        new File("tests/results").mkdirs();
        s.brainProfile("Mona");

        check("navigator id is not a dish", menu.dish(PieMenu.NAVIGATOR_MARKER_ID) == null);
        s.placeCard(NAV, PieMenu.NAVIGATOR_MARKER_ID, 0.5f, 0.5f, 0);
        check("placing the navigator opens the pie", s.view().pie.open && s.view().cards.isEmpty());
        check("starts on the current category", s.view().pie.highlight == 0
                && s.view().category.equals("Main dishes"));
        s.moveCard(NAV, 0.5f, 0.5f, 200); // first TUIO update: real angle, sets the start
        check("first reading moves nothing", s.view().pie.highlight == 0);
        wait(s, 2000);
        check("no dwell before the user turns", s.view().pie.level == PieMenu.Level.CATEGORIES);

        // dinner: Main dishes, Desserts, Drinks -> 120-degree slices, start aimed at the middle of slice 0
        turn(s, 200, 260);
        check("60 degrees stays in slice 0 (border at +60, needs +65)", s.view().pie.highlight == 0);
        turn(s, 260, 270);
        check("70 degrees moves to Desserts", s.view().pie.highlight == 1 && s.view().category.equals("Desserts"));
        turn(s, 270, 260);
        check("10 back stays on Desserts (hysteresis)", s.view().pie.highlight == 1);
        NOW[0] += 500;
        snapshot(panel, "pie-1-categories");
        wait(s, 1100);
        check("holding still 1.5 s selects Desserts", s.view().pie.level == PieMenu.Level.DISHES
                && s.view().pie.category.equals("Desserts"));
        check("dish pie lists the desserts", s.view().pieDishes.size() == 3);
        snapshot(panel, "pie-2-dishes");

        s.gesture("swipe_right", 0.9f);
        check("swipe moves one slice", s.view().pie.highlight == 1);
        s.gesture("swipe_left", 0.9f);
        s.gesture("swipe_left", 0.9f);
        check("swipe wraps to the Back slice", s.view().pie.highlight == 3);
        s.gesture("check", 0.9f);
        check("OK on Back returns to categories", s.view().pie.level == PieMenu.Level.CATEGORIES);

        s.gesture("swipe_left", 0.9f);
        check("swipe on categories moves the menu too", s.view().category.equals("Main dishes"));
        s.gesture("check", 0.9f);
        check("OK selects Main dishes", s.view().pie.level == PieMenu.Level.DISHES);
        check("Mona's favourites first", s.view().pieDishes.get(0).markerId == 4
                && s.view().pieDishes.get(1).markerId == 6);
        s.confirm(); // Enter = OK
        check("OK on a dish enters quantity mode", s.view().pie.level == PieMenu.Level.QUANTITY
                && s.view().pie.dishMarker == 4 && s.view().order.contains(4));
        turn(s, 260, 350);
        check("90 degrees clockwise = 3 Fattah", s.view().order.quantity(4) == 3);
        wait(s, 2000);
        check("no dwell in quantity mode", s.view().pie.level == PieMenu.Level.QUANTITY);
        snapshot(panel, "pie-3-quantity");
        turn(s, 350, 320);
        check("30 back = 2", s.view().order.quantity(4) == 2);
        s.gesture("check", 0.9f);
        check("OK confirms and returns to the dish pie", s.view().pie.level == PieMenu.Level.DISHES
                && s.view().pie.highlight == 0 && s.view().order.quantity(4) == 2);
        s.pieBack();
        check("Backspace goes back to categories", s.view().pie.level == PieMenu.Level.CATEGORIES);

        s.liftCard(NAV);
        check("lifting the navigator closes the pie", !s.view().pie.open);
        check("order kept after closing", s.view().order.quantity(4) == 2);
        s.gesture("check", 0.9f);
        check("with the pie closed, OK sends the order", sent.size() == 1);

        System.out.println(failures == 0 ? "PASS (" + checks + " checks)" : failures + " of " + checks + " FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }

    static void snapshot(TablePanel panel, String name) throws Exception {
        BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
        panel.paint(image.getGraphics());
        ImageIO.write(image, "png", new File("tests/results/" + name + ".png"));
    }
}
