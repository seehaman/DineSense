package dinesense;

import java.awt.BorderLayout;
import java.awt.Font;
import java.time.format.DateTimeFormatter;
import javax.swing.JFrame;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

/** The kitchen/waiter side: every order the table sends, newest at the bottom. */
public final class WaiterWindow extends JFrame {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private final JTextArea log = new JTextArea();

    public WaiterWindow(int tableNumber) {
        super("DineSense waiter: table " + tableNumber);
        log.setEditable(false);
        log.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 18));
        log.setText("Waiting for orders from table " + tableNumber + "...\n");
        add(new JScrollPane(log), BorderLayout.CENTER);
        setSize(520, 640);
        setDefaultCloseOperation(JFrame.HIDE_ON_CLOSE);
    }

    /** Safe to call from any thread. */
    public void show(SentOrder order) {
        SwingUtilities.invokeLater(() -> {
            StringBuilder text = new StringBuilder();
            text.append("\n#").append(order.number).append("  ").append(order.time.format(TIME))
                    .append("  ").append(order.customer).append('\n');
            for (String line : order.lines) {
                text.append("   ").append(line).append('\n');
            }
            for (String note : order.allergyNotes) {
                text.append("   ALLERGY WARNING: ").append(note).append('\n');
            }
            text.append("   Total: ").append(order.total).append(" EGP\n");
            log.append(text.toString());
            log.setCaretPosition(log.getDocument().getLength());
            setVisible(true);
        });
    }

    public String text() {
        return log.getText();
    }
}
