package dinesense;

import java.util.Set;

/**
 * Turns the brain's smoothed expression readings (already averaged over several frames in Python) into two
 * signals. Immutable: {@link #reading} returns a new monitor.
 *  - confusion: a negative expression held for {@link #CONFUSION_MILLIS} while browsing -> offer help (never call)
 *  - satisfaction: share of time positive minus share negative during {@link #SAMPLE_MILLIS} after food is served.
 * Expressions are one weak signal next to SUS, never a satisfaction measure on their own.
 */
public final class ExpressionMonitor {
    public static final long CONFUSION_MILLIS = 5000;
    public static final long SAMPLE_MILLIS = 30_000;
    /** Labels of the lab's expression model that count as frustration or confusion. */
    public static final Set<String> NEGATIVE = Set.of("angry", "disgust", "fear", "sad");
    public static final Set<String> POSITIVE = Set.of("happy");

    private static final long NOT_SAMPLING = Long.MIN_VALUE;
    private static final String NO_FACE = "none";
    public static final ExpressionMonitor START = new ExpressionMonitor(NO_FACE, 0, 0, false, NOT_SAMPLING, 0, 0, 0, "");

    public final String label;       // latest smoothed expression
    public final long since;         // when this label started
    private final long lastAt;       // time of the latest reading
    private final boolean confusionFired;
    private final long sampleFrom;   // NOT_SAMPLING unless food was served
    private final long positiveMillis;
    private final long negativeMillis;
    private final long sampledMillis;
    public final String satisfaction; // "", or e.g. "positive (+0.40)"

    private ExpressionMonitor(String label, long since, long lastAt, boolean confusionFired, long sampleFrom,
                              long positiveMillis, long negativeMillis, long sampledMillis, String satisfaction) {
        this.label = label;
        this.since = since;
        this.lastAt = lastAt;
        this.confusionFired = confusionFired;
        this.sampleFrom = sampleFrom;
        this.positiveMillis = positiveMillis;
        this.negativeMillis = negativeMillis;
        this.sampledMillis = sampledMillis;
        this.satisfaction = satisfaction;
    }

    /** A new smoothed reading at {@code now}. */
    public ExpressionMonitor reading(String newLabel, long now) {
        return accumulate(newLabel, now).finishIfDue(now);
    }

    /** Adds the time since the last reading to the sample, without closing it. */
    private ExpressionMonitor accumulate(String newLabel, long now) {
        long pos = positiveMillis;
        long neg = negativeMillis;
        long total = sampledMillis;
        if (sampling() && lastAt > 0) { // time since the last reading belongs to the previous label
            long dt = Math.max(0, Math.min(now, sampleFrom + SAMPLE_MILLIS) - Math.max(lastAt, sampleFrom));
            total += dt;
            pos += POSITIVE.contains(label) ? dt : 0;
            neg += NEGATIVE.contains(label) ? dt : 0;
        }
        boolean same = newLabel.equals(label);
        return new ExpressionMonitor(newLabel, same ? since : now, now, same && confusionFired, sampleFrom, pos, neg,
                total, satisfaction);
    }

    /** True once per negative stretch longer than 5 s. */
    public boolean confused(long now) {
        return !confusionFired && NEGATIVE.contains(label) && now - since >= CONFUSION_MILLIS;
    }

    public ExpressionMonitor confusionHandled() {
        return new ExpressionMonitor(label, since, lastAt, true, sampleFrom, positiveMillis, negativeMillis,
                sampledMillis, satisfaction);
    }

    /** Food was served: sample expressions for the next 30 s. */
    public ExpressionMonitor startSampling(long now) {
        long from = label.equals(NO_FACE) ? 0 : now; // nothing seen yet: only readings during the sample count
        return new ExpressionMonitor(label, since, from, confusionFired, now, 0, 0, 0, "");
    }

    public boolean sampling() {
        return sampleFrom != NOT_SAMPLING && satisfaction.isEmpty();
    }

    /** Ends the sample after 30 s (also call on a clock tick, readings may stop when nobody is in view). */
    public ExpressionMonitor finishIfDue(long now) {
        if (!sampling() || now < sampleFrom + SAMPLE_MILLIS) {
            return this;
        }
        ExpressionMonitor closed = lastAt > 0 && lastAt < sampleFrom + SAMPLE_MILLIS
                ? accumulate(label, sampleFrom + SAMPLE_MILLIS) : this;
        return new ExpressionMonitor(closed.label, closed.since, closed.lastAt, closed.confusionFired,
                closed.sampleFrom, closed.positiveMillis, closed.negativeMillis, closed.sampledMillis,
                describe(closed.positiveMillis, closed.negativeMillis, closed.sampledMillis));
    }

    /** -1 (all negative) .. +1 (all positive), or NaN without readings. */
    public static double valence(long pos, long neg, long total) {
        return total <= 0 ? Double.NaN : (pos - neg) / (double) total;
    }

    static String describe(long pos, long neg, long total) {
        double v = valence(pos, neg, total);
        if (Double.isNaN(v)) {
            return "no reading";
        }
        String word = v > 0.15 ? "positive" : v < -0.15 ? "negative" : "neutral";
        return String.format("%s (%+.2f)", word, v);
    }
}
