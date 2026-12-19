package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import dev.sluice.core.msg.HttpHeaders;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.Protocol;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Box;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.JToolBar;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

/** Organizes items for manual testing workflows with priority tracking. */
public final class OrganizerPanel extends JPanel {
    private final MainWindow main;
    private final DefaultTableModel model;
    private final JTable table;
    private final JLabel countLabel = new JLabel("0/0 done");
    private final List<OrgItem> items = new ArrayList<>();

    public enum Priority { HIGH, MEDIUM, LOW }

    record OrgItem(boolean done, Priority priority, String title, String notes) {}

    public void addItem(String title) {
        SwingUtilities.invokeLater(() -> {
            OrgItem item = new OrgItem(false, Priority.MEDIUM, title, "");
            items.add(item);
            model.addRow(new Object[]{false, item.priority().name(), item.title(), item.notes()});
            updateCount();
        });
    }

    public OrganizerPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout());

        // Table model and table must be created first since toolbar buttons reference them
        String[] cols = {"Done", "Priority", "Title", "Notes"};
        model = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int row, int col) {
                return col == 0 || col == 3;
            }
            @Override public Class<?> getColumnClass(int col) {
                return col == 0 ? Boolean.class : String.class;
            }
        };
        table = new JTable(model);

        model.addTableModelListener(e -> {
            int row = e.getFirstRow();
            int col = e.getColumn();
            if (row < 0 || row >= items.size()) return;
            if (col == 0) {
                boolean done = (Boolean) model.getValueAt(row, 0);
                OrgItem old = items.get(row);
                items.set(row, new OrgItem(done, old.priority(), old.title(), old.notes()));
                updateCount();
            } else if (col == 3) {
                String notes = (String) model.getValueAt(row, 3);
                OrgItem old = items.get(row);
                items.set(row, new OrgItem(old.done(), old.priority(), old.title(), notes));
            }
        });

        // Toolbar
        JToolBar toolbar = new JToolBar();
        toolbar.setFloatable(false);
        toolbar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(0x3A, 0x3A, 0x3D)),
                BorderFactory.createEmptyBorder(4, 8, 4, 8)));

        JTextField titleField = new JTextField(20);
        titleField.putClientProperty("JTextField.placeholderText", "Item title or URL...");
        JComboBox<Priority> priorityBox = new JComboBox<>(Priority.values());
        priorityBox.setSelectedItem(Priority.MEDIUM);
        priorityBox.setMaximumSize(new Dimension(100, 28));

        JButton addBtn = new JButton("Add");
        addBtn.addActionListener(e -> {
            String text = titleField.getText().trim();
            if (!text.isEmpty()) {
                Priority p = (Priority) priorityBox.getSelectedItem();
                OrgItem item = new OrgItem(false, p, text, "");
                items.add(item);
                model.addRow(new Object[]{false, p.name(), text, ""});
                titleField.setText("");
                updateCount();
            }
        });

        JButton toggleBtn = new JButton("Toggle Done");
        toggleBtn.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) return;
            int modelRow = table.convertRowIndexToModel(row);
            boolean done = !(Boolean) model.getValueAt(modelRow, 0);
            model.setValueAt(done, modelRow, 0);
            OrgItem old = items.get(modelRow);
            items.set(modelRow, new OrgItem(done, old.priority(), old.title(), old.notes()));
            updateCount();
        });

        JButton removeBtn = new JButton("Remove");
        removeBtn.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) return;
            int modelRow = table.convertRowIndexToModel(row);
            items.remove(modelRow);
            model.removeRow(modelRow);
            updateCount();
        });

        JButton toRepeaterBtn = new JButton("Send to Repeater");
        toRepeaterBtn.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row < 0) return;
            int modelRow = table.convertRowIndexToModel(row);
            String title2 = (String) model.getValueAt(modelRow, 2);
            HttpRequest req = new HttpRequest("GET", title2.startsWith("http") ? title2 : "/" + title2,
                    Protocol.HTTP_1_1,
                    new HttpHeaders(List.of(new HttpHeaders.Header("Host", extractHost(title2)))),
                    new byte[0], false);
            main.sendToRepeater(req);
        });

        toolbar.add(titleField);
        toolbar.addSeparator(new Dimension(6, 0));
        toolbar.add(new JLabel("Priority: "));
        toolbar.add(priorityBox);
        toolbar.addSeparator(new Dimension(6, 0));
        toolbar.add(addBtn);
        toolbar.addSeparator(new Dimension(12, 0));
        toolbar.add(toggleBtn);
        toolbar.add(removeBtn);
        toolbar.addSeparator(new Dimension(12, 0));
        toolbar.add(toRepeaterBtn);
        toolbar.add(Box.createHorizontalGlue());
        countLabel.setFont(countLabel.getFont().deriveFont(Font.BOLD, 12f));
        countLabel.setForeground(new Color(0xAA, 0xAA, 0xAA));
        toolbar.add(countLabel);

        add(toolbar, BorderLayout.NORTH);

        // Configure table
        table.setRowHeight(24);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setFont(table.getFont().deriveFont(12f));

        table.getColumnModel().getColumn(0).setPreferredWidth(50);
        table.getColumnModel().getColumn(0).setMaxWidth(60);
        table.getColumnModel().getColumn(1).setPreferredWidth(80);
        table.getColumnModel().getColumn(1).setMaxWidth(100);
        table.getColumnModel().getColumn(2).setPreferredWidth(350);
        table.getColumnModel().getColumn(3).setPreferredWidth(250);

        table.getColumnModel().getColumn(1).setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object value,
                    boolean sel, boolean focus, int row, int col) {
                Component c = super.getTableCellRendererComponent(t, value, sel, focus, row, col);
                if (!sel && value != null) {
                    switch (value.toString()) {
                        case "HIGH" -> { c.setBackground(new Color(180, 40, 40)); c.setForeground(Color.WHITE); }
                        case "MEDIUM" -> { c.setBackground(new Color(200, 120, 20)); c.setForeground(Color.WHITE); }
                        case "LOW" -> { c.setBackground(table.getBackground()); c.setForeground(table.getForeground()); }
                        default -> { c.setBackground(table.getBackground()); c.setForeground(table.getForeground()); }
                    }
                } else if (!sel) {
                    c.setBackground(table.getBackground());
                    c.setForeground(table.getForeground());
                }
                return c;
            }
        });

        table.getColumnModel().getColumn(2).setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object value,
                    boolean sel, boolean focus, int row, int col) {
                Component c = super.getTableCellRendererComponent(t, value, sel, focus, row, col);
                int modelRow = t.convertRowIndexToModel(row);
                if (!sel && modelRow < items.size() && items.get(modelRow).done()) {
                    c.setForeground(new Color(0x66, 0xBB, 0x6A));
                } else if (!sel) {
                    c.setForeground(t.getForeground());
                }
                return c;
            }
        });

        add(new JScrollPane(table), BorderLayout.CENTER);
    }

    private void updateCount() {
        long done = items.stream().filter(OrgItem::done).count();
        countLabel.setText(done + "/" + items.size() + " done");
    }

    private static String extractHost(String titleOrUrl) {
        try {
            if (titleOrUrl.startsWith("http")) {
                java.net.URI uri = java.net.URI.create(titleOrUrl);
                return uri.getHost() != null ? uri.getHost() : "localhost";
            }
        } catch (Exception ignored) {}
        return "localhost";
    }

}
