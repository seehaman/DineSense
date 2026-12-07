package dinesense;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Call for assistance and the proactive "Need help?" offers. Part of TableState: every method runs while the
 * TableState lock is held (only TableState's synchronized methods call it).
 */
final class HelpController {
    private final TableState t;
    HelpDesk help = HelpDesk.IDLE;
    private PieMenu helpPie = PieMenu.CLOSED; // turning the menu card while choosing a reason
    private int helpIds;
    private HelpListener listener = HelpListener.NONE;
    private String offerText = "";
    private long offerUntil;
    private final Map<String, Long> lastOffer = new HashMap<>();

    HelpController(TableState t) {
        this.t = t;
    }

    void connect(HelpListener l) {
        listener = l;
    }

    boolean choosing() {
        return help.phase == HelpDesk.Phase.CHOOSING;
    }

    /** The offer text to show now, or "". */
    String offerShown(long now, boolean editorOpen) {
        return now < offerUntil && !help.active() && !editorOpen ? offerText : "";
    }

    /** HELP button, HELP card, raised hand, H key or an accepted offer. A second call while waiting does nothing. */
    void request(HelpDesk.Trigger how) {
        long now = t.now();
        if (help.phase == HelpDesk.Phase.SENT) {
            t.say("Your request is already with the staff", TableState.BannerKind.INFO);
            return;
        }
        if (help.active()) {
            return;
        }
        help = help.open(how, now);
        helpPie = PieMenu.openAt(HelpDesk.Reason.OTHER.ordinal(), now);
        if (t.menuSession >= 0 && !Float.isNaN(t.pie.lastAngle)) {
            helpPie = helpPie.turn(t.pie.lastAngle, t.settings.invertRotation, HelpDesk.Reason.values().length, now);
        }
        offerUntil = 0;
        t.log("help_open", "trigger=" + how);
        t.say("What do you need help with? Tap, turn the card or ✓", TableState.BannerKind.INFO);
    }

    /** The menu card turned while choosing a reason. */
    void turn(float angleDeg, long now) {
        helpPie = helpPie.turn(angleDeg, t.settings.invertRotation, HelpDesk.Reason.values().length, now);
        help = help.highlight(HelpDesk.Reason.values()[helpPie.highlight], now);
    }

    /** Swipe or arrow key while choosing. */
    void step(int step) {
        HelpDesk.Reason[] reasons = HelpDesk.Reason.values();
        help = help.highlight(reasons[Math.floorMod(help.reason.ordinal() + step, reasons.length)], t.now());
    }

    /** Tap on a reason, or ✓ / Enter on the highlighted one. */
    void choose(HelpDesk.Reason reason) {
        if (help.phase != HelpDesk.Phase.CHOOSING) {
            return;
        }
        help = help.choose(reason, t.now());
        send();
    }

    /** "Cancel request" on the table. */
    void cancel() {
        HelpDesk before = help;
        help = help.cancel(t.now());
        if (before.phase == HelpDesk.Phase.SENT) {
            listener.cancelled(helpIds);
            t.log("help_cancel", "id=" + helpIds + ";after_ms=" + (t.now() - before.sentAt));
            t.say("Request cancelled", TableState.BannerKind.INFO);
        } else if (before.phase == HelpDesk.Phase.CHOOSING) {
            t.log("help_cancel", "id=none;while=choosing");
            t.say("No problem", TableState.BannerKind.INFO);
        }
    }

    /** The waiter pressed "On my way". */
    void acknowledged(int id) {
        if (id != helpIds || help.phase != HelpDesk.Phase.SENT) {
            return;
        }
        help = help.acknowledge(t.now());
        t.log("help_ack", "id=" + id + ";ms=" + help.timeToAcknowledge() + ";reason=" + help.reason
                + ";trigger=" + help.trigger + ";alerts=" + help.alerts);
        t.say("A waiter is on the way", TableState.BannerKind.OK);
    }

    void tick(long now) {
        HelpDesk before = help;
        help = help.tick(now);
        if (before.phase == HelpDesk.Phase.CHOOSING && help.phase == HelpDesk.Phase.SENT) {
            send(); // nobody chose within 5 s: "Something else"
        } else if (help.phase == HelpDesk.Phase.SENT && help.alerts > before.alerts) {
            listener.escalated(helpIds, help.alerts);
            t.log("help_escalate", "id=" + helpIds + ";alerts=" + help.alerts);
            t.say("Still waiting — we've alerted the staff again", TableState.BannerKind.WARNING);
        }
    }

    /** A "Need help?" offer: shown, never acted on by itself; each kind at most every 2 minutes. */
    void offer(String kind, String text) {
        long now = t.now();
        if (help.active() || now - lastOffer.getOrDefault(kind, Long.MIN_VALUE / 2) < TableState.OFFER_REPEAT_MILLIS) {
            return;
        }
        lastOffer.put(kind, now);
        offerText = text;
        offerUntil = now + TableState.OFFER_MILLIS;
        t.log("help_offer", "kind=" + kind);
    }

    private void send() {
        helpIds++;
        Profile profile = t.profile;
        List<String> lines = new ArrayList<>();
        for (int marker : t.order.markers()) {
            Dish dish = t.menu.dish(marker);
            if (dish != null && t.order.quantity(marker) > 0) {
                lines.add(t.order.quantity(marker) + " x " + dish.nameEn);
            }
        }
        List<String> conflicts = t.order.conflicts(t.menu, profile.allergies).stream()
                .map(d -> d.nameEn + " (" + String.join(", ", d.conflictsWith(profile.allergies)) + ")")
                .collect(Collectors.toList());
        HelpRequest request = new HelpRequest(helpIds, TableState.TABLE_NUMBER, help.reason, help.trigger,
                profile.name, new ArrayList<>(profile.allergies), lines, conflicts, LocalTime.now());
        t.log("help_sent", "id=" + helpIds + ";reason=" + help.reason + ";trigger=" + help.trigger
                + ";conflicts=" + conflicts.size());
        t.say("Request sent — " + help.reason.label, TableState.BannerKind.OK);
        listener.sent(request);
    }
}
