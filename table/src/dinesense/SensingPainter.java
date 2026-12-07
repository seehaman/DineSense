package dinesense;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;

/** Privacy and sensing visuals: face-recognition consent card, "not you? Switch", camera-active icon. */
final class SensingPainter {
    private SensingPainter() {
    }

    private static Rectangle consentCard(Rectangle area) {
        int w = Math.min(area.width - 40, 600);
        return new Rectangle(area.x + (area.width - w) / 2, area.y + area.height / 2 - 170, w, 340);
    }

    static Rectangle allowButton(Rectangle area) {
        Rectangle c = consentCard(area);
        return new Rectangle(c.x + 24, c.y + c.height - 84, c.width / 2 - 36, 60);
    }

    static Rectangle declineButton(Rectangle area) {
        Rectangle c = consentCard(area);
        return new Rectangle(c.x + c.width / 2 + 12, c.y + c.height - 84, c.width / 2 - 36, 60);
    }

    /** "Not you? Switch" chip, top-right corner of the table area. */
    static Rectangle switchButton(Rectangle area) {
        return new Rectangle(area.x + area.width - 300 - 16, area.y + 16, 300, 52);
    }

    static void paintConsent(Graphics2D g, TableState.View v, Rectangle area) {
        if (!v.askFaceConsent) {
            return;
        }
        Rectangle c = consentCard(area);
        g.setColor(Theme.alpha(Theme.BG, 0.8f));
        g.fillRoundRect(area.x, area.y, area.width, area.height, Theme.RADIUS, Theme.RADIUS);
        Draw.panel(g, c.x, c.y, c.width, c.height, Theme.SURFACE_HI);
        Draw.outline(g, c.x, c.y, c.width, c.height, Theme.INFO, 2f);
        camera(g, c.x + 44, c.y + 52, Theme.INFO);
        Draw.text(g, "Recognise you next time?", c.x + 84, c.y + 62, Theme.latin(Font.BOLD, Theme.TEXT_BODY + 2),
                Theme.TEXT);
        String text = "The table can recognise returning customers by face to show your favourites and allergy"
                + " warnings. Only a numeric face code is compared; no photos or video are stored.";
        int y = c.y + 108;
        for (String line : Draw.wrap(g, text, Theme.latin(Font.PLAIN, Theme.TEXT_SMALL + 1), c.width - 48, 4)) {
            Draw.text(g, line, c.x + 24, y, Theme.latin(Font.PLAIN, Theme.TEXT_SMALL + 1), Theme.MUTED);
            y += 28;
        }
        button(g, allowButton(area), "Allow  (Enter)", Theme.INFO, Theme.BG);
        button(g, declineButton(area), "Don't recognise me", Theme.SURFACE, Theme.TEXT);
    }

    static void paintNotYou(Graphics2D g, TableState.View v, Rectangle area) {
        if (!v.notYou) {
            return;
        }
        Rectangle b = switchButton(area);
        Draw.panel(g, b.x, b.y, b.width, b.height, Theme.SURFACE_HI);
        Draw.outline(g, b.x, b.y, b.width, b.height, Theme.BRASS, 2f);
        Draw.textCentered(g, "Not " + v.profile.name + "?  Switch", b.x + b.width / 2, b.y + 34,
                Theme.latin(Font.BOLD, Theme.TEXT_SMALL + 2), Theme.TEXT);
    }

    /** Small camera-active indicator, so diners know when they are being sensed. Returns the width used. */
    static int paintCameraIcon(Graphics2D g, TableState.View v, int x, int y) {
        if (!v.sensing) {
            return 0;
        }
        camera(g, x + 14, y, Theme.OK);
        Draw.text(g, "camera on", x + 34, y + 7, Theme.latin(Font.BOLD, 16), Theme.OK);
        return 130;
    }

    private static void camera(Graphics2D g, int cx, int cy, Color c) {
        g.setColor(c);
        g.setStroke(new BasicStroke(3f));
        g.drawRoundRect(cx - 14, cy - 9, 22, 18, 6, 6);
        g.fillPolygon(new int[] {cx + 8, cx + 16, cx + 16}, new int[] {cy, cy - 7, cy + 7}, 3);
        g.setStroke(new BasicStroke(1f));
    }

    private static void button(Graphics2D g, Rectangle r, String label, Color fill, Color ink) {
        Draw.panel(g, r.x, r.y, r.width, r.height, fill);
        Draw.outline(g, r.x, r.y, r.width, r.height, Theme.LINE, 1.5f);
        Draw.textCentered(g, label, r.x + r.width / 2, r.y + 38, Theme.latin(Font.BOLD, Theme.TEXT_SMALL + 1), ink);
    }
}
