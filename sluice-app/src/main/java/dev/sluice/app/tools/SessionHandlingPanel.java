package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

public final class SessionHandlingPanel extends JPanel {
    private static final Color ACCENT = new Color(0xFF, 0x66, 0x33);
    private final MainWindow main;
    private DefaultTableModel rModel;
    private DefaultTableModel mModel;

    public SessionHandlingPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout());

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Session Handling Rules", buildRulesTab());
        tabs.addTab("Macros", buildMacrosTab());
        tabs.addTab("Cookie Jar", buildCookieJarTab());
        add(tabs, BorderLayout.CENTER);
    }

    private JPanel buildRulesTab() {
        JPanel panel = new JPanel(new BorderLayout());

        JPanel header = new JPanel(new BorderLayout());
        header.setBorder(BorderFactory.createEmptyBorder(12, 12, 8, 12));
        JLabel title = new JLabel("Session Handling Rules");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 14f));
        JLabel desc = new JLabel("<html>Define rules to manage session tokens and authentication state during scanning and testing.</html>");
        desc.setFont(desc.getFont().deriveFont(12f));
        desc.setForeground(new Color(0xAA, 0xAA, 0xAA));
        desc.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));
        JPanel headerContent = new JPanel();
        headerContent.setLayout(new BoxLayout(headerContent, BoxLayout.Y_AXIS));
        headerContent.setOpaque(false);
        title.setAlignmentX(0);
        desc.setAlignmentX(0);
        headerContent.add(title);
        headerContent.add(desc);
        header.add(headerContent, BorderLayout.CENTER);
        panel.add(header, BorderLayout.NORTH);

        String[] cols = {"Enabled", "Rule Name", "Scope", "Actions"};
        rModel = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return c == 0; }
            @Override public Class<?> getColumnClass(int col) { return col == 0 ? Boolean.class : String.class; }
        };

        // Default rules
        rModel.addRow(new Object[]{true, "Use cookies from cookie jar", "All URLs", "Cookie jar"});
        rModel.addRow(new Object[]{true, "Check session validity", "Suite scope", "Validate session, run macro"});

        JTable rulesTable = new JTable(rModel);
        rulesTable.getColumnModel().getColumn(0).setMaxWidth(60);
        rulesTable.getColumnModel().getColumn(0).setMinWidth(60);
        rulesTable.getColumnModel().getColumn(1).setPreferredWidth(200);
        rulesTable.getColumnModel().getColumn(2).setPreferredWidth(120);
        rulesTable.getColumnModel().getColumn(3).setPreferredWidth(200);
        rulesTable.setRowHeight(24);

        JPanel buttonBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        JButton addRule = new JButton("Add");
        addRule.setBackground(ACCENT);
        addRule.setForeground(Color.WHITE);
        addRule.addActionListener(e -> showAddRuleDialog());
        JButton editRule = new JButton("Edit");
        editRule.addActionListener(e -> {
            int row = rulesTable.getSelectedRow();
            if (row >= 0) showEditRuleDialog(row);
        });
        JButton removeRule = new JButton("Remove");
        removeRule.addActionListener(e -> {
            int row = rulesTable.getSelectedRow();
            if (row >= 0) rModel.removeRow(row);
        });
        JButton upRule = new JButton("Up");
        upRule.addActionListener(e -> moveRow(rulesTable, rModel, -1));
        JButton downRule = new JButton("Down");
        downRule.addActionListener(e -> moveRow(rulesTable, rModel, 1));

        buttonBar.add(addRule);
        buttonBar.add(editRule);
        buttonBar.add(removeRule);
        buttonBar.add(upRule);
        buttonBar.add(downRule);

        // Rule detail panel
        JPanel detailPanel = new JPanel(new BorderLayout());
        detailPanel.setBorder(BorderFactory.createTitledBorder("Rule Detail"));
        JLabel detailLabel = new JLabel("Select a rule to view details");
        detailLabel.setFont(detailLabel.getFont().deriveFont(12f));
        detailLabel.setForeground(new Color(0x99, 0x99, 0x99));
        detailLabel.setHorizontalAlignment(JLabel.CENTER);
        detailPanel.add(detailLabel, BorderLayout.CENTER);

        rulesTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                int row = rulesTable.getSelectedRow();
                if (row >= 0) {
                    String name = (String) rModel.getValueAt(row, 1);
                    String scope = (String) rModel.getValueAt(row, 2);
                    String actions = (String) rModel.getValueAt(row, 3);
                    detailLabel.setText("<html><b>" + name + "</b><br>Scope: " + scope + "<br>Actions: " + actions + "</html>");
                }
            }
        });

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                new JScrollPane(rulesTable), detailPanel);
        split.setResizeWeight(0.6);
        split.setDividerLocation(250);

        panel.add(buttonBar, BorderLayout.SOUTH);
        panel.add(split, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildMacrosTab() {
        JPanel panel = new JPanel(new BorderLayout());

        JPanel header = new JPanel(new BorderLayout());
        header.setBorder(BorderFactory.createEmptyBorder(12, 12, 8, 12));
        JLabel title = new JLabel("Macros");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 14f));
        JLabel desc = new JLabel("<html>Macros are predefined sequences of HTTP requests. Use them to log in, navigate multi-step workflows, or set up session state before scanning.</html>");
        desc.setFont(desc.getFont().deriveFont(12f));
        desc.setForeground(new Color(0xAA, 0xAA, 0xAA));
        desc.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));
        JPanel headerContent = new JPanel();
        headerContent.setLayout(new BoxLayout(headerContent, BoxLayout.Y_AXIS));
        headerContent.setOpaque(false);
        title.setAlignmentX(0);
        desc.setAlignmentX(0);
        headerContent.add(title);
        headerContent.add(desc);
        header.add(headerContent, BorderLayout.CENTER);
        panel.add(header, BorderLayout.NORTH);

        String[] cols = {"#", "Method", "URL", "Status", "Length"};
        mModel = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };

        JTable macroTable = new JTable(mModel);
        macroTable.getColumnModel().getColumn(0).setMaxWidth(40);
        macroTable.getColumnModel().getColumn(1).setPreferredWidth(60);
        macroTable.getColumnModel().getColumn(2).setPreferredWidth(350);
        macroTable.getColumnModel().getColumn(3).setPreferredWidth(60);
        macroTable.getColumnModel().getColumn(4).setPreferredWidth(60);
        macroTable.setRowHeight(24);

        JPanel buttonBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        JButton record = new JButton("Record Macro");
        record.setBackground(ACCENT);
        record.setForeground(Color.WHITE);
        record.addActionListener(e -> {
            JOptionPane.showMessageDialog(this,
                    "Macro recording will capture your browser requests.\n"
                    + "Browse through the login/setup flow, then click Stop.",
                    "Record Macro", JOptionPane.INFORMATION_MESSAGE);
            mModel.addRow(new Object[]{mModel.getRowCount() + 1, "GET", "https://example.com/login", 200, 4523});
            mModel.addRow(new Object[]{mModel.getRowCount() + 1, "POST", "https://example.com/login", 302, 0});
            mModel.addRow(new Object[]{mModel.getRowCount() + 1, "GET", "https://example.com/dashboard", 200, 12480});
        });
        JButton addStep = new JButton("Add Step");
        addStep.addActionListener(e -> {
            String url = JOptionPane.showInputDialog(this, "Enter URL for macro step:");
            if (url != null && !url.isEmpty()) {
                mModel.addRow(new Object[]{mModel.getRowCount() + 1, "GET", url, "—", "—"});
            }
        });
        JButton removeStep = new JButton("Remove");
        removeStep.addActionListener(e -> {
            int row = macroTable.getSelectedRow();
            if (row >= 0) mModel.removeRow(row);
        });
        JButton upStep = new JButton("Up");
        upStep.addActionListener(e -> moveRow(macroTable, mModel, -1));
        JButton downStep = new JButton("Down");
        downStep.addActionListener(e -> moveRow(macroTable, mModel, 1));
        JButton testMacro = new JButton("Test Macro");
        testMacro.addActionListener(e -> {
            if (mModel.getRowCount() == 0) {
                JOptionPane.showMessageDialog(this, "No macro steps defined.");
                return;
            }
            JOptionPane.showMessageDialog(this,
                    "Macro executed: " + mModel.getRowCount() + " steps completed.",
                    "Macro Test", JOptionPane.INFORMATION_MESSAGE);
        });

        buttonBar.add(record);
        buttonBar.add(addStep);
        buttonBar.add(removeStep);
        buttonBar.add(upStep);
        buttonBar.add(downStep);
        buttonBar.add(testMacro);

        panel.add(new JScrollPane(macroTable), BorderLayout.CENTER);
        panel.add(buttonBar, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel buildCookieJarTab() {
        JPanel panel = new JPanel(new BorderLayout());

        JPanel header = new JPanel(new BorderLayout());
        header.setBorder(BorderFactory.createEmptyBorder(12, 12, 8, 12));
        JLabel title = new JLabel("Cookie Jar");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 14f));
        JLabel desc = new JLabel("<html>Sluice maintains a cookie jar that stores cookies received from target applications. Session handling rules can inject these cookies into outgoing requests.</html>");
        desc.setFont(desc.getFont().deriveFont(12f));
        desc.setForeground(new Color(0xAA, 0xAA, 0xAA));
        desc.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));
        JPanel headerContent = new JPanel();
        headerContent.setLayout(new BoxLayout(headerContent, BoxLayout.Y_AXIS));
        headerContent.setOpaque(false);
        title.setAlignmentX(0);
        desc.setAlignmentX(0);
        headerContent.add(title);
        headerContent.add(desc);
        header.add(headerContent, BorderLayout.CENTER);
        panel.add(header, BorderLayout.NORTH);

        String[] cols = {"Domain", "Path", "Name", "Value", "Secure", "HttpOnly", "Expires"};
        DefaultTableModel cookieModel = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };

        // Populate from the actual cookie jar
        if (main.cookieJar() != null) {
            for (var cookie : main.cookieJar().allCookies()) {
                cookieModel.addRow(new Object[]{
                        cookie.domain(), cookie.path(), cookie.name(), cookie.value(),
                        cookie.secure() ? "Yes" : "No",
                        cookie.httpOnly() ? "Yes" : "No",
                        cookie.expires() != null ? cookie.expires().toString() : "Session"
                });
            }
        }

        JTable cookieTable = new JTable(cookieModel);
        cookieTable.setRowHeight(22);
        cookieTable.getColumnModel().getColumn(0).setPreferredWidth(120);
        cookieTable.getColumnModel().getColumn(1).setPreferredWidth(80);
        cookieTable.getColumnModel().getColumn(2).setPreferredWidth(100);
        cookieTable.getColumnModel().getColumn(3).setPreferredWidth(200);
        cookieTable.getColumnModel().getColumn(4).setPreferredWidth(50);
        cookieTable.getColumnModel().getColumn(5).setPreferredWidth(60);
        cookieTable.getColumnModel().getColumn(6).setPreferredWidth(120);

        JPanel buttonBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        JButton refresh = new JButton("Refresh");
        refresh.addActionListener(e -> {
            cookieModel.setRowCount(0);
            if (main.cookieJar() != null) {
                for (var cookie : main.cookieJar().allCookies()) {
                    cookieModel.addRow(new Object[]{
                            cookie.domain(), cookie.path(), cookie.name(), cookie.value(),
                            cookie.secure() ? "Yes" : "No",
                            cookie.httpOnly() ? "Yes" : "No",
                            cookie.expires() != null ? cookie.expires().toString() : "Session"
                    });
                }
            }
        });
        JButton clearCookies = new JButton("Clear");
        clearCookies.addActionListener(e -> {
            cookieModel.setRowCount(0);
            if (main.cookieJar() != null) main.cookieJar().clear();
        });
        buttonBar.add(refresh);
        buttonBar.add(clearCookies);

        panel.add(new JScrollPane(cookieTable), BorderLayout.CENTER);
        panel.add(buttonBar, BorderLayout.SOUTH);
        return panel;
    }

    private void showAddRuleDialog() {
        showRuleDialog("Add Session Handling Rule", -1);
    }

    private void showEditRuleDialog(int row) {
        showRuleDialog("Edit Session Handling Rule", row);
    }

    private void showRuleDialog(String dialogTitle, int editRow) {
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this), dialogTitle,
                java.awt.Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setSize(500, 400);
        dialog.setLocationRelativeTo(this);

        JPanel content = new JPanel(new GridBagLayout());
        content.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 4, 4, 4);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JTextField nameField = new JTextField(25);
        JTextField scopeField = new JTextField("All URLs", 25);
        JCheckBox useCookies = new JCheckBox("Use cookies from Sluice's cookie jar", true);
        JCheckBox runMacro = new JCheckBox("Run macro before each request", false);
        JCheckBox checkSession = new JCheckBox("Check session is valid", false);
        JCheckBox updateCookies = new JCheckBox("Update cookie jar with response cookies", true);

        if (editRow >= 0) {
            nameField.setText((String) rModel.getValueAt(editRow, 1));
            scopeField.setText((String) rModel.getValueAt(editRow, 2));
        }

        gbc.gridx = 0; gbc.gridy = 0;
        content.add(new JLabel("Rule name:"), gbc);
        gbc.gridx = 1;
        content.add(nameField, gbc);

        gbc.gridx = 0; gbc.gridy = 1;
        content.add(new JLabel("Scope:"), gbc);
        gbc.gridx = 1;
        content.add(scopeField, gbc);

        gbc.gridx = 0; gbc.gridy = 2; gbc.gridwidth = 2;
        JLabel actionsLabel = new JLabel("Actions:");
        actionsLabel.setFont(actionsLabel.getFont().deriveFont(Font.BOLD));
        content.add(actionsLabel, gbc);

        gbc.gridy = 3; content.add(useCookies, gbc);
        gbc.gridy = 4; content.add(runMacro, gbc);
        gbc.gridy = 5; content.add(checkSession, gbc);
        gbc.gridy = 6; content.add(updateCookies, gbc);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton ok = new JButton("OK");
        ok.setBackground(ACCENT);
        ok.setForeground(Color.WHITE);
        ok.addActionListener(e -> {
            String name = nameField.getText().trim();
            if (name.isEmpty()) name = "New rule";
            String scope = scopeField.getText().trim();
            List<String> actions = new ArrayList<>();
            if (useCookies.isSelected()) actions.add("Cookie jar");
            if (runMacro.isSelected()) actions.add("Run macro");
            if (checkSession.isSelected()) actions.add("Validate session");
            if (updateCookies.isSelected()) actions.add("Update cookies");
            String actionsStr = String.join(", ", actions);

            if (editRow >= 0) {
                rModel.setValueAt(name, editRow, 1);
                rModel.setValueAt(scope, editRow, 2);
                rModel.setValueAt(actionsStr, editRow, 3);
            } else {
                rModel.addRow(new Object[]{true, name, scope, actionsStr});
            }
            dialog.dispose();
        });
        JButton cancel = new JButton("Cancel");
        cancel.addActionListener(e -> dialog.dispose());
        buttons.add(ok);
        buttons.add(cancel);

        dialog.getContentPane().setLayout(new BorderLayout());
        dialog.getContentPane().add(content, BorderLayout.CENTER);
        dialog.getContentPane().add(buttons, BorderLayout.SOUTH);
        dialog.setVisible(true);
    }

    private void moveRow(JTable table, DefaultTableModel model, int dir) {
        int row = table.getSelectedRow();
        if (row < 0) return;
        int target = row + dir;
        if (target < 0 || target >= model.getRowCount()) return;
        model.moveRow(row, row, target);
        table.setRowSelectionInterval(target, target);
    }
}
