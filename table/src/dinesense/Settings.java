package dinesense;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Options from table/config.properties. Missing file or keys fall back to the defaults. */
public final class Settings {
    /** menu_marker=any: whichever fiducial is put on the table becomes the menu card. */
    public static final int ANY_MARKER = -1;
    public static final Settings DEFAULT = new Settings(false, true, ANY_MARKER, false);

    /** Flip the turning direction if clockwise on the table counts down (mirrored camera). */
    public final boolean invertRotation;
    /** Short click on every quantity step. */
    public final boolean clickSound;
    /** Fiducial id of the menu card, or {@link #ANY_MARKER}. */
    public final int menuMarker;
    /** Also select by holding the menu card still for 1.5 s (besides the ✓ gesture). */
    public final boolean dwellSelect;

    public Settings(boolean invertRotation, boolean clickSound, int menuMarker, boolean dwellSelect) {
        this.invertRotation = invertRotation;
        this.clickSound = clickSound;
        this.menuMarker = menuMarker;
        this.dwellSelect = dwellSelect;
    }

    public boolean isMenuMarker(int markerId) {
        return menuMarker == ANY_MARKER || markerId == menuMarker;
    }

    /** The marker the keyboard simulator puts down. */
    public int simulatedMenuMarker() {
        return menuMarker == ANY_MARKER ? 0 : menuMarker;
    }

    public static Settings load(Path file) throws IOException {
        if (!Files.exists(file)) {
            return DEFAULT;
        }
        Properties p = new Properties();
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            p.load(in);
        }
        return new Settings(flag(p, "invert_rotation", DEFAULT.invertRotation),
                flag(p, "click_sound", DEFAULT.clickSound), marker(p, file), flag(p, "dwell_select", DEFAULT.dwellSelect));
    }

    private static boolean flag(Properties p, String key, boolean fallback) {
        String value = p.getProperty(key);
        return value == null ? fallback : Boolean.parseBoolean(value.trim());
    }

    private static int marker(Properties p, Path file) throws IOException {
        String value = p.getProperty("menu_marker", "any").trim();
        if (value.equalsIgnoreCase("any")) {
            return ANY_MARKER;
        }
        try {
            int id = Integer.parseInt(value);
            if (id < 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException e) {
            throw new IOException("menu_marker in " + file + " must be 'any' or a marker number, not '" + value + "'", e);
        }
    }
}
