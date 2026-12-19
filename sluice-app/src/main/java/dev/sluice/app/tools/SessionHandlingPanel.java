package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import dev.sluice.core.msg.Target;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

public final class SessionHandlingPanel extends JPanel {
    private static final Color ACCENT = new Color(0xFF, 0x66, 0x33);
    private final MainWindow main;
    private DefaultTableModel rModel;
    private DefaultTableModel mModel;
    private final List<HttpRequest> macroRequests = new ArrayList<>();
    private final AtomicBoolean recording = new AtomicBoolean();
    private int recordingSnapshotSize;
    private JButton recordBtn;
    private JButton stopBtn;
    private JButton testBtn;
    private JLabel macroStatusLabel;

    public SessionHandlingPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout());

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Session Handling Rules", buildRulesTab());
        tabs.addTab("Macros", buildMacrosTab());
        tabs.addTab("Cookie Jar", buildCookieJarTab());
        add(tabs, BorderLayout.CENTER);
    }

    /** Apply session handling rules to an outgoing request. */
    public HttpRequest applySessionRules(HttpRequest req) {
        if (main == null || rModel == null) return req;
        HttpRequest result = req;
        for (int i = 0; i < rModel.getRowCount(); i++) {
            Boolean enabled = (Boolean) rModel.getValueAt(i, 0);
            if (!Boolean.TRUE.equals(enabled)) continue;
            String actions = (String) rModel.getValueAt(i, 3);
            if (actions.contains("Cookie jar")) {
                result = injectCookies(result);
            }
        }
        return result;
    }

    /** After receiving a response, update session state. */
    public void processResponse(HttpRequest req, HttpResponse resp) {
        if (main == null || rModel == null || resp == null) return;
        for (int i = 0; i < rModel.getRowCount(); i++) {
            Boolean enabled = (Boolean) rModel.getValueAt(i, 0);
            if (!Boolean.TRUE.equals(enabled)) continue;
            String actions = (String) rModel.getValueAt(i, 3);
            if (actions.contains("Update cookies")) {
                String host = req.headers().first("Host").orElse("");
                for (String sc : resp.headers().all("Set-Cookie")) {
                    main.cookieJar().store(host, sc);
                }
            }
        }
    }

    /** Replay the recorded macro, chaining cookies between steps. Returns the final response or null. */
    public HttpResponse replayMacro() {
        if (macroRequests.isEmpty() || main == null || main.proxy() == null) return null;
        var loop = new io.netty.channel.nio.NioEventLoopGroup(1);
        HttpResponse lastResp = null;
        String carriedCookies = "";
        try {
            for (HttpRequest req : macroRequests) {
                if (!carriedCookies.isEmpty()) {
                    req = req.withHeaders(req.headers().set("Cookie", carriedCookies));
                }
                req = applySessionRules(req);
                Target t = Target.parse(req.target(), req.headers().first("Host").orElse("localhost"), false);
                try {
                    var result = main.proxy().sendDirect(loop.next(), t.host(), t.port(),
                            t.scheme().equals("https"), req).get(15, java.util.concurrent.TimeUnit.SECONDS);
                    lastResp = result.response();
                    for (String sc : lastResp.headers().all("Set-Cookie")) {
                        String host = req.headers().first("Host").orElse("");
                        main.cookieJar().store(host, sc);
                        int eq = sc.indexOf('=');
                        int semi = sc.indexOf(';');
                        if (eq > 0) {
                            String pair = semi > 0 ? sc.substring(0, semi) : sc;
                            carriedCookies = carriedCookies.isEmpty() ? pair : carriedCookies + "; " + pair;
                        }
                    }
                } catch (Exception e) {
                    break;
                }
            }
        } finally {
            loop.shutdownGracefully();
        }
        return lastResp;
    }

    public List<HttpRequest> macroRequests() { return List.copyOf(macroRequests); }

    private HttpRequest injectCookies(HttpRequest req) {
        if (main.cookieJar() == null) return req;
        String host = req.headers().first("Host").orElse("");
        String path = req.target().split("\\?")[0];
        boolean secure = false;
        String cookieHeader = main.cookieJar().cookieHeader(host, path, secure);
        if (cookieHeader != null && !cookieHeader.isEmpty()) {
            String existing = req.headers().first("Cookie").orElse("");
            String merged = existing.isEmpty() ? cookieHeader : existing + "; " + cookieHeader;
            return req.withHeaders(req.headers().set("Cookie", merged));
        }
        return req;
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

        rModel.addRow(new Object[]{true, "Use cookies from cookie jar", "All URLs", "Cookie jar"});
        rModel.addRow(new Object[]{true, "Update cookies from responses", "All URLs", "Update cookies"});
        rModel.addRow(new Object[]{false, "Run login macro before scanning", "Suite scope", "Run macro, Cookie jar"});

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
        JLabel desc = new JLabel("<html>Macros are predefined sequences of HTTP requests. Record a login flow from live proxy traffic, then replay it to maintain session state during scanning.</html>");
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
        recordBtn = new JButton("Record Macro");
        recordBtn.setBackground(ACCENT);
        recordBtn.setForeground(Color.WHITE);
        recordBtn.addActionListener(e -> startRecording());

        stopBtn = new JButton("Stop Recording");
        stopBtn.setBackground(new Color(0xCC, 0x33, 0x33));
        stopBtn.setForeground(Color.WHITE);
        stopBtn.setVisible(false);
        stopBtn.addActionListener(e -> stopRecording());

        JButton addStep = new JButton("Add from History");
        addStep.addActionListener(e -> addStepFromHistory());
        JButton removeStep = new JButton("Remove");
        removeStep.addActionListener(e -> {
            int row = macroTable.getSelectedRow();
            if (row >= 0) {
                mModel.removeRow(row);
                if (row < macroRequests.size()) macroRequests.remove(row);
                renumberMacroTable();
            }
        });
        JButton upStep = new JButton("Up");
        upStep.addActionListener(e -> {
            int row = macroTable.getSelectedRow();
            if (row > 0) {
                moveRow(macroTable, mModel, -1);
                var req = macroRequests.remove(row);
                macroRequests.add(row - 1, req);
                renumberMacroTable();
            }
        });
        JButton downStep = new JButton("Down");
        downStep.addActionListener(e -> {
            int row = macroTable.getSelectedRow();
            if (row >= 0 && row < mModel.getRowCount() - 1) {
                moveRow(macroTable, mModel, 1);
                var req = macroRequests.remove(row);
                macroRequests.add(row + 1, req);
                renumberMacroTable();
            }
        });
        JButton clearBtn = new JButton("Clear");
        clearBtn.addActionListener(e -> {
            mModel.setRowCount(0);
            macroRequests.clear();
            macroStatusLabel.setText("No macro defined");
        });

        testBtn = new JButton("Test Macro");
        testBtn.addActionListener(e -> testMacro());

        macroStatusLabel = new JLabel("No macro defined");
        macroStatusLabel.setFont(macroStatusLabel.getFont().deriveFont(Font.ITALIC, 11f));
        macroStatusLabel.setForeground(new Color(0xAA, 0xAA, 0xAA));

        buttonBar.add(recordBtn);
        buttonBar.add(stopBtn);
        buttonBar.add(addStep);
        buttonBar.add(removeStep);
        buttonBar.add(upStep);
        buttonBar.add(downStep);
        buttonBar.add(clearBtn);
        buttonBar.add(testBtn);
        buttonBar.add(Box.createHorizontalStrut(12));
        buttonBar.add(macroStatusLabel);

        panel.add(new JScrollPane(macroTable), BorderLayout.CENTER);
        panel.add(buttonBar, BorderLayout.SOUTH);
        return panel;
    }

    private void startRecording() {
        if (main == null || main.proxyPanel() == null) return;
        recordingSnapshotSize = main.proxyPanel().entries().size();
        recording.set(true);
        mModel.setRowCount(0);
        macroRequests.clear();
        recordBtn.setVisible(false);
        stopBtn.setVisible(true);
        testBtn.setEnabled(false);
        macroStatusLabel.setText("Recording... Browse the target, then click Stop.");
        macroStatusLabel.setForeground(new Color(0xCC, 0x33, 0x33));
    }

    private void stopRecording() {
        recording.set(false);
        recordBtn.setVisible(true);
        stopBtn.setVisible(false);
        testBtn.setEnabled(true);

        var allEntries = main.proxyPanel().entries();
        int newEntries = 0;
        for (int i = recordingSnapshotSize; i < allEntries.size(); i++) {
            var entry = allEntries.get(i);
            macroRequests.add(entry.req());
            int status = entry.resp() != null ? entry.resp().status() : 0;
            int length = entry.resp() != null ? entry.resp().bodyUnsafe().length : 0;
            mModel.addRow(new Object[]{mModel.getRowCount() + 1, entry.req().method(),
                    entry.req().target(), status > 0 ? status : "—", length > 0 ? length : "—"});
            newEntries++;
        }
        macroStatusLabel.setText("Recorded " + newEntries + " steps");
        macroStatusLabel.setForeground(new Color(0x66, 0xBB, 0x6A));
    }

    private void addStepFromHistory() {
        if (main == null || main.proxyPanel() == null) return;
        var entries = main.proxyPanel().entries();
        if (entries.isEmpty()) {
            JOptionPane.showMessageDialog(this, "No proxy history entries available.");
            return;
        }
        String[] options = new String[Math.min(entries.size(), 20)];
        for (int i = 0; i < options.length; i++) {
            var e = entries.get(entries.size() - 1 - i);
            options[i] = (entries.size() - i) + ": " + e.req().method() + " " + e.req().target();
        }
        String selected = (String) JOptionPane.showInputDialog(this,
                "Select a request to add:", "Add Macro Step",
                JOptionPane.PLAIN_MESSAGE, null, options, options[0]);
        if (selected != null) {
            int idx = Integer.parseInt(selected.split(":")[0].trim()) - 1;
            var entry = entries.get(idx);
            macroRequests.add(entry.req());
            int status = entry.resp() != null ? entry.resp().status() : 0;
            int length = entry.resp() != null ? entry.resp().bodyUnsafe().length : 0;
            mModel.addRow(new Object[]{mModel.getRowCount() + 1, entry.req().method(),
                    entry.req().target(), status > 0 ? status : "—", length > 0 ? length : "—"});
            macroStatusLabel.setText(macroRequests.size() + " steps defined");
            macroStatusLabel.setForeground(new Color(0xAA, 0xAA, 0xAA));
        }
    }

    private void testMacro() {
        if (macroRequests.isEmpty()) {
            JOptionPane.showMessageDialog(this, "No macro steps defined.\nRecord or add steps from proxy history first.");
            return;
        }
        if (main == null || main.proxy() == null) {
            JOptionPane.showMessageDialog(this, "Proxy not running.");
            return;
        }
        testBtn.setEnabled(false);
        macroStatusLabel.setText("Executing macro...");
        macroStatusLabel.setForeground(ACCENT);

        new Thread(() -> {
            var loop = new io.netty.channel.nio.NioEventLoopGroup(1);
            String carriedCookies = "";
            int step = 0;
            try {
                for (int i = 0; i < macroRequests.size(); i++) {
                    HttpRequest req = macroRequests.get(i);
                    if (!carriedCookies.isEmpty()) {
                        req = req.withHeaders(req.headers().set("Cookie", carriedCookies));
                    }
                    req = applySessionRules(req);
                    Target t = Target.parse(req.target(), req.headers().first("Host").orElse("localhost"), false);
                    step = i;
                    int fStep = i;
                    SwingUtilities.invokeLater(() ->
                            macroStatusLabel.setText("Step " + (fStep + 1) + "/" + macroRequests.size() + "..."));
                    try {
                        var result = main.proxy().sendDirect(loop.next(), t.host(), t.port(),
                                t.scheme().equals("https"), req).get(15, java.util.concurrent.TimeUnit.SECONDS);
                        int status = result.response().status();
                        int length = result.response().bodyUnsafe().length;
                        int row = i;
                        SwingUtilities.invokeLater(() -> {
                            if (row < mModel.getRowCount()) {
                                mModel.setValueAt(status, row, 3);
                                mModel.setValueAt(length, row, 4);
                            }
                        });
                        for (String sc : result.response().headers().all("Set-Cookie")) {
                            String host = req.headers().first("Host").orElse("");
                            main.cookieJar().store(host, sc);
                            int eq = sc.indexOf('=');
                            int semi = sc.indexOf(';');
                            if (eq > 0) {
                                String pair = semi > 0 ? sc.substring(0, semi) : sc;
                                carriedCookies = carriedCookies.isEmpty() ? pair : carriedCookies + "; " + pair;
                            }
                        }
                    } catch (Exception e) {
                        int row = i;
                        SwingUtilities.invokeLater(() -> {
                            if (row < mModel.getRowCount()) {
                                mModel.setValueAt("ERR", row, 3);
                                mModel.setValueAt(0, row, 4);
                            }
                        });
                    }
                }
            } finally {
                loop.shutdownGracefully();
                int fTotal = macroRequests.size();
                SwingUtilities.invokeLater(() -> {
                    testBtn.setEnabled(true);
                    macroStatusLabel.setText("Macro complete: " + fTotal + " steps executed");
                    macroStatusLabel.setForeground(new Color(0x66, 0xBB, 0x6A));
                });
            }
        }).start();
    }

    private void renumberMacroTable() {
        for (int i = 0; i < mModel.getRowCount(); i++) {
            mModel.setValueAt(i + 1, i, 0);
        }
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
        JLabel cookieCount = new JLabel("");
        cookieCount.setFont(cookieCount.getFont().deriveFont(11f));
        cookieCount.setForeground(new Color(0xAA, 0xAA, 0xAA));
        refresh.addActionListener(e2 -> cookieCount.setText(cookieModel.getRowCount() + " cookies"));

        buttonBar.add(refresh);
        buttonBar.add(clearCookies);
        buttonBar.add(Box.createHorizontalStrut(12));
        buttonBar.add(cookieCount);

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
            String existing = (String) rModel.getValueAt(editRow, 3);
            useCookies.setSelected(existing.contains("Cookie jar"));
            runMacro.setSelected(existing.contains("Run macro"));
            checkSession.setSelected(existing.contains("Validate session"));
            updateCookies.setSelected(existing.contains("Update cookies"));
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
