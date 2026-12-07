package dinesense;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.stream.Collectors;

/**
 * Everything the table screen shows, and the rules that change it. TUIO, the Python socket and the keyboard all
 * call these methods from different threads, so every method is synchronized and painting uses an immutable View.
 */
public final class TableState {
    public static final long BANNER_MILLIS = 4000;
    public static final long TUIO_ALIVE_MILLIS = 2000; // reacTIVision sends frames continuously while running
    public static final int MIN_QUANTITY = 0;
    public static final int MAX_QUANTITY = 10;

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
        public final List<Card> cards;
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
        public final long pieStepAt; // last quantity step made with the navigator, for the pulse
        public final boolean simulated;
        public final boolean showHelp;

        View(TableState s, long now) {
            this.now = now;
            profile = s.profile;
            profileManual = s.profileManual;
            mode = s.mode;
            modeManual = s.modeManual;
            categories = s.menu.categories(s.mode);
            category = categories.isEmpty() ? "" : categories.get(Math.floorMod(s.categoryIndex, categories.size()));
            order = s.order;
            cards = Collections.unmodifiableList(new ArrayList<>(s.cards.values()));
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
                    ? s.menu.forPie(s.pie.category, s.mode, s.profile) : List.of();
            dwell = s.pie.dwellProgress(now);
            pieStepAt = s.pieStepAt;
            simulated = s.simulated;
            showHelp = s.showHelp;
        }
    }

    public final Menu menu;
    public final List<Profile> profiles;
    private final LongSupplier clock;
    private final Consumer<SentOrder> waiter;
    private final Settings settings;
    private final Runnable onStep; // click sound

    private Profile profile = Profile.guest();
    private boolean profileManual;
    private Mode mode;
    private boolean modeManual;
    private int categoryIndex;
    private Order order = Order.EMPTY;
    private final Map<Long, Card> cards = new LinkedHashMap<>();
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
    private long navigatorSession = -1;
    private long pieStepAt = Long.MIN_VALUE / 2;
    private boolean simulated;
    private boolean showHelp;

    public TableState(Menu menu, List<Profile> profiles, Mode startMode, LongSupplier clock,
                      Consumer<SentOrder> waiter) {
        this(menu, profiles, startMode, clock, waiter, Settings.DEFAULT, () -> { });
    }

    public TableState(Menu menu, List<Profile> profiles, Mode startMode, LongSupplier clock,
                      Consumer<SentOrder> waiter, Settings settings, Runnable onStep) {
        this.settings = settings;
        this.onStep = onStep;
        this.menu = menu;
        this.profiles = List.copyOf(profiles);
        this.mode = startMode;
        this.clock = clock;
        this.waiter = waiter;
    }

    public synchronized View view() {
        return new View(this, clock.getAsLong());
    }

    // ---- TUIO marker cards ----

    public synchronized void placeCard(long sessionId, int markerId, float x, float y, float angleDeg) {
        if (markerId == PieMenu.NAVIGATOR_MARKER_ID) {
            navigatorSession = sessionId;
            pie = PieMenu.openAt(currentCategoryIndex(), clock.getAsLong());
            say("Menu open: turn the round card, hold still or ✓ to choose", BannerKind.INFO);
            return;
        }
        cards.put(sessionId, new Card(sessionId, markerId, x, y, angleDeg, clock.getAsLong()));
        Dish dish = menu.dish(markerId);
        if (dish == null) {
            return;
        }
        if (!order.contains(markerId)) {
            order = order.withQuantity(markerId, 0); // shown greyed until the card is turned
            say(dish.nameEn + ": turn the card clockwise to add", BannerKind.INFO);
        } else {
            say(dish.nameEn + ": " + order.quantity(markerId) + " in your order", BannerKind.INFO);
        }
    }

    /** Moving or turning a card. Every 30 degrees clockwise is +1, counter-clockwise -1, kept within 0..10. */
    public synchronized void moveCard(long sessionId, float x, float y, float angleDeg) {
        if (sessionId == navigatorSession) {
            turnNavigator(angleDeg);
            return;
        }
        Card card = cards.get(sessionId);
        if (card == null) {
            return;
        }
        Card moved = card.movedTo(x, y, angleDeg, settings.invertRotation, clock.getAsLong());
        cards.put(sessionId, moved);
        Dish dish = menu.dish(card.markerId);
        if (dish != null && moved.spin.steps != 0) {
            changeQuantity(dish, moved.spin.steps);
        }
    }

    /** Adds steps to a dish's quantity (rotation, simulator keys). */
    public synchronized void changeQuantity(Dish dish, int steps) {
        int before = order.quantity(dish.markerId);
        int after = Spin.clamp(before, steps, MIN_QUANTITY, MAX_QUANTITY);
        order = order.withQuantity(dish.markerId, after);
        if (after != before) {
            onStep.run();
            awaitingSendAnyway = false;
            say(after == 0 ? dish.nameEn + ": none (turn clockwise to add)" : after + " × " + dish.nameEn,
                    BannerKind.INFO);
        } else {
            say(dish.nameEn + ": " + (after == MAX_QUANTITY ? "maximum is " + MAX_QUANTITY : "already 0"),
                    BannerKind.INFO);
        }
    }

    /** Lifting a card keeps the dish in the order; only the X gesture removes it. */
    public synchronized void liftCard(long sessionId) {
        if (sessionId == navigatorSession) {
            navigatorSession = -1;
            pie = PieMenu.CLOSED;
            say("Menu closed", BannerKind.INFO);
            return;
        }
        cards.remove(sessionId);
    }

    /** Called ~30 times a second by the screen timer: lets a dwell (holding the navigator still) select. */
    public synchronized void tick() {
        if (pie.dwellDone(clock.getAsLong())) {
            pieSelect();
        }
    }

    public synchronized void tuioFrame() {
        lastTuioFrame = clock.getAsLong();
    }

    // ---- gestures from Python ----

    public synchronized void gesture(String name, float score) {
        lastGesture = String.format("%s (%.2f)", name, score);
        if (pie.open && !name.equals("cross")) {
            pieGesture(name);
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

    public synchronized void moveCategory(int step) {
        List<String> categories = menu.categories(mode);
        if (categories.isEmpty()) {
            return;
        }
        if (pie.open) {
            pieStep(step);
            return;
        }
        categoryIndex = Math.floorMod(categoryIndex + step, categories.size());
        say(categories.get(categoryIndex), BannerKind.INFO);
    }

    /** ✓ gesture or Enter: send the order, asking "Send anyway?" first when it has an allergy conflict. */
    public synchronized void confirm() {
        if (pie.open) {
            pieSelect();
            return;
        }
        if (!order.hasItems()) {
            awaitingSendAnyway = false;
            say("The order is empty. Place a dish card first.", BannerKind.WARNING);
            return;
        }
        List<Dish> conflicts = order.conflicts(menu, profile.allergies);
        if (!conflicts.isEmpty() && !awaitingSendAnyway) {
            awaitingSendAnyway = true;
            say(profile.name + " is allergic to " + allergyText(conflicts) + ". Send anyway?  ✓ / Enter = send,  ✗ / Esc = no",
                    BannerKind.WARNING);
            return;
        }
        awaitingSendAnyway = false;
        send(conflicts);
    }

    /** ✗ gesture or Esc: answer "no" to Send anyway, otherwise remove the last dish touched. */
    public synchronized void cancel() {
        if (awaitingSendAnyway) {
            awaitingSendAnyway = false;
            say("Not sent. Change the order or send again.", BannerKind.INFO);
            return;
        }
        Dish dish = menu.dish(order.lastTouched);
        if (dish == null) {
            say("Nothing to cancel", BannerKind.INFO);
            return;
        }
        order = order.without(dish.markerId);
        say(dish.nameEn + " removed", BannerKind.INFO);
    }

    // ---- context: profile and mode ----

    /** Bluetooth result from Python. Ignored while a profile was picked by hand (keys 1-3). */
    public synchronized void brainProfile(String name) {
        if (!profileManual) {
            setProfile(name);
        }
    }

    public synchronized void pickProfile(int index) {
        if (index >= 0 && index < profiles.size()) {
            profileManual = true;
            setProfile(profiles.get(index).name);
        }
    }

    public synchronized void autoProfile() {
        profileManual = false;
        say("Customer from Bluetooth again", BannerKind.INFO);
    }

    public synchronized void toggleMode() {
        mode = mode.other();
        modeManual = true;
        categoryIndex = 0;
        if (pie.open) {
            pie = pie.toCategories(0, menu.categories(mode).size(), clock.getAsLong());
        }
        say(mode.label + " menu", BannerKind.INFO);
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

    // ---- pie menu (navigator card) ----

    /** Back one level: quantity -> dishes -> categories. Backspace, or the Back slice. */
    public synchronized void pieBack() {
        long now = clock.getAsLong();
        if (!pie.open) {
            return;
        }
        if (pie.level == PieMenu.Level.QUANTITY) {
            pie = pie.toDishes(pie.category, dishIndex(pie.dishMarker), pieSlices(), now);
        } else if (pie.level == PieMenu.Level.DISHES) {
            pie = pie.toCategories(currentCategoryIndex(), menu.categories(mode).size(), now);
            say("Categories", BannerKind.INFO);
        } else {
            say("Lift the round card to close the menu", BannerKind.INFO);
        }
    }

    /** OK gesture, Enter or dwell: choose the highlighted slice, or finish the quantity. */
    public synchronized void pieSelect() {
        long now = clock.getAsLong();
        if (!pie.open) {
            return;
        }
        if (pie.level == PieMenu.Level.CATEGORIES) {
            List<String> categories = menu.categories(mode);
            if (categories.isEmpty()) {
                return;
            }
            categoryIndex = pie.highlight;
            String category = categories.get(pie.highlight);
            pie = pie.toDishes(category, 0, menu.forPie(category, mode, profile).size() + 1, now);
            say(category + ": turn to a dish", BannerKind.INFO);
            return;
        }
        if (pie.level == PieMenu.Level.QUANTITY) {
            Dish dish = menu.dish(pie.dishMarker);
            pie = pie.toDishes(pie.category, dishIndex(pie.dishMarker), pieSlices(), now);
            say(order.quantity(dish.markerId) + " × " + dish.nameEn, BannerKind.OK);
            return;
        }
        List<Dish> dishes = menu.forPie(pie.category, mode, profile);
        if (pie.highlight >= dishes.size()) { // the Back slice
            pieBack();
            return;
        }
        Dish dish = dishes.get(pie.highlight);
        if (!order.contains(dish.markerId)) {
            order = order.withQuantity(dish.markerId, 0);
        }
        pie = pie.toQuantity(dish.markerId, now);
        say(dish.nameEn + ": turn to set how many, ✓ when done", BannerKind.INFO);
    }

    private void pieGesture(String name) {
        if (name.equals("check")) {
            pieSelect();
        } else if (name.equals("swipe_left") || name.equals("swipe_right")) {
            pieStep(name.equals("swipe_right") ? 1 : -1);
        } else {
            say("Unknown gesture " + name, BannerKind.WARNING);
        }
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

    private void turnNavigator(float angleDeg) {
        long now = clock.getAsLong();
        pie = pie.turn(angleDeg, settings.invertRotation, pieSlices(), now);
        if (pie.level == PieMenu.Level.CATEGORIES) {
            categoryIndex = pie.highlight; // the menu panel follows the pie
        } else if (pie.level == PieMenu.Level.QUANTITY && pie.spin.steps != 0) {
            pieStepAt = now;
            changeQuantity(menu.dish(pie.dishMarker), pie.spin.steps);
        }
    }

    private int pieSlices() {
        if (pie.level == PieMenu.Level.CATEGORIES) {
            return menu.categories(mode).size();
        }
        return menu.forPie(pie.category, mode, profile).size() + 1; // + Back
    }

    private int dishIndex(int marker) {
        List<Dish> dishes = menu.forPie(pie.category, mode, profile);
        for (int i = 0; i < dishes.size(); i++) {
            if (dishes.get(i).markerId == marker) {
                return i;
            }
        }
        return 0;
    }

    private int currentCategoryIndex() {
        int n = menu.categories(mode).size();
        return n == 0 ? 0 : Math.floorMod(categoryIndex, n);
    }

    // ---- helpers ----

    private void setProfile(String name) {
        Profile next = profiles.stream().filter(p -> p.name.equalsIgnoreCase(name)).findFirst()
                .orElse(Profile.guest());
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
        order = Order.EMPTY;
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
