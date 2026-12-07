package dinesense;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.stream.Collectors;

/**
 * Everything the table screen shows, and the rules that change it. TUIO, the Python socket and the keyboard all
 * call these methods from different threads, so every method is synchronized and painting uses an immutable View.
 *
 * One marker is the whole menu: turn it to pick a category in the pie, ✓ opens that category's dishes,
 * ✓ on a dish lets you turn the card to set how many, ✓ again confirms.
 */
public final class TableState {
    public static final long BANNER_MILLIS = 4000;
    public static final long TUIO_ALIVE_MILLIS = 2000; // reacTIVision sends frames continuously while running
    public static final int MIN_QUANTITY = 0;
    public static final int MAX_QUANTITY = 10;
    public static final int TABLE_NUMBER = 4;
    public static final long OFFER_MILLIS = 10_000;        // how long a "Need help?" offer stays
    public static final long OFFER_REPEAT_MILLIS = 120_000; // the same offer at most every 2 minutes
    public static final long BROWSING_OFFER_MILLIS = 45_000;
    public static final long NOT_YOU_MILLIS = 10_000;     // how long "not you? Switch" stays
    public static final long SENSING_MILLIS = 3000;       // camera-active icon after the last face/expression reading
    public static final int MAX_MANUAL_PARTY = 6;

    /** Where the current customer came from. Face beats Bluetooth beats Guest; keys beat everything. */
    public enum Source { GUEST, BLUETOOTH, FACE, KEY }

    public enum BannerKind { INFO, OK, WARNING }

    /** Immutable snapshot for painting. */
    public static final class View {
        public final Profile profile;
        public final boolean profileManual;
        public final Mode mode;
        public final boolean modeManual;
        public final String category;
        public final List<String> categories;
        public final Order order;
        public final boolean menuCardDown;
        public final String lastGesture;
        public final boolean brainConnected;
        public final boolean tuioAlive;
        public final boolean awaitingSendAnyway;
        public final String banner;
        public final BannerKind bannerKind;
        public final long bannerSince;
        public final long now;
        public final PieMenu pie;
        public final List<Dish> pieDishes; // dishes of the pie's category (favourites first); Back is the extra slice
        public final float dwell;
        public final long pieStepAt; // last quantity step, for the pulse
        public final boolean simulated;
        public final boolean showHelp;
        public final HelpDesk help;
        public final String offer; // "Need help?" text, or ""
        public final Sus sus;      // the SUS questionnaire on screen, or null
        public final int task;     // evaluation task number (0 = none running)
        public final Source source;
        public final boolean askFaceConsent; // show the one-time consent card
        public final boolean notYou;         // show "not you? Switch"
        public final boolean sensing;        // camera-active icon
        public final int party;
        public final Scene scene;
        public final String satisfaction;    // waiter-side signal, "" until sampled
        public final ProfileEditor editor;   // the diner's allergies & favourites panel, or null
        public final boolean visitChanges;   // the current customer has unsaved changes

        View(TableState s, long now) {
            this.now = now;
            profile = s.profile;
            profileManual = s.profileManual;
            mode = s.mode;
            modeManual = s.modeManual;
            categories = s.menu.categories();
            category = categories.isEmpty() ? "" : categories.get(s.currentCategoryIndex());
            order = s.order;
            menuCardDown = s.menuSession >= 0;
            lastGesture = s.lastGesture;
            brainConnected = s.brainConnected;
            tuioAlive = now - s.lastTuioFrame < TUIO_ALIVE_MILLIS;
            awaitingSendAnyway = s.awaitingSendAnyway;
            boolean showBanner = s.awaitingSendAnyway || now < s.bannerUntil;
            banner = showBanner ? s.banner : "";
            bannerKind = s.bannerKind;
            bannerSince = s.bannerSince;
            pie = s.pie;
            pieDishes = s.pie.open && s.pie.level != PieMenu.Level.CATEGORIES
                    ? s.menu.forPie(s.pie.category, s.profile) : List.of();
            dwell = s.settings.dwellSelect ? s.pie.dwellProgress(now) : 0f;
            pieStepAt = s.pieStepAt;
            simulated = s.simulated;
            showHelp = s.showHelp;
            help = s.help;
            offer = now < s.offerUntil && !s.help.active() && s.editor == null ? s.offerText : "";
            sus = s.sus;
            task = s.taskRunning ? s.task : 0;
            source = s.profileSource;
            askFaceConsent = s.pendingFace != null;
            notYou = s.profileSource == Source.FACE && now < s.notYouUntil;
            sensing = now - s.lastSensedAt < SENSING_MILLIS;
            party = s.scene.party();
            scene = s.scene;
            satisfaction = s.expressions.satisfaction;
            editor = s.editor;
            visitChanges = s.visit.containsKey(s.profile.name);
        }
    }

    public final Menu menu;
    private List<Profile> profiles;                       // saved customers (profiles.csv)
    private final Map<String, Profile> visit = new HashMap<>(); // this visit's unsaved changes, by name
    private ProfileEditor editor;                         // "My allergies & favourites" panel, or null
    private Spin editorSpin = Spin.START;
    private java.util.function.Consumer<List<Profile>> profileSaver = list -> { };
    public final Settings settings;
    private final LongSupplier clock;
    private final Consumer<SentOrder> waiter;
    private final Runnable onStep; // click sound

    private Profile profile = Profile.guest();
    private boolean profileManual;
    private Mode mode;
    private boolean modeManual;
    private int categoryIndex;
    private Order order = Order.EMPTY;
    private String lastGesture = "none yet";
    private boolean brainConnected;
    private long lastTuioFrame = Long.MIN_VALUE / 2;
    private boolean awaitingSendAnyway;
    private String banner = "";
    private BannerKind bannerKind = BannerKind.INFO;
    private long bannerUntil;
    private long bannerSince;
    private int ordersSent;
    private PieMenu pie = PieMenu.CLOSED;
    private long menuSession = -1;
    private long pieStepAt = Long.MIN_VALUE / 2;
    private boolean simulated;
    private boolean showHelp;
    private HelpDesk help = HelpDesk.IDLE;
    private PieMenu helpPie = PieMenu.CLOSED; // turning the menu card while choosing a reason
    private int helpIds;
    private HelpListener helpListener = HelpListener.NONE;
    private EventLog.Sink events = EventLog.NONE;
    private String offerText = "";
    private long offerUntil;
    private final Map<String, Long> lastOffer = new HashMap<>();
    private long pieOpenedAt;
    private long lastAddAt;
    private Sus sus;                      // null unless the questionnaire is on screen
    private Spin susSpin = Spin.START;    // turning the menu card answers it
    private java.util.function.Consumer<int[]> susResults = a -> { };
    private int task;
    private boolean taskRunning;
    private final Map<Integer, Integer> lastDirection = new HashMap<>(); // per dish, for quantity reversals
    private Source profileSource = Source.GUEST;
    private Boolean faceConsent;          // null = not asked yet
    private String pendingFace;           // face match waiting for consent
    private String rejectedFace = "";     // "not you" for this face, this session
    private long notYouUntil;
    private long lastSensedAt = Long.MIN_VALUE / 2;
    private ExpressionMonitor expressions = ExpressionMonitor.START;
    private Scene scene = Scene.EMPTY;
    private java.util.function.Consumer<String> toBrain = line -> { };
    private java.util.function.Consumer<String> waiterStatus = line -> { };

    public TableState(Menu menu, List<Profile> profiles, Mode startMode, LongSupplier clock,
                      Consumer<SentOrder> waiter) {
        this(menu, profiles, startMode, clock, waiter, Settings.DEFAULT, () -> { });
    }

    public TableState(Menu menu, List<Profile> profiles, Mode startMode, LongSupplier clock,
                      Consumer<SentOrder> waiter, Settings settings, Runnable onStep) {
        this.menu = menu;
        this.profiles = List.copyOf(profiles);
        this.mode = startMode;
        this.clock = clock;
        this.waiter = waiter;
        this.settings = settings;
        this.onStep = onStep;
    }

    public synchronized View view() {
        return new View(this, clock.getAsLong());
    }

    /** Set once at start-up: the waiter window and the session log. */
    public synchronized void connect(HelpListener listener, EventLog.Sink sink) {
        helpListener = listener;
        events = sink;
    }

    private void log(String event, String detail) {
        events.log(event, profile.name, detail);
    }

    // ---- the menu card (TUIO) ----

    /** A marker was put on the table: the menu card opens the pie; any other marker is ignored. */
    public synchronized void placeCard(long sessionId, int markerId, float x, float y, float angleDeg) {
        if (settings.isHelpMarker(markerId)) {
            requestHelp(HelpDesk.Trigger.CARD);
            return;
        }
        if (!settings.isMenuMarker(markerId)) {
            say("Marker " + markerId + " is not the menu card (menu card is " + settings.menuMarker + ")",
                    BannerKind.INFO);
            return;
        }
        if (menuSession >= 0) {
            say("One menu card at a time", BannerKind.INFO);
            return;
        }
        menuSession = sessionId;
        pie = PieMenu.openAt(currentCategoryIndex(), clock.getAsLong());
        pieOpenedAt = clock.getAsLong();
        say("Menu open: turn the card to a category, ✓ to choose", BannerKind.INFO);
    }

    /** The menu card moved or turned: moves the pie highlight, or the quantity in quantity mode. */
    public synchronized void moveCard(long sessionId, float x, float y, float angleDeg) {
        if (sessionId != menuSession) {
            return;
        }
        long now = clock.getAsLong();
        if (editor != null) { // the card moves through the allergens
            editorSpin = editorSpin.turnTo(angleDeg, settings.invertRotation);
            if (editorSpin.steps != 0) {
                editor = editor.step(editorSpin.steps);
            }
            pie = pie.turn(angleDeg, settings.invertRotation, pieSlices(), now).withoutMovement(pie);
            return;
        }
        if (sus != null) { // the card answers the questionnaire: every 30 degrees one step on the 1-5 scale
            susSpin = susSpin.turnTo(angleDeg, settings.invertRotation);
            if (susSpin.steps != 0) {
                sus = sus.step(susSpin.steps, now);
            }
            pie = pie.turn(angleDeg, settings.invertRotation, pieSlices(), now).withoutMovement(pie);
            return;
        }
        if (help.phase == HelpDesk.Phase.CHOOSING) { // the card picks the reason instead
            helpPie = helpPie.turn(angleDeg, settings.invertRotation, HelpDesk.Reason.values().length, now);
            help = help.highlight(HelpDesk.Reason.values()[helpPie.highlight], now);
            pie = pie.turn(angleDeg, settings.invertRotation, pieSlices(), now).withoutMovement(pie);
            return;
        }
        pie = pie.turn(angleDeg, settings.invertRotation, pieSlices(), now);
        if (pie.level == PieMenu.Level.CATEGORIES) {
            categoryIndex = pie.highlight; // the menu panel follows the pie
        } else if (pie.level == PieMenu.Level.QUANTITY && pie.spin.steps != 0) {
            pieStepAt = now;
            changeQuantity(menu.dish(pie.dishMarker), pie.spin.steps);
        }
    }

    /** Lifting the menu card closes the pie. The order is kept. */
    public synchronized void liftCard(long sessionId) {
        if (sessionId != menuSession) {
            return;
        }
        menuSession = -1;
        leaveQuantity();
        pie = PieMenu.CLOSED;
        say("Menu closed. ✓ sends the order", BannerKind.INFO);
    }

    /** Adds steps to a dish's quantity, kept within 0..10. */
    public synchronized void changeQuantity(Dish dish, int steps) {
        int before = order.quantity(dish.markerId);
        int after = Spin.clamp(before, steps, MIN_QUANTITY, MAX_QUANTITY);
        order = order.withQuantity(dish.markerId, after);
        if (after != before) {
            onStep.run();
            awaitingSendAnyway = false;
            log("quantity", "dish=" + dish.markerId + ";from=" + before + ";to=" + after);
            int direction = Integer.signum(after - before);
            Integer previous = lastDirection.put(dish.markerId, direction);
            if (previous != null && previous != direction) {
                log("correction", "type=reversal;dish=" + dish.markerId);
            }
            if (after > before) {
                lastAddAt = clock.getAsLong();
            }
            if (after > 0 && !dish.conflictsWith(profile.allergies).isEmpty()) {
                offer("allergy", "Need help? Ask a waiter about " + dish.nameEn + " — press HELP or raise your hand");
            }
            say(after == 0 ? dish.nameEn + ": none (turn clockwise to add)" : after + " × " + dish.nameEn,
                    BannerKind.INFO);
        } else {
            say(dish.nameEn + ": " + (after == MAX_QUANTITY ? "maximum is " + MAX_QUANTITY : "already 0"),
                    BannerKind.INFO);
        }
    }

    /** Called ~30 times a second by the screen timer: dwell selection, when switched on in config.properties. */
    public synchronized void tick() {
        long now = clock.getAsLong();
        if (settings.dwellSelect && help.phase != HelpDesk.Phase.CHOOSING && pie.dwellDone(now)) {
            pieSelect();
        }
        tickHelp(now);
        tickSensing(now);
        if (pie.open && now - Math.max(pieOpenedAt, lastAddAt) > BROWSING_OFFER_MILLIS) {
            offer("browsing", "Need help choosing? Press HELP or raise your hand");
        }
    }

    public synchronized void tuioFrame() {
        lastTuioFrame = clock.getAsLong();
    }

    // ---- gestures from Python ----

    public synchronized void gesture(String name, float score) {
        lastGesture = String.format("%s (%.2f)", name, score);
        log("gesture", "name=" + name + ";score=" + String.format("%.2f", score));
        if (editor != null) {
            if (name.equals("check")) {
                editorSelect();
            } else if (name.equals("cross")) {
                editorCancel();
            } else if (name.startsWith("swipe")) {
                editorStep(name.equals("swipe_right") ? 1 : -1);
            }
            return;
        }
        if (sus != null) {
            if (name.equals("check")) {
                susNext();
            } else if (name.startsWith("swipe")) {
                susStep(name.equals("swipe_right") ? 1 : -1);
            }
            return;
        }
        switch (name) {
            case "swipe_left":
                moveCategory(-1);
                break;
            case "swipe_right":
                moveCategory(1);
                break;
            case "check":
                confirm();
                break;
            case "cross":
                cancel();
                break;
            default:
                say("Unknown gesture " + name, BannerKind.WARNING);
        }
    }

    /** Swipe or arrow key: next/previous slice when the pie is open, otherwise next/previous category. */
    public synchronized void moveCategory(int step) {
        if (help.phase == HelpDesk.Phase.CHOOSING) {
            HelpDesk.Reason[] reasons = HelpDesk.Reason.values();
            help = help.highlight(reasons[Math.floorMod(help.reason.ordinal() + step, reasons.length)],
                    clock.getAsLong());
            return;
        }
        if (pie.open) {
            pieStep(step);
            return;
        }
        List<String> categories = menu.categories();
        if (categories.isEmpty()) {
            return;
        }
        categoryIndex = Math.floorMod(categoryIndex + step, categories.size());
        say(categories.get(categoryIndex), BannerKind.INFO);
    }

    /** ✓ gesture or Enter: choose in the pie; with the menu card lifted, send the order. */
    public synchronized void confirm() {
        if (help.phase == HelpDesk.Phase.CHOOSING) {
            chooseHelpReason(help.reason);
            return;
        }
        if (pie.open) {
            pieSelect();
            return;
        }
        if (!order.hasItems()) {
            awaitingSendAnyway = false;
            say("The order is empty. Put the menu card on the table to choose dishes.", BannerKind.WARNING);
            return;
        }
        List<Dish> conflicts = order.conflicts(menu, profile.allergies);
        if (!conflicts.isEmpty() && !awaitingSendAnyway) {
            awaitingSendAnyway = true;
            log("allergy_warning", "dishes=" + conflicts.size());
            say(profile.name + " is allergic to " + allergyText(conflicts) + ". Send anyway?  ✓ / Enter = send,  ✗ / Esc = no",
                    BannerKind.WARNING);
            return;
        }
        awaitingSendAnyway = false;
        send(conflicts);
    }

    /** ✗ gesture or Esc: answer "no" to Send anyway, otherwise remove the last dish changed. */
    public synchronized void cancel() {
        if (help.phase == HelpDesk.Phase.CHOOSING) {
            cancelHelp();
            return;
        }
        if (awaitingSendAnyway) {
            awaitingSendAnyway = false;
            log("allergy_warning_heeded", "");
            say("Not sent. Change the order or send again.", BannerKind.INFO);
            return;
        }
        Dish dish = menu.dish(order.lastTouched);
        if (dish == null) {
            say("Nothing to cancel", BannerKind.INFO);
            return;
        }
        order = order.without(dish.markerId);
        log("correction", "type=removed;dish=" + dish.markerId);
        if (pie.level == PieMenu.Level.QUANTITY && pie.dishMarker == dish.markerId) {
            pie = pie.toDishes(pie.category, dishIndex(dish.markerId), pieSlices(), clock.getAsLong());
        }
        say(dish.nameEn + " removed", BannerKind.INFO);
    }

    // ---- context: profile and mode ----

    /** Bluetooth result from Python. Ignored while a profile was picked by hand (keys 1-3). */
    public synchronized void brainProfile(String name) {
        if (!profileManual && profileSource != Source.FACE) {
            setProfile(name);
            profileSource = profile.name.equals(Profile.GUEST) ? Source.GUEST : Source.BLUETOOTH;
        }
    }

    public synchronized void pickProfile(int index) {
        if (index >= 0 && index < profiles.size()) {
            profileManual = true;
            setProfile(profiles.get(index).name);
            profileSource = Source.KEY;
        }
    }

    public synchronized void autoProfile() {
        profileManual = false;
        profileSource = profile.name.equals(Profile.GUEST) ? Source.GUEST : Source.BLUETOOTH;
        say("Customer from Bluetooth again", BannerKind.INFO);
    }

    /** T key: breakfast / dinner. All categories stay in the pie; only which dishes can be ordered changes. */
    public synchronized void toggleMode() {
        mode = mode.other();
        modeManual = true;
        say(mode.label + " time", BannerKind.INFO);
    }

    /** Keyboard simulator instead of reacTIVision (--sim): shown in the status bar. */
    public synchronized void setSimulated(boolean on) {
        simulated = on;
        showHelp = on; // first-time users of the simulator see the keys straight away
    }

    public synchronized void toggleHelp() {
        showHelp = !showHelp;
    }

    /** Backspace: back one level in the pie, otherwise the previous category (like swiping left). */
    public synchronized void back() {
        if (pie.open) {
            pieBack();
        } else {
            moveCategory(-1);
        }
    }

    public synchronized void setBrainConnected(boolean connected) {
        brainConnected = connected;
    }

    // ---- call for assistance ----

    /** HELP button, HELP card, raised hand, H key or an accepted offer. A second call while waiting does nothing. */
    public synchronized void requestHelp(HelpDesk.Trigger how) {
        long now = clock.getAsLong();
        if (help.phase == HelpDesk.Phase.SENT) {
            say("Your request is already with the staff", BannerKind.INFO);
            return;
        }
        if (help.active()) {
            return;
        }
        help = help.open(how, now);
        helpPie = PieMenu.openAt(HelpDesk.Reason.OTHER.ordinal(), now);
        if (menuSession >= 0 && !Float.isNaN(pie.lastAngle)) {
            helpPie = helpPie.turn(pie.lastAngle, settings.invertRotation, HelpDesk.Reason.values().length, now);
        }
        offerUntil = 0;
        log("help_open", "trigger=" + how);
        say("What do you need help with? Tap, turn the card or ✓", BannerKind.INFO);
    }

    /** Tap on a reason, or ✓ / Enter on the highlighted one. */
    public synchronized void chooseHelpReason(HelpDesk.Reason reason) {
        if (help.phase != HelpDesk.Phase.CHOOSING) {
            return;
        }
        help = help.choose(reason, clock.getAsLong());
        sendHelp();
    }

    /** "Cancel request" on the table. */
    public synchronized void cancelHelp() {
        HelpDesk before = help;
        help = help.cancel(clock.getAsLong());
        if (before.phase == HelpDesk.Phase.SENT) {
            helpListener.cancelled(helpIds);
            log("help_cancel", "id=" + helpIds + ";after_ms=" + (clock.getAsLong() - before.sentAt));
            say("Request cancelled", BannerKind.INFO);
        } else if (before.phase == HelpDesk.Phase.CHOOSING) {
            log("help_cancel", "id=none;while=choosing");
            say("No problem", BannerKind.INFO);
        }
    }

    /** The waiter pressed "On my way". */
    public synchronized void helpAcknowledged(int id) {
        if (id != helpIds || help.phase != HelpDesk.Phase.SENT) {
            return;
        }
        help = help.acknowledge(clock.getAsLong());
        log("help_ack", "id=" + id + ";ms=" + help.timeToAcknowledge() + ";reason=" + help.reason
                + ";trigger=" + help.trigger + ";alerts=" + help.alerts);
        say("A waiter is on the way", BannerKind.OK);
    }

    /** Python saw sustained confusion (Task 3): offer help, never call on its own. */
    public synchronized void confusion() {
        offer("confusion", "Need help? Press HELP or raise your hand");
    }

    private void tickHelp(long now) {
        HelpDesk before = help;
        help = help.tick(now);
        if (before.phase == HelpDesk.Phase.CHOOSING && help.phase == HelpDesk.Phase.SENT) {
            sendHelp(); // nobody chose within 5 s: "Something else"
        } else if (help.phase == HelpDesk.Phase.SENT && help.alerts > before.alerts) {
            helpListener.escalated(helpIds, help.alerts);
            log("help_escalate", "id=" + helpIds + ";alerts=" + help.alerts);
            say("Still waiting — we've alerted the staff again", BannerKind.WARNING);
        }
    }

    private void sendHelp() {
        helpIds++;
        List<String> lines = new ArrayList<>();
        for (int marker : order.markers()) {
            Dish dish = menu.dish(marker);
            if (dish != null && order.quantity(marker) > 0) {
                lines.add(order.quantity(marker) + " x " + dish.nameEn);
            }
        }
        List<String> conflicts = order.conflicts(menu, profile.allergies).stream()
                .map(d -> d.nameEn + " (" + String.join(", ", d.conflictsWith(profile.allergies)) + ")")
                .collect(Collectors.toList());
        HelpRequest request = new HelpRequest(helpIds, TABLE_NUMBER, help.reason, help.trigger, profile.name,
                new ArrayList<>(profile.allergies), lines, conflicts, LocalTime.now());
        log("help_sent", "id=" + helpIds + ";reason=" + help.reason + ";trigger=" + help.trigger
                + ";conflicts=" + conflicts.size());
        say("Request sent — " + help.reason.label, BannerKind.OK);
        helpListener.sent(request);
    }

    /** A "Need help?" offer: shown, never acted on by itself; each kind at most every 2 minutes. */
    private void offer(String kind, String text) {
        long now = clock.getAsLong();
        if (help.active() || now - lastOffer.getOrDefault(kind, Long.MIN_VALUE / 2) < OFFER_REPEAT_MILLIS) {
            return;
        }
        lastOffer.put(kind, now);
        offerText = text;
        offerUntil = now + OFFER_MILLIS;
        log("help_offer", "kind=" + kind);
    }

    // ---- sensing: face identification, expressions, objects (Phase 2) ----

    /** Set once at start-up: lines back to the Python brain, and the waiter's table-status line. */
    public synchronized void connectSensing(java.util.function.Consumer<String> brain,
                                            java.util.function.Consumer<String> waiter) {
        toBrain = brain;
        waiterStatus = waiter;
    }

    /** FACE|Mona|0.62 from the brain. The first time, consent is asked before anything is used. */
    public synchronized void faceSeen(String name, float confidence) {
        lastSensedAt = clock.getAsLong();
        if (Boolean.FALSE.equals(faceConsent) || profileManual || name.equalsIgnoreCase(rejectedFace)
                || profiles.stream().noneMatch(p -> p.name.equalsIgnoreCase(name))
                || name.equalsIgnoreCase(Profile.GUEST)) {
            return;
        }
        if (faceConsent == null) {
            pendingFace = name;
            return;
        }
        if (profileSource == Source.FACE && profile.name.equalsIgnoreCase(name)) {
            return;
        }
        setProfile(name);
        profileSource = Source.FACE;
        notYouUntil = clock.getAsLong() + NOT_YOU_MILLIS;
        log("face_match", "name=" + name + ";confidence=" + String.format("%.2f", confidence));
        say("Welcome back, " + profile.name + " — not you? Tap Switch", BannerKind.OK);
    }

    /** The one-time consent card: Allow, or "Don't recognise me". */
    public synchronized void faceConsent(boolean allow) {
        faceConsent = allow;
        String waiting = pendingFace;
        pendingFace = null;
        log("face_consent", "allow=" + allow);
        toBrain.accept("PRIVACY|face=" + (allow ? "on" : "off"));
        if (allow && waiting != null) {
            faceSeen(waiting, Float.NaN);
        } else if (!allow) {
            say("OK — the table will not recognise faces", BannerKind.INFO);
        }
    }

    /** "Not you? Switch": back to Guest in one step, and ignore this face for the rest of the visit. */
    public synchronized void notYou() {
        if (profileSource != Source.FACE) {
            return;
        }
        rejectedFace = profile.name;
        log("face_rejected", "name=" + profile.name);
        setProfile(Profile.GUEST);
        profileSource = Source.GUEST;
        notYouUntil = 0;
    }

    /** EXPR|<label>|<confidence>: a smoothed reading from the brain. */
    public synchronized void expression(String label) {
        long now = clock.getAsLong();
        lastSensedAt = now;
        String before = expressions.label;
        expressions = expressions.reading(label, now);
        if (!label.equals(before)) {
            log("expression_signal", "label=" + label);
        }
        checkConfusion(now);
    }

    /** SEEN|person=2;cup=1 from YOLO. */
    public synchronized void seen(Map<String, Integer> counts) {
        Scene before = scene;
        scene = scene.seen(counts);
        if (scene.partySize != before.partySize) {
            log("yolo_party", "size=" + scene.partySize);
        }
        if (scene.drinksServed && !before.drinksServed) {
            log("yolo_drinks_served", "");
        }
        if (scene.foodServed && !before.foodServed) {
            log("yolo_food_served", "");
            expressions = expressions.startSampling(clock.getAsLong());
        }
        if (scene.phoneOnTable && !before.phoneOnTable) {
            log("yolo_phone", "");
            offer("phone", "Paying by phone? Call the waiter — press HELP");
        }
        if (scene.party() != before.party() || scene.drinksServed != before.drinksServed
                || scene.foodServed != before.foodServed) {
            pushWaiterStatus();
        }
    }

    /** Food is on the table (waiter button, S key): start the 30-second expression sample. */
    public synchronized void served() {
        scene = scene.served();
        expressions = expressions.startSampling(clock.getAsLong());
        log("served", "by=staff");
        pushWaiterStatus();
    }

    /** P key: party size 1..6, then back to the camera's count. */
    public synchronized void cycleParty() {
        int next = scene.manualParty >= MAX_MANUAL_PARTY ? 0 : scene.manualParty + 1;
        scene = scene.withManualParty(next);
        say(next == 0 ? "Party size from the camera" : "Party of " + next, BannerKind.INFO);
        pushWaiterStatus();
    }

    private void tickSensing(long now) {
        String before = expressions.satisfaction;
        expressions = expressions.finishIfDue(now);
        if (!expressions.satisfaction.isEmpty() && before.isEmpty()) {
            log("expression_satisfaction", "signal=" + expressions.satisfaction);
            pushWaiterStatus();
        }
        checkConfusion(now);
    }

    private void checkConfusion(long now) {
        boolean browsing = pie.open || help.phase == HelpDesk.Phase.NONE && order.markers().isEmpty();
        if (browsing && expressions.confused(now)) {
            expressions = expressions.confusionHandled();
            log("expression_confused", "label=" + expressions.label);
            offer("confusion", "Need help? Press HELP or raise your hand");
        }
    }

    private void pushWaiterStatus() {
        StringBuilder line = new StringBuilder("Table " + TABLE_NUMBER);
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

    // ---- CRUD by context: the recognised diner edits their own record; staff edit all ----

    public synchronized List<Profile> profiles() {
        return List.copyOf(profiles);
    }

    /** Where saved profiles go (profiles.csv). Set once at start-up. */
    public synchronized void connectProfiles(java.util.function.Consumer<List<Profile>> saver) {
        profileSaver = saver;
    }

    /** ☆ on the highlighted dish in the dish pie (tap or V): add or remove a favourite for this visit. */
    public synchronized void toggleFavourite() {
        if (!pie.open || pie.level != PieMenu.Level.DISHES) {
            say("Turn to a dish in the menu first, then ☆", BannerKind.INFO);
            return;
        }
        List<Dish> dishes = menu.forPie(pie.category, profile);
        if (pie.highlight >= dishes.size()) {
            return;
        }
        Dish dish = dishes.get(pie.highlight);
        boolean add = !profile.isFavourite(dish);
        changeVisitProfile(profile.withFavourite(dish.markerId, add));
        pie = pie.toDishes(pie.category, dishIndex(dish.markerId), pieSlices(), clock.getAsLong());
        log("crud_favourite", "dish=" + dish.markerId + ";add=" + add);
        say((add ? "★ " + dish.nameEn + " added to" : dish.nameEn + " removed from") + " your favourites"
                + (profile.isGuest() ? " for this visit" : " — ✎ My allergies & favourites to save"), BannerKind.OK);
    }

    /** "My allergies & favourites" (tap or M). */
    public synchronized void openProfileEditor() {
        editor = ProfileEditor.open(profile, ProfileBook.allergens(menu), clock.getAsLong());
        editorSpin = menuSession >= 0 && !Float.isNaN(pie.lastAngle) ? Spin.START.turnTo(pie.lastAngle, false)
                : Spin.START;
        log("crud_open", "");
    }

    public synchronized void editorToggle(String allergen) {
        if (editor != null) {
            editor = editor.toggle(allergen);
        }
    }

    public synchronized void editorRemoveFavourite(int dish) {
        if (editor != null) {
            editor = editor.removeFavourite(dish);
        }
    }

    public synchronized void editorStep(int delta) {
        if (editor != null) {
            editor = editor.step(delta);
        }
    }

    /** ✓ in the panel: toggle the highlighted allergen, or on Done keep the changes for this visit. */
    public synchronized void editorSelect() {
        if (editor == null) {
            return;
        }
        if (editor.onDone()) {
            editorFinish(false);
        } else {
            editor = editor.toggleHighlighted();
        }
    }

    /**
     * Apply the panel. save=true writes the customer's record (consent given on the panel); Guests and
     * save=false keep the changes for this visit only.
     */
    public synchronized void editorFinish(boolean save) {
        if (editor == null) {
            return;
        }
        Profile edited = editor.draft;
        editor = null;
        changeVisitProfile(edited);
        boolean persist = save && !edited.isGuest();
        if (persist) {
            profiles = ProfileBook.upsert(profiles, new Profile(edited.name, deviceOf(edited.name), edited.allergies,
                    edited.favourites));
            visit.remove(edited.name);
            profileSaver.accept(List.copyOf(profiles));
        }
        log("crud_update", "saved=" + persist + ";allergies=" + String.join("/", edited.allergies)
                + ";favourites=" + edited.favourites.size());
        say(persist ? "Saved — we'll remember this next time" : "Changed for this visit", BannerKind.OK);
    }

    public synchronized void editorCancel() {
        editor = null;
        say("No changes", BannerKind.INFO);
    }

    /** "Forget me": the first press asks, the second deletes the saved record and switches to Guest. */
    public synchronized void forgetMe() {
        if (editor == null || profile.isGuest()) {
            return;
        }
        if (!editor.confirmForget) {
            editor = editor.armForget();
            return;
        }
        String name = profile.name;
        profiles = ProfileBook.remove(profiles, name);
        visit.remove(name);
        editor = null;
        rejectedFace = name;
        profileSaver.accept(List.copyOf(profiles));
        log("crud_delete", "name=" + name);
        setProfile(Profile.GUEST);
        profileSource = Source.GUEST;
        profileManual = false;
        say("Your saved details are deleted. Ask staff to delete your face photos too.", BannerKind.OK);
    }

    /** Staff "Profiles" tab: replace the whole list. Returns the problems; nothing changes unless it is empty. */
    public synchronized List<String> replaceProfiles(List<Profile> next) {
        List<String> problems = ProfileBook.problems(next, menu);
        if (!problems.isEmpty()) {
            return problems;
        }
        profiles = List.copyOf(next);
        profileSaver.accept(profiles);
        log("crud_staff", "profiles=" + profiles.size());
        String current = profile.name;
        visit.remove(current);
        boolean stillThere = profiles.stream().anyMatch(p -> p.name.equalsIgnoreCase(current));
        profile = Profile.guest(); // reload the current customer from the new list
        setProfile(stillThere ? current : Profile.GUEST);
        if (!stillThere) {
            profileSource = Source.GUEST;
        }
        return problems;
    }

    public synchronized boolean editorOpen() {
        return editor != null;
    }

    private void changeVisitProfile(Profile changed) {
        profile = changed;
        visit.put(changed.name, changed);
        awaitingSendAnyway = false;
    }

    private String deviceOf(String name) {
        return profiles.stream().filter(p -> p.name.equalsIgnoreCase(name)).map(p -> p.device).findFirst().orElse("");
    }

    // ---- evaluation: tasks and the SUS questionnaire (Lecture 8) ----

    /** Where finished questionnaires go (logs/sus.csv). Set once at start-up. */
    public synchronized void connectSus(java.util.function.Consumer<int[]> results) {
        susResults = results;
    }

    /** [ key: the evaluator starts the next study task. */
    public synchronized void startTask() {
        if (taskRunning) {
            endTask();
        }
        task++;
        taskRunning = true;
        log("task_start", "task=" + task);
        say("Task " + task + " started", BannerKind.INFO);
    }

    /** ] key: the evaluator ends the current task. */
    public synchronized void endTask() {
        if (!taskRunning) {
            return;
        }
        taskRunning = false;
        log("task_end", "task=" + task);
        say("Task " + task + " finished", BannerKind.INFO);
    }

    /** Q key: show the end-of-session SUS questionnaire. */
    public synchronized void startSus() {
        sus = Sus.start(clock.getAsLong());
        susSpin = menuSession >= 0 && !Float.isNaN(pie.lastAngle) ? Spin.START.turnTo(pie.lastAngle, false) : Spin.START;
        log("sus_start", "");
    }

    public synchronized boolean susActive() {
        return sus != null;
    }

    /** Tap on a value, number keys 1-5. */
    public synchronized void susChoose(int value) {
        if (sus != null) {
            sus = sus.choose(value, clock.getAsLong());
        }
    }

    /** Swipe / arrow keys. */
    public synchronized void susStep(int delta) {
        if (sus != null) {
            sus = sus.step(delta, clock.getAsLong());
        }
    }

    /** ✓ / Enter: confirm this answer; after the 10th, save and close. */
    public synchronized void susNext() {
        if (sus == null) {
            return;
        }
        sus = sus.next(clock.getAsLong());
        if (sus.finished()) {
            int[] answers = sus.answers();
            double score = Sus.score(answers);
            log("sus_done", "score=" + score);
            susResults.accept(answers);
            sus = null;
            say(String.format("Thank you! SUS score %.1f", score), BannerKind.OK);
        }
    }

    /** Backspace: previous statement. */
    public synchronized void susPrevious() {
        if (sus != null) {
            sus = sus.previous(clock.getAsLong());
        }
    }

    // ---- pie menu ----

    /** Back one level: quantity -> dishes -> categories. Backspace, or the Back slice. */
    public synchronized void pieBack() {
        long now = clock.getAsLong();
        if (!pie.open) {
            return;
        }
        if (pie.level == PieMenu.Level.QUANTITY) {
            leaveQuantity();
            pie = pie.toDishes(pie.category, dishIndex(pie.dishMarker), pieSlices(), now);
        } else if (pie.level == PieMenu.Level.DISHES) {
            pie = pie.toCategories(currentCategoryIndex(), menu.categories().size(), now);
            say("Categories", BannerKind.INFO);
        } else {
            say("Lift the menu card to close the menu", BannerKind.INFO);
        }
    }

    /** ✓, Enter or dwell: open the highlighted category, start a dish's quantity, or finish the quantity. */
    public synchronized void pieSelect() {
        long now = clock.getAsLong();
        if (!pie.open) {
            return;
        }
        if (pie.level == PieMenu.Level.CATEGORIES) {
            List<String> categories = menu.categories();
            if (categories.isEmpty()) {
                return;
            }
            categoryIndex = pie.highlight;
            String category = categories.get(pie.highlight);
            pie = pie.toDishes(category, 0, menu.forPie(category, profile).size() + 1, now);
            say(category + ": turn to a dish, ✓ to choose", BannerKind.INFO);
            return;
        }
        if (pie.level == PieMenu.Level.QUANTITY) {
            Dish dish = menu.dish(pie.dishMarker);
            int quantity = order.quantity(dish.markerId);
            leaveQuantity();
            pie = pie.toDishes(pie.category, dishIndex(pie.dishMarker), pieSlices(), now);
            say(quantity == 0 ? dish.nameEn + " not added" : quantity + " × " + dish.nameEn, BannerKind.OK);
            return;
        }
        List<Dish> dishes = menu.forPie(pie.category, profile);
        if (pie.highlight >= dishes.size()) { // the Back slice
            pieBack();
            return;
        }
        Dish dish = dishes.get(pie.highlight);
        if (!dish.isServedIn(mode)) {
            say(dish.nameEn + " is served at " + dish.served + " only", BannerKind.WARNING);
            return;
        }
        if (!order.contains(dish.markerId)) {
            order = order.withQuantity(dish.markerId, 0);
        }
        pie = pie.toQuantity(dish.markerId, now);
        say(dish.nameEn + ": turn the card to set how many, ✓ when done", BannerKind.INFO);
    }

    /** Swipes and arrow keys move one slice; in quantity mode they go back to the dishes. */
    private void pieStep(int step) {
        if (pie.level == PieMenu.Level.QUANTITY) {
            pieBack();
            return;
        }
        pie = pie.step(step, pieSlices(), clock.getAsLong());
        if (pie.level == PieMenu.Level.CATEGORIES) {
            categoryIndex = pie.highlight;
        }
    }

    /** Leaving a dish's quantity: a dish left at 0 is not part of the order. */
    private void leaveQuantity() {
        if (pie.level == PieMenu.Level.QUANTITY && order.contains(pie.dishMarker)
                && order.quantity(pie.dishMarker) == 0) {
            order = order.without(pie.dishMarker);
        }
    }

    private int pieSlices() {
        if (pie.level == PieMenu.Level.CATEGORIES) {
            return menu.categories().size();
        }
        return menu.forPie(pie.category, profile).size() + 1; // + Back
    }

    private int dishIndex(int marker) {
        List<Dish> dishes = menu.forPie(pie.category, profile);
        for (int i = 0; i < dishes.size(); i++) {
            if (dishes.get(i).markerId == marker) {
                return i;
            }
        }
        return 0;
    }

    private int currentCategoryIndex() {
        int n = menu.categories().size();
        return n == 0 ? 0 : Math.floorMod(categoryIndex, n);
    }

    // ---- helpers ----

    private void setProfile(String name) {
        Profile stored = profiles.stream().filter(p -> p.name.equalsIgnoreCase(name)).findFirst()
                .orElse(Profile.guest());
        Profile next = visit.getOrDefault(stored.name, stored); // keep this visit's changes
        if (next.name.equals(profile.name)) {
            return;
        }
        profile = next;
        awaitingSendAnyway = false;
        if (pie.open && pie.level == PieMenu.Level.DISHES) { // favourites order changes with the customer
            pie = pie.toDishes(pie.category, 0, pieSlices(), clock.getAsLong());
        }
        say(next.name.equals(Profile.GUEST) ? "Welcome!" : "Welcome back, " + next.name + "!", BannerKind.OK);
    }

    private void send(List<Dish> conflicts) {
        List<String> lines = new ArrayList<>();
        for (int marker : order.markers()) {
            Dish dish = menu.dish(marker);
            int quantity = order.quantity(marker);
            if (dish != null && quantity > 0) {
                lines.add(quantity + " x " + dish.nameEn + "  " + dish.price * quantity + " EGP");
            }
        }
        List<String> notes = conflicts.stream()
                .map(d -> d.nameEn + ": contains " + String.join(", ", d.conflictsWith(profile.allergies)))
                .collect(Collectors.toList());
        ordersSent++;
        SentOrder sent = new SentOrder(ordersSent, profile.name, LocalTime.now(), lines, notes, order.total(menu));
        if (!conflicts.isEmpty()) {
            log("allergy_override", "dishes=" + conflicts.size());
        }
        log("order_sent", "id=" + ordersSent + ";lines=" + lines.size() + ";total=" + sent.total
                + ";allergy_overridden=" + !conflicts.isEmpty());
        order = Order.EMPTY;
        scene = scene.orderSent();
        say("Order sent to the waiter", BannerKind.OK);
        waiter.accept(sent);
    }

    private String allergyText(List<Dish> conflicts) {
        return conflicts.stream()
                .map(d -> String.join("/", d.conflictsWith(profile.allergies)) + " (" + d.nameEn + ")")
                .collect(Collectors.joining(", "));
    }

    private void say(String text, BannerKind kind) {
        banner = text;
        bannerKind = kind;
        bannerSince = clock.getAsLong();
        bannerUntil = bannerSince + BANNER_MILLIS;
    }
}
