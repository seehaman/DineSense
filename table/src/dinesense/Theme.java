package dinesense;

import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.util.Arrays;

/**
 * Design tokens for the dark tabletop look: warm charcoal surfaces, brass accent, large type for older diners.
 * Colours carry meaning: brass = selection/favourite, red = allergy conflict, green = sent/ok, blue = info.
 */
public final class Theme {
    public static final Color BG = new Color(0x14161A);
    public static final Color FELT = new Color(0x1A1D22);       // the table area
    public static final Color SURFACE = new Color(0x22262D);
    public static final Color SURFACE_HI = new Color(0x2C313A);
    public static final Color LINE = new Color(0x3A404B);
    public static final Color TEXT = new Color(0xF4EFE6);
    public static final Color MUTED = new Color(0xA9A39A);
    public static final Color BRASS = new Color(0xE8B04B);
    public static final Color OK = new Color(0x4CC38A);
    public static final Color DANGER = new Color(0xFF5C5C);
    public static final Color DANGER_BG = new Color(0x4A1A1C);
    public static final Color INFO = new Color(0x6AA8FF);
    public static final Color BADGE = new Color(0x3B4250);

    // Sizes in points. Body text never goes below 24 pt.
    public static final int TEXT_BODY = 24;
    public static final int TEXT_TITLE = 34;
    public static final int TEXT_HERO = 44;
    public static final int TEXT_SMALL = 20; // badges and secondary lines only

    public static final int RADIUS = 18;
    public static final int GAP = 16;

    public static final long ANIM_MILLIS = 200; // all transitions: short, so the demo never waits on them

    private static final String LATIN = pick("Avenir Next", "Helvetica Neue", Font.SANS_SERIF);
    private static final String ARABIC = pick("Geeza Pro", "Al Nile", Font.SANS_SERIF);

    private Theme() {
    }

    public static Font latin(int style, int size) {
        return new Font(LATIN, style, size);
    }

    public static Font arabic(int style, int size) {
        return new Font(ARABIC, style, size);
    }

    /** 0..1 progress of an animation that started at {@code since}, eased out. */
    public static float ease(long since, long now) {
        float t = Math.min(1f, Math.max(0f, (now - since) / (float) ANIM_MILLIS));
        return 1f - (1f - t) * (1f - t) * (1f - t);
    }

    public static Color alpha(Color c, float a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.round(255 * Math.min(1f, Math.max(0f, a))));
    }

    private static String pick(String... families) {
        String[] installed = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
        for (String family : families) {
            if (Arrays.asList(installed).contains(family)) {
                return family;
            }
        }
        return Font.SANS_SERIF;
    }
}
