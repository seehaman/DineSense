package dinesense;

/** The waiter side of a help request (the waiter window). Called from TableState; must not block. */
public interface HelpListener {
    HelpListener NONE = new HelpListener() {
        @Override
        public void sent(HelpRequest request) {
        }

        @Override
        public void escalated(int id, int alerts) {
        }

        @Override
        public void cancelled(int id) {
        }
    };

    void sent(HelpRequest request);

    /** Still unanswered: alert the staff again. */
    void escalated(int id, int alerts);

    void cancelled(int id);
}
