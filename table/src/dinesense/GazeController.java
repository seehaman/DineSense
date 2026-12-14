package dinesense;

import java.awt.Rectangle;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Gaze on the table screen (Lab 8): runs the 9-dot calibration, turns gaze points into "hits" (which pie slice,
 * dish or panel is looked at, and for how long) and records the raw points for the Lab 8 heatmap.
 * Thread-safe: gaze points arrive on the socket thread, ticks and painting on the Swing thread.
 */
public final class GazeController {
    public static final long DOT_MILLIS = 1800;      // each calibration dot: 0.6 s to settle, then samples
    public static final long FIXATION_MILLIS = 300;  // a look shorter than this is not a hit
    /** 3 x 3 grid, inset so the dots are fully on screen. */
    public static final float[][] DOTS = {
        {0.1f, 0.1f}, {0.5f, 0.1f}, {0.9f, 0.1f}, {0.1f, 0.5f}, {0.5f, 0.5f}, {0.9f, 0.5f},
        {0.1f, 0.9f}, {0.5f, 0.9f}, {0.9f, 0.9f},
    };

    /** Where the screen is, for turning gaze fractions into pixels and hits. Set by the table panel. */
    public interface Screen {
        int width();

        int height();
    }

    private final TableState state;
    private final LongSupplier clock;
    private Consumer<String> toBrain = line -> { };
    private EventLog.Sink events = EventLog.NONE;
    private Consumer<float[]> rawPoints = p -> { };   // logs/gaze_<session>.csv, pixel X, Y
    private Runnable saveBackground = () -> { };     // screenshot for the heatmap
    private Screen screen = new Screen() {
        public int width() {
            return 1440;
        }

        public int height() {
            return 900;
        }
    };

    private boolean calibrated;
    private String calibration = "not calibrated (G)";
    private int dot = -1;                 // calibration dot on screen, -1 when not calibrating
    private long dotSince;
    private long backgroundAt = Long.MAX_VALUE;
    private float x = Float.NaN;          // last gaze point, screen fractions
    private float y = Float.NaN;
    private long lastPointAt = Long.MIN_VALUE / 2;
    private boolean showDot;
    private String target = "";
    private long targetSince;
    private boolean targetCounted;
    private final Map<String, Long> dwell = new LinkedHashMap<>(); // target -> milliseconds looked at

    public GazeController(TableState state, LongSupplier clock) {
        this.state = state;
        this.clock = clock;
    }

    public synchronized void connect(Consumer<String> brain, EventLog.Sink sink, Consumer<float[]> raw,
                                     Runnable background, Screen s) {
        toBrain = brain;
        events = sink;
        rawPoints = raw;
        saveBackground = background;
        screen = s;
    }

    /** G key: start the 9-dot calibration. */
    public synchronized void startCalibration() {
        dot = 0;
        dotSince = clock.getAsLong();
        toBrain.accept("CALIB|start");
        sendDot();
        log("gaze_calibration_start", "");
    }

    public synchronized void toggleDot() {
        showDot = !showDot;
    }

    /** GAZE|x|y, GAZE|calibrated|err or GAZE|failed|0 from the brain. Bad lines are ignored. */
    public synchronized void line(String[] parts) {
        if (parts.length != 3) {
            return;
        }
        if (parts[1].equals("calibrated") || parts[1].equals("failed")) {
            calibrated = parts[1].equals("calibrated");
            calibration = calibrated ? "calibrated (error " + parts[2] + ")" : "calibration failed — press G";
            log("gaze_calibrated", "ok=" + calibrated + ";error=" + parts[2]);
            backgroundAt = clock.getAsLong() + 1000; // screenshot once the calibration dots are gone
            return;
        }
        try {
            point(Float.parseFloat(parts[1]), Float.parseFloat(parts[2]));
        } catch (NumberFormatException e) {
            // ignore a damaged line
        }
    }

    /** A gaze point in screen fractions. */
    public synchronized void point(float fx, float fy) {
        long now = clock.getAsLong();
        x = fx;
        y = fy;
        lastPointAt = now;
        rawPoints.accept(new float[] {fx * screen.width(), fy * screen.height()});
        String hit = target(state.view(), Math.round(fx * screen.width()), Math.round(fy * screen.height()),
                screen.width(), screen.height());
        if (!hit.equals(target)) {
            endLook(now);
            target = hit;
            targetSince = now;
            targetCounted = false;
        } else if (!targetCounted && now - targetSince >= FIXATION_MILLIS) {
            targetCounted = true;
            log("gaze_hit", "target=" + target);
        }
    }

    /** Called by the screen timer: moves the calibration on, takes the heatmap screenshot. */
    public synchronized void tick() {
        long now = clock.getAsLong();
        if (dot >= 0 && now - dotSince >= DOT_MILLIS) {
            dot++;
            dotSince = now;
            if (dot < DOTS.length) {
                sendDot();
            } else {
                dot = -1;
                toBrain.accept("CALIB|done");
            }
        }
        if (now >= backgroundAt) {
            backgroundAt = Long.MAX_VALUE;
            saveBackground.run();
        }
    }

    /** Milliseconds looked at each target so far (fixations only). */
    public synchronized Map<String, Long> dwell() {
        endLook(clock.getAsLong());
        target = "";
        return new LinkedHashMap<>(dwell);
    }

    /** What to draw: calibration dot, gaze dot, status text. */
    public synchronized Snapshot snapshot() {
        long now = clock.getAsLong();
        boolean fresh = now - lastPointAt < 1000;
        float[] d = dot >= 0 ? DOTS[dot] : null;
        float progress = dot >= 0 ? Math.min(1f, (now - dotSince) / (float) DOT_MILLIS) : 0f;
        return new Snapshot(d, progress, dot, showDot && fresh ? x : Float.NaN, showDot && fresh ? y : Float.NaN,
                calibration, target);
    }

    /** Immutable state for painting. */
    public static final class Snapshot {
        public final float[] dot;          // calibration dot (fractions) or null
        public final float dotProgress;
        public final int dotIndex;
        public final float x;              // gaze dot (fractions) or NaN
        public final float y;
        public final String status;
        public final String target;

        Snapshot(float[] dot, float dotProgress, int dotIndex, float x, float y, String status, String target) {
            this.dot = dot;
            this.dotProgress = dotProgress;
            this.dotIndex = dotIndex;
            this.x = x;
            this.y = y;
            this.status = status;
            this.target = target;
        }
    }

    /**
     * What is at pixel (px, py) of a w x h table screen: a pie slice or dish when the pie is open, else the
     * panel. Uses the same geometry as TablePanel and PiePainter.
     */
    public static String target(TableState.View v, int px, int py, int w, int h) {
        if (py < TablePanel.STATUS_H) {
            return "status bar";
        }
        if (py > h - TablePanel.BANNER_H) {
            return "banner";
        }
        if (px < TablePanel.MENU_W) {
            return "menu panel";
        }
        if (px > w - TablePanel.ORDER_W) {
            return "order panel";
        }
        Rectangle area = TablePanel.tableArea(w, h);
        if (!v.pie.open) {
            return "table";
        }
        int cx = area.x + area.width / 2;
        int cy = area.y + area.height / 2;
        double radius = PiePainter.radius(area);
        double dist = Math.hypot(px - cx, py - cy);
        if (dist > radius + 20) {
            return "table";
        }
        if (dist < radius * PiePainter.HOLE) {
            return "pie centre";
        }
        double angle = Math.toDegrees(Math.atan2(px - cx, -(py - cy))); // clockwise from 12 o'clock
        List<String> names = PiePainter.sliceNames(v);
        int slice = Slices.sliceAt((float) angle, names.size());
        return (v.pie.level == PieMenu.Level.CATEGORIES ? "category: " : "dish: ") + names.get(slice);
    }

    private void endLook(long now) {
        if (!target.isEmpty() && now - targetSince >= FIXATION_MILLIS) {
            long ms = now - targetSince;
            dwell.merge(target, ms, Long::sum);
            log("gaze_dwell", "target=" + target + ";ms=" + ms);
        }
    }

    private void sendDot() {
        toBrain.accept("CALIB|dot|" + DOTS[dot][0] + "|" + DOTS[dot][1]);
    }

    private void log(String event, String detail) {
        events.log(event, state.view().profile.name, detail);
    }
}
