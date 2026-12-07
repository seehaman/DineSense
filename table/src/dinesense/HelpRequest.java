package dinesense;

import java.time.LocalTime;
import java.util.Collections;
import java.util.List;

/** What the waiter sees for one help request. */
public final class HelpRequest {
    public final int id;
    public final int table;
    public final HelpDesk.Reason reason;
    public final HelpDesk.Trigger trigger;
    public final String customer;
    public final List<String> allergies;
    public final List<String> orderLines;
    public final List<String> conflicts;
    public final LocalTime time;

    public HelpRequest(int id, int table, HelpDesk.Reason reason, HelpDesk.Trigger trigger, String customer,
                       List<String> allergies, List<String> orderLines, List<String> conflicts, LocalTime time) {
        this.id = id;
        this.table = table;
        this.reason = reason;
        this.trigger = trigger;
        this.customer = customer;
        this.allergies = Collections.unmodifiableList(allergies);
        this.orderLines = Collections.unmodifiableList(orderLines);
        this.conflicts = Collections.unmodifiableList(conflicts);
        this.time = time;
    }
}
