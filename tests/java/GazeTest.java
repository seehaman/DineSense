import dinesense.GazeController;
import dinesense.Menu;
import dinesense.Mode;
import dinesense.Profile;
import dinesense.TablePanel;
import dinesense.TableState;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

/** Gaze on the table (Lab 8): hits on panels and pie slices, calibration sequence, fixations, logging. */
public final class GazeTest {
    private static int checks;
    private static int failures;
    static final long[] NOW = {90_000_000};
    static final int W = 1440;
    static final int H = 900;

    static void check(String name, boolean ok) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + name);
        }
    }

    /** A pixel on the pie at a clock angle (degrees from 12 o'clock, clockwise), 75 % of the way out. */
    static int[] onPie(double degrees) {
        java.awt.Rectangle area = new java.awt.Rectangle(380 + 20, 76 + 20, W - 380 - 360 - 40, 900 - 76 - 76 - 40);
        int cx = area.x + area.width / 2;
        int cy = area.y + area.height / 2;
        double r = Math.min(area.width, area.height) * 0.44 * 0.75;
        double a = Math.toRadians(degrees);
        return new int[] {(int) Math.round(cx + Math.sin(a) * r), (int) Math.round(cy - Math.cos(a) * r)};
    }

    static void look(GazeController g, int px, int py, long millis) {
        for (long t = 0; t <= millis; t += 100) {
            NOW[0] += 100;
            g.point(px / (float) W, py / (float) H);
        }
    }

    public static void main(String[] args) throws Exception {
        Menu menu = Menu.load(Paths.get("menu.csv"));
        TableState s = new TableState(menu, Profile.load(Paths.get("profiles.csv")), Mode.DINNER, () -> NOW[0],
                o -> { });
        TableState.View v = s.view();
        check("status bar", GazeController.target(v, 700, 30, W, H).equals("status bar"));
        check("menu panel", GazeController.target(v, 100, 400, W, H).equals("menu panel"));
        check("order panel", GazeController.target(v, 1300, 400, W, H).equals("order panel"));
        check("banner", GazeController.target(v, 700, 880, W, H).equals("banner"));
        check("table with the pie closed", GazeController.target(v, 700, 450, W, H).equals("table"));

        s.placeCard(1, 3, 0.5f, 0.5f, 0);
        v = s.view();
        int[] p = onPie(45);
        check("pie slice 1 of 4 = Breakfast", GazeController.target(v, p[0], p[1], W, H).equals("category: Breakfast"));
        p = onPie(135);
        check("slice 2 = Main dishes", GazeController.target(v, p[0], p[1], W, H).equals("category: Main dishes"));
        p = onPie(315);
        check("slice 4 = Drinks", GazeController.target(v, p[0], p[1], W, H).equals("category: Drinks"));
        check("pie centre", GazeController.target(v, 730, 448, W, H).equals("pie centre"));
        s.gesture("check", 0.9f); // Breakfast dishes + Back = 5 slices
        v = s.view();
        p = onPie(36);
        check("dish slices", GazeController.target(v, p[0], p[1], W, H).startsWith("dish: "));
        p = onPie(330);
        check("the Back slice", GazeController.target(v, p[0], p[1], W, H).equals("dish: Back"));

        // calibration + fixations
        GazeController g = new GazeController(s, () -> NOW[0]);
        List<String> brain = new ArrayList<>();
        List<String> logs = new ArrayList<>();
        List<float[]> raw = new ArrayList<>();
        int[] backgrounds = {0};
        g.connect(brain::add, (e, c, d) -> logs.add(e + "|" + d), raw::add, () -> backgrounds[0]++,
                new GazeController.Screen() {
                    public int width() {
                        return W;
                    }

                    public int height() {
                        return H;
                    }
                });
        TablePanel panel = new TablePanel(s);
        panel.setSize(W, H);
        panel.setGaze(g);
        new File("tests/results").mkdirs();

        g.startCalibration();
        check("calibration starts with dot 1", brain.equals(List.of("CALIB|start", "CALIB|dot|0.1|0.1")));
        check("dot on screen", g.snapshot().dot != null && g.snapshot().dotIndex == 0);
        NOW[0] += 900;
        snapshot(panel, "gaze-1-calibration");
        for (int i = 0; i < 9; i++) {
            NOW[0] += GazeController.DOT_MILLIS;
            g.tick();
        }
        check("9 dots then done", brain.size() == 11 && brain.get(brain.size() - 1).equals("CALIB|done")
                && g.snapshot().dot == null);
        g.line("GAZE|calibrated|0.042".split("\\|"));
        check("calibrated status", g.snapshot().status.startsWith("calibrated (error 0.042"));
        NOW[0] += 1100;
        g.tick();
        check("heatmap background saved after calibration", backgrounds[0] == 1);
        g.line("GAZE|bad".split("\\|"));
        g.line("GAZE|x|y".split("\\|"));
        check("bad lines ignored", raw.isEmpty());

        p = onPie(36);
        look(g, p[0], p[1], 250);
        check("a glance under 300 ms is not a hit", logs.stream().noneMatch(l -> l.startsWith("gaze_hit")));
        look(g, p[0], p[1], 600);
        check("a fixation is a hit", logs.stream().anyMatch(l -> l.startsWith("gaze_hit|target=dish: ")));
        look(g, 1300, 400, 1000);
        check("moving on logs the dwell", logs.stream().anyMatch(l -> l.startsWith("gaze_dwell|target=dish: ")));
        g.toggleDot();
        snapshot(panel, "gaze-2-dot");
        Map<String, Long> dwell = g.dwell();
        check("dwell per target", dwell.size() == 2 && dwell.get("order panel") >= 1000);
        check("raw points in pixels for the heatmap", raw.size() > 20 && Math.abs(raw.get(raw.size() - 1)[0] - 1300) < 1);

        System.out.println(failures == 0 ? "PASS (" + checks + " checks)" : failures + " of " + checks + " FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }

    static void snapshot(TablePanel panel, String name) throws Exception {
        BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
        panel.paint(image.getGraphics());
        ImageIO.write(image, "png", new File("tests/results/" + name + ".png"));
    }
}
