package dinesense;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;

/**
 * Visibility of system status (Nielsen heuristic 1): who the table thinks you are, which menu is on,
 * whether markers and the Python brain are connected, and the last gesture it understood.
 */
final class StatusBar {
    private static final int GAP = 36;

    private StatusBar() {
    }

    static void paint(Graphics2D g, TableState.View v, int w, int h) {
        g.setColor(Theme.SURFACE);
        g.fillRect(0, 0, w, h);
        g.setColor(Theme.LINE);
        g.drawLine(0, h - 1, w, h - 1);

        int x = 24;
        x = brand(g, x, h);
        x = chip(g, x, h, "CUSTOMER", v.profile.name + (v.profileManual ? " (key)" : ""),
                v.profile.name.equals(Profile.GUEST) ? Theme.TEXT : Theme.BRASS, null);
        x = chip(g, x, h, "MENU", v.mode.label + (v.modeManual ? " (key)" : ""), Theme.TEXT, null);
        if (v.simulated) {
            x = chip(g, x, h, "MARKERS", "Simulator (K keys)", Theme.TEXT, Theme.INFO);
        } else {
            x = chip(g, x, h, "MARKERS", v.tuioAlive ? "Connected" : "No signal", Theme.TEXT,
                    v.tuioAlive ? Theme.OK : Theme.DANGER);
        }
        x = chip(g, x, h, "GESTURES", v.brainConnected ? "Connected" : "Waiting", Theme.TEXT,
                v.brainConnected ? Theme.OK : Theme.DANGER);
        chip(g, x, h, "LAST GESTURE", v.lastGesture, Theme.TEXT, null);
    }

    private static int brand(Graphics2D g, int x, int h) {
        int w = Draw.text(g, "DineSense", x, h / 2 + 12, Theme.latin(Font.BOLD, Theme.TEXT_TITLE - 4), Theme.BRASS);
        return x + w + GAP + 8;
    }

    /** Small caps label over a large value, with an optional status dot. Returns the next x. */
    private static int chip(Graphics2D g, int x, int h, String label, String value, Color valueColor, Color dot) {
        Draw.text(g, label, x, h / 2 - 10, Theme.latin(Font.BOLD, 14), Theme.MUTED);
        int vx = x;
        if (dot != null) {
            Draw.dot(g, x + 7, h / 2 + 12, 7, dot);
            vx += 22;
        }
        int vw = Draw.text(g, value, vx, h / 2 + 20, Theme.latin(Font.BOLD, Theme.TEXT_BODY), valueColor);
        int lw = g.getFontMetrics(Theme.latin(Font.BOLD, 14)).stringWidth(label);
        return Math.max(vx + vw, x + lw) + GAP;
    }
}
