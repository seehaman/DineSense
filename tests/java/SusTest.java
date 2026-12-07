import dinesense.Menu;
import dinesense.Mode;
import dinesense.Profile;
import dinesense.Sus;
import dinesense.TableState;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/** SUS scoring and the on-table questionnaire; evaluation task markers and correction logging. */
public final class SusTest {
    private static int checks;
    private static int failures;
    static final long[] NOW = {0};

    static void check(String name, boolean ok) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + name);
        }
    }

    static boolean throwsOn(int[] a) {
        try {
            Sus.score(a);
            return false;
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    public static void main(String[] args) throws Exception {
        check("all neutral = 50", Sus.score(new int[] {3, 3, 3, 3, 3, 3, 3, 3, 3, 3}) == 50.0);
        check("best = 100", Sus.score(new int[] {5, 1, 5, 1, 5, 1, 5, 1, 5, 1}) == 100.0);
        check("worst = 0", Sus.score(new int[] {1, 5, 1, 5, 1, 5, 1, 5, 1, 5}) == 0.0);
        check("mixed answers = 87.5", Sus.score(new int[] {4, 1, 5, 2, 4, 1, 5, 1, 4, 2}) == 87.5); // (17 + 18) x 2.5
        check("rejects 9 answers", throwsOn(new int[9]));
        check("rejects a 6", throwsOn(new int[] {6, 3, 3, 3, 3, 3, 3, 3, 3, 3}));

        Sus s = Sus.start(0);
        check("starts at item 1, neutral", s.item == 0 && s.value == 3 && !s.finished());
        check("clamped to 1-5", s.step(9, 1).value == 5 && s.step(-9, 1).value == 1);
        Sus back = s.choose(5, 1).next(2).previous(3);
        check("previous keeps the answer", back.item == 0 && back.value == 5);

        List<int[]> saved = new ArrayList<>();
        List<String> logs = new ArrayList<>();
        TableState t = new TableState(Menu.load(Paths.get("menu.csv")), Profile.load(Paths.get("profiles.csv")),
                Mode.DINNER, () -> NOW[0], o -> { });
        t.connectSus(saved::add);
        t.connect(dinesense.HelpListener.NONE, (e, c, d) -> logs.add(e + "|" + d));
        t.startTask();
        check("task markers", t.view().task == 1 && logs.contains("task_start|task=1"));
        t.endTask();
        check("task end", t.view().task == 0 && logs.contains("task_end|task=1"));

        t.startSus();
        check("questionnaire open", t.susActive() && t.view().sus.item == 0);
        int[] answers = {4, 1, 5, 2, 4, 1, 5, 1, 4, 2};
        for (int i = 0; i < answers.length; i++) {
            if (i == 3) {
                t.susChoose(3);
                t.susNext();
                t.susPrevious(); // fix an answer
            }
            t.susChoose(answers[i]);
            t.gesture("check", 0.9f); // ✓ confirms
        }
        check("closes after 10 answers", !t.susActive());
        check("answers saved", saved.size() == 1 && java.util.Arrays.equals(saved.get(0), answers));
        check("score logged", logs.contains("sus_done|score=87.5"));

        t.placeCard(9, 2, 0.5f, 0.5f, 0);
        t.moveCard(9, 0.5f, 0.5f, 0);
        t.startSus();
        t.moveCard(9, 0.5f, 0.5f, 30);
        t.moveCard(9, 0.5f, 0.5f, 60);
        check("turning the card answers: +60 degrees = 5", t.view().sus.value == 5);
        check("the pie underneath did not move", t.view().pie.highlight == 0);
        t.gesture("swipe_left", 0.9f);
        check("swipe changes the answer", t.view().sus.value == 4);

        TableState q = new TableState(Menu.load(Paths.get("menu.csv")), Profile.load(Paths.get("profiles.csv")),
                Mode.DINNER, () -> NOW[0], o -> { });
        List<String> qlog = new ArrayList<>();
        q.connect(dinesense.HelpListener.NONE, (e, c, d) -> qlog.add(e + "|" + d));
        q.changeQuantity(q.menu.dish(5), 2);
        q.changeQuantity(q.menu.dish(5), -1);
        check("turning a quantity back is a correction", qlog.contains("correction|type=reversal;dish=5"));
        q.brainProfile("Mona");
        q.changeQuantity(q.menu.dish(9), 1);
        q.confirm();
        q.confirm();
        check("allergy warning and override logged", qlog.contains("allergy_warning|dishes=1")
                && qlog.contains("allergy_override|dishes=1"));

        System.out.println(failures == 0 ? "PASS (" + checks + " checks)" : failures + " of " + checks + " FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }
}
