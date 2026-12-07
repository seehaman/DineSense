package dinesense;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Arc2D;
import java.awt.geom.Path2D;

/** Simple line icons per menu category, drawn with shapes so no image files or emoji fonts are needed. */
final class Icons {
    private Icons() {
    }

    static void category(Graphics2D g, String category, int cx, int cy, int size, Color color) {
        g.setColor(color);
        g.setStroke(new BasicStroke(Math.max(2f, size / 12f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        int r = size / 2;
        String c = category.toLowerCase();
        if (c.contains("breakfast")) {
            sun(g, cx, cy, r);
        } else if (c.contains("dessert")) {
            cake(g, cx, cy, r);
        } else if (c.contains("drink")) {
            cup(g, cx, cy, r);
        } else {
            plate(g, cx, cy, r);
        }
        g.setStroke(new BasicStroke(1f));
    }

    private static void sun(Graphics2D g, int cx, int cy, int r) {
        int core = r / 2;
        g.drawOval(cx - core, cy - core, 2 * core, 2 * core);
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * i / 4;
            g.drawLine(cx + (int) (Math.cos(a) * (core + r / 5)), cy + (int) (Math.sin(a) * (core + r / 5)),
                    cx + (int) (Math.cos(a) * r), cy + (int) (Math.sin(a) * r));
        }
    }

    private static void plate(Graphics2D g, int cx, int cy, int r) {
        int p = (int) (r * 0.75);
        g.drawOval(cx - p + r / 6, cy - p, 2 * p, 2 * p);
        g.drawOval(cx - p / 2 + r / 6, cy - p / 2, p, p);
        int fx = cx - r + r / 8; // fork
        g.drawLine(fx, cy - p, fx, cy + p);
        g.drawLine(fx - r / 8, cy - p, fx - r / 8, cy - p / 3);
        g.drawLine(fx + r / 8, cy - p, fx + r / 8, cy - p / 3);
    }

    private static void cake(Graphics2D g, int cx, int cy, int r) {
        Path2D.Float slice = new Path2D.Float();
        slice.moveTo(cx - r, cy + r * 0.6f);
        slice.lineTo(cx + r, cy + r * 0.6f);
        slice.lineTo(cx + r, cy - r * 0.1f);
        slice.lineTo(cx - r, cy + r * 0.1f);
        slice.closePath();
        g.draw(slice);
        g.draw(new Arc2D.Float(cx + r * 0.3f, cy - r * 0.75f, r * 0.5f, r * 0.5f, 0, 360, Arc2D.OPEN)); // cherry
    }

    private static void cup(Graphics2D g, int cx, int cy, int r) {
        Path2D.Float glass = new Path2D.Float();
        glass.moveTo(cx - r * 0.6f, cy - r * 0.6f);
        glass.lineTo(cx + r * 0.6f, cy - r * 0.6f);
        glass.lineTo(cx + r * 0.4f, cy + r);
        glass.lineTo(cx - r * 0.4f, cy + r);
        glass.closePath();
        g.draw(glass);
        g.drawLine(cx + r / 8, cy - r * 6 / 10, cx + r / 2, cy - r); // straw
    }
}
