package dinesense;

import java.util.List;

/**
 * The diner's "My allergies & favourites" panel: a draft of the current profile that is only applied on
 * "Save for next visits" or "Just this visit". Immutable. Highlight items: each allergen, then DONE.
 */
public final class ProfileEditor {
    public final Profile draft;
    public final List<String> allergens;
    public final int highlight;        // 0..allergens.size(); the last one is "Done"
    public final boolean confirmForget; // "Forget me" pressed once: the next press deletes
    public final long openedAt;

    private ProfileEditor(Profile draft, List<String> allergens, int highlight, boolean confirmForget, long openedAt) {
        this.draft = draft;
        this.allergens = List.copyOf(allergens);
        this.highlight = highlight;
        this.confirmForget = confirmForget;
        this.openedAt = openedAt;
    }

    public static ProfileEditor open(Profile current, List<String> allergens, long now) {
        return new ProfileEditor(current, allergens, 0, false, now);
    }

    public int items() {
        return allergens.size() + 1;
    }

    public boolean onDone() {
        return highlight == allergens.size();
    }

    public ProfileEditor step(int delta) {
        return new ProfileEditor(draft, allergens, Math.floorMod(highlight + delta, items()), false, openedAt);
    }

    public ProfileEditor toggle(String allergen) {
        if (!allergens.contains(allergen)) {
            return this;
        }
        return new ProfileEditor(draft.withAllergy(allergen, !draft.allergies.contains(allergen)), allergens,
                allergens.indexOf(allergen), false, openedAt);
    }

    /** ✓ on the highlighted allergen toggles it (✓ on Done is handled by the table). */
    public ProfileEditor toggleHighlighted() {
        return onDone() ? this : toggle(allergens.get(highlight));
    }

    public ProfileEditor removeFavourite(int dish) {
        return new ProfileEditor(draft.withFavourite(dish, false), allergens, highlight, false, openedAt);
    }

    public ProfileEditor armForget() {
        return new ProfileEditor(draft, allergens, highlight, true, openedAt);
    }
}
