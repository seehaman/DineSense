import dinesense.BrainLink;
import dinesense.ExpressionMonitor;
import dinesense.Menu;
import dinesense.Mode;
import dinesense.Profile;
import dinesense.Scene;
import dinesense.TablePanel;
import dinesense.TableState;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

/** Profile priority + consent, expression smoothing outcomes, YOLO scene rules, waiter status. */
public final class SensingTest {
    private static int checks;
    private static int failures;
    static final long[] NOW = {50_000_000};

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
        // ---- ExpressionMonitor on its own ----
        ExpressionMonitor m = ExpressionMonitor.START.reading("sad", 0);
        check("not confused before 5 s", !m.confused(4999));
        check("confused after 5 s of a negative expression", m.confused(5000));
        check("only once per stretch", !m.confusionHandled().reading("sad", 9000).confused(9000));
        check("a new negative stretch can fire again", m.confusionHandled().reading("neutral", 9000)
                .reading("angry", 10_000).confused(15_000));
        check("positive expressions never confuse", !ExpressionMonitor.START.reading("happy", 0).confused(60_000));
        ExpressionMonitor sample = ExpressionMonitor.START.reading("neutral", 0).startSampling(1000)
                .reading("happy", 11_000).reading("happy", 21_000).finishIfDue(31_000);
        check("satisfaction: 20 of 30 s happy = positive (+0.67)", sample.satisfaction.equals("positive (+0.67)"));
        check("no readings = no claim", ExpressionMonitor.START.startSampling(0).finishIfDue(30_000)
                .satisfaction.equals("no reading"));

        // ---- Scene on its own ----
        Scene sc = Scene.EMPTY.seen(Map.of("person", 2, "cup", 1));
        check("party of 2", sc.party() == 2);
        check("someone hidden for one frame keeps the party", sc.seen(Map.of("person", 1)).party() == 2);
        Scene ordered = sc.orderSent();
        check("cup already there is not 'served'", !ordered.seen(Map.of("person", 2, "cup", 1)).drinksServed);
        check("a new cup after ordering = drinks served", ordered.seen(Map.of("person", 2, "cup", 2)).drinksServed);
        check("cutlery after ordering = food served", ordered.seen(Map.of("fork", 1)).foodServed);
        check("phone on the table", Scene.EMPTY.seen(Map.of("cell phone", 1)).phoneOnTable);
        check("parse counts", Scene.parse("person=2;cell phone=1;bad=x").equals(Map.of("person", 2, "cell phone", 1)));
        check("manual party wins", sc.withManualParty(5).party() == 5);

        // ---- in the table ----
        Menu menu = Menu.load(Paths.get("menu.csv"));
        TableState s = new TableState(menu, Profile.load(Paths.get("profiles.csv")), Mode.DINNER, () -> NOW[0],
                o -> { });
        List<String> toBrain = new ArrayList<>();
        List<String> waiter = new ArrayList<>();
        List<String> logs = new ArrayList<>();
        s.connectSensing(toBrain::add, waiter::add);
        s.connect(dinesense.HelpListener.NONE, (e, c, d) -> logs.add(e + "|" + d));
        TablePanel panel = new TablePanel(s);
        panel.setSize(1440, 900);
        new File("tests/results").mkdirs();

        s.brainProfile("Karim");
        check("Bluetooth sets Karim", s.view().profile.name.equals("Karim")
                && s.view().source == TableState.Source.BLUETOOTH);
        BrainLink.apply(s, "FACE|Mona|0.62");
        check("first face match asks for consent, changes nothing yet", s.view().askFaceConsent
                && s.view().profile.name.equals("Karim"));
        check("camera-active icon while sensing", s.view().sensing);
        snapshot(panel, "sensing-1-consent");
        s.faceConsent(true);
        check("after consent: face beats Bluetooth", s.view().profile.name.equals("Mona")
                && s.view().source == TableState.Source.FACE && toBrain.contains("PRIVACY|face=on"));
        check("welcome + not you? Switch", s.view().notYou && s.view().banner.startsWith("Welcome back, Mona"));
        snapshot(panel, "sensing-2-welcome");
        s.brainProfile("Karim");
        check("Bluetooth cannot override a face match", s.view().profile.name.equals("Mona"));
        s.notYou();
        check("not you -> Guest in one step", s.view().profile.name.equals("Guest") && !s.view().notYou);
        BrainLink.apply(s, "FACE|Mona|0.70");
        check("the rejected face is ignored for this visit", s.view().profile.name.equals("Guest"));
        BrainLink.apply(s, "FACE|Karim|0.70");
        check("another face still works", s.view().profile.name.equals("Karim"));
        s.pickProfile(0);
        BrainLink.apply(s, "FACE|Karim|0.70");
        check("keys 1/2/3 beat face", s.view().profile.name.equals("Mona")
                && s.view().source == TableState.Source.KEY);
        BrainLink.apply(s, "FACE|Stranger|0.9");
        check("unknown face names are ignored", s.view().profile.name.equals("Mona"));

        TableState optOut = new TableState(menu, Profile.load(Paths.get("profiles.csv")), Mode.DINNER, () -> NOW[0],
                o -> { });
        List<String> optOutBrain = new ArrayList<>();
        optOut.connectSensing(optOutBrain::add, l -> { });
        optOut.faceSeen("Mona", 0.8f);
        optOut.faceConsent(false);
        optOut.faceSeen("Mona", 0.8f);
        check("Don't recognise me: no face profile, Python told to stop", optOut.view().profile.name.equals("Guest")
                && !optOut.view().askFaceConsent && optOutBrain.contains("PRIVACY|face=off"));

        // expressions while browsing -> offer, never a call
        s.placeCard(3, 1, 0.5f, 0.5f, 0);
        BrainLink.apply(s, "EXPR|fear|0.70");
        wait(s, 4000);
        check("no offer before 5 s", s.view().offer.isEmpty());
        wait(s, 1200);
        check("sustained confusion offers help", s.view().offer.startsWith("Need help?")
                && s.view().help.phase == dinesense.HelpDesk.Phase.NONE);
        s.liftCard(3);

        // YOLO + served + satisfaction on the waiter window
        BrainLink.apply(s, "SEEN|person=3;cup=0");
        check("party size on the order panel and the waiter", s.view().party == 3
                && waiter.get(waiter.size() - 1).contains("party of 3"));
        s.changeQuantity(menu.dish(5), 1);
        s.confirm();
        BrainLink.apply(s, "SEEN|person=3;cup=2");
        check("drinks served logged", logs.contains("yolo_drinks_served|"));
        BrainLink.apply(s, "EXPR|happy|0.8");
        BrainLink.apply(s, "SEEN|person=3;cup=2;fork=2");
        check("food served starts sampling", logs.contains("yolo_food_served|")
                && waiter.get(waiter.size() - 1).contains("food served"));
        wait(s, 30_200);
        check("satisfaction signal after 30 s, shown to the waiter", s.view().satisfaction.startsWith("positive")
                && waiter.get(waiter.size() - 1).contains("mood positive"));
        BrainLink.apply(s, "SEEN|person=3;cell phone=1");
        check("phone on table offers 'paying by phone?'", s.view().offer.startsWith("Paying by phone"));
        snapshot(panel, "sensing-3-party-phone");
        s.cycleParty();
        check("P sets a party of 1", s.view().party == 1);

        System.out.println(failures == 0 ? "PASS (" + checks + " checks)" : failures + " of " + checks + " FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }

    static void snapshot(TablePanel panel, String name) throws Exception {
        BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
        panel.paint(image.getGraphics());
        ImageIO.write(image, "png", new File("tests/results/" + name + ".png"));
    }
}
