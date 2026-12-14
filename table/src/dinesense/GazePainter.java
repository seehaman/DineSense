package dinesense;

import java.awt.BasicStroke;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.geom.Arc2D;

/** Gaze visuals: the calibration dots (with a ring that fills), the optional gaze dot, the gaze status. */
final class GazePainter {
    private static final int DOT_R = 16;

    private GazePainter() {
    }

    static void paint(Graphics2D g, GazeController.Snapshot s, int w, int h) {
        if (s.dot != null) {
            g.setColor(Theme.alpha(Theme.BG, 0.92f));
            g.fillRect(0, 0, w, h);
            int cx = Math.round(s.dot[0] * w);
            int cy = Math.round(s.dot[1] * h);
            Draw.dot(g, cx, cy, DOT_R, Theme.BRASS);
            Draw.dot(g, cx, cy, 4, Theme.BG);
            g.setColor(Theme.TEXT);
            g.setStroke(new BasicStroke(3f));
            g.draw(new Arc2D.Float(cx - DOT_R - 10, cy - DOT_R - 10, 2 * DOT_R + 20, 2 * DOT_R + 20, 90,
                    -360f * s.dotProgress, Arc2D.OPEN));
            g.setStroke(new BasicStroke(1f));
            Draw.textCentered(g, "Look at the dot  (" + (s.dotIndex + 1) + " / " + GazeController.DOTS.length + ")",
                    w / 2, h / 2 + (s.dot[1] == 0.5f ? 70 : 0), Theme.latin(Font.BOLD, Theme.TEXT_BODY), Theme.MUTED);
            return;
        }
        if (!Float.isNaN(s.x)) { // J: where the table thinks you are looking
            int gx = Math.round(s.x * w);
            int gy = Math.round(s.y * h);
            Draw.dot(g, gx, gy, 22, Theme.alpha(Theme.INFO, 0.35f));
            Draw.dot(g, gx, gy, 6, Theme.INFO);
            Draw.text(g, s.target, gx + 26, gy + 6, Theme.latin(Font.BOLD, 16), Theme.INFO);
        }
    }

    /** "gaze: calibrated" under the status bar, left of the table area. */
    static void paintStatus(Graphics2D g, GazeController.Snapshot s, int x, int y) {
        Draw.text(g, "gaze: " + s.status, x, y, Theme.latin(Font.PLAIN, 14), Theme.MUTED);
    }
}
