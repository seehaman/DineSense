package dinesense;

/** A marker card lying on the table, as reported by TUIO. Position 0..1, angle in degrees. */
public final class Card {
    public final long sessionId;
    public final int markerId;
    public final float x;
    public final float y;
    public final float angleDeg;
    public final long placedAt; // millis, for the appear animation

    public Card(long sessionId, int markerId, float x, float y, float angleDeg, long placedAt) {
        this.sessionId = sessionId;
        this.markerId = markerId;
        this.x = x;
        this.y = y;
        this.angleDeg = angleDeg;
        this.placedAt = placedAt;
    }

    public Card movedTo(float newX, float newY, float newAngleDeg) {
        return new Card(sessionId, markerId, newX, newY, newAngleDeg, placedAt);
    }
}
