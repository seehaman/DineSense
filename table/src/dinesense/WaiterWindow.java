package dinesense;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Font;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;

/** The waiter's side: every order the table sends, newest on top. Styled by FlatLaf. */
public final class WaiterWindow extends JFrame {
    private static final long serialVersionUID = 1L;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final JPanel list = new JPanel();
    private final JLabel empty;
    private final List<String> history = Collections.synchronizedList(new ArrayList<>());

    public WaiterWindow(int tableNumber) {
        super("DineSense waiter: table " + tableNumber);
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        list.setBackground(Theme.BG);
        empty = label("Waiting for orders from table " + tableNumber + "…", Font.PLAIN, Theme.TEXT_BODY);
        empty.setForeground(Theme.MUTED);
        list.add(empty);
        JScrollPane scroll = new JScrollPane(list);
        scroll.setBorder(null);
        add(scroll, BorderLayout.CENTER);
        setSize(560, 720);
        setDefaultCloseOperation(JFrame.HIDE_ON_CLOSE);
    }

    /** Safe to call from any thread. */
    public void show(SentOrder order) {
        history.add(order.number + "|" + order.customer + "|" + String.join(";", order.lines));
        SwingUtilities.invokeLater(() -> {
            list.remove(empty);
            list.add(card(order), 0);
            list.add(Box.createVerticalStrut(14), 1);
            list.revalidate();
            list.repaint();
            setVisible(true);
            toFront();
        });
    }

    /** Orders received so far, one line each (for tests). */
    public List<String> history() {
        return new ArrayList<>(history);
    }

    private JPanel card(SentOrder order) {
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.putClientProperty("FlatLaf.style", "arc: 18; background: #22262D");
        card.setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));
        card.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel head = label("#" + order.number + "   " + order.time.format(TIME) + "   " + order.customer, Font.BOLD,
                Theme.TEXT_BODY + 2);
        head.setForeground(Theme.BRASS);
        card.add(head);
        for (String line : order.lines) {
            card.add(label(line, Font.PLAIN, Theme.TEXT_BODY));
        }
        for (String note : order.allergyNotes) {
            JLabel warn = label("⚠ ALLERGY: " + note, Font.BOLD, Theme.TEXT_BODY);
            warn.setForeground(Theme.DANGER);
            card.add(warn);
        }
        JLabel total = label("Total  " + order.total + " EGP", Font.BOLD, Theme.TEXT_BODY);
        total.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
        card.add(total);
        return card;
    }

    private static JLabel label(String text, int style, int size) {
        JLabel label = new JLabel(text);
        label.setFont(Theme.latin(style, size));
        label.setForeground(Theme.TEXT);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        return label;
    }
}
