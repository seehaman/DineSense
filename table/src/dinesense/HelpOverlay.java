package dinesense;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;

/** Key list shown with H (and at start in simulator mode). */
final class HelpOverlay {
    private static final String[][] TABLE_KEYS = {
        {"1 / 2 / 3", "Customer Mona / Karim / Guest"}, {"0", "Customer from Bluetooth again"},
        {"T", "Breakfast / dinner time"}, {"Enter", "✓ choose / confirm / send"}, {"Esc", "✗ cancel / remove last"},
        {"Backspace", "Back (pie) / previous category"}, {"Q", "SUS questionnaire"},
        {"M / V", "My allergies & favourites / ☆ dish"},
        {"G / J", "Gaze calibration (9 dots) / show gaze dot"},
        {"[  ]", "Start / end study task"}, {"← →", "Previous / next slice or category"},
        {"H", "Call a waiter (HELP)"}, {"K", "Show / hide keys"},
    };
    private static final String[][] SIM_KEYS = {
        {"N", "Put down / lift the menu card"}, {"← →", "Turn the menu card 15°"},
        {"F", "Fake face match (cycles)"}, {"E", "Fake confusion"}, {"S", "Fake food served"},
        {"P", "Party size 1-6 / camera"},
    };

    private HelpOverlay() {
    }

    static void paint(Graphics2D g, TableState.View v, Rectangle area) {
        String[][] sim = v.simulated ? SIM_KEYS : new String[0][];
        int rows = TABLE_KEYS.length + sim.length + (v.simulated ? 1 : 0);
        int w = Math.min(area.width - 40, 620);
        int h = 86 + rows * 38;
        int x = area.x + (area.width - w) / 2;
        int y = area.y + Math.max(10, (area.height - h) / 2);
        Draw.panel(g, x + 4, y + 6, w, h, Theme.alpha(java.awt.Color.BLACK, 0.4f));
        Draw.panel(g, x, y, w, h, Theme.SURFACE_HI);
        Draw.outline(g, x, y, w, h, Theme.BRASS, 1.5f);
        Draw.text(g, "Keys", x + 24, y + 48, Theme.latin(Font.BOLD, Theme.TEXT_TITLE - 4), Theme.BRASS);
        Draw.textRight(g, "K to close", x + w - 24, y + 46, Theme.latin(Font.PLAIN, Theme.TEXT_SMALL), Theme.MUTED);
        int row = y + 92;
        row = rows(g, TABLE_KEYS, x + 24, row);
        if (v.simulated) {
            Draw.text(g, "SIMULATOR", x + 24, row + 4, Theme.latin(Font.BOLD, 16), Theme.INFO);
            rows(g, SIM_KEYS, x + 24, row + 38);
        }
    }

    private static int rows(Graphics2D g, String[][] keys, int x, int y) {
        for (String[] k : keys) {
            Draw.text(g, k[0], x, y, Theme.latin(Font.BOLD, Theme.TEXT_SMALL + 2), Theme.TEXT);
            Draw.text(g, k[1], x + 210, y, Theme.latin(Font.PLAIN, Theme.TEXT_SMALL + 2), Theme.MUTED);
            y += 38;
        }
        return y;
    }
}
