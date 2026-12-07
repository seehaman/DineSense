package dinesense;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** All dishes from menu.csv, looked up by marker id. */
public final class Menu {
    private final Map<Integer, Dish> byMarker;

    public Menu(List<Dish> dishes) {
        Map<Integer, Dish> map = new LinkedHashMap<>();
        for (Dish dish : dishes) {
            if (map.put(dish.markerId, dish) != null) {
                throw new IllegalArgumentException("Marker " + dish.markerId + " is used twice in menu.csv");
            }
        }
        byMarker = Collections.unmodifiableMap(map);
    }

    public static Menu load(Path file) throws IOException {
        List<Dish> dishes = new ArrayList<>();
        for (Map<String, String> row : Csv.read(file)) {
            try {
                dishes.add(new Dish(Integer.parseInt(row.get("marker_id")), row.get("name_en"), row.get("name_ar"),
                        row.get("category"), row.get("served"), Integer.parseInt(row.get("price_egp")),
                        Csv.list(row.get("ingredients")), Csv.list(row.get("allergens")), Csv.list(row.get("tags"))));
            } catch (NumberFormatException | NullPointerException e) {
                throw new IOException("Bad row in " + file + ": " + row, e);
            }
        }
        return new Menu(dishes);
    }

    public Dish dish(int markerId) {
        return byMarker.get(markerId);
    }

    public List<Dish> all() {
        return new ArrayList<>(byMarker.values());
    }

    public List<Dish> servedIn(Mode mode) {
        return byMarker.values().stream().filter(d -> d.isServedIn(mode)).collect(Collectors.toList());
    }

    /** Categories in menu order that have at least one dish in this mode. */
    public List<String> categories(Mode mode) {
        return servedIn(mode).stream().map(d -> d.category).distinct().collect(Collectors.toList());
    }

    /** Dishes of a category for the pie: the customer's favourites first, otherwise menu order. */
    public List<Dish> forPie(String category, Mode mode, Profile profile) {
        List<Dish> dishes = new ArrayList<>(inCategory(category, mode));
        dishes.sort((a, b) -> Boolean.compare(profile.isFavourite(b), profile.isFavourite(a)));
        return dishes;
    }

    public List<Dish> inCategory(String category, Mode mode) {
        return servedIn(mode).stream().filter(d -> d.category.equals(category)).collect(Collectors.toList());
    }
}
