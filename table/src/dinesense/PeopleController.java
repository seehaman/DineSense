package dinesense;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Customer records and CRUD by context: the recognised diner edits their own record (favourites, allergies,
 * save with consent, forget me); staff replace the whole list. Part of TableState: every method runs while the
 * TableState lock is held.
 */
final class PeopleController {
    private final TableState t;
    private List<Profile> profiles;                             // saved customers (profiles.csv)
    private final Map<String, Profile> visit = new HashMap<>(); // this visit's unsaved changes, by name
    ProfileEditor editor;                                       // "My allergies & favourites" panel, or null
    private Spin editorSpin = Spin.START;
    private Consumer<List<Profile>> saver = list -> { };

    PeopleController(TableState t, List<Profile> profiles) {
        this.t = t;
        this.profiles = List.copyOf(profiles);
    }

    List<Profile> all() {
        return profiles;
    }

    void connect(Consumer<List<Profile>> s) {
        saver = s;
    }

    boolean exists(String name) {
        return profiles.stream().anyMatch(p -> p.name.equalsIgnoreCase(name));
    }

    /** The profile to use for this name: this visit's changes if any, else the saved record, else Guest. */
    Profile lookup(String name) {
        Profile stored = profiles.stream().filter(p -> p.name.equalsIgnoreCase(name)).findFirst()
                .orElse(Profile.guest());
        return visit.getOrDefault(stored.name, stored);
    }

    boolean visitChanges(String name) {
        return visit.containsKey(name);
    }

    /** ☆ on the highlighted dish in the dish pie (tap or V): add or remove a favourite for this visit. */
    void toggleFavourite() {
        PieMenu pie = t.pie;
        if (!pie.open || pie.level != PieMenu.Level.DISHES) {
            t.say("Turn to a dish in the menu first, then ☆", TableState.BannerKind.INFO);
            return;
        }
        List<Dish> dishes = t.menu.forPie(pie.category, t.profile);
        if (pie.highlight >= dishes.size()) {
            return;
        }
        Dish dish = dishes.get(pie.highlight);
        boolean add = !t.profile.isFavourite(dish);
        changeVisitProfile(t.profile.withFavourite(dish.markerId, add));
        t.pie = pie.toDishes(pie.category, t.dishIndex(dish.markerId), t.pieSlices(), t.now());
        t.log("crud_favourite", "dish=" + dish.markerId + ";add=" + add);
        t.say((add ? "★ " + dish.nameEn + " added to" : dish.nameEn + " removed from") + " your favourites"
                + (t.profile.isGuest() ? " for this visit" : " — ✎ My allergies & favourites to save"),
                TableState.BannerKind.OK);
    }

    /** "My allergies & favourites" (tap or M). */
    void openEditor() {
        editor = ProfileEditor.open(t.profile, ProfileBook.allergens(t.menu), t.now());
        editorSpin = t.menuSession >= 0 && !Float.isNaN(t.pie.lastAngle) ? Spin.START.turnTo(t.pie.lastAngle, false)
                : Spin.START;
        t.log("crud_open", "");
    }

    /** The menu card turned while the panel is open: move through the allergens. */
    void turn(float angleDeg) {
        editorSpin = editorSpin.turnTo(angleDeg, t.settings.invertRotation);
        if (editorSpin.steps != 0) {
            editor = editor.step(editorSpin.steps);
        }
    }

    void toggle(String allergen) {
        if (editor != null) {
            editor = editor.toggle(allergen);
        }
    }

    void removeFavourite(int dish) {
        if (editor != null) {
            editor = editor.removeFavourite(dish);
        }
    }

    void step(int delta) {
        if (editor != null) {
            editor = editor.step(delta);
        }
    }

    /** ✓ in the panel: toggle the highlighted allergen, or on Done keep the changes for this visit. */
    void select() {
        if (editor == null) {
            return;
        }
        if (editor.onDone()) {
            finish(false);
        } else {
            editor = editor.toggleHighlighted();
        }
    }

    /**
     * Apply the panel. save=true writes the customer's record (consent given on the panel); Guests and
     * save=false keep the changes for this visit only.
     */
    void finish(boolean save) {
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
            saver.accept(List.copyOf(profiles));
        }
        t.log("crud_update", "saved=" + persist + ";allergies=" + String.join("/", edited.allergies)
                + ";favourites=" + edited.favourites.size());
        t.say(persist ? "Saved — we'll remember this next time" : "Changed for this visit", TableState.BannerKind.OK);
    }

    void cancel() {
        editor = null;
        t.say("No changes", TableState.BannerKind.INFO);
    }

    /** "Forget me": the first press asks, the second deletes the saved record and switches to Guest. */
    void forgetMe() {
        if (editor == null || t.profile.isGuest()) {
            return;
        }
        if (!editor.confirmForget) {
            editor = editor.armForget();
            return;
        }
        String name = t.profile.name;
        profiles = ProfileBook.remove(profiles, name);
        visit.remove(name);
        editor = null;
        t.sensing.rejectFace(name);
        saver.accept(List.copyOf(profiles));
        t.log("crud_delete", "name=" + name);
        t.setProfile(Profile.GUEST);
        t.profileSource = TableState.Source.GUEST;
        t.profileManual = false;
        t.say("Your saved details are deleted. Ask staff to delete your face photos too.", TableState.BannerKind.OK);
    }

    /** Staff "Profiles" tab: replace the whole list. Returns the problems; nothing changes unless it is empty. */
    List<String> replace(List<Profile> next) {
        List<String> problems = ProfileBook.problems(next, t.menu);
        if (!problems.isEmpty()) {
            return problems;
        }
        profiles = List.copyOf(next);
        saver.accept(profiles);
        t.log("crud_staff", "profiles=" + profiles.size());
        String current = t.profile.name;
        visit.remove(current);
        boolean stillThere = exists(current);
        t.profile = Profile.guest(); // reload the current customer from the new list
        t.setProfile(stillThere ? current : Profile.GUEST);
        if (!stillThere) {
            t.profileSource = TableState.Source.GUEST;
        }
        return problems;
    }

    private void changeVisitProfile(Profile changed) {
        t.profile = changed;
        visit.put(changed.name, changed);
        t.awaitingSendAnyway = false;
    }

    private String deviceOf(String name) {
        return profiles.stream().filter(p -> p.name.equalsIgnoreCase(name)).map(p -> p.device).findFirst().orElse("");
    }
}
