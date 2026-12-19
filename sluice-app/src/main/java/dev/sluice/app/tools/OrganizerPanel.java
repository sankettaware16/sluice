package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import java.awt.BorderLayout;
import java.awt.Font;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JToolBar;
import javax.swing.SwingUtilities;

/** Organizes items for manual testing workflows. */
public final class OrganizerPanel extends JPanel {
    private final DefaultListModel<OrgItem> itemModel = new DefaultListModel<>();
    private final JList<OrgItem> itemList = new JList<>(itemModel);
    private final JTextArea notes = new JTextArea();

    record OrgItem(String title, String notes, boolean done) {
        @Override public String toString() { return (done ? "[x] " : "[ ] ") + title; }
    }

    public void addItem(String title) {
        SwingUtilities.invokeLater(() -> itemModel.addElement(new OrgItem(title, "", false)));
    }

    public OrganizerPanel(MainWindow main) {
        setLayout(new BorderLayout());

        JToolBar toolbar = new JToolBar();
        toolbar.setFloatable(false);
        JTextField title = new JTextField(20);
        JButton add = new JButton("Add");
        JButton toggle = new JButton("Toggle Done");
        JButton remove = new JButton("Remove");
        add.addActionListener(e -> {
            if (!title.getText().isBlank()) {
                itemModel.addElement(new OrgItem(title.getText().trim(), "", false));
                title.setText("");
            }
        });
        toggle.addActionListener(e -> {
            int idx = itemList.getSelectedIndex();
            if (idx >= 0) {
                OrgItem old = itemModel.get(idx);
                itemModel.set(idx, new OrgItem(old.title(), notes.getText(), !old.done()));
            }
        });
        remove.addActionListener(e -> {
            int idx = itemList.getSelectedIndex();
            if (idx >= 0) itemModel.remove(idx);
        });
        toolbar.add(title);
        toolbar.add(add);
        toolbar.addSeparator();
        toolbar.add(toggle);
        toolbar.add(remove);
        add(toolbar, BorderLayout.NORTH);

        notes.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        itemList.addListSelectionListener(e -> {
            int idx = itemList.getSelectedIndex();
            if (idx >= 0) notes.setText(itemModel.get(idx).notes());
        });

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                new JScrollPane(itemList), new JScrollPane(notes));
        split.setDividerLocation(300);
        add(split, BorderLayout.CENTER);
    }
}
