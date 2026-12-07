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
 * call these methods from different threads, so every public method is synchronized and painting uses an
 * immutable View.
 *
 * One marker is the whole menu: turn it to pick a category in the pie, ✓ opens that category's dishes,
 * ✓ on a dish lets you turn the card to set how many, ✓ again confirms.
 *
 * The shared core (customer, menu card, pie, order, banner) lives here. Feature areas live in package-private
 * controllers that run under this object's lock: {@link HelpController} (call for assistance),
 * {@link SensingController} (face ID, expressions, YOLO), {@link PeopleController} (customer CRUD) and
 * {@link StudyController} (tasks, SUS).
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
            help = s.helper.help;
            offer = s.helper.offerShown(now, s.people.editor != null);
            sus = s.study.sus;
            task = s.study.taskRunning ? s.study.task : 0;
            source = s.profileSource;
            askFaceConsent = s.sensing.pendingFace != null;
            notYou = s.profileSource == Source.FACE && now < s.sensing.notYouUntil;
            sensing = now - s.sensing.lastSensedAt < SENSING_MILLIS;
            party = s.sensing.scene.party();
            scene = s.sensing.scene;
            satisfaction = s.sensing.expressions.satisfaction;
            editor = s.people.editor;
            visitChanges = s.people.visitChanges(s.profile.name);
        }
    }

    public final Menu menu;
    public final Settings settings;
    private final LongSupplier clock;
    private final Consumer<SentOrder> waiter;
    private final Runnable onStep; // click sound
    final HelpController helper = new HelpController(this);
    final SensingController sensing = new SensingController(this);
    final StudyController study = new StudyController(this);
    final PeopleController people;
    private EventLog.Sink events = EventLog.NONE;

    // the shared core; the controllers read and change these under this object's lock
    Profile profile = Profile.guest();
    boolean profileManual;
    Source profileSource = Source.GUEST;
    private Mode mode;
    private boolean modeManual;
    private int categoryIndex;
    Order order = Order.EMPTY;
    private String lastGesture = "none yet";
    private boolean brainConnected;
    private long lastTuioFrame = Long.MIN_VALUE / 2;
    boolean awaitingSendAnyway;
    private String banner = "";
    private BannerKind bannerKind = BannerKind.INFO;
    private long bannerUntil;
    private long bannerSince;
    private int ordersSent;
    PieMenu pie = PieMenu.CLOSED;
    long menuSession = -1;
    private long pieStepAt = Long.MIN_VALUE / 2;
    private boolean simulated;
    private boolean showHelp;
    private long pieOpenedAt;
    private long lastAddAt;
    private final Map<Integer, Integer> lastDirection = new HashMap<>(); // per dish, for quantity reversals

    public TableState(Menu menu, List<Profile> profiles, Mode startMode, LongSupplier clock,
                      Consumer<SentOrder> waiter) {
        this(menu, profiles, startMode, clock, waiter, Settings.DEFAULT, () -> { });
    }

    public TableState(Menu menu, List<Profile> profiles, Mode startMode, LongSupplier clock,
                      Consumer<SentOrder> waiter, Settings settings, Runnable onStep) {
        this.menu = menu;
        this.people = new PeopleController(this, profiles);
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
        helper.connect(listener);
        events = sink;
    }

    long now() {
        return clock.getAsLong();
    }

    void log(String event, String detail) {
        events.log(event, profile.name, detail);
    }

    // ---- the menu card (TUIO) ----

    /** A marker was put on the table: the menu card opens the pie; any other marker is ignored. */
    public synchronized void placeCard(long sessionId, int markerId, float x, float y, float angleDeg) {
        if (settings.isHelpMarker(markerId)) {
            helper.request(HelpDesk.Trigger.CARD);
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

    /**
     * The menu card moved or turned: the open panel (allergies, SUS, help reasons) takes the turn first;
     * otherwise it moves the pie highlight, or the quantity in quantity mode.
     */
    public synchronized void moveCard(long sessionId, float x, float y, float angleDeg) {
        if (sessionId != menuSession) {
            return;
        }
        long now = clock.getAsLong();
        if (people.editor != null || study.sus != null || helper.choosing()) {
            if (people.editor != null) {
                people.turn(angleDeg);
            } else if (study.sus != null) {
                study.turn(angleDeg, now);
            } else {
                helper.turn(angleDeg, now);
            }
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
                helper.offer("allergy", "Need help? Ask a waiter about " + dish.nameEn
                        + " — press HELP or raise your hand");
            }
            say(after == 0 ? dish.nameEn + ": none (turn clockwise to add)" : after + " × " + dish.nameEn,
                    BannerKind.INFO);
        } else {
            say(dish.nameEn + ": " + (after == MAX_QUANTITY ? "maximum is " + MAX_QUANTITY : "already 0"),
                    BannerKind.INFO);
        }
    }

    /** Called ~30 times a second by the screen timer: dwell, help timers, expression sampling, browsing offer. */
    public synchronized void tick() {
        long now = clock.getAsLong();
        if (settings.dwellSelect && !helper.choosing() && pie.dwellDone(now)) {
            pieSelect();
        }
        helper.tick(now);
        sensing.tick(now);
        if (pie.open && now - Math.max(pieOpenedAt, lastAddAt) > BROWSING_OFFER_MILLIS) {
            helper.offer("browsing", "Need help choosing? Press HELP or raise your hand");
        }
    }

    public synchronized void tuioFrame() {
        lastTuioFrame = clock.getAsLong();
    }

    // ---- gestures from Python ----

    public synchronized void gesture(String name, float score) {
        lastGesture = String.format("%s (%.2f)", name, score);
        log("gesture", "name=" + name + ";score=" + String.format("%.2f", score));
        if (people.editor != null) {
            if (name.equals("check")) {
                people.select();
            } else if (name.equals("cross")) {
                people.cancel();
            } else if (name.startsWith("swipe")) {
                people.step(name.equals("swipe_right") ? 1 : -1);
            }
            return;
        }
        if (study.sus != null) {
            if (name.equals("check")) {
                study.next();
            } else if (name.startsWith("swipe")) {
                study.step(name.equals("swipe_right") ? 1 : -1);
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
        if (helper.choosing()) {
            helper.step(step);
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
        if (helper.choosing()) {
            helper.choose(helper.help.reason);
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
        if (helper.choosing()) {
            helper.cancel();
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

    /** Bluetooth result from Python. Ignored while a profile was picked by hand (keys 1-3) or by face. */
    public synchronized void brainProfile(String name) {
        if (!profileManual && profileSource != Source.FACE) {
            setProfile(name);
            profileSource = profile.name.equals(Profile.GUEST) ? Source.GUEST : Source.BLUETOOTH;
        }
    }

    public synchronized void pickProfile(int index) {
        List<Profile> all = people.all();
        if (index >= 0 && index < all.size()) {
            profileManual = true;
            setProfile(all.get(index).name);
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

    // ---- call for assistance (HelpController) ----

    /** HELP button, HELP card, raised hand, H key or an accepted offer. A second call while waiting does nothing. */
    public synchronized void requestHelp(HelpDesk.Trigger how) {
        helper.request(how);
    }

    /** Tap on a reason, or ✓ / Enter on the highlighted one. */
    public synchronized void chooseHelpReason(HelpDesk.Reason reason) {
        helper.choose(reason);
    }

    /** "Cancel request" on the table. */
    public synchronized void cancelHelp() {
        helper.cancel();
    }

    /** The waiter pressed "On my way". */
    public synchronized void helpAcknowledged(int id) {
        helper.acknowledged(id);
    }

    /** Sustained confusion: offer help, never call on its own. */
    public synchronized void confusion() {
        helper.offer("confusion", "Need help? Press HELP or raise your hand");
    }

    // ---- sensing: face identification, expressions, objects (SensingController) ----

    /** Set once at start-up: lines back to the Python brain, and the waiter's table-status line. */
    public synchronized void connectSensing(Consumer<String> brain, Consumer<String> waiterLine) {
        sensing.connect(brain, waiterLine);
    }

    /** FACE|Mona|0.62 from the brain. The first time, consent is asked before anything is used. */
    public synchronized void faceSeen(String name, float confidence) {
        sensing.faceSeen(name, confidence);
    }

    /** The one-time consent card: Allow, or "Don't recognise me". */
    public synchronized void faceConsent(boolean allow) {
        sensing.faceConsent(allow);
    }

    /** "Not you? Switch": back to Guest in one step, and ignore this face for the rest of the visit. */
    public synchronized void notYou() {
        sensing.notYou();
    }

    /** EXPR|<label>|<confidence>: a smoothed reading from the brain. */
    public synchronized void expression(String label) {
        sensing.expression(label);
    }

    /** SEEN|person=2;cup=1 from YOLO. */
    public synchronized void seen(Map<String, Integer> counts) {
        sensing.seen(counts);
    }

    /** Food is on the table (waiter button, S key): start the 30-second expression sample. */
    public synchronized void served() {
        sensing.served();
    }

    /** P key: party size 1..6, then back to the camera's count. */
    public synchronized void cycleParty() {
        sensing.cycleParty();
    }

    // ---- CRUD by context (PeopleController) ----

    public synchronized List<Profile> profiles() {
        return List.copyOf(people.all());
    }

    /** Where saved profiles go (profiles.csv). Set once at start-up. */
    public synchronized void connectProfiles(Consumer<List<Profile>> saver) {
        people.connect(saver);
    }

    /** ☆ on the highlighted dish in the dish pie (tap or V): add or remove a favourite for this visit. */
    public synchronized void toggleFavourite() {
        people.toggleFavourite();
    }

    /** "My allergies & favourites" (tap or M). */
    public synchronized void openProfileEditor() {
        people.openEditor();
    }

    public synchronized void editorToggle(String allergen) {
        people.toggle(allergen);
    }

    public synchronized void editorRemoveFavourite(int dish) {
        people.removeFavourite(dish);
    }

    public synchronized void editorStep(int delta) {
        people.step(delta);
    }

    /** ✓ in the panel: toggle the highlighted allergen, or on Done keep the changes for this visit. */
    public synchronized void editorSelect() {
        people.select();
    }

    /** save=true writes the customer's record (consent on the panel); Guests and save=false: this visit only. */
    public synchronized void editorFinish(boolean save) {
        people.finish(save);
    }

    public synchronized void editorCancel() {
        people.cancel();
    }

    /** "Forget me": the first press asks, the second deletes the saved record and switches to Guest. */
    public synchronized void forgetMe() {
        people.forgetMe();
    }

    /** Staff "Profiles" tab: replace the whole list. Returns the problems; nothing changes unless it is empty. */
    public synchronized List<String> replaceProfiles(List<Profile> next) {
        return people.replace(next);
    }

    public synchronized boolean editorOpen() {
        return people.editor != null;
    }

    // ---- evaluation: tasks and the SUS questionnaire (StudyController) ----

    /** Where finished questionnaires go (logs/sus.csv). Set once at start-up. */
    public synchronized void connectSus(Consumer<int[]> results) {
        study.connect(results);
    }

    /** [ key: the evaluator starts the next study task. */
    public synchronized void startTask() {
        study.startTask();
    }

    /** ] key: the evaluator ends the current task. */
    public synchronized void endTask() {
        study.endTask();
    }

    /** Q key: show the end-of-session SUS questionnaire. */
    public synchronized void startSus() {
        study.startSus();
    }

    public synchronized boolean susActive() {
        return study.sus != null;
    }

    /** Tap on a value, number keys 1-5. */
    public synchronized void susChoose(int value) {
        study.choose(value);
    }

    /** Swipe / arrow keys. */
    public synchronized void susStep(int delta) {
        study.step(delta);
    }

    /** ✓ / Enter: confirm this answer; after the 10th, save and close. */
    public synchronized void susNext() {
        study.next();
    }

    /** Backspace: previous statement. */
    public synchronized void susPrevious() {
        study.previous();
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

    int pieSlices() {
        if (pie.level == PieMenu.Level.CATEGORIES) {
            return menu.categories().size();
        }
        return menu.forPie(pie.category, profile).size() + 1; // + Back
    }

    int dishIndex(int marker) {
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

    void setProfile(String name) {
        Profile next = people.lookup(name); // keeps this visit's changes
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
        sensing.orderSent();
        say("Order sent to the waiter", BannerKind.OK);
        waiter.accept(sent);
    }

    private String allergyText(List<Dish> conflicts) {
        return conflicts.stream()
                .map(d -> String.join("/", d.conflictsWith(profile.allergies)) + " (" + d.nameEn + ")")
                .collect(Collectors.joining(", "));
    }

    void say(String text, BannerKind kind) {
        banner = text;
        bannerKind = kind;
        bannerSince = clock.getAsLong();
        bannerUntil = bannerSince + BANNER_MILLIS;
    }
}
