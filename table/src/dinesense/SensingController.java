package dinesense;

import java.util.Map;
import java.util.function.Consumer;

/**
 * Face identification (with consent), expression signals and YOLO table context. Part of TableState: every
 * method runs while the TableState lock is held.
 */
final class SensingController {
    private final TableState t;
    private Boolean faceConsent;          // null = not asked yet
    String pendingFace;                   // face match waiting for consent
    private String rejectedFace = "";     // "not you" for this face, this session
    long notYouUntil;
    long lastSensedAt = Long.MIN_VALUE / 2;
    ExpressionMonitor expressions = ExpressionMonitor.START;
    Scene scene = Scene.EMPTY;
    private Consumer<String> toBrain = line -> { };
    private Consumer<String> waiterStatus = line -> { };

    SensingController(TableState t) {
        this.t = t;
    }

    void connect(Consumer<String> brain, Consumer<String> waiter) {
        toBrain = brain;
        waiterStatus = waiter;
    }

    /** FACE|Mona|0.62 from the brain. The first time, consent is asked before anything is used. */
    void faceSeen(String name, float confidence) {
        lastSensedAt = t.now();
        if (Boolean.FALSE.equals(faceConsent) || t.profileManual || name.equalsIgnoreCase(rejectedFace)
                || !t.people.exists(name) || name.equalsIgnoreCase(Profile.GUEST)) {
            return;
        }
        if (faceConsent == null) {
            pendingFace = name;
            return;
        }
        if (t.profileSource == TableState.Source.FACE && t.profile.name.equalsIgnoreCase(name)) {
            return;
        }
        t.setProfile(name);
        t.profileSource = TableState.Source.FACE;
        notYouUntil = t.now() + TableState.NOT_YOU_MILLIS;
        t.log("face_match", "name=" + name + ";confidence=" + String.format("%.2f", confidence));
        t.say("Welcome back, " + t.profile.name + " — not you? Tap Switch", TableState.BannerKind.OK);
    }

    /** The one-time consent card: Allow, or "Don't recognise me". */
    void faceConsent(boolean allow) {
        faceConsent = allow;
        String waiting = pendingFace;
        pendingFace = null;
        t.log("face_consent", "allow=" + allow);
        toBrain.accept("PRIVACY|face=" + (allow ? "on" : "off"));
        if (allow && waiting != null) {
            faceSeen(waiting, Float.NaN);
        } else if (!allow) {
            t.say("OK — the table will not recognise faces", TableState.BannerKind.INFO);
        }
    }

    /** "Not you? Switch": back to Guest in one step, and ignore this face for the rest of the visit. */
    void notYou() {
        if (t.profileSource != TableState.Source.FACE) {
            return;
        }
        rejectFace(t.profile.name);
        t.log("face_rejected", "name=" + t.profile.name);
        t.setProfile(Profile.GUEST);
        t.profileSource = TableState.Source.GUEST;
        notYouUntil = 0;
    }

    /** This face is ignored for the rest of the visit ("not you", "forget me"). */
    void rejectFace(String name) {
        rejectedFace = name;
    }

    /** EXPR|<label>|<confidence>: a smoothed reading from the brain. */
    void expression(String label) {
        long now = t.now();
        lastSensedAt = now;
        String before = expressions.label;
        expressions = expressions.reading(label, now);
        if (!label.equals(before)) {
            t.log("expression_signal", "label=" + label);
        }
        checkConfusion(now);
    }

    /** SEEN|person=2;cup=1 from YOLO. */
    void seen(Map<String, Integer> counts) {
        Scene before = scene;
        scene = scene.seen(counts);
        if (scene.partySize != before.partySize) {
            t.log("yolo_party", "size=" + scene.partySize);
        }
        if (scene.drinksServed && !before.drinksServed) {
            t.log("yolo_drinks_served", "");
        }
        if (scene.foodServed && !before.foodServed) {
            t.log("yolo_food_served", "");
            expressions = expressions.startSampling(t.now());
        }
        if (scene.phoneOnTable && !before.phoneOnTable) {
            t.log("yolo_phone", "");
            t.helper.offer("phone", "Paying by phone? Call the waiter — press HELP");
        }
        if (scene.party() != before.party() || scene.drinksServed != before.drinksServed
                || scene.foodServed != before.foodServed) {
            pushWaiterStatus();
        }
    }

    /** Food is on the table (waiter button, S key): start the 30-second expression sample. */
    void served() {
        scene = scene.served();
        expressions = expressions.startSampling(t.now());
        t.log("served", "by=staff");
        pushWaiterStatus();
    }

    /** P key: party size 1..6, then back to the camera's count. */
    void cycleParty() {
        int next = scene.manualParty >= TableState.MAX_MANUAL_PARTY ? 0 : scene.manualParty + 1;
        scene = scene.withManualParty(next);
        t.say(next == 0 ? "Party size from the camera" : "Party of " + next, TableState.BannerKind.INFO);
        pushWaiterStatus();
    }

    void orderSent() {
        scene = scene.orderSent();
    }

    void tick(long now) {
        String before = expressions.satisfaction;
        expressions = expressions.finishIfDue(now);
        if (!expressions.satisfaction.isEmpty() && before.isEmpty()) {
            t.log("expression_satisfaction", "signal=" + expressions.satisfaction);
            pushWaiterStatus();
        }
        checkConfusion(now);
    }

    private void checkConfusion(long now) {
        boolean browsing = t.pie.open || t.helper.help.phase == HelpDesk.Phase.NONE && t.order.markers().isEmpty();
        if (browsing && expressions.confused(now)) {
            expressions = expressions.confusionHandled();
            t.log("expression_confused", "label=" + expressions.label);
            t.helper.offer("confusion", "Need help? Press HELP or raise your hand");
        }
    }

    private void pushWaiterStatus() {
        StringBuilder line = new StringBuilder("Table " + TableState.TABLE_NUMBER);
        if (scene.party() > 0) {
            line.append("  ·  party of ").append(scene.party());
        }
        if (scene.drinksServed) {
            line.append("  ·  drinks served");
        }
        if (scene.foodServed) {
            line.append("  ·  food served");
        }
        if (!expressions.satisfaction.isEmpty()) {
            line.append("  ·  mood ").append(expressions.satisfaction);
        } else if (expressions.sampling()) {
            line.append("  ·  mood: sampling…");
        }
        waiterStatus.accept(line.toString());
    }
}
