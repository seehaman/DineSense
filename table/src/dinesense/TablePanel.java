package dinesense;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.util.List;
import javax.swing.JPanel;

/** The table screen: status bar, category menu, the table with dish cards, order summary, message banner. */
public final class TablePanel extends JPanel {
    private static final long serialVersionUID = 1L;
    static final int STATUS_H = 76;
    static final int BANNER_H = 76;
    static final int MENU_W = 380;
    static final int ORDER_W = 360;
    private static final int PAD = 20;

    private final transient TableState state;
    private transient GazeController gaze; // null until Main connects it

    public TablePanel(TableState state) {
        this.state = state;
        addMouseListener(new java.awt.event.MouseAdapter() { // mouse and touch screens
            @Override
            public void mousePressed(java.awt.event.MouseEvent e) {
                tap(e.getX(), e.getY());
            }
        });
        setPreferredSize(new Dimension(1440, 900));
        setBackground(Theme.BG);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        TableState.View v = state.view();
        int w = getWidth();
        int h = getHeight();
        int top = STATUS_H;
        int bodyH = h - STATUS_H - BANNER_H;
        StatusBar.paint(g, v, w, STATUS_H);
        paintMenu(g, v, new Rectangle(PAD, top + PAD, MENU_W - PAD, bodyH - 2 * PAD));
        paintTable(g, v, tableArea(w, h));
        paintOrder(g, v, orderArea(w, h));
        paintBanner(g, v, w, h);
        if (v.editor != null) {
            ProfilePainter.paintEditor(g, v, state.menu, tableArea(w, h));
        }
        HelpPainter.paintOverlay(g, v, tableArea(w, h));
        SensingPainter.paintConsent(g, v, tableArea(w, h));
        HelpPainter.paintButton(g, v, w);
        HelpPainter.paintOffer(g, v, w);
        SensingPainter.paintNotYou(g, v, tableArea(w, h));
        SensingPainter.paintCameraIcon(g, v, HelpPainter.button(w).x - 150, STATUS_H / 2);
        if (v.sus != null) { // the questionnaire covers everything
            SusPainter.paint(g, v, w, h);
            g.dispose();
            return;
        }
        if (gaze != null) {
            GazeController.Snapshot gs = gaze.snapshot();
            GazePainter.paintStatus(g, gs, MENU_W + PAD, STATUS_H + PAD - 4);
            GazePainter.paint(g, gs, w, h);
        }
        if (v.showHelp) { // on top of everything
            HelpOverlay.paint(g, v, new Rectangle(MENU_W + PAD, top + PAD, w - MENU_W - ORDER_W - 2 * PAD,
                    bodyH - 2 * PAD));
        }
        g.dispose();
    }

    private void paintMenu(Graphics2D g, TableState.View v, Rectangle r) {
        Draw.panel(g, r.x, r.y, r.width, r.height, Theme.SURFACE);
        int x = r.x + PAD;
        int inner = r.width - 2 * PAD;
        Draw.text(g, ("Menu · " + v.mode.label + " time").toUpperCase(), x, r.y + 36,
                Theme.latin(Font.BOLD, Theme.TEXT_SMALL), Theme.MUTED);
        Draw.text(g, v.category, x, r.y + 80, Theme.latin(Font.BOLD, Theme.TEXT_TITLE), Theme.BRASS);
        // position among the categories, so swiping has a visible effect
        int dots = v.categories.size();
        for (int i = 0; i < dots; i++) {
            boolean on = v.categories.get(i).equals(v.category);
            Draw.dot(g, x + 6 + i * 22, r.y + 102, on ? 6 : 4, on ? Theme.BRASS : Theme.LINE);
        }
        int row = r.y + 126;
        for (Dish dish : state.menu.inCategory(v.category)) {
            row += menuRow(g, v, dish, x - 8, row, inner + 16) + 10;
            if (row > r.y + r.height - 60) {
                break;
            }
        }
        Draw.text(g, "turn the menu card to browse", x, r.y + r.height - 22, Theme.latin(Font.PLAIN, Theme.TEXT_SMALL),
                Theme.MUTED);
    }

    private int menuRow(Graphics2D g, TableState.View v, Dish dish, int x, int y, int w) {
        boolean conflict = !dish.conflictsWith(v.profile.allergies).isEmpty();
        boolean ordered = v.order.quantity(dish.markerId) > 0;
        boolean available = dish.isServedIn(v.mode);
        int h = 98;
        Draw.panel(g, x, y, w, h, conflict ? Theme.DANGER_BG : ordered ? Theme.SURFACE_HI : Theme.SURFACE);
        if (conflict) {
            Draw.outline(g, x, y, w, h, Theme.DANGER, 2f);
        }
        // quantity already ordered, or a dot
        Draw.dot(g, x + 28, y + 30, 18, ordered ? Theme.BRASS : conflict ? Theme.DANGER : Theme.BADGE);
        Draw.textCentered(g, ordered ? String.valueOf(v.order.quantity(dish.markerId)) : "·", x + 28, y + 38,
                Theme.latin(Font.BOLD, Theme.TEXT_SMALL), ordered ? Theme.BG : Theme.TEXT);
        String star = v.profile.isFavourite(dish) ? "★ " : "";
        Font name = Theme.latin(Font.BOLD, Theme.TEXT_BODY);
        Font priceFont = Theme.latin(Font.BOLD, Theme.TEXT_SMALL + 2);
        String price = String.valueOf(dish.price);
        int priceW = g.getFontMetrics(priceFont).stringWidth(price) + 16;
        int nx = Draw.text(g, star, x + 56, y + 38, name, Theme.BRASS);
        Draw.text(g, Draw.fit(g, dish.nameEn, name, w - 56 - 12 - priceW - nx), x + 56 + nx, y + 38, name,
                available ? Theme.TEXT : Theme.MUTED);
        Draw.textRight(g, price, x + w - 12, y + 38, priceFont, Theme.BRASS);
        Font arabic = Theme.arabic(Font.PLAIN, Theme.TEXT_SMALL + 2);
        Draw.textRight(g, dish.nameAr, x + w - 12, y + 80, arabic, Theme.MUTED);
        int arabicW = g.getFontMetrics(arabic).stringWidth(dish.nameAr) + 20;
        String allergens = !available ? dish.servedLabel()
                : dish.allergens.isEmpty() ? "no allergens" : String.join(" · ", dish.allergens);
        Font allergenFont = Theme.latin(conflict ? Font.BOLD : Font.PLAIN, Theme.TEXT_SMALL);
        Draw.text(g, Draw.fit(g, (conflict ? "⚠ " : "") + allergens, allergenFont, w - 56 - 12 - arabicW),
                x + 56, y + 78, allergenFont, conflict ? Theme.DANGER : Theme.MUTED);
        return h;
    }

    /** Gaze (Lab 8): drawn on top, and told this panel's size for its hits. */
    public void setGaze(GazeController g) {
        gaze = g;
    }

    /** The middle of the screen, where the pie and the help picker are drawn. */
    static Rectangle tableArea(int w, int h) {
        int bodyH = h - STATUS_H - BANNER_H;
        return new Rectangle(MENU_W + PAD, STATUS_H + PAD, w - MENU_W - ORDER_W - 2 * PAD, bodyH - 2 * PAD);
    }

    static Rectangle orderArea(int w, int h) {
        int bodyH = h - STATUS_H - BANNER_H;
        return new Rectangle(w - ORDER_W, STATUS_H + PAD, ORDER_W - PAD, bodyH - 2 * PAD);
    }

    /** Taps in the diner's allergies & favourites panel. */
    private void tapEditor(TableState.View v, Rectangle area, int x, int y) {
        ProfileEditor e = v.editor;
        for (int i = 0; i < e.allergens.size(); i++) {
            if (ProfilePainter.allergenTile(i, e.allergens.size(), area).contains(x, y)) {
                state.editorToggle(e.allergens.get(i));
            }
        }
        List<Dish> favs = ProfilePainter.favourites(e, state.menu);
        for (int i = 0; i < favs.size() && i < 6; i++) {
            if (ProfilePainter.favouriteChip(i, area).contains(x, y)) {
                state.editorRemoveFavourite(favs.get(i).markerId);
            }
        }
        if (ProfilePainter.saveButton(area).contains(x, y) && !e.draft.isGuest()) {
            state.editorFinish(true);
        } else if (ProfilePainter.visitButton(area).contains(x, y)) {
            state.editorFinish(false);
        } else if (ProfilePainter.cancelButton(area).contains(x, y)) {
            state.editorCancel();
        } else if (!e.draft.isGuest() && ProfilePainter.forgetButton(area).contains(x, y)) {
            state.forgetMe();
        }
    }

    /** A tap or click: HELP button, a reason card, or "Cancel request". */
    public void tap(int x, int y) {
        TableState.View v = state.view();
        Rectangle area = tableArea(getWidth(), getHeight());
        if (v.askFaceConsent) {
            if (SensingPainter.allowButton(area).contains(x, y)) {
                state.faceConsent(true);
            } else if (SensingPainter.declineButton(area).contains(x, y)) {
                state.faceConsent(false);
            }
            repaint();
            return;
        }
        if (v.notYou && SensingPainter.switchButton(area).contains(x, y)) {
            state.notYou();
            repaint();
            return;
        }
        if (v.editor != null && v.sus == null) {
            tapEditor(v, area, x, y);
            repaint();
            return;
        }
        if (v.sus != null) {
            for (int value = Sus.MIN; value <= Sus.MAX; value++) {
                if (SusPainter.answer(value, getWidth(), getHeight()).contains(x, y)) {
                    state.susChoose(value);
                    state.susNext(); // a tap answers and moves on
                }
            }
        } else if (v.help.phase == HelpDesk.Phase.CHOOSING) {
            HelpDesk.Reason[] reasons = HelpDesk.Reason.values();
            for (int i = 0; i < reasons.length; i++) {
                if (HelpPainter.reasonCard(i, area).contains(x, y)) {
                    state.chooseHelpReason(reasons[i]);
                }
            }
        } else if (v.help.phase == HelpDesk.Phase.SENT && HelpPainter.cancelButton(area).contains(x, y)) {
            state.cancelHelp();
        } else if (v.pie.open && ProfilePainter.starButton(area).contains(x, y)) {
            state.toggleFavourite();
        } else if (ProfilePainter.editButton(orderArea(getWidth(), getHeight())).contains(x, y)) {
            state.openProfileEditor();
        } else if (HelpPainter.button(getWidth()).contains(x, y)) {
            state.requestHelp(v.offer.isEmpty() ? HelpDesk.Trigger.BUTTON : HelpDesk.Trigger.OFFER);
        }
        repaint();
    }

    private void paintTable(Graphics2D g, TableState.View v, Rectangle r) {
        g.setPaint(new GradientPaint(r.x, r.y, Theme.FELT, r.x, r.y + r.height, Theme.BG));
        g.fill(new java.awt.geom.RoundRectangle2D.Float(r.x, r.y, r.width, r.height, Theme.RADIUS, Theme.RADIUS));
        for (int gx = r.x + 30; gx < r.x + r.width; gx += 40) { // faint felt texture
            for (int gy = r.y + 30; gy < r.y + r.height; gy += 40) {
                Draw.dot(g, gx, gy, 1, Theme.alpha(Theme.LINE, 0.6f));
            }
        }
        if (!v.pie.open) {
            if (v.help.phase == HelpDesk.Phase.CHOOSING) {
                return; // the help picker covers the table
            }
            String hint = v.order.hasItems() ? "✓ to send your order, or put the menu card back"
                    : "Put the menu card on the table";
            Draw.textCentered(g, hint, r.x + r.width / 2, r.y + r.height / 2, Theme.latin(Font.BOLD, Theme.TEXT_BODY + 2),
                    Theme.MUTED);
            Draw.textCentered(g, "ضع بطاقة القائمة على الطاولة", r.x + r.width / 2, r.y + r.height / 2 + 46,
                    Theme.arabic(Font.PLAIN, Theme.TEXT_BODY), Theme.alpha(Theme.MUTED, 0.8f));
            return;
        }
        if (v.pie.open) {
            PiePainter.paint(g, v, state.menu, r);
            ProfilePainter.paintStar(g, v, r);
        }
    }

    private void paintOrder(Graphics2D g, TableState.View v, Rectangle r) {
        Draw.panel(g, r.x, r.y, r.width, r.height, Theme.SURFACE);
        int x = r.x + PAD;
        int right = r.x + r.width - PAD;
        Draw.text(g, v.party > 0 ? "YOUR ORDER · PARTY OF " + v.party : "YOUR ORDER", x, r.y + 36,
                Theme.latin(Font.BOLD, Theme.TEXT_SMALL), Theme.MUTED);
        Draw.textRight(g, "طلبك", right, r.y + 38, Theme.arabic(Font.PLAIN, Theme.TEXT_SMALL + 2), Theme.MUTED);
        List<Integer> markers = v.order.markers();
        int row = r.y + 84;
        if (markers.isEmpty()) {
            Draw.text(g, "Nothing yet", x, row, Theme.latin(Font.PLAIN, Theme.TEXT_BODY), Theme.MUTED);
        }
        for (int marker : markers) {
            Dish dish = state.menu.dish(marker);
            if (dish == null || row > r.y + r.height - 230) { // room for the ✎ button and the total
                continue;
            }
            int q = v.order.quantity(marker);
            boolean conflict = !dish.conflictsWith(v.profile.allergies).isEmpty();
            boolean last = marker == v.order.lastTouched;
            Color color = q == 0 ? Theme.MUTED : conflict ? Theme.DANGER : Theme.TEXT;
            if (last) {
                Draw.panel(g, r.x + 8, row - 32, r.width - 16, 70, Theme.alpha(Theme.BRASS, 0.12f));
            }
            Font font = Theme.latin(Font.BOLD, Theme.TEXT_BODY);
            int qw = Draw.text(g, q + " ×", x, row, font, Theme.BRASS);
            Draw.text(g, Draw.fit(g, (conflict ? "⚠ " : "") + dish.nameEn, font, r.width - 2 * PAD - qw - 10),
                    x + qw + 10, row, font, color);
            Draw.text(g, dish.nameAr, x + qw + 10, row + 30, Theme.arabic(Font.PLAIN, Theme.TEXT_SMALL), Theme.MUTED);
            Draw.textRight(g, dish.price * q + " EGP", right, row + 30, Theme.latin(Font.PLAIN, Theme.TEXT_SMALL),
                    Theme.MUTED);
            row += 72;
        }
        int bottom = r.y + r.height;
        g.setColor(Theme.LINE);
        g.drawLine(x, bottom - 120, right, bottom - 120);
        Draw.text(g, "Total", x, bottom - 72, Theme.latin(Font.BOLD, Theme.TEXT_BODY), Theme.TEXT);
        Draw.textRight(g, v.order.total(state.menu) + " EGP", right, bottom - 72,
                Theme.latin(Font.BOLD, Theme.TEXT_TITLE), Theme.BRASS);
        ProfilePainter.paintEditButton(g, v, r);
        Draw.text(g, "lift card + ✓ send   ✗ remove last", x, bottom - 24, Theme.latin(Font.PLAIN, Theme.TEXT_SMALL),
                Theme.MUTED);
    }

    private void paintBanner(Graphics2D g, TableState.View v, int w, int h) {
        if (v.banner.isEmpty()) {
            return;
        }
        float t = Theme.ease(v.bannerSince, v.now);
        Color fill = v.bannerKind == TableState.BannerKind.WARNING ? Theme.DANGER
                : v.bannerKind == TableState.BannerKind.OK ? Theme.OK : Theme.INFO;
        int y = h - BANNER_H + Math.round((1 - t) * BANNER_H); // slides up
        Draw.panel(g, PAD, y + 6, w - 2 * PAD, BANNER_H - 14, Theme.alpha(fill, 0.95f));
        Font font = Theme.latin(Font.BOLD, Theme.TEXT_BODY);
        Color ink = v.bannerKind == TableState.BannerKind.INFO ? Theme.BG : Color.WHITE;
        Draw.text(g, Draw.fit(g, v.banner, font, w - 4 * PAD), 2 * PAD, y + 50, font, ink);
    }
}
