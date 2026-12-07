import dinesense.BrainLink;
import dinesense.Menu;
import dinesense.Mode;
import dinesense.Profile;
import dinesense.SentOrder;
import dinesense.Settings;
import dinesense.TableState;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/** Table rules without any window, camera or network. Run with tests/run_java_tests.sh. */
public final class TableStateTest {
    private static int checks;
    private static int failures;

    static void check(String name, boolean ok) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + name);
        }
    }

    static final long[] NOW = {0};

    public static void main(String[] args) throws Exception {
        Menu menu = Menu.load(Paths.get("menu.csv"));
        List<Profile> profiles = Profile.load(Paths.get("profiles.csv"));
        List<SentOrder> sent = new ArrayList<>();

        check("14 dishes", menu.all().size() == 14);
        check("Arabic name read as UTF-8", "كشري".equals(menu.dish(5).nameAr));
        check("quoted ingredients split", menu.dish(4).ingredients.size() == 5);
        check("all four categories in menu order", menu.categories().equals(
                List.of("Breakfast", "Main dishes", "Desserts", "Drinks")));
        check("breakfast dishes labelled", menu.dish(0).servedLabel().equals("breakfast only")
                && menu.dish(5).servedLabel().isEmpty());
        check("served by mode", menu.dish(0).isServedIn(Mode.BREAKFAST) && !menu.dish(0).isServedIn(Mode.DINNER)
                && menu.dish(5).isServedIn(Mode.DINNER));
        check("mode by hour", Mode.forHour(9) == Mode.BREAKFAST && Mode.forHour(19) == Mode.DINNER);
        check("profiles: Mona, Karim, Guest", profiles.size() == 3 && profiles.get(0).allergies.contains("nuts"));
        check("favourites first in the pie", menu.forPie("Main dishes", profiles.get(0)).get(0).markerId == 4);

        check("default menu card is any marker", Settings.DEFAULT.isMenuMarker(0) && Settings.DEFAULT.isMenuMarker(33));
        Settings only7 = new Settings(false, false, 7, false);
        check("fixed menu card", only7.isMenuMarker(7) && !only7.isMenuMarker(3) && only7.simulatedMenuMarker() == 7);

        TableState s = new TableState(menu, profiles, Mode.DINNER, () -> NOW[0], sent::add);
        check("no menu card yet", !s.view().menuCardDown && !s.view().pie.open);
        s.changeQuantity(menu.dish(5), 2);
        check("quantity up", s.view().order.quantity(5) == 2);
        s.changeQuantity(menu.dish(5), 20);
        check("quantity stops at 10", s.view().order.quantity(5) == 10);
        s.changeQuantity(menu.dish(5), 1);
        check("trying past 10 says so", s.view().order.quantity(5) == 10 && s.view().banner.contains("maximum"));
        s.changeQuantity(menu.dish(5), -30);
        check("quantity stops at 0 and stays listed", s.view().order.quantity(5) == 0 && s.view().order.contains(5));
        s.changeQuantity(menu.dish(5), 2);
        s.changeQuantity(menu.dish(9), 1);
        check("total", s.view().order.total(menu) == 2 * 65 + 110);

        String first = s.view().category;
        s.gesture("swipe_right", 0.9f);
        check("swipe right moves category (card lifted)", !s.view().category.equals(first));
        s.gesture("swipe_left", 0.9f);
        check("swipe left moves back", s.view().category.equals(first));
        for (int i = 0; i < menu.categories().size(); i++) {
            s.moveCategory(1);
        }
        check("categories wrap around", s.view().category.equals(first));
        check("last gesture shown", s.view().lastGesture.startsWith("swipe_left"));

        s.brainProfile("Mona");
        check("Bluetooth sets Mona", s.view().profile.name.equals("Mona"));
        s.gesture("check", 0.9f);
        check("kunafa conflict asks Send anyway", s.view().awaitingSendAnyway && sent.isEmpty());
        check("warning names the allergen", s.view().banner.contains("nuts"));
        s.gesture("cross", 0.9f);
        check("cross answers no", !s.view().awaitingSendAnyway && s.view().order.contains(9));
        s.confirm();
        s.confirm();
        check("second confirm sends anyway", sent.size() == 1 && !s.view().order.hasItems());
        check("waiter gets allergy note", sent.get(0).allergyNotes.size() == 1
                && sent.get(0).allergyNotes.get(0).contains("Pistachio Kunafa"));
        check("waiter gets lines and total", sent.get(0).lines.size() == 2 && sent.get(0).total == 240
                && sent.get(0).lines.get(0).startsWith("2 x Koshary"));

        s.changeQuantity(menu.dish(6), 1);
        s.changeQuantity(menu.dish(7), 1);
        s.gesture("cross", 0.9f);
        check("cross removes the last dish changed", !s.view().order.contains(7) && s.view().order.contains(6));
        s.confirm();
        check("no conflict sends at once", sent.size() == 2);
        s.confirm();
        check("empty order is not sent", sent.size() == 2 && s.view().banner.contains("empty"));

        s.pickProfile(1);
        s.brainProfile("Mona");
        check("manual profile beats Bluetooth", s.view().profile.name.equals("Karim") && s.view().profileManual);
        s.autoProfile();
        s.brainProfile("Mona");
        check("key 0 gives control back to Bluetooth", s.view().profile.name.equals("Mona"));
        s.brainProfile("Stranger");
        check("unknown name is Guest", s.view().profile.name.equals("Guest"));

        s.toggleMode();
        check("T toggles to breakfast time", s.view().mode == Mode.BREAKFAST && s.view().modeManual);
        check("all categories stay", s.view().categories.size() == 4);

        NOW[0] += TableState.BANNER_MILLIS + 1;
        check("banner times out", s.view().banner.isEmpty());
        check("TUIO off without frames", !s.view().tuioAlive);
        s.tuioFrame();
        check("TUIO on after a frame", s.view().tuioAlive);

        BrainLink.apply(s, "GESTURE|swipe_right|0.81");
        BrainLink.apply(s, "GESTURE|check|notanumber");
        BrainLink.apply(s, "NONSENSE");
        BrainLink.apply(s, "PROFILE|Karim");
        check("socket lines applied, bad ones ignored", s.view().profile.name.equals("Karim")
                && s.view().lastGesture.startsWith("swipe_right"));

        System.out.println(failures == 0 ? "PASS (" + checks + " checks)" : failures + " of " + checks + " FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }
}
