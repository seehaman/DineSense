package dinesense;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Arc2D;
import java.util.ArrayList;
import java.util.List;

/** Draws the navigator's radial menu in the middle of the table. */
final class PiePainter {
    private static final float POP_OUT = 16f;  // highlighted slice moves outwards
    private static final float GAP_DEG = 1.5f;  // space between slices
    static final float HOLE = 0.5f;             // centre circle radius as a share of the pie radius

    private PiePainter() {
    }

    /** One slice: its label and how to colour it. */
    private static final class Slice {
        final String label;
        final String category; // for the icon, level 1 only
        final boolean warn;
        final boolean favourite;
        final boolean available; // served at this time of day

        Slice(String label, String category, boolean warn, boolean favourite, boolean available) {
            this.label = label;
            this.category = category;
            this.warn = warn;
            this.favourite = favourite;
            this.available = available;
        }
    }

    static void paint(Graphics2D g, TableState.View v, Menu menu, Rectangle area) {
        PieMenu pie = v.pie;
        int cx = area.x + area.width / 2;
        int cy = area.y + area.height / 2;
        int radius = radius(area);
        float t = Theme.ease(pie.changedAt, v.now);

        g.setColor(Theme.alpha(Theme.BG, 0.7f)); // dim the cards underneath
        g.fillRoundRect(area.x, area.y, area.width, area.height, Theme.RADIUS, Theme.RADIUS);

        List<Slice> slices = slices(v, menu);
        int n = slices.size();
        int hole = Math.round(radius * HOLE);
        if (pie.level == PieMenu.Level.QUANTITY) {
            paintQuantity(g, v, menu, cx, cy, radius);
            return;
        }
        for (int i = 0; i < n; i++) {
            paintSlice(g, slices.get(i), i, n, i == pie.highlight, cx, cy, radius, hole, t);
        }
        Draw.dot(g, cx, cy, hole - 6, Theme.SURFACE);
        if (v.dwell > 0f) { // dwell progress: hold still to choose
            g.setColor(Theme.BRASS);
            g.setStroke(new BasicStroke(6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Arc2D.Float(cx - hole + 2, cy - hole + 2, 2 * hole - 4, 2 * hole - 4, 90, -360f * v.dwell,
                    Arc2D.OPEN));
            g.setStroke(new BasicStroke(1f));
        }
        if (pie.level == PieMenu.Level.CATEGORIES) {
            centreCategory(g, v, menu, slices.get(Math.min(pie.highlight, n - 1)), cx, cy, hole);
        } else {
            centreDish(g, v, cx, cy, hole);
        }
    }

    static int radius(Rectangle area) {
        return (int) (Math.min(area.width, area.height) * 0.44);
    }

    /** Slice labels in pie order (categories, or dishes then "Back"), for gaze hits. */
    static List<String> sliceNames(TableState.View v) {
        List<String> names = new ArrayList<>();
        if (v.pie.level == PieMenu.Level.CATEGORIES) {
            names.addAll(v.categories);
        } else {
            for (Dish d : v.pieDishes) {
                names.add(d.nameEn);
            }
            names.add("Back");
        }
        return names;
    }

    private static List<Slice> slices(TableState.View v, Menu menu) {
        List<Slice> out = new ArrayList<>();
        if (v.pie.level == PieMenu.Level.CATEGORIES) {
            for (String category : v.categories) {
                List<Dish> dishes = menu.inCategory(category);
                boolean warn = dishes.stream().anyMatch(d -> !d.conflictsWith(v.profile.allergies).isEmpty());
                boolean available = dishes.stream().anyMatch(d -> d.isServedIn(v.mode));
                out.add(new Slice(category, category, warn, false, available));
            }
            return out;
        }
        for (Dish dish : v.pieDishes) {
            out.add(new Slice(dish.nameEn, null, !dish.conflictsWith(v.profile.allergies).isEmpty(),
                    v.profile.isFavourite(dish), dish.isServedIn(v.mode)));
        }
        out.add(new Slice("← Back", null, false, false, true));
        return out;
    }

    private static void paintSlice(Graphics2D g, Slice s, int i, int n, boolean on, int cx, int cy, int radius,
                                   int hole, float t) {
        float size = 360f / n;
        float mid = Slices.centreOf(i, n);
        double rad = Math.toRadians(mid - 90); // 0 degrees = 12 o'clock, clockwise
        float pop = on ? POP_OUT * t : 0f;
        int ox = (int) Math.round(Math.cos(rad) * pop);
        int oy = (int) Math.round(Math.sin(rad) * pop);
        int r = on ? radius + 6 : radius;
        // Java arcs start at 3 o'clock and go counter-clockwise, so convert
        float start = 90f - (i * size) - GAP_DEG / 2;
        Arc2D.Float arc = new Arc2D.Float(cx + ox - r, cy + oy - r, 2 * r, 2 * r, start, -(size - GAP_DEG), Arc2D.PIE);
        Color base = !s.available ? Theme.SURFACE : s.warn ? Theme.DANGER_BG : Theme.SURFACE_HI;
        g.setColor(on ? (s.warn ? Theme.DANGER : Theme.BRASS) : base);
        g.fill(arc);
        if (on) {
            g.setColor(Theme.alpha(Color.WHITE, 0.15f));
            g.setStroke(new BasicStroke(3f));
            g.draw(arc);
            g.setStroke(new BasicStroke(1f));
        }
        int lr = (hole + r) / 2;
        int lx = cx + ox + (int) Math.round(Math.cos(rad) * lr);
        int ly = cy + oy + (int) Math.round(Math.sin(rad) * lr);
        Color ink = on ? Theme.BG : !s.available ? Theme.alpha(Theme.MUTED, 0.7f) : s.warn ? Theme.DANGER : Theme.TEXT;
        if (s.category != null) {
            Icons.category(g, s.category, lx, ly - 22, 34, ink);
        }
        String text = (s.favourite ? "★ " : "") + s.label + (s.warn ? " ⚠" : "");
        Font font = Theme.latin(Font.BOLD, n > 6 ? Theme.TEXT_SMALL : Theme.TEXT_SMALL + 2);
        int maxW = (int) Math.max(90, Math.min(170, 2 * Math.PI * lr / n - 40));
        List<String> lines = Draw.wrap(g, text, font, maxW, 2);
        int y0 = ly + (s.category != null ? 24 : 8) - (lines.size() - 1) * 12;
        for (int k = 0; k < lines.size(); k++) {
            Draw.textCentered(g, lines.get(k), lx, y0 + k * 24, font, ink);
        }
        if (!s.available) {
            Draw.textCentered(g, "not now", lx, y0 + lines.size() * 24, Theme.latin(Font.PLAIN, 16), ink);
        }
    }

    private static void centreCategory(Graphics2D g, TableState.View v, Menu menu, Slice s, int cx, int cy,
                                       int hole) {
        Icons.category(g, s.label, cx, cy - 46, 54, Theme.BRASS);
        Font name = Theme.latin(Font.BOLD, Theme.TEXT_BODY + 2);
        Draw.textCentered(g, Draw.fit(g, s.label, name, 2 * hole - 40), cx, cy + 22, name, Theme.TEXT);
        List<Dish> dishes = menu.inCategory(s.label);
        long now = dishes.stream().filter(d -> d.isServedIn(v.mode)).count();
        String count = now == dishes.size() ? dishes.size() + " dishes"
                : now == 0 ? dishes.get(0).servedLabel() : now + " of " + dishes.size() + " now";
        Draw.textCentered(g, count, cx, cy + 54, Theme.latin(Font.PLAIN, Theme.TEXT_SMALL + 2),
                now == 0 ? Theme.DANGER : Theme.MUTED);
        Draw.textCentered(g, "✓ to choose", cx, cy + 86, Theme.latin(Font.PLAIN, Theme.TEXT_SMALL), Theme.MUTED);
    }

    private static void centreDish(Graphics2D g, TableState.View v, int cx, int cy, int hole) {
        if (v.pie.highlight >= v.pieDishes.size()) {
            Draw.textCentered(g, "← Back", cx, cy, Theme.latin(Font.BOLD, Theme.TEXT_TITLE), Theme.TEXT);
            Draw.textCentered(g, "to categories", cx, cy + 34, Theme.latin(Font.PLAIN, Theme.TEXT_SMALL + 2),
                    Theme.MUTED);
            return;
        }
        Dish dish = v.pieDishes.get(v.pie.highlight);
        int w = 2 * hole - 56;
        int y = cy - hole + 64;
        Font name = Theme.latin(Font.BOLD, Theme.TEXT_BODY);
        for (String line : Draw.wrap(g, dish.nameEn, name, w, 2)) {
            Draw.textCentered(g, line, cx, y, name, Theme.TEXT);
            y += 28;
        }
        // Arabic and the price drawn separately: mixed in one string, bidi would reorder "110 EGP"
        Draw.textCentered(g, dish.nameAr, cx, y + 2, Theme.arabic(Font.PLAIN, Theme.TEXT_SMALL), Theme.MUTED);
        y += 26;
        Draw.textCentered(g, dish.price + " EGP", cx, y + 2, Theme.latin(Font.BOLD, Theme.TEXT_SMALL - 2), Theme.BRASS);
        y += 26;
        Font small = Theme.latin(Font.PLAIN, Theme.TEXT_SMALL - 2);
        for (String line : Draw.wrap(g, String.join(", ", dish.ingredients), small, w, 3)) {
            Draw.textCentered(g, line, cx, y, small, Theme.alpha(Theme.TEXT, 0.85f));
            y += 22;
        }
        boolean conflict = !dish.conflictsWith(v.profile.allergies).isEmpty();
        String allergens = dish.allergens.isEmpty() ? "no common allergens"
                : (conflict ? "⚠ " : "") + String.join(" · ", dish.allergens);
        Draw.textCentered(g, Draw.fit(g, allergens, Theme.latin(Font.BOLD, Theme.TEXT_SMALL - 2), w), cx, y + 6,
                Theme.latin(Font.BOLD, Theme.TEXT_SMALL - 2), conflict ? Theme.DANGER : Theme.OK);
        if (!dish.isServedIn(v.mode)) {
            Draw.textCentered(g, dish.servedLabel(), cx, y + 32, Theme.latin(Font.BOLD, Theme.TEXT_SMALL - 2),
                    Theme.BRASS);
        }
    }

    private static void paintQuantity(Graphics2D g, TableState.View v, Menu menu, int cx, int cy, int radius) {
        Dish dish = menu.dish(v.pie.dishMarker);
        if (dish == null) {
            return;
        }
        boolean conflict = !dish.conflictsWith(v.profile.allergies).isEmpty();
        Draw.dot(g, cx, cy, radius, Theme.alpha(Theme.SURFACE, 0.95f));
        Draw.textCentered(g, dish.nameEn, cx, cy - radius + 56, Theme.latin(Font.BOLD, Theme.TEXT_TITLE - 4),
                Theme.TEXT);
        QuantityRing.paint(g, cx, cy + 10, (int) (radius * 0.55), v.order.quantity(dish.markerId),
                TableState.MAX_QUANTITY, conflict ? Theme.DANGER : Theme.BRASS,
                v.pie.spin.accumulated / Spin.STEP_DEG, v.pieStepAt, v.now, 1f);
        Draw.textCentered(g, "turn ↻ to change  ·  ✓ done  ·  swipe back", cx, cy + radius - 36,
                Theme.latin(Font.PLAIN, Theme.TEXT_SMALL), Theme.MUTED);
        if (conflict) {
            Draw.textCentered(g, "⚠ " + v.profile.name + " is allergic", cx, cy - radius + 92,
                    Theme.latin(Font.BOLD, Theme.TEXT_SMALL + 2), Theme.DANGER);
        }
    }
}
