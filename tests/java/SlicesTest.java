import dinesense.Slices;

/** Slice index from an angle, wrap-around and the 5-degree hysteresis. */
public final class SlicesTest {
    private static int checks;
    private static int failures;

    static void check(String name, boolean ok) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + name);
        }
    }

    public static void main(String[] args) {
        check("normalize negative", Slices.normalize360(-30) == 330f);
        check("normalize over 360", Slices.normalize360(725) == 5f);
        check("normalize 360 is 0", Slices.normalize360(360) == 0f);

        check("4 slices: 10 degrees -> 0", Slices.sliceAt(10, 4) == 0);
        check("4 slices: 100 degrees -> 1", Slices.sliceAt(100, 4) == 1);
        check("4 slices: 359 degrees -> 3", Slices.sliceAt(359, 4) == 3);
        check("4 slices: -10 degrees wraps to 3", Slices.sliceAt(-10, 4) == 3);
        check("5 slices: 144 degrees -> 2", Slices.sliceAt(144, 5) == 2);
        check("1 slice is always 0", Slices.sliceAt(270, 1) == 0);
        check("no slices is 0", Slices.sliceAt(90, 0) == 0);

        // 4 slices of 90 degrees; border between 0 and 1 at 90
        check("just past the border keeps the old slice", Slices.sliceWithHysteresis(93, 4, 0, 5) == 0);
        check("more than 5 past the border switches", Slices.sliceWithHysteresis(96, 4, 0, 5) == 1);
        check("coming back inside the 5 keeps the new slice", Slices.sliceWithHysteresis(87, 4, 1, 5) == 1);
        check("coming back further switches back", Slices.sliceWithHysteresis(84, 4, 1, 5) == 0);
        check("hysteresis across 0/360", Slices.sliceWithHysteresis(357, 4, 0, 5) == 0
                && Slices.sliceWithHysteresis(354, 4, 0, 5) == 3);
        check("big jump goes straight to the slice", Slices.sliceWithHysteresis(200, 4, 0, 5) == 2);
        check("centre of slice 1 of 4 is 135", Slices.centreOf(1, 4) == 135f);

        System.out.println(failures == 0 ? "PASS (" + checks + " checks)" : failures + " of " + checks + " FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }
}
