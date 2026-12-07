package dinesense;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;

/** The SUS questionnaire over the whole screen: one statement at a time, five large answer buttons. */
final class SusPainter {
    private static final int GAP = 14;

    private SusPainter() {
    }

    /** Answer button for value 1..5 (shared by drawing and taps). */
    static Rectangle answer(int value, int w, int h) {
        int bw = Math.min(220, (w - 160 - 4 * GAP) / 5);
        int total = 5 * bw + 4 * GAP;
        int x = (w - total) / 2 + (value - 1) * (bw + GAP);
        return new Rectangle(x, h / 2 + 40, bw, 150);
    }

    static void paint(Graphics2D g, TableState.View v, int w, int h) {
        Sus s = v.sus;
        g.setColor(Theme.alpha(Theme.BG, 0.97f));
        g.fillRect(0, 0, w, h);
        Draw.text(g, "A few questions about DineSense", 60, 80, Theme.latin(Font.BOLD, Theme.TEXT_TITLE), Theme.BRASS);
        Draw.textRight(g, (s.item + 1) + " / " + Sus.ITEMS.length, w - 60, 80, Theme.latin(Font.BOLD, Theme.TEXT_TITLE),
                Theme.MUTED);
        for (int i = 0; i < Sus.ITEMS.length; i++) { // progress
            Draw.dot(g, 66 + i * 26, 112, i == s.item ? 7 : 5, i < s.item ? Theme.BRASS : i == s.item ? Theme.TEXT
                    : Theme.LINE);
        }
        Font statement = Theme.latin(Font.BOLD, Theme.TEXT_TITLE + 2);
        int y = h / 2 - 120;
        for (String line : Draw.wrap(g, Sus.ITEMS[s.item], statement, w - 160, 3)) {
            Draw.textCentered(g, line, w / 2, y, statement, Theme.TEXT);
            y += 50;
        }
        for (int value = Sus.MIN; value <= Sus.MAX; value++) {
            Rectangle r = answer(value, w, h);
            boolean on = value == s.value;
            Draw.panel(g, r.x, r.y, r.width, r.height, on ? Theme.BRASS : Theme.SURFACE_HI);
            Draw.textCentered(g, String.valueOf(value), r.x + r.width / 2, r.y + 64, Theme.latin(Font.BOLD, 48),
                    on ? Theme.BG : Theme.TEXT);
            for (String line : Draw.wrap(g, Sus.SCALE[value - 1], Theme.latin(Font.BOLD, Theme.TEXT_SMALL), r.width - 16,
                    2)) {
                Draw.textCentered(g, line, r.x + r.width / 2, r.y + 108, Theme.latin(Font.BOLD, Theme.TEXT_SMALL),
                        on ? Theme.BG : Theme.MUTED);
                r.y += 22;
            }
        }
        Draw.textCentered(g, "Tap · turn the card · ← → then ✓ / Enter to confirm · Backspace = previous", w / 2,
                h - 60, Theme.latin(Font.PLAIN, Theme.TEXT_SMALL + 2), Theme.MUTED);
    }
}
