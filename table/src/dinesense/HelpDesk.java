package dinesense;

/**
 * "Call for assistance" state machine. Immutable: every change returns a new HelpDesk.
 *
 *   NONE --open--> CHOOSING --choose / 5 s default--> SENT --waiter "On my way"--> ACKNOWLEDGED
 *                     |                                  |  every 60 s unanswered: escalation + re-alert
 *                     +--cancel--> NONE                  +--cancel--> CANCELLED
 */
public final class HelpDesk {
    public enum Phase { NONE, CHOOSING, SENT, ACKNOWLEDGED, CANCELLED }

    public enum Reason {
        ALLERGY("Allergy question", "سؤال عن الحساسية"),
        MENU("Help with the menu", "مساعدة في القائمة"),
        OTHER("Something else", "شيء آخر");

        public final String label;
        public final String labelAr;

        Reason(String label, String labelAr) {
            this.label = label;
            this.labelAr = labelAr;
        }
    }

    /** How the request was started; logged for the evaluation. */
    public enum Trigger { BUTTON, CARD, GESTURE, KEY, OFFER }

    public static final long DEFAULT_REASON_MILLIS = 5000; // nobody gets stuck in the picker
    public static final long ESCALATE_MILLIS = 60_000;
    public static final long SHOW_DONE_MILLIS = 30_000;    // how long "on the way" / "cancelled" stay visible

    public static final HelpDesk IDLE = new HelpDesk(Phase.NONE, Trigger.BUTTON, Reason.OTHER, 0, 0, 0, 0, 0);

    public final Phase phase;
    public final Trigger trigger;
    public final Reason reason;      // highlighted while CHOOSING, chosen afterwards
    public final long openedAt;
    public final long sentAt;
    public final long doneAt;        // acknowledged or cancelled
    public final int alerts;         // 1 when sent, +1 for each escalation
    public final long changedAt;     // for animations

    private HelpDesk(Phase phase, Trigger trigger, Reason reason, long openedAt, long sentAt, long doneAt, int alerts,
                     long changedAt) {
        this.phase = phase;
        this.trigger = trigger;
        this.reason = reason;
        this.openedAt = openedAt;
        this.sentAt = sentAt;
        this.doneAt = doneAt;
        this.alerts = alerts;
        this.changedAt = changedAt;
    }

    /** A request is open (being chosen or waiting for the waiter). */
    public boolean active() {
        return phase == Phase.CHOOSING || phase == Phase.SENT;
    }

    public HelpDesk open(Trigger how, long now) {
        if (active()) {
            return this;
        }
        return new HelpDesk(Phase.CHOOSING, how, Reason.OTHER, now, 0, 0, 0, now);
    }

    public HelpDesk highlight(Reason r, long now) {
        return phase != Phase.CHOOSING ? this
                : new HelpDesk(phase, trigger, r, openedAt, sentAt, doneAt, alerts, now);
    }

    public HelpDesk choose(Reason r, long now) {
        return phase != Phase.CHOOSING ? this : new HelpDesk(Phase.SENT, trigger, r, openedAt, now, 0, 1, now);
    }

    public HelpDesk acknowledge(long now) {
        return phase != Phase.SENT ? this : new HelpDesk(Phase.ACKNOWLEDGED, trigger, reason, openedAt, sentAt, now,
                alerts, now);
    }

    public HelpDesk cancel(long now) {
        if (phase == Phase.CHOOSING) {
            return IDLE;
        }
        return phase != Phase.SENT ? this : new HelpDesk(Phase.CANCELLED, trigger, reason, openedAt, sentAt, now,
                alerts, now);
    }

    /** Time passing: the default reason after 5 s, an escalation every 60 s unanswered, finished cards fading out. */
    public HelpDesk tick(long now) {
        if (phase == Phase.CHOOSING && now - openedAt >= DEFAULT_REASON_MILLIS) {
            return choose(Reason.OTHER, now);
        }
        if (phase == Phase.SENT && now - sentAt >= (long) alerts * ESCALATE_MILLIS) {
            return new HelpDesk(phase, trigger, reason, openedAt, sentAt, doneAt, alerts + 1, now);
        }
        if ((phase == Phase.ACKNOWLEDGED || phase == Phase.CANCELLED) && now - doneAt >= SHOW_DONE_MILLIS) {
            return IDLE;
        }
        return this;
    }

    public boolean escalated() {
        return alerts > 1;
    }

    /** Milliseconds from sending to "On my way". */
    public long timeToAcknowledge() {
        return phase == Phase.ACKNOWLEDGED ? doneAt - sentAt : -1;
    }

    /** 0..1 of the 5-second default countdown in the picker. */
    public float defaultProgress(long now) {
        return phase != Phase.CHOOSING ? 0f : Math.min(1f, (now - openedAt) / (float) DEFAULT_REASON_MILLIS);
    }
}
