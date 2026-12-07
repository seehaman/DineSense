package dinesense;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.Set;

/**
 * What YOLO sees at the table (COCO classes, Lab 7), turned into table context. Immutable.
 *  - party size: the most persons seen in the last few reports (people hide behind each other)
 *  - drinks / food served: more cups or cutlery than when the order was sent
 *  - a phone on the table: "Paying by phone? Call the waiter" hint
 */
public final class Scene {
    public static final Set<String> DRINKS = Set.of("cup", "bottle", "wine glass");
    public static final Set<String> FOOD = Set.of("bowl", "fork", "knife", "spoon");
    public static final String PHONE = "cell phone";
    public static final String PERSON = "person";
    private static final int PARTY_WINDOW = 5;

    public static final Scene EMPTY = new Scene(new ArrayDeque<>(), 0, 0, false, -1, -1, false, false, false);

    private final Deque<Integer> persons; // last few person counts
    public final int partySize;
    public final int manualParty;          // simulator / staff override, 0 = use the camera
    public final boolean ordered;
    private final int drinksAtOrder;
    private final int foodAtOrder;
    public final boolean drinksServed;
    public final boolean foodServed;
    public final boolean phoneOnTable;

    private Scene(Deque<Integer> persons, int partySize, int manualParty, boolean ordered, int drinksAtOrder,
                  int foodAtOrder, boolean drinksServed, boolean foodServed, boolean phoneOnTable) {
        this.persons = persons;
        this.partySize = partySize;
        this.manualParty = manualParty;
        this.ordered = ordered;
        this.drinksAtOrder = drinksAtOrder;
        this.foodAtOrder = foodAtOrder;
        this.drinksServed = drinksServed;
        this.foodServed = foodServed;
        this.phoneOnTable = phoneOnTable;
    }

    public int party() {
        return manualParty > 0 ? manualParty : partySize;
    }

    /** One YOLO report: object counts by class name. */
    public Scene seen(Map<String, Integer> counts) {
        Deque<Integer> recent = new ArrayDeque<>(persons);
        recent.addLast(counts.getOrDefault(PERSON, 0));
        while (recent.size() > PARTY_WINDOW) {
            recent.removeFirst();
        }
        int party = recent.stream().mapToInt(Integer::intValue).max().orElse(0);
        int drinks = sum(counts, DRINKS);
        int food = sum(counts, FOOD);
        boolean drinksNow = drinksServed || (ordered && drinks > drinksAtOrder);
        boolean foodNow = foodServed || (ordered && food > foodAtOrder);
        return new Scene(recent, party, manualParty, ordered, ordered ? drinksAtOrder : drinks,
                ordered ? foodAtOrder : food, drinksNow, foodNow, counts.getOrDefault(PHONE, 0) > 0);
    }

    /** The order was sent: what is on the table now is the baseline for "served". */
    public Scene orderSent() {
        return new Scene(persons, partySize, manualParty, true, Math.max(0, drinksAtOrder), Math.max(0, foodAtOrder),
                false, false, phoneOnTable);
    }

    /** Waiter button or simulator: food is served. */
    public Scene served() {
        return new Scene(persons, partySize, manualParty, ordered, drinksAtOrder, foodAtOrder, true, true,
                phoneOnTable);
    }

    public Scene withManualParty(int size) {
        return new Scene(persons, partySize, size, ordered, drinksAtOrder, foodAtOrder, drinksServed, foodServed,
                phoneOnTable);
    }

    private static int sum(Map<String, Integer> counts, Set<String> names) {
        int total = 0;
        for (String name : names) {
            total += counts.getOrDefault(name, 0);
        }
        return total;
    }

    /** "person=2;cup=1" -> counts; unknown or bad parts are skipped. */
    public static Map<String, Integer> parse(String text) {
        Map<String, Integer> counts = new java.util.HashMap<>();
        for (String part : text.split(";")) {
            String[] kv = part.split("=", 2);
            if (kv.length == 2) {
                try {
                    counts.put(kv[0].trim(), Math.max(0, Integer.parseInt(kv[1].trim())));
                } catch (NumberFormatException e) {
                    // skip
                }
            }
        }
        return counts;
    }
}
