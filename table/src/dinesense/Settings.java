package dinesense;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Options from table/config.properties. Missing file or keys fall back to the defaults. */
public final class Settings {
    public static final Settings DEFAULT = new Settings(false, true);

    /** Flip the turning direction if clockwise on the table counts down (mirrored camera). */
    public final boolean invertRotation;
    /** Short click on every quantity step. */
    public final boolean clickSound;

    public Settings(boolean invertRotation, boolean clickSound) {
        this.invertRotation = invertRotation;
        this.clickSound = clickSound;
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
                flag(p, "click_sound", DEFAULT.clickSound));
    }

    private static boolean flag(Properties p, String key, boolean fallback) {
        String value = p.getProperty(key);
        return value == null ? fallback : Boolean.parseBoolean(value.trim());
    }
}
