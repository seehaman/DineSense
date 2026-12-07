package dinesense;

import java.util.Arrays;

/**
 * System Usability Scale (Brooke, 1996; Lecture 8): 10 standard statements, answered 1 (strongly disagree) to
 * 5 (strongly agree). Immutable: every answer returns a new Sus. Score = 2.5 x sum of item contributions, where odd
 * items count (answer - 1) and even items count (5 - answer); 0..100, 68 is the usual "average".
 */
public final class Sus {
    public static final String[] ITEMS = {
        "I think that I would like to use DineSense frequently.",
        "I found DineSense unnecessarily complex.",
        "I thought DineSense was easy to use.",
        "I think that I would need the support of a technical person to be able to use DineSense.",
        "I found the various functions in DineSense were well integrated.",
        "I thought there was too much inconsistency in DineSense.",
        "I would imagine that most people would learn to use DineSense very quickly.",
        "I found DineSense very cumbersome to use.",
        "I felt very confident using DineSense.",
        "I needed to learn a lot of things before I could get going with DineSense.",
    };
    public static final String[] SCALE = {"Strongly disagree", "Disagree", "Neutral", "Agree", "Strongly agree"};
    public static final int MIN = 1;
    public static final int MAX = 5;
    private static final int START = 3; // neutral, so turning either way is equally short

    public final int item;          // 0..9 while answering, 10 when finished
    public final int value;         // current choice for this item
    private final int[] answers;
    public final long changedAt;

    private Sus(int item, int value, int[] answers, long changedAt) {
        this.item = item;
        this.value = value;
        this.answers = answers;
        this.changedAt = changedAt;
    }

    public static Sus start(long now) {
        int[] blank = new int[ITEMS.length];
        return new Sus(0, START, blank, now);
    }

    public boolean finished() {
        return item >= ITEMS.length;
    }

    public Sus choose(int v, long now) {
        return finished() ? this : new Sus(item, Math.max(MIN, Math.min(MAX, v)), answers, now);
    }

    public Sus step(int delta, long now) {
        return choose(value + delta, now);
    }

    /** Confirm the current value and go to the next statement. */
    public Sus next(long now) {
        if (finished()) {
            return this;
        }
        int[] copy = Arrays.copyOf(answers, answers.length);
        copy[item] = value;
        int nextItem = item + 1;
        int nextValue = nextItem < ITEMS.length && copy[nextItem] > 0 ? copy[nextItem] : START;
        return new Sus(nextItem, nextValue, copy, now);
    }

    /** Back to the previous statement, keeping its answer. */
    public Sus previous(long now) {
        if (item == 0) {
            return this;
        }
        return new Sus(item - 1, answers[item - 1], answers, now);
    }

    public int[] answers() {
        return Arrays.copyOf(answers, answers.length);
    }

    /** SUS score 0..100 from 10 answers of 1..5. */
    public static double score(int[] a) {
        if (a.length != ITEMS.length) {
            throw new IllegalArgumentException("SUS needs " + ITEMS.length + " answers, got " + a.length);
        }
        int sum = 0;
        for (int i = 0; i < a.length; i++) {
            if (a[i] < MIN || a[i] > MAX) {
                throw new IllegalArgumentException("SUS answer " + (i + 1) + " must be 1-5, got " + a[i]);
            }
            sum += i % 2 == 0 ? a[i] - 1 : MAX - a[i]; // items 1,3,5,7,9 positive; 2,4,6,8,10 negative
        }
        return sum * 2.5;
    }
}
