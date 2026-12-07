package dinesense;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * The waiter's side: help requests (flashing, with sound, "On my way") and every order the table sends,
 * newest on top. Styled by FlatLaf.
 */
public final class WaiterWindow extends JFrame implements HelpListener {
    private static final long serialVersionUID = 1L;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final JPanel list = new JPanel();
    private final JLabel empty;
    private final List<String> history = Collections.synchronizedList(new ArrayList<>());
    private static final int FLASH_MILLIS = 450;
    private final Map<Integer, JPanel> helpCards = new HashMap<>();
    private final Map<Integer, Timer> flashers = new HashMap<>();
    private final int tableNumber;
    private IntConsumer onMyWay = id -> { };
    private Runnable onServed = () -> { };
    private final JLabel status = new JLabel(" ");
    private final javax.swing.JTabbedPane tabs = new javax.swing.JTabbedPane();

    public WaiterWindow(int tableNumber) {
        super("DineSense waiter: table " + tableNumber);
        this.tableNumber = tableNumber;
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        list.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        list.setBackground(Theme.BG);
        empty = label("Waiting for orders from table " + tableNumber + "…", Font.PLAIN, Theme.TEXT_BODY);
        empty.setForeground(Theme.MUTED);
        list.add(empty);
        JScrollPane scroll = new JScrollPane(list);
        scroll.setBorder(null);
        tabs.addTab("Requests & orders", scroll);
        add(tabs, BorderLayout.CENTER);
        JPanel top = new JPanel(new BorderLayout(12, 0));
        top.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));
        status.setFont(Theme.latin(Font.BOLD, Theme.TEXT_SMALL));
        status.setText("Table " + tableNumber);
        JButton served = new JButton("Food served");
        served.setFont(Theme.latin(Font.BOLD, Theme.TEXT_SMALL));
        served.addActionListener(e -> onServed.run());
        top.add(status, BorderLayout.CENTER);
        top.add(served, BorderLayout.EAST);
        add(top, BorderLayout.NORTH);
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

    /** Staff CRUD: the "Profiles" tab edits every customer record and saves it through the table. */
    public void connectProfiles(TableState state) {
        SwingUtilities.invokeLater(() -> tabs.addTab("Profiles", new ProfilesTab(state, this)));
    }

    /** Called when the waiter presses "Food served". */
    public void setOnServed(Runnable handler) {
        onServed = handler;
    }

    /** Party size, served, mood: one line per table. Safe from any thread. */
    public void status(String line) {
        history.add("STATUS " + line);
        SwingUtilities.invokeLater(() -> status.setText(line));
    }

    /** Called with the request id when the waiter presses "On my way". */
    public void setOnMyWay(IntConsumer handler) {
        onMyWay = handler;
    }

    @Override
    public void sent(HelpRequest r) {
        history.add("HELP " + r.id + "|" + r.reason + "|" + r.customer);
        SwingUtilities.invokeLater(() -> {
            JPanel card = helpCard(r);
            helpCards.put(r.id, card);
            list.remove(empty);
            list.add(card, 0);
            list.add(Box.createVerticalStrut(14), 1);
            list.revalidate();
            setVisible(true);
            toFront();
            flash(r.id, card);
            Sound.alert();
        });
    }

    @Override
    public void escalated(int id, int alerts) {
        history.add("HELP " + id + " escalated " + alerts);
        SwingUtilities.invokeLater(() -> {
            JPanel card = helpCards.get(id);
            if (card != null) {
                ((JLabel) card.getComponent(0)).setText("HELP — table " + tableNumber + "  ·  STILL WAITING (alert "
                        + alerts + ")");
                toFront();
                Sound.alert();
            }
        });
    }

    @Override
    public void cancelled(int id) {
        history.add("HELP " + id + " cancelled");
        SwingUtilities.invokeLater(() -> finish(id, "Cancelled by the table", Theme.MUTED));
    }

    private void flash(int id, JPanel card) {
        boolean[] on = {false};
        Timer t = new Timer(FLASH_MILLIS, e -> { // a request card that cannot be missed
            on[0] = !on[0];
            card.setBackground(on[0] ? Theme.DANGER : Theme.DANGER_BG);
        });
        flashers.put(id, t);
        t.start();
    }

    private void finish(int id, String status, Color color) {
        Timer t = flashers.remove(id);
        if (t != null) {
            t.stop();
        }
        JPanel card = helpCards.get(id);
        if (card == null) {
            return;
        }
        card.setBackground(Theme.SURFACE);
        for (Component c : card.getComponents()) {
            if (c instanceof JButton) {
                card.remove(c);
            }
        }
        JLabel done = label(status, Font.BOLD, Theme.TEXT_BODY);
        done.setForeground(color);
        card.add(done);
        card.revalidate();
        card.repaint();
    }

    private JPanel helpCard(HelpRequest r) {
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBackground(Theme.DANGER_BG);
        card.setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));
        card.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(label("HELP — table " + r.table, Font.BOLD, Theme.TEXT_TITLE - 6));
        card.add(label(r.reason.label + "   ·   " + r.time.format(TIME) + "   ·   " + r.customer, Font.BOLD,
                Theme.TEXT_BODY));
        card.add(label("Allergies: " + (r.allergies.isEmpty() ? "none known" : String.join(", ", r.allergies)),
                Font.PLAIN, Theme.TEXT_BODY));
        card.add(label("Order: " + (r.orderLines.isEmpty() ? "nothing yet" : String.join(", ", r.orderLines)),
                Font.PLAIN, Theme.TEXT_BODY));
        for (String conflict : r.conflicts) {
            JLabel warn = label("⚠ ALLERGY CONFLICT: " + conflict, Font.BOLD, Theme.TEXT_BODY);
            warn.setForeground(Color.WHITE);
            card.add(warn);
        }
        JButton go = new JButton("On my way");
        go.setFont(Theme.latin(Font.BOLD, Theme.TEXT_BODY));
        go.setAlignmentX(Component.LEFT_ALIGNMENT);
        go.addActionListener(e -> {
            finish(r.id, "On my way ✓", Theme.OK);
            onMyWay.accept(r.id);
        });
        card.add(Box.createVerticalStrut(8));
        card.add(go);
        return card;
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
