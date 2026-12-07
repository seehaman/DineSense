import dinesense.BrainLink;
import dinesense.HelpDesk;
import dinesense.HelpListener;
import dinesense.HelpRequest;
import dinesense.Menu;
import dinesense.Mode;
import dinesense.Profile;
import dinesense.Settings;
import dinesense.TablePanel;
import dinesense.TableState;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/** Call for assistance: state machine (sent / acknowledged / escalated / cancelled), triggers, offers, logging. */
public final class HelpTest {
    private static int checks;
    private static int failures;
    static final long[] NOW = {10_000_000};

    static void check(String name, boolean ok) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + name);
        }
    }

    static void wait(TableState s, long millis) {
        for (long t = 0; t < millis; t += 100) {
            NOW[0] += 100;
            s.tick();
        }
    }

    public static void main(String[] args) throws Exception {
        // ---- the state machine on its own ----
        HelpDesk h = HelpDesk.IDLE.open(HelpDesk.Trigger.BUTTON, 0);
        check("open -> choosing, default highlight Something else", h.phase == HelpDesk.Phase.CHOOSING
                && h.reason == HelpDesk.Reason.OTHER && h.active());
        check("still choosing at 4.9 s", h.tick(4900).phase == HelpDesk.Phase.CHOOSING);
        HelpDesk auto = h.tick(5000);
        check("5 s: Something else is sent", auto.phase == HelpDesk.Phase.SENT && auto.reason == HelpDesk.Reason.OTHER);
        HelpDesk sent = h.choose(HelpDesk.Reason.ALLERGY, 1000);
        check("choose -> sent", sent.phase == HelpDesk.Phase.SENT && sent.reason == HelpDesk.Reason.ALLERGY
                && sent.alerts == 1);
        check("opening again while sent changes nothing", sent.open(HelpDesk.Trigger.CARD, 2000) == sent);
        HelpDesk esc = sent.tick(61_000);
        check("60 s unanswered -> escalated", esc.escalated() && esc.alerts == 2);
        check("120 s -> third alert", esc.tick(121_000).alerts == 3);
        HelpDesk ack = esc.acknowledge(70_000);
        check("acknowledged, time to ack", ack.phase == HelpDesk.Phase.ACKNOWLEDGED
                && ack.timeToAcknowledge() == 69_000);
        check("finished card fades after 30 s", ack.tick(100_001).phase == HelpDesk.Phase.NONE);
        check("cancel while sent", sent.cancel(3000).phase == HelpDesk.Phase.CANCELLED);
        check("cancel while choosing = back to idle", h.cancel(500) == HelpDesk.IDLE);
        check("acknowledge only when sent", h.acknowledge(10) == h);

        // ---- in the table ----
        Menu menu = Menu.load(Paths.get("menu.csv"));
        List<HelpRequest> requests = new ArrayList<>();
        List<String> waiter = new ArrayList<>();
        List<String> logs = new ArrayList<>();
        HelpListener listener = new HelpListener() {
            @Override
            public void sent(HelpRequest r) {
                requests.add(r);
            }

            @Override
            public void escalated(int id, int alerts) {
                waiter.add("escalated " + id + " " + alerts);
            }

            @Override
            public void cancelled(int id) {
                waiter.add("cancelled " + id);
            }
        };
        TableState s = new TableState(menu, Profile.load(Paths.get("profiles.csv")), Mode.DINNER, () -> NOW[0],
                o -> { });
        s.connect(listener, (event, customer, detail) -> logs.add(event + "|" + customer + "|" + detail));
        TablePanel panel = new TablePanel(s);
        panel.setSize(1440, 900);
        new File("tests/results").mkdirs();
        s.brainProfile("Mona");
        s.changeQuantity(menu.dish(9), 1); // Kunafa: Mona is allergic to nuts
        check("allergy dish > 0 offers help, does not call", !s.view().offer.isEmpty()
                && s.view().help.phase == HelpDesk.Phase.NONE && requests.isEmpty());
        snapshot(panel, "help-0-offer");

        check("HELP card is never the menu card", !Settings.DEFAULT.isMenuMarker(Settings.DEFAULT_HELP_MARKER));
        s.placeCard(5, Settings.DEFAULT_HELP_MARKER, 0.5f, 0.5f, 0);
        check("HELP card opens the reason picker", s.view().help.phase == HelpDesk.Phase.CHOOSING
                && s.view().help.trigger == HelpDesk.Trigger.CARD && !s.view().pie.open);
        check("the offer disappears once help is open", s.view().offer.isEmpty());
        snapshot(panel, "help-1-picker");
        s.gesture("swipe_left", 0.9f);
        check("swipe moves the highlight", s.view().help.reason == HelpDesk.Reason.MENU);
        s.gesture("swipe_left", 0.9f);
        s.gesture("check", 0.9f);
        check("✓ sends the highlighted reason", requests.size() == 1
                && requests.get(0).reason == HelpDesk.Reason.ALLERGY);
        HelpRequest r = requests.get(0);
        check("waiter gets table, customer, allergies, order, conflicts", r.table == 4 && r.customer.equals("Mona")
                && r.allergies.contains("nuts") && r.orderLines.get(0).contains("Pistachio Kunafa")
                && r.conflicts.get(0).contains("nuts"));
        check("table says Request sent", s.view().banner.startsWith("Request sent"));
        snapshot(panel, "help-2-sent");
        wait(s, 60_100);
        check("60 s: table says still waiting, waiter re-alerted", s.view().banner.startsWith("Still waiting")
                && waiter.contains("escalated 1 2"));
        s.helpAcknowledged(1);
        check("On my way -> a waiter is on the way", s.view().help.phase == HelpDesk.Phase.ACKNOWLEDGED
                && s.view().banner.contains("on the way"));
        snapshot(panel, "help-3-on-the-way");
        check("ack logged with time", logs.stream().anyMatch(l -> l.startsWith("help_ack|Mona|id=1;ms=60")));

        wait(s, 31_000);
        BrainLink.apply(s, "HELP|gesture");
        check("raised hand from Python opens the picker", s.view().help.phase == HelpDesk.Phase.CHOOSING
                && s.view().help.trigger == HelpDesk.Trigger.GESTURE);
        wait(s, 5_100);
        check("nobody chooses: Something else after 5 s", requests.size() == 2
                && requests.get(1).reason == HelpDesk.Reason.OTHER);
        s.cancelHelp();
        check("cancel request", s.view().help.phase == HelpDesk.Phase.CANCELLED && waiter.contains("cancelled 2"));

        wait(s, 31_000);
        s.placeCard(7, 3, 0.5f, 0.5f, 0); // menu card
        s.moveCard(7, 0.5f, 0.5f, 100);
        s.requestHelp(HelpDesk.Trigger.KEY);
        s.moveCard(7, 0.5f, 0.5f, 110);
        s.moveCard(7, 0.5f, 0.5f, 120);
        s.moveCard(7, 0.5f, 0.5f, 130);
        s.moveCard(7, 0.5f, 0.5f, 140);
        s.moveCard(7, 0.5f, 0.5f, 150);
        s.moveCard(7, 0.5f, 0.5f, 160);
        s.moveCard(7, 0.5f, 0.5f, 170); // 3 reasons = 120-degree slices: +60 border, +65 with hysteresis
        check("turning the menu card picks the reason", s.view().help.reason == HelpDesk.Reason.ALLERGY);
        check("the pie underneath did not move", s.view().pie.highlight == 0);
        s.cancel(); // Esc / ✗ while choosing
        check("✗ closes the picker", s.view().help.phase == HelpDesk.Phase.NONE);

        s.gesture("check", 0.9f); // into Breakfast dishes, then wait without adding anything
        wait(s, 46_000);
        check("45 s browsing without adding offers help", !s.view().offer.isEmpty());
        s.confusion();
        check("same kind of offer is not repeated within 2 minutes", logs.stream()
                .filter(l -> l.startsWith("help_offer")).count() == 3);

        System.out.println(failures == 0 ? "PASS (" + checks + " checks)" : failures + " of " + checks + " FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }

    static void snapshot(TablePanel panel, String name) throws Exception {
        BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
        panel.paint(image.getGraphics());
        ImageIO.write(image, "png", new File("tests/results/" + name + ".png"));
    }
}
