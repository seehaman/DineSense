package dinesense;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

/** Draws a dish card where its marker lies: a ring on the marker and an info card beside it. */
final class DishCardPainter {
    static final int CARD_W = 300; // two boxes fit side by side on the table
    static final int MARKER_R = 62; // quantity ring around the marker
    private static final int PAD = 18;

    private DishCardPainter() {
    }

    /** Where each card's info box goes: beside its marker, avoiding other boxes and markers when possible. */
    static List<Rectangle> layout(Graphics2D g, List<Card> cards, Menu menu, TableState.View v, Rectangle area) {
        List<Rectangle> boxes = new ArrayList<>();
        List<Rectangle> taken = new ArrayList<>();
        for (Card card : cards) {
            taken.add(markerBounds(card, area));
        }
        for (Card card : cards) {
            Dish dish = menu.dish(card.markerId);
            if (dish == null) {
                boxes.add(null);
                continue;
            }
            Rectangle best = place(card, height(g, dish, !dish.conflictsWith(v.profile.allergies).isEmpty()), area,
                    taken);
            boxes.add(best);
            taken.add(best);
        }
        return boxes;
    }

    private static Rectangle markerBounds(Card card, Rectangle area) {
        int mx = area.x + Math.round(card.x * area.width);
        int my = area.y + Math.round(card.y * area.height);
        return new Rectangle(mx - MARKER_R, my - MARKER_R, 2 * MARKER_R, 2 * MARKER_R);
    }

    private static Rectangle place(Card card, int h, Rectangle area, List<Rectangle> taken) {
        Rectangle m = markerBounds(card, area);
        int cx = m.x + MARKER_R;
        int cy = m.y + MARKER_R;
        int[][] candidates = {
            {m.x + m.width + PAD, cy - h / 2}, {m.x - PAD - CARD_W, cy - h / 2},
            {cx - CARD_W / 2, m.y + m.height + PAD}, {cx - CARD_W / 2, m.y - PAD - h},
            {m.x + m.width + PAD, m.y + m.height}, {m.x - PAD - CARD_W, m.y + m.height},
            {m.x + m.width + PAD, m.y - h}, {m.x - PAD - CARD_W, m.y - h},
        };
        Rectangle best = null;
        long bestOverlap = Long.MAX_VALUE;
        for (int[] c : candidates) {
            int x = Math.max(area.x + PAD, Math.min(c[0], area.x + area.width - CARD_W - PAD));
            int y = Math.max(area.y + PAD, Math.min(c[1], area.y + area.height - h - PAD));
            Rectangle box = new Rectangle(x, y, CARD_W, h);
            long overlap = 0;
            for (Rectangle other : taken) {
                Rectangle hit = box.intersection(other);
                if (!hit.isEmpty()) {
                    overlap += (long) hit.width * hit.height;
                }
            }
            if (overlap < bestOverlap) {
                best = box;
                bestOverlap = overlap;
            }
            if (overlap == 0) {
                break;
            }
        }
        return best;
    }

    /** Marker rings first (under everything), then the info boxes. */
    static void paintMarker(Graphics2D g, Card card, Dish dish, TableState.View v, Rectangle area) {
        float t = Theme.ease(card.placedAt, v.now);
        Rectangle m = markerBounds(card, area);
        int r = Math.round(MARKER_R * (0.6f + 0.4f * t));
        int mx = m.x + MARKER_R;
        int my = m.y + MARKER_R;
        if (dish == null) {
            marker(g, mx, my, r, Theme.MUTED, t);
            Draw.textCentered(g, "Unknown card " + card.markerId, mx, my + r + 34,
                    Theme.latin(Font.PLAIN, Theme.TEXT_BODY), Theme.alpha(Theme.MUTED, t));
            return;
        }
        boolean conflict = !dish.conflictsWith(v.profile.allergies).isEmpty();
        QuantityRing.paint(g, mx, my, r, v.order.quantity(dish.markerId), TableState.MAX_QUANTITY,
                conflict ? Theme.DANGER : Theme.BRASS, card.spin.accumulated / Spin.STEP_DEG, card.lastStepAt, v.now, t);
    }

    static void paintBox(Graphics2D g, Card card, Dish dish, TableState.View v, Rectangle box) {
        float t = Theme.ease(card.placedAt, v.now) * (v.order.quantity(dish.markerId) == 0 ? 0.6f : 1f);
        boolean conflict = !dish.conflictsWith(v.profile.allergies).isEmpty();
        Color accent = conflict ? Theme.DANGER : Theme.BRASS;
        int x = box.x;
        int y = box.y + Math.round((1 - t) * 12); // slides up into place as it appears
        int h = box.height;


        Draw.panel(g, x + 4, y + 6, CARD_W, h, Theme.alpha(Color.BLACK, 0.35f * t)); // shadow
        Draw.panel(g, x, y, CARD_W, h, Theme.alpha(conflict ? Theme.DANGER_BG : Theme.SURFACE_HI, t));
        Draw.outline(g, x, y, CARD_W, h, Theme.alpha(accent, t), conflict ? 3f : 1.5f);
        body(g, dish, v.profile, conflict, x + PAD, y + PAD, CARD_W - 2 * PAD, t);
    }

    private static void marker(Graphics2D g, int cx, int cy, int r, Color color, float t) {
        Draw.dot(g, cx, cy, r, Theme.alpha(color, 0.18f * t));
        g.setColor(Theme.alpha(color, t));
        g.setStroke(new BasicStroke(4f));
        g.drawOval(cx - r, cy - r, 2 * r, 2 * r);
        g.setStroke(new BasicStroke(1f));
    }

    private static int height(Graphics2D g, Dish dish, boolean conflict) {
        int inner = CARD_W - 2 * PAD;
        int lines = Draw.wrap(g, String.join(", ", dish.ingredients), Theme.latin(Font.PLAIN, Theme.TEXT_SMALL + 2),
                inner, 3).size();
        int h = PAD + 34 + 34 + lines * 26 + 12 + Draw.badgeHeight(g) * 2 + PAD;
        return conflict ? h + 34 : h;
    }

    private static void body(Graphics2D g, Dish dish, Profile profile, boolean conflict, int x, int y, int w,
                             float t) {
        int row = y + 28;
        Font name = Theme.latin(Font.BOLD, Theme.TEXT_BODY + 2);
        Font priceFont = Theme.latin(Font.BOLD, Theme.TEXT_SMALL + 2);
        String price = dish.price + " EGP";
        int sx = profile.isFavourite(dish) ? Draw.text(g, "★ ", x, row, name, Theme.alpha(Theme.BRASS, t)) : 0;
        Draw.text(g, Draw.fit(g, dish.nameEn, name, w - sx), x + sx, row, name, Theme.alpha(Theme.TEXT, t));
        row += 34;
        Draw.text(g, price, x, row, priceFont, Theme.alpha(Theme.BRASS, t));
        Draw.textRight(g, dish.nameAr, x + w, row, Theme.arabic(Font.PLAIN, Theme.TEXT_BODY),
                Theme.alpha(Theme.MUTED, t));
        row += 8;
        Font small = Theme.latin(Font.PLAIN, Theme.TEXT_SMALL + 2);
        List<String> lines = Draw.wrap(g, String.join(", ", dish.ingredients), small, w, 3);
        for (String line : lines) {
            row += 26;
            Draw.text(g, line, x, row, small, Theme.alpha(Theme.TEXT, 0.85f * t));
        }
        row += 14;
        if (dish.allergens.isEmpty()) {
            Draw.badge(g, "no common allergens", x, row, Theme.alpha(Theme.OK, 0.25f), Theme.OK);
            row += Draw.badgeHeight(g);
        } else {
            row += Draw.allergenBadges(g, dish, profile, x, row, w);
        }
        if (conflict) {
            Draw.text(g, "⚠ " + profile.name + " is allergic", x, row + 30, Theme.latin(Font.BOLD, Theme.TEXT_BODY - 2),
                    Theme.DANGER);
        }
    }
}
