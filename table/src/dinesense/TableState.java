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
        cards.remove(sessionId);
    }

    public synchronized void tuioFrame() {
        lastTuioFrame = clock.getAsLong();
    }

    // ---- gestures from Python ----

    public synchronized void gesture(String name, float score) {
        lastGesture = String.format("%s (%.2f)", name, score);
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
        categoryIndex = Math.floorMod(categoryIndex + step, categories.size());
        say(categories.get(categoryIndex), BannerKind.INFO);
    }

    /** ✓ gesture or Enter: send the order, asking "Send anyway?" first when it has an allergy conflict. */
    public synchronized void confirm() {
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
        say(mode.label + " menu", BannerKind.INFO);
    }

    public synchronized void setBrainConnected(boolean connected) {
        brainConnected = connected;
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
