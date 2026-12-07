package dinesense;

import java.time.LocalTime;
import java.util.Collections;
import java.util.List;

/** An order the table sent to the waiter window. */
public final class SentOrder {
    public final int number;
    public final String customer;
    public final LocalTime time;
    public final List<String> lines; // "2 x Koshary  130 EGP"
    public final List<String> allergyNotes;
    public final int total;

    public SentOrder(int number, String customer, LocalTime time, List<String> lines, List<String> allergyNotes,
                     int total) {
        this.number = number;
        this.customer = customer;
        this.time = time;
        this.lines = Collections.unmodifiableList(lines);
        this.allergyNotes = Collections.unmodifiableList(allergyNotes);
        this.total = total;
    }
}
