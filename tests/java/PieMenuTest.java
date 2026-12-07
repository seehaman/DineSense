import dinesense.Menu;
import dinesense.Mode;
import dinesense.PieMenu;
import dinesense.Profile;
import dinesense.SentOrder;
import dinesense.Settings;
import dinesense.TablePanel;
import dinesense.TableState;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/** One menu card: pie of categories -> ✓ -> pie of dishes -> ✓ -> turn for quantity -> ✓. */
public final class PieMenuTest {
    private static int checks;
    private static int failures;
    static final long[] NOW = {1_000_000};
    static final int CARD = 77; // TUIO session of the menu card

    static void check(String name, boolean ok) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + name);
        }
    }

    /** Turn the menu card from one angle to another in 10-degree frames, 30 ms apart. */
    static void turn(TableState s, float from, float to) {
        float step = to > from ? 10 : -10;
        for (float a = from; step > 0 ? a <= to : a >= to; a += step) {
            NOW[0] += 30;
            s.moveCard(CARD, 0.5f, 0.5f, ((a % 360) + 360) % 360);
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

        s.placeCard(CARD, 5, 0.5f, 0.5f, 0); // any marker is the menu card by default
        check("putting down a card opens the pie", s.view().pie.open && s.view().menuCardDown);
        check("starts on Breakfast", s.view().pie.highlight == 0 && s.view().category.equals("Breakfast"));
        check("Breakfast is in the pie even at dinner", s.view().categories.contains("Breakfast"));
        s.placeCard(88, 3, 0.2f, 0.2f, 0);
        check("a second card is ignored", s.view().banner.contains("One menu card"));
        s.moveCard(CARD, 0.5f, 0.5f, 200); // first TUIO update: real angle, sets the start
        check("first reading moves nothing", s.view().pie.highlight == 0);

        // 4 categories -> 90-degree slices, start aimed at the middle of slice 0
        turn(s, 200, 245);
        check("45 degrees stays on Breakfast (border at +45, needs +50)", s.view().pie.highlight == 0);
        turn(s, 245, 255);
        check("55 degrees moves to Main dishes", s.view().pie.highlight == 1
                && s.view().category.equals("Main dishes"));
        turn(s, 255, 245);
        check("10 back stays (hysteresis)", s.view().pie.highlight == 1);
        wait(s, 2000);
        check("no dwell by default: ✓ needed", s.view().pie.level == PieMenu.Level.CATEGORIES);
        turn(s, 245, 345); // Main dishes' border is at +90 from the start; hysteresis needs +95
        check("turning on to Desserts", s.view().pie.highlight == 2);
        NOW[0] += 500;
        snapshot(panel, "pie-1-categories");

        s.gesture("check", 0.9f);
        check("✓ opens the Desserts pie", s.view().pie.level == PieMenu.Level.DISHES
                && s.view().pie.category.equals("Desserts") && s.view().pieDishes.size() == 3);
        NOW[0] += 500;
        snapshot(panel, "pie-2-dishes");
        s.gesture("swipe_right", 0.9f);
        check("swipe moves one slice", s.view().pie.highlight == 1);
        s.gesture("swipe_left", 0.9f);
        s.gesture("swipe_left", 0.9f);
        check("swipe wraps to the Back slice", s.view().pie.highlight == 3);
        s.gesture("check", 0.9f);
        check("✓ on Back returns to categories", s.view().pie.level == PieMenu.Level.CATEGORIES);

        s.gesture("swipe_left", 0.9f);
        s.gesture("swipe_left", 0.9f);
        check("swipes reach Breakfast", s.view().category.equals("Breakfast"));
        s.gesture("check", 0.9f);
        check("Breakfast opens at dinner time too", s.view().pie.level == PieMenu.Level.DISHES
                && s.view().pieDishes.size() == 4);
        s.gesture("check", 0.9f);
        check("but a breakfast dish cannot be ordered at dinner", s.view().pie.level == PieMenu.Level.DISHES
                && s.view().banner.contains("breakfast only") && !s.view().order.contains(0));
        s.toggleMode();
        s.gesture("check", 0.9f);
        check("at breakfast time it can", s.view().pie.level == PieMenu.Level.QUANTITY
                && s.view().pie.dishMarker == 0);
        s.pieBack();
        check("backing out at 0 leaves nothing in the order", !s.view().order.contains(0));
        s.pieBack();
        s.toggleMode();

        s.gesture("swipe_right", 0.9f);
        s.gesture("check", 0.9f);
        check("Main dishes: Mona's favourites first", s.view().pieDishes.get(0).markerId == 4
                && s.view().pieDishes.get(1).markerId == 6);
        s.confirm(); // Enter = ✓
        check("✓ on a dish enters quantity mode", s.view().pie.level == PieMenu.Level.QUANTITY
                && s.view().pie.dishMarker == 4 && s.view().order.contains(4));
        turn(s, 345, 435);
        check("90 degrees clockwise = 3 Fattah", s.view().order.quantity(4) == 3);
        NOW[0] += 500;
        snapshot(panel, "pie-3-quantity");
        turn(s, 435, 405);
        check("30 back = 2", s.view().order.quantity(4) == 2);
        s.gesture("check", 0.9f);
        check("✓ confirms and returns to the dish pie", s.view().pie.level == PieMenu.Level.DISHES
                && s.view().pie.highlight == 0 && s.view().order.quantity(4) == 2);
        s.pieBack();
        check("Backspace goes back to categories", s.view().pie.level == PieMenu.Level.CATEGORIES);

        s.liftCard(CARD);
        check("lifting the card closes the pie", !s.view().pie.open && !s.view().menuCardDown);
        check("order kept after closing", s.view().order.quantity(4) == 2);
        snapshot(panel, "pie-4-closed");
        s.gesture("check", 0.9f);
        check("with the card lifted, ✓ sends the order", sent.size() == 1);

        // dwell can be switched on in config.properties
        TableState d = new TableState(menu, profiles, Mode.DINNER, () -> NOW[0], o -> { },
                new Settings(false, false, Settings.ANY_MARKER, true), () -> { });
        d.placeCard(CARD, 1, 0.5f, 0.5f, 0);
        d.moveCard(CARD, 0.5f, 0.5f, 0);
        turn(d, 0, 60);
        wait(d, 1600);
        check("dwell_select=true: holding still selects", d.view().pie.level == PieMenu.Level.DISHES);
        TableState fixed = new TableState(menu, profiles, Mode.DINNER, () -> NOW[0], o -> { },
                new Settings(false, false, 7, false), () -> { });
        fixed.placeCard(CARD, 3, 0.5f, 0.5f, 0);
        check("menu_marker=7 ignores marker 3", !fixed.view().pie.open);
        fixed.placeCard(CARD, 7, 0.5f, 0.5f, 0);
        check("menu_marker=7 opens on marker 7", fixed.view().pie.open);

        System.out.println(failures == 0 ? "PASS (" + checks + " checks)" : failures + " of " + checks + " FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }

    static void snapshot(TablePanel panel, String name) throws Exception {
        BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
        panel.paint(image.getGraphics());
        ImageIO.write(image, "png", new File("tests/results/" + name + ".png"));
    }
}
