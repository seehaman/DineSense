package dinesense;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.List;
import javax.swing.JPanel;

/** The table screen: status bar, category menu, cards on the table, order summary, message banner. */
public final class TablePanel extends JPanel {
    static final int STATUS_H = 56;
    static final int BANNER_H = 64;
    static final int MENU_W = 330;
    static final int ORDER_W = 330;

    private final TableState state;

    public TablePanel(TableState state) {
        this.state = state;
        setPreferredSize(new Dimension(1280, 800));
        setBackground(new Color(24, 26, 30));
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        TableState.View view = state.view();
        int w = getWidth();
        int h = getHeight();
        paintStatus(g, view, w);
        paintMenu(g, view, 0, STATUS_H, MENU_W, h - STATUS_H - BANNER_H);
        paintCards(g, view, MENU_W, STATUS_H, w - MENU_W - ORDER_W, h - STATUS_H - BANNER_H);
        paintOrder(g, view, w - ORDER_W, STATUS_H, ORDER_W, h - STATUS_H - BANNER_H);
        paintBanner(g, view, 0, h - BANNER_H, w);
    }

    private void paintStatus(Graphics2D g, TableState.View v, int w) {
        g.setColor(new Color(40, 44, 52));
        g.fillRect(0, 0, w, STATUS_H);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));
        String text = String.format("Customer: %s%s   |   %s%s   |   TUIO: %s   |   Python: %s   |   Gesture: %s",
                v.profile.name, v.profileManual ? " (manual)" : "", v.mode.label, v.modeManual ? " (manual)" : "",
                v.tuioAlive ? "on" : "off", v.brainConnected ? "connected" : "waiting", v.lastGesture);
        g.setColor(Color.WHITE);
        g.drawString(text, 16, 36);
    }

    private void paintMenu(Graphics2D g, TableState.View v, int x, int y, int w, int h) {
        g.setColor(new Color(32, 35, 41));
        g.fillRect(x, y, w, h);
        g.setColor(new Color(255, 200, 90));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 28));
        g.drawString(v.category, x + 16, y + 40);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 22));
        int row = y + 84;
        List<Dish> dishes = state.menu.inCategory(v.category, v.mode);
        for (Dish dish : dishes) {
            boolean warn = !dish.conflictsWith(v.profile.allergies).isEmpty();
            g.setColor(warn ? new Color(255, 110, 110) : Color.WHITE);
            String star = v.profile.isFavourite(dish) ? "★ " : "";
            g.drawString(star + dish.markerId + "  " + dish.nameEn + (warn ? "  ⚠" : ""), x + 16, row);
            row += 36;
        }
    }

    private void paintCards(Graphics2D g, TableState.View v, int x, int y, int w, int h) {
        for (Card card : v.cards) {
            Dish dish = state.menu.dish(card.markerId);
            int cx = x + Math.round(card.x * w);
            int cy = y + Math.round(card.y * h);
            g.setColor(dish == null ? Color.GRAY : new Color(70, 130, 220));
            g.fillOval(cx - 40, cy - 40, 80, 80);
            g.setColor(Color.WHITE);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 22));
            g.drawString(dish == null ? "marker " + card.markerId : dish.nameEn, cx - 40, cy + 70);
            if (dish != null) {
                g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 18));
                g.drawString(String.join(", ", dish.ingredients), cx - 40, cy + 96);
                g.drawString("Allergens: " + (dish.allergens.isEmpty() ? "none" : String.join(", ", dish.allergens)),
                        cx - 40, cy + 120);
            }
        }
    }

    private void paintOrder(Graphics2D g, TableState.View v, int x, int y, int w, int h) {
        g.setColor(new Color(32, 35, 41));
        g.fillRect(x, y, w, h);
        g.setColor(Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 28));
        g.drawString("Your order", x + 16, y + 40);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 22));
        int row = y + 84;
        for (int marker : v.order.markers()) {
            Dish dish = state.menu.dish(marker);
            if (dish != null) {
                g.drawString(v.order.quantity(marker) + " x " + dish.nameEn, x + 16, row);
                row += 34;
            }
        }
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 26));
        g.drawString("Total: " + v.order.total(state.menu) + " EGP", x + 16, y + h - 24);
    }

    private void paintBanner(Graphics2D g, TableState.View v, int x, int y, int w) {
        if (v.banner.isEmpty()) {
            return;
        }
        g.setColor(v.bannerKind == TableState.BannerKind.WARNING ? new Color(170, 40, 40)
                : v.bannerKind == TableState.BannerKind.OK ? new Color(40, 130, 70) : new Color(50, 60, 80));
        g.fillRect(x, y, w, BANNER_H);
        g.setColor(Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 24));
        g.drawString(v.banner, x + 16, y + 40);
    }
}
