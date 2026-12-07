package dinesense;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * CRUD for customer profiles (Phase 2 "CRUD content based on context"): validation and saving profiles.csv.
 * Saving writes a temporary file and then replaces profiles.csv, so a crash never leaves half a file.
 */
public final class ProfileBook {
    private static final Pattern NAME = Pattern.compile("[A-Za-z][A-Za-z ]{0,29}"); // also a data/faces folder name

    private ProfileBook() {
    }

    /** Problems that would make the list unsafe to save; empty when it is fine. */
    public static List<String> problems(List<Profile> profiles, Menu menu) {
        List<String> problems = new ArrayList<>();
        Set<String> names = new HashSet<>();
        Set<String> known = new HashSet<>();
        for (Dish d : menu.all()) {
            known.addAll(d.allergens);
        }
        for (Profile p : profiles) {
            if (p.name == null || !NAME.matcher(p.name).matches()) {
                problems.add("Name '" + p.name + "' must be 1-30 letters/spaces");
            } else if (!names.add(p.name.toLowerCase())) {
                problems.add("Name '" + p.name + "' is used twice");
            }
            if (p.device.contains(",") || p.device.contains("\n")) {
                problems.add(p.name + ": device must not contain commas");
            }
            for (String a : p.allergies) {
                if (!known.contains(a)) {
                    problems.add(p.name + ": unknown allergen '" + a + "' (known: " + String.join(", ", sorted(known))
                            + ")");
                }
            }
            for (int f : p.favourites) {
                if (menu.dish(f) == null) {
                    problems.add(p.name + ": favourite dish " + f + " is not on the menu");
                }
            }
        }
        if (profiles.stream().noneMatch(Profile::isGuest)) {
            problems.add("The Guest profile must stay");
        }
        return problems;
    }

    public static void save(List<Profile> profiles, Path file) throws IOException {
        StringBuilder csv = new StringBuilder("name,device,allergies,favourites\n");
        for (Profile p : profiles) {
            List<String> favs = new ArrayList<>();
            for (int f : p.favourites) {
                favs.add(String.valueOf(f));
            }
            csv.append(p.name).append(',').append(p.device).append(',').append(String.join(";", p.allergies))
                    .append(',').append(String.join(";", favs)).append('\n');
        }
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(tmp, csv.toString().getBytes(StandardCharsets.UTF_8));
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /** Replaces the profile with the same name, or adds it. */
    public static List<Profile> upsert(List<Profile> profiles, Profile p) {
        List<Profile> next = new ArrayList<>();
        boolean replaced = false;
        for (Profile old : profiles) {
            if (old.name.equalsIgnoreCase(p.name)) {
                next.add(p);
                replaced = true;
            } else {
                next.add(old);
            }
        }
        if (!replaced) {
            next.add(next.size() > 0 && next.get(next.size() - 1).isGuest() ? next.size() - 1 : next.size(), p);
        }
        return next;
    }

    public static List<Profile> remove(List<Profile> profiles, String name) {
        List<Profile> next = new ArrayList<>();
        for (Profile p : profiles) {
            if (!p.name.equalsIgnoreCase(name) || p.isGuest()) {
                next.add(p);
            }
        }
        return next;
    }

    /** Allergens used on the menu, in a stable order, for the allergy editor. */
    public static List<String> allergens(Menu menu) {
        Set<String> all = new java.util.LinkedHashSet<>();
        for (Dish d : menu.all()) {
            all.addAll(d.allergens);
        }
        return sorted(all);
    }

    private static List<String> sorted(Set<String> values) {
        List<String> list = new ArrayList<>(values);
        java.util.Collections.sort(list);
        return list;
    }
}
