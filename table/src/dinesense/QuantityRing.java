package dinesense;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.geom.Arc2D;

/**
 * The quantity dial drawn around a turned card: one tick per possible portion (filled up to the quantity),
 * a big number in the middle, a thin arc showing progress to the next step, and a short pulse on each step.
 */
final class QuantityRing {
    private static final float PULSE = 0.18f;

    private QuantityRing() {
    }

    /**
     * @param progress -1..1: share of the next step already turned (negative = counter-clockwise)
     * @param stepAt   millis of the last step, for the pulse
     */
    static void paint(Graphics2D g, int cx, int cy, int radius, int quantity, int max, Color accent, float progress,
                      long stepAt, long now, float appear) {
        float pulse = 1f + PULSE * (1f - Theme.ease(stepAt, now));
        int r = Math.round(radius * pulse);
        boolean empty = quantity == 0;
        Color ink = empty ? Theme.MUTED : accent;

        Draw.dot(g, cx, cy, r, Theme.alpha(empty ? Theme.SURFACE : Theme.SURFACE_HI, 0.92f * appear));
        g.setStroke(new BasicStroke(Math.max(5f, r / 18f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < max; i++) { // ticks clockwise from 12 o'clock
            double a = Math.toRadians(-90 + i * 360.0 / max);
            int tick = Math.max(10, r / 6);
            int x1 = cx + (int) Math.round(Math.cos(a) * (r - 4 - tick));
            int y1 = cy + (int) Math.round(Math.sin(a) * (r - 4 - tick));
            int x2 = cx + (int) Math.round(Math.cos(a) * (r - 4));
            int y2 = cy + (int) Math.round(Math.sin(a) * (r - 4));
            g.setColor(Theme.alpha(i < quantity ? accent : Theme.LINE, appear));
            g.drawLine(x1, y1, x2, y2);
        }
        if (progress != 0f) { // how far towards the next step the card has been turned
            g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(Theme.alpha(Theme.TEXT, 0.7f * appear));
            g.draw(new Arc2D.Float(cx - r - 8, cy - r - 8, 2 * r + 16, 2 * r + 16, 90,
                    -progress * 360f / max, Arc2D.OPEN));
        }
        g.setStroke(new BasicStroke(1f));
        int size = Math.max(Theme.TEXT_HERO - 6, Math.round(r * 0.7f)); // the number grows with the dial
        Draw.textCentered(g, String.valueOf(quantity), cx, cy + size * 36 / 100, Theme.latin(Font.BOLD, size),
                Theme.alpha(empty ? Theme.MUTED : Theme.TEXT, appear));
        if (empty) {
            Draw.textCentered(g, "↻ turn", cx, cy + r + 30, Theme.latin(Font.BOLD, Theme.TEXT_SMALL),
                    Theme.alpha(ink, appear));
        }
    }
}
