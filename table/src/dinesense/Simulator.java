package dinesense;

import java.awt.event.KeyEvent;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Simulator mode (--sim): plays reacTIVision with the keyboard, through the same TableState calls TUIO makes.
 *   Shift+0..9         place / lift dish card 0-9      Shift+Q W E R   dish cards 10-13
 *   N                  place / lift the NAVIGATOR      Left / Right    turn the navigator 15 degrees
 *   A / D              turn the last placed dish card 15 degrees
 * Enter (OK), Backspace (back) and the profile keys are handled by Main.Keys.
 */
public final class Simulator {
    public static final float TURN_DEG = 15f;
    private static final long SESSION_BASE = 1_000_000L; // never clashes with reacTIVision session ids
    private static final long NAVIGATOR_SESSION = SESSION_BASE - 1;
    private static final float[][] SPOTS = { // where simulated cards lie (0..1 of the table)
        {0.22f, 0.25f}, {0.72f, 0.25f}, {0.22f, 0.72f}, {0.72f, 0.72f}, {0.47f, 0.48f}, {0.47f, 0.15f},
    };
    private static final int[] LETTER_MARKERS = {KeyEvent.VK_Q, KeyEvent.VK_W, KeyEvent.VK_E, KeyEvent.VK_R};

    private final TableState state;
    private final Map<Integer, float[]> onTable = new LinkedHashMap<>(); // marker -> {x, y, angle}
    private boolean navigatorDown;
    private float navigatorAngle;
    private int selected = -1;

    public Simulator(TableState state) {
        this.state = state;
    }

    /** @return true when the key was a simulator key */
    public boolean handle(KeyEvent e) {
        int code = e.getKeyCode();
        if (e.isShiftDown()) {
            int marker = markerFor(code);
            if (marker >= 0) {
                toggleCard(marker);
                return true;
            }
        }
        switch (code) {
            case KeyEvent.VK_N:
                toggleNavigator();
                return true;
            case KeyEvent.VK_LEFT:
            case KeyEvent.VK_RIGHT:
                if (!navigatorDown) {
                    return false; // without the navigator, arrows change the category (Main.Keys)
                }
                navigatorAngle = Slices.normalize360(navigatorAngle + (code == KeyEvent.VK_RIGHT ? TURN_DEG : -TURN_DEG));
                state.moveCard(NAVIGATOR_SESSION, 0.5f, 0.5f, navigatorAngle);
                return true;
            case KeyEvent.VK_A:
            case KeyEvent.VK_D:
                turnSelected(code == KeyEvent.VK_D ? TURN_DEG : -TURN_DEG);
                return true;
            default:
                return false;
        }
    }

    public boolean navigatorDown() {
        return navigatorDown;
    }

    static int markerFor(int code) {
        if (code >= KeyEvent.VK_0 && code <= KeyEvent.VK_9) {
            return code - KeyEvent.VK_0;
        }
        for (int i = 0; i < LETTER_MARKERS.length; i++) {
            if (code == LETTER_MARKERS[i]) {
                return 10 + i;
            }
        }
        return -1;
    }

    private void toggleCard(int marker) {
        long session = SESSION_BASE + marker;
        if (onTable.containsKey(marker)) {
            onTable.remove(marker);
            state.liftCard(session);
            selected = onTable.isEmpty() ? -1 : onTable.keySet().stream().reduce((a, b) -> b).orElse(-1);
            return;
        }
        float[] spot = freeSpot();
        onTable.put(marker, new float[] {spot[0], spot[1], 0f});
        state.placeCard(session, marker, spot[0], spot[1], 0f);
        state.moveCard(session, spot[0], spot[1], 0f); // like TUIO: the first update carries the real angle
        selected = marker;
    }

    private void toggleNavigator() {
        navigatorDown = !navigatorDown;
        if (navigatorDown) {
            navigatorAngle = 0f;
            state.placeCard(NAVIGATOR_SESSION, PieMenu.NAVIGATOR_MARKER_ID, 0.5f, 0.5f, 0f);
            state.moveCard(NAVIGATOR_SESSION, 0.5f, 0.5f, navigatorAngle);
        } else {
            state.liftCard(NAVIGATOR_SESSION);
        }
    }

    private void turnSelected(float deg) {
        if (selected < 0) {
            return;
        }
        float[] card = onTable.get(selected);
        float angle = Slices.normalize360(card[2] + deg);
        onTable.put(selected, new float[] {card[0], card[1], angle});
        state.moveCard(SESSION_BASE + selected, card[0], card[1], angle);
    }

    /** First spot no simulated card is lying on. */
    private float[] freeSpot() {
        for (float[] spot : SPOTS) {
            boolean used = onTable.values().stream().anyMatch(c -> c[0] == spot[0] && c[1] == spot[1]);
            if (!used) {
                return spot;
            }
        }
        return SPOTS[onTable.size() % SPOTS.length];
    }
}
