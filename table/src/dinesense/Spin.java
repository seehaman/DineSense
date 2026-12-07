package dinesense;

/**
 * Turns a marker's rotation into steps. Immutable: {@link #turnTo} returns the new Spin and the steps taken.
 * The angle change is normalised to -180..+180 so crossing 0/360 never jumps, changes under
 * {@link #JITTER_DEG} are ignored, and every {@link #STEP_DEG} of accumulated turning is one step.
 */
public final class Spin {
    public static final float STEP_DEG = 30f;
    public static final float JITTER_DEG = 2f;
    /** TUIO sends radians; converting leaves 30 degrees as 29.99997. This much rounding still counts as a step. */
    private static final float ROUNDING_DEG = 0.01f;

    /** Unset spin: the first angle seen becomes the starting point (TUIO reports angle 0 on add). */
    public static final Spin START = new Spin(Float.NaN, 0f, 0);

    public final float lastAngle;   // degrees, NaN until the first reading
    public final float accumulated; // degrees turned that have not made a full step yet
    public final int steps;         // steps produced by the last turnTo (+ clockwise, - counter-clockwise)

    private Spin(float lastAngle, float accumulated, int steps) {
        this.lastAngle = lastAngle;
        this.accumulated = accumulated;
        this.steps = steps;
    }

    /** Signed smallest difference between two angles, in (-180, 180]. */
    public static float delta(float fromDeg, float toDeg) {
        float d = (toDeg - fromDeg) % 360f;
        if (d > 180f) {
            d -= 360f;
        } else if (d <= -180f) {
            d += 360f;
        }
        return d;
    }

    /**
     * @param angleDeg the marker's angle now
     * @param invert   true when the camera is mirrored, so the user's clockwise is the camera's counter-clockwise
     */
    public Spin turnTo(float angleDeg, boolean invert) {
        if (Float.isNaN(lastAngle)) {
            return new Spin(angleDeg, 0f, 0);
        }
        float d = delta(lastAngle, angleDeg);
        if (Math.abs(d) < JITTER_DEG) {
            return new Spin(lastAngle, accumulated, 0); // keep the old reference, so slow turns still add up
        }
        float total = accumulated + (invert ? -d : d);
        int made = (int) ((total + Math.copySign(ROUNDING_DEG, total)) / STEP_DEG); // toward zero, both ways
        return new Spin(angleDeg, total - made * STEP_DEG, made);
    }

    /** Applies steps to a quantity, kept within min..max. */
    public static int clamp(int quantity, int steps, int min, int max) {
        return Math.max(min, Math.min(max, quantity + steps));
    }
}
