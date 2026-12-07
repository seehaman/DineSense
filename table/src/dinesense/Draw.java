package dinesense;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;

/** Small drawing helpers shared by the table screen painters. */
final class Draw {
    private Draw() {
    }

    static void panel(Graphics2D g, int x, int y, int w, int h, Color fill) {
        g.setColor(fill);
        g.fill(new RoundRectangle2D.Float(x, y, w, h, Theme.RADIUS, Theme.RADIUS));
    }

    static void outline(Graphics2D g, int x, int y, int w, int h, Color color, float width) {
        g.setColor(color);
        g.setStroke(new BasicStroke(width));
        g.draw(new RoundRectangle2D.Float(x, y, w, h, Theme.RADIUS, Theme.RADIUS));
        g.setStroke(new BasicStroke(1f));
    }

    /** Text with its baseline at y. Returns the width drawn. */
    static int text(Graphics2D g, String text, int x, int y, Font font, Color color) {
        g.setFont(font);
        g.setColor(color);
        g.drawString(text, x, y);
        return g.getFontMetrics().stringWidth(text);
    }

    /** Text ending at x (used for prices and Arabic names). */
    static void textRight(Graphics2D g, String text, int right, int y, Font font, Color color) {
        g.setFont(font);
        int w = g.getFontMetrics().stringWidth(text);
        text(g, text, right - w, y, font, color);
    }

    static void textCentered(Graphics2D g, String text, int cx, int y, Font font, Color color) {
        g.setFont(font);
        int w = g.getFontMetrics().stringWidth(text);
        text(g, text, cx - w / 2, y, font, color);
    }

    /** Cuts text with "…" so it fits in maxWidth. */
    static String fit(Graphics2D g, String text, Font font, int maxWidth) {
        FontMetrics fm = g.getFontMetrics(font);
        if (fm.stringWidth(text) <= maxWidth) {
            return text;
        }
        String cut = text;
        while (cut.length() > 1 && fm.stringWidth(cut + "…") > maxWidth) {
            cut = cut.substring(0, cut.length() - 1);
        }
        return cut + "…";
    }

    /** Word-wraps text into lines no wider than maxWidth, at most maxLines (the last one ends with …). */
    static List<String> wrap(Graphics2D g, String text, Font font, int maxWidth, int maxLines) {
        FontMetrics fm = g.getFontMetrics(font);
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (fm.stringWidth(candidate) <= maxWidth || line.length() == 0) {
                line = new StringBuilder(candidate);
            } else {
                lines.add(line.toString());
                line = new StringBuilder(word);
            }
        }
        if (line.length() > 0) {
            lines.add(line.toString());
        }
        if (lines.size() > maxLines) {
            List<String> cut = new ArrayList<>(lines.subList(0, maxLines));
            cut.set(maxLines - 1, fit(g, cut.get(maxLines - 1) + " …", font, maxWidth));
            return cut;
        }
        return lines;
    }

    /** A pill-shaped badge; returns its width so badges can be laid out in a row. */
    static int badge(Graphics2D g, String label, int x, int y, Color fill, Color textColor) {
        Font font = Theme.latin(Font.BOLD, Theme.TEXT_SMALL);
        FontMetrics fm = g.getFontMetrics(font);
        int w = fm.stringWidth(label) + 20;
        int h = fm.getHeight() + 4;
        g.setColor(fill);
        g.fill(new RoundRectangle2D.Float(x, y, w, h, h, h));
        text(g, label, x + 10, y + fm.getAscent() + 2, font, textColor);
        return w;
    }

    static int badgeHeight(Graphics2D g) {
        return g.getFontMetrics(Theme.latin(Font.BOLD, Theme.TEXT_SMALL)).getHeight() + 4;
    }

    /** One badge per allergen; conflicting ones are red. Returns the height used (0 when there are none). */
    static int allergenBadges(Graphics2D g, Dish dish, Profile profile, int x, int y, int maxWidth) {
        int cx = x;
        int row = y;
        for (String allergen : dish.allergens) {
            boolean conflict = profile.allergies.contains(allergen);
            String label = (conflict ? "⚠ " : "") + allergen;
            int w = g.getFontMetrics(Theme.latin(Font.BOLD, Theme.TEXT_SMALL)).stringWidth(label) + 20;
            if (cx + w > x + maxWidth && cx > x) {
                cx = x;
                row += badgeHeight(g) + 6;
            }
            cx += badge(g, label, cx, row, conflict ? Theme.DANGER : Theme.BADGE,
                    conflict ? Color.WHITE : Theme.TEXT) + 6;
        }
        return dish.allergens.isEmpty() ? 0 : row - y + badgeHeight(g);
    }

    static void dot(Graphics2D g, int cx, int cy, int r, Color color) {
        g.setColor(color);
        g.fillOval(cx - r, cy - r, 2 * r, 2 * r);
    }
}
