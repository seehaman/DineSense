package dinesense;

/** A marker card lying on the table, as reported by TUIO. Position 0..1, angle in degrees. Immutable. */
public final class Card {
    public final long sessionId;
    public final int markerId;
    public final float x;
    public final float y;
    public final float angleDeg;
    public final long placedAt;  // millis, for the appear animation
    public final Spin spin;      // rotation -> quantity steps
    public final long lastStepAt; // millis of the last quantity step, for the pulse

    public Card(long sessionId, int markerId, float x, float y, float angleDeg, long placedAt) {
        this(sessionId, markerId, x, y, angleDeg, placedAt, Spin.START, Long.MIN_VALUE / 2);
    }

    private Card(long sessionId, int markerId, float x, float y, float angleDeg, long placedAt, Spin spin,
                 long lastStepAt) {
        this.sessionId = sessionId;
        this.markerId = markerId;
        this.x = x;
        this.y = y;
        this.angleDeg = angleDeg;
        this.placedAt = placedAt;
        this.spin = spin;
        this.lastStepAt = lastStepAt;
    }

    /** Moved and/or turned; the spin is updated from the new angle. */
    public Card movedTo(float newX, float newY, float newAngleDeg, boolean invertRotation, long now) {
        Spin next = spin.turnTo(newAngleDeg, invertRotation);
        return new Card(sessionId, markerId, newX, newY, newAngleDeg, placedAt, next,
                next.steps != 0 ? now : lastStepAt);
    }
}
