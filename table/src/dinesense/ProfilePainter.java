package dinesense;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

/** The diner's CRUD visuals: "My allergies & favourites" panel, ☆ favourite button, ✎ button. Tappable. */
final class ProfilePainter {
    private static final int TILE_H = 110;
    private static final int GAP = 12;

    private ProfilePainter() {
    }

    static Rectangle panel(Rectangle area) {
        return new Rectangle(area.x + 8, area.y + 8, area.width - 16, area.height - 16);
    }

    static Rectangle allergenTile(int i, int n, Rectangle area) {
        Rectangle p = panel(area);
        int w = (p.width - 48 - (n - 1) * GAP) / n;
        return new Rectangle(p.x + 24 + i * (w + GAP), p.y + 110, w, TILE_H);
    }

    /** Favourite chips, one row per dish, with ✕ to remove. */
    static Rectangle favouriteChip(int i, Rectangle area) {
        Rectangle p = panel(area);
        return new Rectangle(p.x + 24 + (i % 2) * ((p.width - 60) / 2 + 12), p.y + 290 + (i / 2) * 56,
                (p.width - 60) / 2, 46);
    }

    static Rectangle saveButton(Rectangle area) {
        Rectangle p = panel(area);
        return new Rectangle(p.x + 24, p.y + p.height - 78, (p.width - 72) / 3, 56);
    }

    static Rectangle visitButton(Rectangle area) {
        Rectangle s = saveButton(area);
        return new Rectangle(s.x + s.width + 12, s.y, s.width, s.height);
    }

    static Rectangle cancelButton(Rectangle area) {
        Rectangle v = visitButton(area);
        return new Rectangle(v.x + v.width + 12, v.y, v.width, v.height);
    }

    static Rectangle forgetButton(Rectangle area) {
        Rectangle p = panel(area);
        return new Rectangle(p.x + p.width - 24 - 220, p.y + 28, 220, 44);
    }

    /** ☆ / ★ under the dish pie. */
    static Rectangle starButton(Rectangle area) {
        return new Rectangle(area.x + area.width / 2 - 150, area.y + area.height - 58, 300, 50);
    }

    /** ✎ on the order panel. */
    static Rectangle editButton(Rectangle orderPanel) {
        return new Rectangle(orderPanel.x + 12, orderPanel.y + orderPanel.height - 182, orderPanel.width - 24, 50);
    }

    static List<Dish> favourites(ProfileEditor e, Menu menu) {
        List<Dish> list = new ArrayList<>();
        for (int id : e.draft.favourites) {
            if (menu.dish(id) != null) {
                list.add(menu.dish(id));
            }
        }
        return list;
    }

    static void paintEditButton(Graphics2D g, TableState.View v, Rectangle orderPanel) {
        Rectangle b = editButton(orderPanel);
        Draw.panel(g, b.x, b.y, b.width, b.height, Theme.SURFACE_HI);
        Draw.outline(g, b.x, b.y, b.width, b.height, v.visitChanges ? Theme.BRASS : Theme.LINE, 1.5f);
        String label = "✎ My allergies & favourites" + (v.visitChanges ? " •" : "");
        Draw.textCentered(g, label, b.x + b.width / 2, b.y + 32, Theme.latin(Font.BOLD, Theme.TEXT_SMALL), Theme.TEXT);
    }

    static void paintStar(Graphics2D g, TableState.View v, Rectangle area) {
        if (!v.pie.open || v.pie.level != PieMenu.Level.DISHES || v.pie.highlight >= v.pieDishes.size()) {
            return;
        }
        boolean fav = v.profile.isFavourite(v.pieDishes.get(v.pie.highlight));
        Rectangle b = starButton(area);
        Draw.panel(g, b.x, b.y, b.width, b.height, fav ? Theme.BRASS : Theme.SURFACE_HI);
        Draw.textCentered(g, fav ? "★ Favourite (tap to remove)" : "☆ Add to my favourites", b.x + b.width / 2, b.y + 33,
                Theme.latin(Font.BOLD, Theme.TEXT_SMALL), fav ? Theme.BG : Theme.TEXT);
    }

    static void paintEditor(Graphics2D g, TableState.View v, Menu menu, Rectangle area) {
        ProfileEditor e = v.editor;
        Rectangle p = panel(area);
        Draw.panel(g, p.x + 4, p.y + 6, p.width, p.height, Theme.alpha(Color.BLACK, 0.4f));
        Draw.panel(g, p.x, p.y, p.width, p.height, Theme.SURFACE);
        Draw.outline(g, p.x, p.y, p.width, p.height, Theme.BRASS, 2f);
        boolean guest = e.draft.isGuest();
        Draw.text(g, guest ? "Your allergies" : e.draft.name + " — allergies & favourites", p.x + 24, p.y + 56,
                Theme.latin(Font.BOLD, Theme.TEXT_BODY + 2), Theme.TEXT);
        Draw.text(g, guest ? "For this visit only. Tap what you are allergic to." : "Tap to change. Turn the card + ✓ works too.",
                p.x + 24, p.y + 90, Theme.latin(Font.PLAIN, Theme.TEXT_SMALL), Theme.MUTED);
        if (!guest) {
            Rectangle f = forgetButton(area);
            Draw.panel(g, f.x, f.y, f.width, f.height, e.confirmForget ? Theme.DANGER : Theme.SURFACE_HI);
            Draw.textCentered(g, e.confirmForget ? "Tap again to delete" : "Forget me", f.x + f.width / 2, f.y + 29,
                    Theme.latin(Font.BOLD, Theme.TEXT_SMALL - 2), e.confirmForget ? Color.WHITE : Theme.DANGER);
        }
        int n = e.allergens.size();
        for (int i = 0; i < n; i++) {
            String a = e.allergens.get(i);
            boolean on = e.draft.allergies.contains(a);
            Rectangle t = allergenTile(i, n, area);
            Draw.panel(g, t.x, t.y, t.width, t.height, on ? Theme.DANGER_BG : Theme.SURFACE_HI);
            Draw.outline(g, t.x, t.y, t.width, t.height, i == e.highlight ? Theme.BRASS : on ? Theme.DANGER : Theme.LINE,
                    i == e.highlight ? 3f : 1.5f);
            Draw.textCentered(g, on ? "⚠" : "○", t.x + t.width / 2, t.y + 46, Theme.latin(Font.BOLD, 30),
                    on ? Theme.DANGER : Theme.MUTED);
            Draw.textCentered(g, a, t.x + t.width / 2, t.y + 86, Theme.latin(Font.BOLD, Theme.TEXT_SMALL),
                    on ? Theme.TEXT : Theme.MUTED);
        }
        Draw.text(g, "Favourites", p.x + 24, p.y + 268, Theme.latin(Font.BOLD, Theme.TEXT_SMALL), Theme.MUTED);
        List<Dish> favs = favourites(e, menu);
        if (favs.isEmpty()) {
            Draw.text(g, "None yet — tap ☆ on a dish in the menu", p.x + 24, p.y + 316,
                    Theme.latin(Font.PLAIN, Theme.TEXT_SMALL), Theme.MUTED);
        }
        for (int i = 0; i < favs.size() && i < 6; i++) {
            Rectangle c = favouriteChip(i, area);
            Draw.panel(g, c.x, c.y, c.width, c.height, Theme.SURFACE_HI);
            Font font = Theme.latin(Font.BOLD, Theme.TEXT_SMALL - 2);
            Draw.text(g, Draw.fit(g, "★ " + favs.get(i).nameEn, font, c.width - 50), c.x + 14, c.y + 30, font, Theme.BRASS);
            Draw.textRight(g, "✕", c.x + c.width - 14, c.y + 30, font, Theme.MUTED);
        }
        if (!guest) { // the consent text, right above the Save button
            Font small = Theme.latin(Font.PLAIN, 15);
            List<String> lines = Draw.wrap(g, "Saving keeps these at this restaurant so we can warn you next time."
                    + " You can delete them any time with Forget me.", small, p.width - 48, 2);
            int y = p.y + p.height - 92 - (lines.size() - 1) * 20;
            for (String line : lines) {
                Draw.text(g, line, p.x + 24, y, small, Theme.MUTED);
                y += 20;
            }
        }
        button(g, saveButton(area), guest ? "—" : "Save for next visits", guest ? Theme.SURFACE : Theme.OK,
                guest ? Theme.MUTED : Theme.BG);
        button(g, visitButton(area), "Just this visit", e.onDone() ? Theme.BRASS : Theme.SURFACE_HI,
                e.onDone() ? Theme.BG : Theme.TEXT);
        button(g, cancelButton(area), "Cancel", Theme.SURFACE_HI, Theme.TEXT);
    }

    private static void button(Graphics2D g, Rectangle r, String label, Color fill, Color ink) {
        Draw.panel(g, r.x, r.y, r.width, r.height, fill);
        Font font = Theme.latin(Font.BOLD, Theme.TEXT_SMALL - 1);
        Draw.textCentered(g, Draw.fit(g, label, font, r.width - 12), r.x + r.width / 2, r.y + 35, font, ink);
    }
}
