package dinesense;

/** Angle -> pie slice, with hysteresis so the highlight does not flicker on a slice border. */
public final class Slices {
    public static final float HYSTERESIS_DEG = 5f;

    private Slices() {
    }

    /** Any angle -> [0, 360). */
    public static float normalize360(float deg) {
        float a = deg % 360f;
        return a < 0 ? a + 360f : a;
    }

    /** slice index = floor(normalised angle / (360 / n)). Slice 0 starts at 12 o'clock, going clockwise. */
    public static int sliceAt(float angleDeg, int n) {
        if (n <= 0) {
            return 0;
        }
        int i = (int) Math.floor(normalize360(angleDeg) / (360f / n));
        return Math.min(i, n - 1);
    }

    /**
     * Like {@link #sliceAt}, but keeps {@code current} until the angle is more than {@code hysteresis} degrees
     * past the border of the current slice.
     */
    public static int sliceWithHysteresis(float angleDeg, int n, int current, float hysteresis) {
        int raw = sliceAt(angleDeg, n);
        if (n <= 1 || current < 0 || current >= n || raw == current) {
            return raw;
        }
        float size = 360f / n;
        float centre = current * size + size / 2f;
        float away = Math.abs(Spin.delta(centre, normalize360(angleDeg)));
        return away > size / 2f + hysteresis ? raw : current;
    }

    /** Centre angle of a slice, for laying out the pie and for re-aiming after a level change. */
    public static float centreOf(int index, int n) {
        float size = 360f / n;
        return index * size + size / 2f;
    }
}
