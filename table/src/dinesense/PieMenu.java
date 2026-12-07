package dinesense;

/**
 * State of the radial menu that the menu card controls. Immutable: every change returns a new PieMenu.
 *
 * Level 1 CATEGORIES -> ✓ -> level 2 DISHES (plus a Back slice) -> ✓ -> QUANTITY for that dish -> ✓ back.
 * Turning the card moves the highlight (or, in QUANTITY, changes the quantity by the 30-degree rule).
 * Optionally, holding still for {@link #DWELL_MILLIS} after turning also selects (dwell_select).
 */
public final class PieMenu {
    public enum Level { CATEGORIES, DISHES, QUANTITY }

    public static final long DWELL_MILLIS = 1500;

    public static final PieMenu CLOSED = new PieMenu(false, Level.CATEGORIES, 0, "", -1, Float.NaN, 0f, Float.NaN,
            0L, false, Spin.START, 0L);

    public final boolean open;
    public final Level level;
    public final int highlight;     // slice index in the current level
    public final String category;   // chosen category (levels DISHES and QUANTITY)
    public final int dishMarker;    // chosen dish (level QUANTITY), else -1
    public final float virtual;     // card angle accumulated from its turns (invert applied), NaN until read
    public final float reference;   // virtual angle that maps to 0 degrees of the pie
    public final float lastAngle;   // last raw TUIO angle used, for jitter filtering
    public final long lastMoveAt;   // millis of the last real turn, for dwell
    public final boolean armed;     // dwell only selects after the user has turned at this level
    public final Spin spin;         // quantity steps in level QUANTITY
    public final long changedAt;    // millis of the last level/highlight change, for animation

    private PieMenu(boolean open, Level level, int highlight, String category, int dishMarker, float virtual,
                    float reference, float lastAngle, long lastMoveAt, boolean armed, Spin spin, long changedAt) {
        this.open = open;
        this.level = level;
        this.highlight = highlight;
        this.category = category;
        this.dishMarker = dishMarker;
        this.virtual = virtual;
        this.reference = reference;
        this.lastAngle = lastAngle;
        this.lastMoveAt = lastMoveAt;
        this.armed = armed;
        this.spin = spin;
        this.changedAt = changedAt;
    }

    public static PieMenu openAt(int highlight, long now) {
        return new PieMenu(true, Level.CATEGORIES, highlight, "", -1, Float.NaN, 0f, Float.NaN, now, false,
                Spin.START, now);
    }

    /** Re-aim so that the card's current angle points at the middle of slice {@code index}. */
    private float aim(int index, int slices) {
        return Float.isNaN(virtual) ? 0f : virtual - Slices.centreOf(index, Math.max(1, slices));
    }

    /** The menu card turned to {@code angleDeg}. {@code slices} = number of slices at this level. */
    public PieMenu turn(float angleDeg, boolean invert, int slices, long now) {
        if (Float.isNaN(virtual)) { // first reading (TUIO reports 0 on add): start from here, no movement
            PieMenu started = new PieMenu(open, level, highlight, category, dishMarker, 0f, 0f, angleDeg, now, armed,
                    spin.turnTo(0f, false), changedAt);
            return started.withReference(started.aim(highlight, slices));
        }
        float d = Spin.delta(lastAngle, angleDeg);
        if (Math.abs(d) < Spin.JITTER_DEG) {
            return withSpin(spin.turnTo(virtual, false)); // no movement: no steps
        }
        float v = virtual + (invert ? -d : d);
        if (level == Level.QUANTITY) {
            return new PieMenu(open, level, highlight, category, dishMarker, v, reference, angleDeg, now, true,
                    spin.turnTo(v, false), changedAt);
        }
        int next = Slices.sliceWithHysteresis(v - reference, slices, highlight, Slices.HYSTERESIS_DEG);
        return new PieMenu(open, level, next, category, dishMarker, v, reference, angleDeg, now, true, spin,
                next != highlight ? now : changedAt);
    }

    /**
     * The card turned while something else (the help picker) used the turn: keep this pie's angle tracking up to
     * date, but keep the highlight, quantity and dwell of {@code before}, so nothing changes underneath.
     */
    public PieMenu withoutMovement(PieMenu before) {
        if (!open || Float.isNaN(virtual)) {
            return this;
        }
        float ref = before.reference + (virtual - (Float.isNaN(before.virtual) ? virtual : before.virtual));
        return new PieMenu(open, level, before.highlight, category, dishMarker, virtual, ref, lastAngle,
                before.lastMoveAt, before.armed, Spin.START.turnTo(virtual, false), before.changedAt); // no half step left
    }

    /** Swipe or arrow key: move the highlight by one slice and keep the card aimed at it. */
    public PieMenu step(int delta, int slices, long now) {
        int next = Math.floorMod(highlight + delta, Math.max(1, slices));
        return new PieMenu(open, level, next, category, dishMarker, virtual, reference, lastAngle, now, false, spin,
                now).withReference(aim(next, slices));
    }

    public PieMenu toDishes(String chosenCategory, int highlightIndex, int slices, long now) {
        return new PieMenu(open, Level.DISHES, highlightIndex, chosenCategory, -1, virtual, reference, lastAngle, now,
                false, spin, now).withReference(aim(highlightIndex, slices));
    }

    public PieMenu toCategories(int highlightIndex, int slices, long now) {
        return new PieMenu(open, Level.CATEGORIES, highlightIndex, "", -1, virtual, reference, lastAngle, now, false,
                spin, now).withReference(aim(highlightIndex, slices));
    }

    public PieMenu toQuantity(int marker, long now) {
        Spin fresh = Float.isNaN(virtual) ? Spin.START : Spin.START.turnTo(virtual, false);
        return new PieMenu(open, Level.QUANTITY, highlight, category, marker, virtual, reference, lastAngle, now, false,
                fresh, now);
    }

    /** True when the card has been still long enough after a turn to select the highlighted slice. */
    public boolean dwellDone(long now) {
        return open && armed && level != Level.QUANTITY && now - lastMoveAt >= DWELL_MILLIS;
    }

    /** 0..1 progress of the dwell, for the progress arc. */
    public float dwellProgress(long now) {
        if (!open || !armed || level == Level.QUANTITY) {
            return 0f;
        }
        return Math.min(1f, (now - lastMoveAt) / (float) DWELL_MILLIS);
    }

    private PieMenu withReference(float ref) {
        return new PieMenu(open, level, highlight, category, dishMarker, virtual, ref, lastAngle, lastMoveAt, armed,
                spin, changedAt);
    }

    private PieMenu withSpin(Spin s) {
        return new PieMenu(open, level, highlight, category, dishMarker, virtual, reference, lastAngle, lastMoveAt,
                armed, s, changedAt);
    }
}
