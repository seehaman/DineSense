package dinesense;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Immutable order: quantity per dish marker, in the order dishes were added. */
public final class Order {
    public static final Order EMPTY = new Order(new LinkedHashMap<>(), -1);

    private final Map<Integer, Integer> quantities;
    /** Marker of the dish changed most recently; the X gesture removes this one. -1 when none. */
    public final int lastTouched;

    private Order(Map<Integer, Integer> quantities, int lastTouched) {
        this.quantities = Collections.unmodifiableMap(new LinkedHashMap<>(quantities));
        this.lastTouched = lastTouched;
    }

    public int quantity(int marker) {
        return quantities.getOrDefault(marker, 0);
    }

    public boolean contains(int marker) {
        return quantities.containsKey(marker);
    }

    public Order withQuantity(int marker, int quantity) {
        Map<Integer, Integer> copy = new LinkedHashMap<>(quantities);
        copy.put(marker, quantity);
        return new Order(copy, marker);
    }

    public Order without(int marker) {
        Map<Integer, Integer> copy = new LinkedHashMap<>(quantities);
        copy.remove(marker);
        List<Integer> left = new ArrayList<>(copy.keySet());
        return new Order(copy, left.isEmpty() ? -1 : left.get(left.size() - 1));
    }

    /** Markers in the order, including dishes at quantity 0. */
    public List<Integer> markers() {
        return new ArrayList<>(quantities.keySet());
    }

    /** Only dishes with a quantity above 0 are sent to the waiter. */
    public boolean hasItems() {
        return quantities.values().stream().anyMatch(q -> q > 0);
    }

    public int total(Menu menu) {
        int sum = 0;
        for (Map.Entry<Integer, Integer> line : quantities.entrySet()) {
            Dish dish = menu.dish(line.getKey());
            sum += dish == null ? 0 : dish.price * line.getValue();
        }
        return sum;
    }

    /** Ordered dishes (quantity above 0) that contain something the customer is allergic to. */
    public List<Dish> conflicts(Menu menu, Set<String> allergies) {
        List<Dish> result = new ArrayList<>();
        for (Map.Entry<Integer, Integer> line : quantities.entrySet()) {
            Dish dish = menu.dish(line.getKey());
            if (dish != null && line.getValue() > 0 && !dish.conflictsWith(allergies).isEmpty()) {
                result.add(dish);
            }
        }
        return result;
    }
}
