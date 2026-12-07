package dinesense;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** A customer from profiles.csv: Bluetooth device, allergies and favourite dishes (dish numbers). Immutable. */
public final class Profile {
    public static final String GUEST = "Guest";

    public final String name;
    public final String device; // part of the phone's Bluetooth name or its address; "" for Guest
    public final Set<String> allergies;
    public final Set<Integer> favourites;

    public Profile(String name, Set<String> allergies, Set<Integer> favourites) {
        this(name, "", allergies, favourites);
    }

    public Profile(String name, String device, Set<String> allergies, Set<Integer> favourites) {
        this.name = name;
        this.device = device == null ? "" : device;
        this.allergies = Collections.unmodifiableSet(new LinkedHashSet<>(allergies));
        this.favourites = Collections.unmodifiableSet(new LinkedHashSet<>(favourites));
    }

    public static Profile guest() {
        return new Profile(GUEST, Set.of(), Set.of());
    }

    public boolean isGuest() {
        return name.equals(GUEST);
    }

    public boolean isFavourite(Dish dish) {
        return favourites.contains(dish.markerId);
    }

    public Profile withAllergy(String allergen, boolean on) {
        Set<String> next = new LinkedHashSet<>(allergies);
        if (on) {
            next.add(allergen);
        } else {
            next.remove(allergen);
        }
        return new Profile(name, device, next, favourites);
    }

    public Profile withFavourite(int dish, boolean on) {
        Set<Integer> next = new LinkedHashSet<>(favourites);
        if (on) {
            next.add(dish);
        } else {
            next.remove(dish);
        }
        return new Profile(name, device, allergies, next);
    }

    public static List<Profile> load(Path file) throws IOException {
        List<Profile> profiles = new ArrayList<>();
        for (Map<String, String> row : Csv.read(file)) {
            Set<Integer> favourites = new LinkedHashSet<>();
            for (String id : Csv.list(row.getOrDefault("favourites", ""))) {
                try {
                    favourites.add(Integer.parseInt(id));
                } catch (NumberFormatException e) {
                    throw new IOException("Bad favourite '" + id + "' in " + file, e);
                }
            }
            profiles.add(new Profile(row.get("name"), row.getOrDefault("device", ""),
                    new LinkedHashSet<>(Csv.list(row.getOrDefault("allergies", ""))), favourites));
        }
        if (profiles.stream().noneMatch(Profile::isGuest)) {
            profiles.add(guest());
        }
        return profiles;
    }
}
