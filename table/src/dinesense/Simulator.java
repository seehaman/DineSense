package dinesense;

import java.awt.event.KeyEvent;

/**
 * Simulator mode (--sim): plays reacTIVision with the keyboard, through the same TableState calls TUIO makes.
 *   N               put down / lift the menu card
 *   Left / Right    turn the menu card 15 degrees
 *   F fake face match (cycles profiles)   E fake confusion   S fake "food served"   P cycle party size
 * Enter (✓), Esc (✗), Backspace (back) and the customer keys are handled by Main.Keys.
 */
public final class Simulator {
    public static final float TURN_DEG = 15f;
    private static final long SESSION = 1_000_000L; // never clashes with reacTIVision session ids

    private final TableState state;
    private boolean cardDown;
    private int face = -1;
    private float angle;

    public Simulator(TableState state) {
        this.state = state;
    }

    /** @return true when the key was a simulator key */
    public boolean handle(KeyEvent e) {
        int code = e.getKeyCode();
        switch (code) {
            case KeyEvent.VK_N:
                toggleCard();
                return true;
            case KeyEvent.VK_F: // fake face match: the next non-Guest profile
                face = (face + 1) % state.profiles().size();
                if (state.profiles().get(face).name.equals(Profile.GUEST)) {
                    face = (face + 1) % state.profiles().size();
                }
                state.faceSeen(state.profiles().get(face).name, 0.9f);
                return true;
            case KeyEvent.VK_E: // fake sustained confusion
                state.expression("fear");
                state.confusion();
                return true;
            case KeyEvent.VK_S:
                state.served();
                return true;
            case KeyEvent.VK_P:
                state.cycleParty();
                return true;
            default:
                break;
        }
        if ((code == KeyEvent.VK_LEFT || code == KeyEvent.VK_RIGHT) && cardDown) {
            angle = Slices.normalize360(angle + (code == KeyEvent.VK_RIGHT ? TURN_DEG : -TURN_DEG));
            state.moveCard(SESSION, 0.5f, 0.5f, angle);
            return true;
        }
        return false; // without the card, arrows change the category (Main.Keys)
    }

    private void toggleCard() {
        cardDown = !cardDown;
        if (cardDown) {
            angle = 0f;
            state.placeCard(SESSION, state.settings.simulatedMenuMarker(), 0.5f, 0.5f, 0f);
            state.moveCard(SESSION, 0.5f, 0.5f, angle); // like TUIO: the first update carries the real angle
        } else {
            state.liftCard(SESSION);
        }
    }
}
