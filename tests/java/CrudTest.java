import dinesense.Menu;
import dinesense.Mode;
import dinesense.PieMenu;
import dinesense.Profile;
import dinesense.ProfileBook;
import dinesense.TablePanel;
import dinesense.TableState;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;

/** CRUD by context: the recognised diner edits their own record (with consent), staff edit all. */
public final class CrudTest {
    private static int checks;
    private static int failures;
    static final long[] NOW = {70_000_000};

    static void check(String name, boolean ok) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + name);
        }
    }

    public static void main(String[] args) throws Exception {
        Menu menu = Menu.load(Paths.get("menu.csv"));
        List<Profile> original = Profile.load(Paths.get("profiles.csv"));
        check("device column is read", original.get(0).device.equals("Mona"));

        // ---- ProfileBook: save / load / validate ----
        Path dir = Files.createTempDirectory("crud");
        Path file = dir.resolve("profiles.csv");
        ProfileBook.save(original, file);
        List<Profile> again = Profile.load(file);
        check("save + load round trip keeps everything", again.size() == original.size()
                && again.get(0).device.equals("Mona") && again.get(0).allergies.equals(Set.of("nuts"))
                && again.get(1).favourites.equals(Set.of(5, 7)));
        check("no temp file left", !Files.exists(dir.resolve("profiles.csv.tmp")));
        check("current file is valid", ProfileBook.problems(original, menu).isEmpty());
        List<Profile> bad = new ArrayList<>(original);
        bad.add(new Profile("mona", "", Set.of("peanuts"), Set.of(99)));
        List<String> problems = ProfileBook.problems(bad, menu);
        check("duplicate name, unknown allergen, unknown dish caught", problems.size() == 3);
        check("bad name caught", !ProfileBook.problems(List.of(new Profile("../x", Set.of(), Set.of()),
                Profile.guest()), menu).isEmpty());
        check("Guest must stay", ProfileBook.problems(List.of(original.get(0)), menu).contains("The Guest profile must stay"));
        check("allergen list from the menu", ProfileBook.allergens(menu).equals(
                List.of("dairy", "egg", "gluten", "nuts", "sesame")));
        check("upsert adds before Guest", ProfileBook.upsert(original, new Profile("Laila", Set.of(), Set.of()))
                .get(2).name.equals("Laila"));
        check("remove keeps Guest", ProfileBook.remove(original, "Guest").size() == original.size());

        // ---- diners ----
        List<List<Profile>> saved = new ArrayList<>();
        List<String> logs = new ArrayList<>();
        TableState s = new TableState(menu, original, Mode.DINNER, () -> NOW[0], o -> { });
        s.connectProfiles(saved::add);
        s.connect(dinesense.HelpListener.NONE, (e, c, d) -> logs.add(e + "|" + d));
        TablePanel panel = new TablePanel(s);
        panel.setSize(1440, 900);
        new File("tests/results").mkdirs();

        s.openProfileEditor();
        s.editorToggle("nuts");
        check("guest panel shows the change in the draft", s.view().editor.draft.allergies.contains("nuts"));
        s.editorFinish(true);
        check("a guest's allergies apply for this visit, never saved", s.view().profile.allergies.contains("nuts")
                && saved.isEmpty() && s.view().visitChanges);
        s.changeQuantity(menu.dish(9), 1);
        s.confirm();
        check("guest with a nut allergy now gets the warning", s.view().awaitingSendAnyway);
        s.cancel();

        s.brainProfile("Mona");
        check("Mona from Bluetooth: her saved record", s.view().profile.name.equals("Mona")
                && !s.view().visitChanges);
        s.placeCard(1, 2, 0.5f, 0.5f, 0);
        s.gesture("swipe_right", 0.9f); // Main dishes
        s.gesture("check", 0.9f);
        s.gesture("swipe_right", 0.9f);
        s.gesture("swipe_right", 0.9f); // third dish
        int dish = s.view().pieDishes.get(s.view().pie.highlight).markerId;
        s.toggleFavourite();
        check("☆ adds the highlighted dish to favourites", s.view().profile.favourites.contains(dish)
                && s.view().visitChanges && saved.isEmpty());
        check("the dish pie re-orders favourites first", s.view().pieDishes.get(0).markerId == 4
                && s.view().profile.isFavourite(s.view().pieDishes.get(s.view().pie.highlight)));
        NOW[0] += 500;
        snapshot(panel, "crud-1-star");
        s.liftCard(1);

        s.openProfileEditor();
        s.editorToggle("dairy");
        s.editorRemoveFavourite(6);
        NOW[0] += 500;
        snapshot(panel, "crud-2-editor");
        s.editorCancel();
        check("Cancel discards", !s.view().profile.allergies.contains("dairy") && s.view().profile.favourites.contains(6));

        s.openProfileEditor();
        s.editorToggle("dairy");
        s.editorRemoveFavourite(6);
        s.editorFinish(true);
        Profile mona = saved.get(saved.size() - 1).get(0);
        check("Save for next visits writes Mona's record", saved.size() == 1 && mona.name.equals("Mona")
                && mona.allergies.equals(Set.of("nuts", "dairy")) && !mona.favourites.contains(6)
                && mona.favourites.contains(dish) && mona.device.equals("Mona"));
        check("logged as a saved update", logs.stream().anyMatch(l -> l.startsWith("crud_update|saved=true")));

        s.brainProfile("Karim");
        s.brainProfile("Mona");
        check("Mona comes back with the saved changes", s.view().profile.allergies.contains("dairy"));

        s.openProfileEditor();
        s.forgetMe();
        check("Forget me asks once", s.view().editor != null && s.view().editor.confirmForget);
        s.forgetMe();
        check("second press deletes the record and switches to Guest", s.view().profile.isGuest()
                && saved.get(saved.size() - 1).stream().noneMatch(p -> p.name.equals("Mona")));

        // ---- staff ----
        List<Profile> staff = new ArrayList<>(s.profiles());
        staff.add(0, new Profile("Laila", "Laila Pixel", Set.of("sesame"), Set.of(12)));
        List<String> wrong = s.replaceProfiles(List.of(new Profile("Bad Name 1", Set.of(), Set.of())));
        check("invalid staff edit is refused, nothing changes", !wrong.isEmpty() && s.profiles().size() == 2);
        check("valid staff edit saves", s.replaceProfiles(staff).isEmpty() && s.profiles().get(0).name.equals("Laila")
                && saved.get(saved.size() - 1).size() == 3);
        s.pickProfile(0);
        check("new customer usable at once", s.view().profile.name.equals("Laila")
                && s.view().profile.allergies.contains("sesame"));
        check("deleting the current customer falls back to Guest",
                s.replaceProfiles(ProfileBook.remove(s.profiles(), "Laila")).isEmpty() && s.view().profile.isGuest());

        System.out.println(failures == 0 ? "PASS (" + checks + " checks)" : failures + " of " + checks + " FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }

    static void snapshot(TablePanel panel, String name) throws Exception {
        BufferedImage image = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
        panel.paint(image.getGraphics());
        ImageIO.write(image, "png", new File("tests/results/" + name + ".png"));
    }
}
