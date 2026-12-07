package dinesense;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;

/** Staff CRUD on customer profiles: add, edit in place, delete, save (validated) to profiles.csv. */
final class ProfilesTab extends JPanel {
    private static final long serialVersionUID = 1L;
    private static final String[] COLUMNS = {"Name", "Bluetooth device", "Allergies (a; b)", "Favourite dish numbers"};

    private final transient TableState state;
    private final DefaultTableModel model = new DefaultTableModel(COLUMNS, 0);
    private final JTable table = new JTable(model);

    ProfilesTab(TableState state, Component owner) {
        super(new BorderLayout(0, 8));
        this.state = state;
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        table.setFont(Theme.latin(Font.PLAIN, Theme.TEXT_SMALL - 2));
        table.setRowHeight(32);
        JLabel help = new JLabel("<html>Edit cells, then Save. Allergens: " + String.join(", ", ProfileBook.allergens(
                state.menu)) + ". Dish numbers are the menu.csv ids. Face photos: data/faces/&lt;Name&gt;/.</html>");
        help.setFont(Theme.latin(Font.PLAIN, 14));
        JButton add = new JButton("Add customer");
        JButton delete = new JButton("Delete selected");
        JButton save = new JButton("Save");
        JButton reload = new JButton("Reload");
        add.addActionListener(e -> model.addRow(new Object[] {"New customer", "", "", ""}));
        delete.addActionListener(e -> deleteSelected(owner));
        save.addActionListener(e -> save(owner));
        reload.addActionListener(e -> load());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(add);
        buttons.add(delete);
        buttons.add(save);
        buttons.add(reload);
        add(help, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(buttons, BorderLayout.SOUTH);
        load();
    }

    private void load() {
        model.setRowCount(0);
        for (Profile p : state.profiles()) {
            List<String> favs = new ArrayList<>();
            for (int f : p.favourites) {
                favs.add(String.valueOf(f));
            }
            model.addRow(new Object[] {p.name, p.device, String.join("; ", p.allergies), String.join("; ", favs)});
        }
    }

    private void deleteSelected(Component owner) {
        int row = table.getSelectedRow();
        if (row < 0) {
            return;
        }
        if (Profile.GUEST.equals(model.getValueAt(row, 0))) {
            JOptionPane.showMessageDialog(owner, "The Guest profile must stay.");
            return;
        }
        model.removeRow(row); // takes effect on Save
    }

    private void save(Component owner) {
        if (table.isEditing()) {
            table.getCellEditor().stopCellEditing();
        }
        List<Profile> next = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        for (int r = 0; r < model.getRowCount(); r++) {
            String name = text(r, 0);
            Set<Integer> favs = new LinkedHashSet<>();
            for (String id : Csv.list(text(r, 3))) {
                try {
                    favs.add(Integer.parseInt(id));
                } catch (NumberFormatException e) {
                    problems.add(name + ": favourite '" + id + "' is not a number");
                }
            }
            next.add(new Profile(name, text(r, 1), new LinkedHashSet<>(Csv.list(text(r, 2))), favs));
        }
        problems.addAll(problems.isEmpty() ? state.replaceProfiles(next) : List.of());
        if (problems.isEmpty()) {
            JOptionPane.showMessageDialog(owner, "Saved " + next.size() + " profiles to profiles.csv.");
            load();
        } else {
            JOptionPane.showMessageDialog(owner, "Not saved:\n• " + String.join("\n• ", problems), "Check the profiles",
                    JOptionPane.WARNING_MESSAGE);
        }
    }

    private String text(int row, int col) {
        Object v = model.getValueAt(row, col);
        return v == null ? "" : v.toString().trim();
    }
}
