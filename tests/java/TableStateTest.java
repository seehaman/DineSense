import dinesense.BrainLink;
import dinesense.Menu;
import dinesense.Mode;
import dinesense.Profile;
import dinesense.SentOrder;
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

    static TableState fresh(Menu menu, List<Profile> profiles, Mode mode, List<SentOrder> sent) {
        return new TableState(menu, profiles, mode, () -> NOW[0], sent::add);
    }

    public static void main(String[] args) throws Exception {
        Menu menu = Menu.load(Paths.get("menu.csv"));
        List<Profile> profiles = Profile.load(Paths.get("profiles.csv"));
        List<SentOrder> sent = new ArrayList<>();

        check("14 dishes", menu.all().size() == 14);
        check("Arabic name read as UTF-8", "كشري".equals(menu.dish(5).nameAr));
        check("quoted ingredients split", menu.dish(4).ingredients.size() == 5);
        check("breakfast categories", menu.categories(Mode.BREAKFAST).equals(
                List.of("Breakfast", "Main dishes", "Desserts", "Drinks")));
        check("dinner has no breakfast dishes", !menu.categories(Mode.DINNER).contains("Breakfast"));
        check("mode by hour", Mode.forHour(9) == Mode.BREAKFAST && Mode.forHour(19) == Mode.DINNER);
        check("profiles: Mona, Karim, Guest", profiles.size() == 3 && profiles.get(0).allergies.contains("nuts"));

        TableState s = fresh(menu, profiles, Mode.DINNER, sent);
        s.placeCard(1, 5, 0.5f, 0.5f, 0);
        check("placing a card shows it at 0", s.view().order.contains(5) && s.view().order.quantity(5) == 0
                && s.view().banner.contains("turn"));
        s.moveCard(1, 0.5f, 0.5f, 0);    // TUIO: first update after add carries the real angle
        s.moveCard(1, 0.5f, 0.5f, 30);
        check("turning 30 degrees clockwise adds 1", s.view().order.quantity(5) == 1);
        s.moveCard(1, 0.5f, 0.5f, 120);
        check("90 more degrees adds 3", s.view().order.quantity(5) == 4);
        s.moveCard(1, 0.5f, 0.5f, 60);
        check("turning back removes 2", s.view().order.quantity(5) == 2);
        for (int a = 60; a <= 60 + 15 * 40; a += 15) {
            s.moveCard(1, 0.5f, 0.5f, a % 360);
        }
        check("quantity stops at 10", s.view().order.quantity(5) == 10 && s.view().banner.contains("maximum"));
        for (int a = 0; a >= -15 * 50; a -= 15) {
            s.moveCard(1, 0.5f, 0.5f, ((a % 360) + 360) % 360);
        }
        check("quantity stops at 0 and stays in the order", s.view().order.quantity(5) == 0
                && s.view().order.contains(5));
        s.moveCard(1, 0.5f, 0.5f, 0);    // the loop above ended at 330 degrees: 330 -> 0 -> 30 is +2
        s.moveCard(1, 0.5f, 0.5f, 30);
        s.liftCard(1);
        check("lifting keeps the quantity", s.view().order.quantity(5) == 2 && s.view().cards.isEmpty());
        s.placeCard(6, 5, 0.5f, 0.5f, 0);
        check("putting the card back keeps the quantity", s.view().order.quantity(5) == 2);
        s.liftCard(6);
        s.placeCard(2, 9, 0.3f, 0.3f, 0);
        s.moveCard(2, 0.3f, 0.3f, 100);
        s.moveCard(2, 0.3f, 0.3f, 130);
        s.placeCard(3, 42, 0.1f, 0.1f, 0);
        check("unknown marker shown but not ordered", s.view().cards.size() == 2 && !s.view().order.contains(42));
        check("total", s.view().order.total(menu) == 2 * 65 + 110);

        String first = s.view().category;
        s.gesture("swipe_right", 0.9f);
        check("swipe right moves category", !s.view().category.equals(first));
        s.gesture("swipe_left", 0.9f);
        check("swipe left moves back", s.view().category.equals(first));
        for (int i = 0; i < menu.categories(Mode.DINNER).size(); i++) {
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

        s.placeCard(4, 6, 0.5f, 0.5f, 0);
        s.changeQuantity(menu.dish(6), 1);
        s.placeCard(5, 7, 0.6f, 0.5f, 0);
        s.gesture("cross", 0.9f);
        check("cross removes the last dish touched", !s.view().order.contains(7) && s.view().order.contains(6));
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
        check("T toggles to breakfast", s.view().mode == Mode.BREAKFAST && s.view().modeManual
                && s.view().category.equals("Breakfast"));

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
