package dinesense;

import java.util.function.Consumer;

/**
 * Evaluation support (Lecture 8): study task markers and the on-table SUS questionnaire. Part of TableState:
 * every method runs while the TableState lock is held.
 */
final class StudyController {
    private final TableState t;
    Sus sus;                             // null unless the questionnaire is on screen
    private Spin susSpin = Spin.START;   // turning the menu card answers it
    private Consumer<int[]> results = a -> { };
    int task;
    boolean taskRunning;

    StudyController(TableState t) {
        this.t = t;
    }

    void connect(Consumer<int[]> r) {
        results = r;
    }

    /** [ key: the evaluator starts the next study task. */
    void startTask() {
        if (taskRunning) {
            endTask();
        }
        task++;
        taskRunning = true;
        t.log("task_start", "task=" + task);
        t.say("Task " + task + " started", TableState.BannerKind.INFO);
    }

    /** ] key: the evaluator ends the current task. */
    void endTask() {
        if (!taskRunning) {
            return;
        }
        taskRunning = false;
        t.log("task_end", "task=" + task);
        t.say("Task " + task + " finished", TableState.BannerKind.INFO);
    }

    /** Q key: show the end-of-session SUS questionnaire. */
    void startSus() {
        sus = Sus.start(t.now());
        susSpin = t.menuSession >= 0 && !Float.isNaN(t.pie.lastAngle) ? Spin.START.turnTo(t.pie.lastAngle, false)
                : Spin.START;
        t.log("sus_start", "");
    }

    /** The menu card turned: every 30 degrees one step on the 1-5 scale. */
    void turn(float angleDeg, long now) {
        susSpin = susSpin.turnTo(angleDeg, t.settings.invertRotation);
        if (susSpin.steps != 0) {
            sus = sus.step(susSpin.steps, now);
        }
    }

    /** Tap on a value, number keys 1-5. */
    void choose(int value) {
        if (sus != null) {
            sus = sus.choose(value, t.now());
        }
    }

    /** Swipe / arrow keys. */
    void step(int delta) {
        if (sus != null) {
            sus = sus.step(delta, t.now());
        }
    }

    /** ✓ / Enter: confirm this answer; after the 10th, save and close. */
    void next() {
        if (sus == null) {
            return;
        }
        sus = sus.next(t.now());
        if (sus.finished()) {
            int[] answers = sus.answers();
            double score = Sus.score(answers);
            t.log("sus_done", "score=" + score);
            results.accept(answers);
            sus = null;
            t.say(String.format("Thank you! SUS score %.1f", score), TableState.BannerKind.OK);
        }
    }

    /** Backspace: previous statement. */
    void previous() {
        if (sus != null) {
            sus = sus.previous(t.now());
        }
    }
}
