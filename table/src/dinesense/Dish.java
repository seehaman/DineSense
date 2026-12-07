package dinesense;

import java.util.Collections;
import java.util.List;
import java.util.Set;

/** One row of menu.csv. The marker id is the fiducial printed on the dish card. */
public final class Dish {
    public final int markerId;
    public final String nameEn;
    public final String nameAr;
    public final String category;
    public final String served; // breakfast, dinner or all
    public final int price;     // EGP
    public final List<String> ingredients;
    public final List<String> allergens;
    public final List<String> tags;

    public Dish(int markerId, String nameEn, String nameAr, String category, String served, int price,
                List<String> ingredients, List<String> allergens, List<String> tags) {
        this.markerId = markerId;
        this.nameEn = nameEn;
        this.nameAr = nameAr;
        this.category = category;
        this.served = served;
        this.price = price;
        this.ingredients = Collections.unmodifiableList(ingredients);
        this.allergens = Collections.unmodifiableList(allergens);
        this.tags = Collections.unmodifiableList(tags);
    }

    public boolean isServedIn(Mode mode) {
        return served.equals("all") || served.equals(mode.csvValue);
    }

    /** "breakfast only" / "dinner only", or "" when served all day. */
    public String servedLabel() {
        return served.equals("all") ? "" : served + " only";
    }

    /** Allergens of this dish that the given person is allergic to. */
    public List<String> conflictsWith(Set<String> allergies) {
        return allergens.stream().filter(allergies::contains).collect(java.util.stream.Collectors.toList());
    }
}
