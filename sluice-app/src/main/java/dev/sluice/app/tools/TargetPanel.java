package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import dev.sluice.core.proxy.PatternScope;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

public final class TargetPanel extends JPanel {
    private final MainWindow main;
    private final SiteMapPanel siteMapPanel;
    private final DefaultTableModel includeModel;
    private final DefaultTableModel excludeModel;
    private final List<PatternScope.Rule> includeRules = new ArrayList<>();
    private final List<PatternScope.Rule> excludeRules = new ArrayList<>();

    public TargetPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout());

        JTabbedPane inner = new JTabbedPane();

        // Site map tab
        siteMapPanel = new SiteMapPanel(main);
        inner.addTab("Site map", siteMapPanel);

        // Scope tab
        JPanel scopePanel = new JPanel(new BorderLayout());
        JPanel scopeContent = new JPanel(new GridLayout(2, 1, 5, 5));

        // Include table
        String[] cols = {"Scheme", "Host Pattern", "Port", "Path Prefix"};
        includeModel = new DefaultTableModel(cols, 0);
        JTable includeTable = new JTable(includeModel);
        JPanel includePanel = new JPanel(new BorderLayout());
        includePanel.setBorder(BorderFactory.createTitledBorder("Include in scope"));
        JToolBar includeBar = new JToolBar();
        includeBar.setFloatable(false);
        JButton addInclude = new JButton("Add");
        JButton removeInclude = new JButton("Remove");
        addInclude.addActionListener(e -> addScopeRule(includeModel, includeRules));
        removeInclude.addActionListener(e -> removeScopeRule(includeTable, includeModel, includeRules));
        includeBar.add(addInclude);
        includeBar.add(removeInclude);
        includePanel.add(includeBar, BorderLayout.NORTH);
        includePanel.add(new JScrollPane(includeTable), BorderLayout.CENTER);

        // Exclude table
        excludeModel = new DefaultTableModel(cols, 0);
        JTable excludeTable = new JTable(excludeModel);
        JPanel excludePanel = new JPanel(new BorderLayout());
        excludePanel.setBorder(BorderFactory.createTitledBorder("Exclude from scope"));
        JToolBar excludeBar = new JToolBar();
        excludeBar.setFloatable(false);
        JButton addExclude = new JButton("Add");
        JButton removeExclude = new JButton("Remove");
        addExclude.addActionListener(e -> addScopeRule(excludeModel, excludeRules));
        removeExclude.addActionListener(e -> removeScopeRule(excludeTable, excludeModel, excludeRules));
        excludeBar.add(addExclude);
        excludeBar.add(removeExclude);
        excludePanel.add(excludeBar, BorderLayout.NORTH);
        excludePanel.add(new JScrollPane(excludeTable), BorderLayout.CENTER);

        scopeContent.add(includePanel);
        scopeContent.add(excludePanel);
        scopePanel.add(scopeContent, BorderLayout.CENTER);
        inner.addTab("Scope", scopePanel);

        add(inner, BorderLayout.CENTER);
    }

    public SiteMapPanel siteMapPanel() { return siteMapPanel; }

    public PatternScope currentScope() {
        return new PatternScope(List.copyOf(includeRules), List.copyOf(excludeRules));
    }

    public boolean isInScope(String url) {
        try {
            var uri = java.net.URI.create(url);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            int port = uri.getPort();
            if (port < 0) port = "https".equals(scheme) ? 443 : 80;
            String path = uri.getPath();
            if (path == null) path = "/";
            return currentScope().inScope(scheme, host, port, path);
        } catch (Exception e) { return false; }
    }

    public void addToScope(String url) {
        try {
            var uri = java.net.URI.create(url);
            String host = uri.getHost();
            if (host == null) return;
            String scheme = uri.getScheme();
            int port = uri.getPort();
            PatternScope.Rule rule = new PatternScope.Rule(scheme, Pattern.compile(Pattern.quote(host)), port < 0 ? 0 : port, "/");
            includeRules.add(rule);
            includeModel.addRow(new Object[]{scheme != null ? scheme : "Any", host, port > 0 ? port : "Any", "/"});
        } catch (Exception ignored) {}
    }

    private void addScopeRule(DefaultTableModel model, List<PatternScope.Rule> rules) {
        JTextField scheme = new JTextField("Any");
        JTextField host = new JTextField();
        JTextField port = new JTextField("Any");
        JTextField path = new JTextField("/");
        JPanel panel = new JPanel(new GridLayout(4, 2, 5, 5));
        panel.add(new JLabel("Scheme (or Any):")); panel.add(scheme);
        panel.add(new JLabel("Host regex:")); panel.add(host);
        panel.add(new JLabel("Port (or Any):")); panel.add(port);
        panel.add(new JLabel("Path prefix:")); panel.add(path);
        int result = JOptionPane.showConfirmDialog(this, panel, "Add Scope Rule", JOptionPane.OK_CANCEL_OPTION);
        if (result == JOptionPane.OK_OPTION && !host.getText().isBlank()) {
            String s = scheme.getText().trim();
            String h = host.getText().trim();
            String po = port.getText().trim();
            String pa = path.getText().trim();
            PatternScope.Rule rule = new PatternScope.Rule(
                "Any".equalsIgnoreCase(s) ? null : s,
                Pattern.compile(h),
                "Any".equalsIgnoreCase(po) ? 0 : Integer.parseInt(po),
                pa.isEmpty() ? null : pa
            );
            rules.add(rule);
            model.addRow(new Object[]{s, h, po, pa});
        }
    }

    private void removeScopeRule(JTable table, DefaultTableModel model, List<PatternScope.Rule> rules) {
        int idx = table.getSelectedRow();
        if (idx >= 0 && idx < rules.size()) {
            rules.remove(idx);
            model.removeRow(idx);
        }
    }
}
