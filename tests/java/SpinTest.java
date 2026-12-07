import dinesense.Spin;

/** Angle wrap-around, jitter, stepping and clamping for turning a card. */
public final class SpinTest {
    private static int checks;
    private static int failures;

    static void check(String name, boolean ok) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + name);
        }
    }

    static boolean near(float a, float b) {
        return Math.abs(a - b) < 1e-3;
    }

    /** Turns from start through each angle; returns total steps. */
    static int turn(boolean invert, float... angles) {
        Spin s = Spin.START;
        int steps = 0;
        for (float a : angles) {
            s = s.turnTo(a, invert);
            steps += s.steps;
        }
        return steps;
    }

    public static void main(String[] args) {
        check("delta simple", near(Spin.delta(10, 40), 30));
        check("delta wraps forward 350 -> 10", near(Spin.delta(350, 10), 20));
        check("delta wraps back 10 -> 350", near(Spin.delta(10, 350), -20));
        check("delta 180 stays 180", near(Spin.delta(0, 180), 180));
        check("delta -180 becomes 180", near(Spin.delta(180, 0), 180));
        check("delta over a full turn", near(Spin.delta(0, 725), 5));

        check("first reading only sets the start", turn(false, 200) == 0);
        check("30 degrees clockwise = +1", turn(false, 0, 30) == 1);
        check("29 degrees = nothing yet", turn(false, 0, 29) == 0);
        check("counter-clockwise = -1", turn(false, 0, -30) == -1);
        check("crossing 0/360 does not jump", turn(false, 345, 355, 5, 15) == 1);
        check("crossing 360/0 backwards", turn(false, 15, 5, 355, 345) == -1);
        check("90 degrees in small steps = +3", turn(false, 0, 15, 30, 45, 60, 75, 90) == 3);
        check("90 degrees in one go = +3", turn(false, 0, 90) == 3);
        check("back and forth cancels", turn(false, 0, 20, 0, 20, 0) == 0);
        check("jitter under 2 degrees ignored", turn(false, 0, 1.5f, 0, 1.5f, 0) == 0);
        check("slow 1-degree turns still add up", turn(false, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16,
                17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31) == 1);
        check("invert flips the direction", turn(true, 0, 60) == -2);
        check("radian rounding still counts: 29.99997 = +1", turn(false, 0, 29.99997f) == 1);
        check("radian rounding: 60 in 10s with float noise = +2", turn(false, 0, 10.000015f, 19.999985f, 29.99997f,
                40f, 49.99997f, 59.99997f) == 2);
        check("rounding backwards too", turn(false, 0, -29.99997f) == -1);
        Spin partial = Spin.START.turnTo(0, false).turnTo(45, false);
        check("remainder kept for the next step", partial.steps == 1 && near(partial.accumulated, 15));

        check("clamp up", Spin.clamp(3, 2, 0, 10) == 5);
        check("clamp at max", Spin.clamp(9, 5, 0, 10) == 10);
        check("clamp at 0", Spin.clamp(1, -4, 0, 10) == 0);

        System.out.println(failures == 0 ? "PASS (" + checks + " checks)" : failures + " of " + checks + " FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }
}
