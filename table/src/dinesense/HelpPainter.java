package dinesense;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Arc2D;

/**
 * Call-for-assistance visuals. The same rectangles are used for drawing and for mouse/touch hit tests, so what you
 * see is exactly what you can tap.
 */
final class HelpPainter {
    static final int BUTTON_W = 190;
    static final int BUTTON_H = 58;
    private static final int CARD_GAP = 24;

    private HelpPainter() {
    }

    /** The always-visible HELP button, top-right corner of the status bar. */
    static Rectangle button(int screenW) {
        return new Rectangle(screenW - BUTTON_W - 16, (TablePanel.STATUS_H - BUTTON_H) / 2, BUTTON_W, BUTTON_H);
    }

    /** One of the three reason cards in the picker. */
    static Rectangle reasonCard(int index, Rectangle area) {
        int n = HelpDesk.Reason.values().length;
        int w = Math.min(240, (area.width - (n + 1) * CARD_GAP) / n);
        int h = 260;
        int total = n * w + (n - 1) * CARD_GAP;
        int x = area.x + (area.width - total) / 2 + index * (w + CARD_GAP);
        int y = area.y + (area.height - h) / 2 + 20;
        return new Rectangle(x, y, w, h);
    }

    /** "Cancel request" on the status card. */
    static Rectangle cancelButton(Rectangle area) {
        Rectangle card = statusCard(area);
        return new Rectangle(card.x + card.width - 230, card.y + card.height - 66, 210, 50);
    }

    private static Rectangle statusCard(Rectangle area) {
        int w = Math.min(area.width - 40, 560);
        return new Rectangle(area.x + (area.width - w) / 2, area.y + 16, w, 186);
    }

    static void paintButton(Graphics2D g, TableState.View v, int screenW) {
        Rectangle b = button(screenW);
        boolean busy = v.help.active();
        boolean offered = !v.offer.isEmpty();
        float pulse = offered ? 0.5f + 0.5f * (float) Math.sin(v.now / 160.0) : 1f; // draws the eye to the offer
        Color fill = busy ? Theme.BRASS : Theme.DANGER;
        Draw.panel(g, b.x, b.y, b.width, b.height, Theme.alpha(fill, 0.75f + 0.25f * pulse));
        if (offered) {
            Draw.outline(g, b.x - 4, b.y - 4, b.width + 8, b.height + 8, Theme.alpha(Color.WHITE, pulse), 3f);
        }
        hand(g, b.x + 32, b.y + b.height / 2, Color.WHITE);
        Draw.text(g, "HELP", b.x + 60, b.y + 30, Theme.latin(Font.BOLD, Theme.TEXT_BODY), Color.WHITE);
        Draw.text(g, "مساعدة", b.x + 62, b.y + 50, Theme.arabic(Font.PLAIN, 16), Color.WHITE);
    }

    /** A raised hand: palm and fingers. */
    private static void hand(Graphics2D g, int cx, int cy, Color c) {
        g.setColor(c);
        g.fillRoundRect(cx - 10, cy - 4, 20, 20, 8, 8);
        for (int i = 0; i < 4; i++) {
            g.fillRoundRect(cx - 10 + i * 5, cy - 18, 4, 16, 4, 4);
        }
        g.fillRoundRect(cx + 9, cy - 4, 6, 12, 4, 4);
    }

    static void paintOffer(Graphics2D g, TableState.View v, int screenW) {
        if (v.offer.isEmpty()) {
            return;
        }
        Rectangle b = button(screenW);
        Font font = Theme.latin(Font.BOLD, Theme.TEXT_SMALL + 2);
        int w = Math.min(screenW - 40, g.getFontMetrics(font).stringWidth(v.offer) + 40);
        int x = b.x + b.width - w;
        int y = b.y + b.height + 14;
        Draw.panel(g, x, y, w, 52, Theme.SURFACE_HI);
        Draw.outline(g, x, y, w, 52, Theme.BRASS, 2f);
        Draw.text(g, v.offer, x + 20, y + 34, font, Theme.TEXT);
    }

    /** The reason picker (CHOOSING) or the request status card (SENT / ACKNOWLEDGED / CANCELLED). */
    static void paintOverlay(Graphics2D g, TableState.View v, Rectangle area) {
        HelpDesk h = v.help;
        if (h.phase == HelpDesk.Phase.CHOOSING) {
            paintPicker(g, v, area);
        } else if (h.phase != HelpDesk.Phase.NONE) {
            paintStatus(g, v, area);
        }
    }

    private static void paintPicker(Graphics2D g, TableState.View v, Rectangle area) {
        g.setColor(Theme.alpha(Theme.BG, 0.85f));
        g.fillRoundRect(area.x, area.y, area.width, area.height, Theme.RADIUS, Theme.RADIUS);
        Draw.textCentered(g, "What do you need help with?", area.x + area.width / 2, area.y + 70,
                Theme.latin(Font.BOLD, Theme.TEXT_TITLE - 2), Theme.TEXT);
        Draw.textCentered(g, "Tap · turn the card · ✓ to choose", area.x + area.width / 2, area.y + 108,
                Theme.latin(Font.PLAIN, Theme.TEXT_SMALL + 2), Theme.MUTED);
        HelpDesk.Reason[] reasons = HelpDesk.Reason.values();
        for (int i = 0; i < reasons.length; i++) {
            Rectangle r = reasonCard(i, area);
            boolean on = reasons[i] == v.help.reason;
            Draw.panel(g, r.x, r.y, r.width, r.height, on ? Theme.BRASS : Theme.SURFACE_HI);
            Color ink = on ? Theme.BG : Theme.TEXT;
            icon(g, reasons[i], r.x + r.width / 2, r.y + 80, ink);
            for (String line : Draw.wrap(g, reasons[i].label, Theme.latin(Font.BOLD, Theme.TEXT_BODY), r.width - 24, 2)) {
                Draw.textCentered(g, line, r.x + r.width / 2, r.y + 170, Theme.latin(Font.BOLD, Theme.TEXT_BODY), ink);
                r.y += 28;
            }
            Draw.textCentered(g, reasons[i].labelAr, r.x + r.width / 2, r.y + 184, Theme.arabic(Font.PLAIN, 18), ink);
        }
        // countdown to the default, so nobody gets stuck
        float p = v.help.defaultProgress(v.now);
        long left = Math.max(0, (HelpDesk.DEFAULT_REASON_MILLIS - (v.now - v.help.openedAt) + 999) / 1000);
        int cx = area.x + area.width / 2;
        int cy = area.y + area.height - 60;
        g.setColor(Theme.LINE);
        g.setStroke(new BasicStroke(5f));
        g.drawOval(cx - 22, cy - 22, 44, 44);
        g.setColor(Theme.BRASS);
        g.draw(new Arc2D.Float(cx - 22, cy - 22, 44, 44, 90, -360f * p, Arc2D.OPEN));
        g.setStroke(new BasicStroke(1f));
        Draw.textCentered(g, String.valueOf(left), cx, cy + 8, Theme.latin(Font.BOLD, Theme.TEXT_SMALL), Theme.TEXT);
        Draw.text(g, "then \"Something else\"", cx + 36, cy + 8, Theme.latin(Font.PLAIN, Theme.TEXT_SMALL), Theme.MUTED);
    }

    private static void icon(Graphics2D g, HelpDesk.Reason reason, int cx, int cy, Color c) {
        g.setColor(c);
        g.setStroke(new BasicStroke(6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        if (reason == HelpDesk.Reason.ALLERGY) { // warning triangle
            g.drawPolygon(new int[] {cx, cx + 42, cx - 42}, new int[] {cy - 40, cy + 34, cy + 34}, 3);
            g.drawLine(cx, cy - 12, cx, cy + 10);
            g.fillOval(cx - 4, cy + 18, 8, 8);
        } else if (reason == HelpDesk.Reason.MENU) { // a pie
            g.drawOval(cx - 40, cy - 40, 80, 80);
            g.drawLine(cx, cy, cx, cy - 40);
            g.drawLine(cx, cy, cx + 38, cy + 14);
            g.drawLine(cx, cy, cx - 30, cy + 27);
        } else {
            Draw.textCentered(g, "?", cx, cy + 30, Theme.latin(Font.BOLD, 90), c);
        }
        g.setStroke(new BasicStroke(1f));
    }

    private static void paintStatus(Graphics2D g, TableState.View v, Rectangle area) {
        HelpDesk h = v.help;
        Rectangle card = statusCard(area);
        Color accent;
        String title;
        String line;
        if (h.phase == HelpDesk.Phase.ACKNOWLEDGED) {
            accent = Theme.OK;
            title = "A waiter is on the way";
            line = h.reason.label;
        } else if (h.phase == HelpDesk.Phase.CANCELLED) {
            accent = Theme.MUTED;
            title = "Request cancelled";
            line = "Press HELP any time";
        } else if (h.escalated()) {
            accent = Theme.DANGER;
            title = "Still waiting — we've alerted the staff again";
            line = h.reason.label + " · waiting " + mmss(v.now - h.sentAt);
        } else {
            accent = Theme.BRASS;
            title = "Request sent";
            line = h.reason.label + " · waiting " + mmss(v.now - h.sentAt);
        }
        Draw.panel(g, card.x + 4, card.y + 6, card.width, card.height, Theme.alpha(Color.BLACK, 0.4f));
        Draw.panel(g, card.x, card.y, card.width, card.height, Theme.SURFACE_HI);
        Draw.outline(g, card.x, card.y, card.width, card.height, accent, 3f);
        hand(g, card.x + 40, card.y + 48, accent);
        Font titleFont = Theme.latin(Font.BOLD, Theme.TEXT_BODY);
        Draw.text(g, Draw.fit(g, title, titleFont, card.width - 90), card.x + 72, card.y + 52, titleFont, Theme.TEXT);
        Draw.text(g, line, card.x + 72, card.y + 86, Theme.latin(Font.PLAIN, Theme.TEXT_SMALL + 2), Theme.MUTED);
        if (h.phase == HelpDesk.Phase.SENT) {
            Rectangle c = cancelButton(area);
            Draw.panel(g, c.x, c.y, c.width, c.height, Theme.SURFACE);
            Draw.outline(g, c.x, c.y, c.width, c.height, Theme.LINE, 1.5f);
            Draw.textCentered(g, "Cancel request", c.x + c.width / 2, c.y + 33, Theme.latin(Font.BOLD, Theme.TEXT_SMALL + 2),
                    Theme.TEXT);
        }
    }

    private static String mmss(long millis) {
        long s = Math.max(0, millis / 1000);
        return String.format("%d:%02d", s / 60, s % 60);
    }
}
