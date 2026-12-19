package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;

public final class SettingsDialog extends JDialog {
    private final MainWindow main;
    private final CardLayout cardLayout = new CardLayout();
    private final JPanel cardsPanel = new JPanel(cardLayout);

    public SettingsDialog(MainWindow main) {
        super(SwingUtilities.getWindowAncestor(main), "Settings", ModalityType.APPLICATION_MODAL);
        this.main = main;
        setMinimumSize(new Dimension(800, 600));
        setLocationRelativeTo(main);
        buildUi();
    }

    private void buildUi() {
        DefaultListModel<String> catModel = new DefaultListModel<>();
        catModel.addElement("Proxy");
        catModel.addElement("Scanner");
        catModel.addElement("Intruder");
        catModel.addElement("Repeater");
        catModel.addElement("Collaborator");
        catModel.addElement("Connections");
        catModel.addElement("User Interface");
        catModel.addElement("Project");

        JList<String> categoryList = new JList<>(catModel);
        categoryList.setSelectedIndex(0);
        categoryList.setFont(categoryList.getFont().deriveFont(14f));
        categoryList.setFixedCellHeight(32);

        cardsPanel.add(buildProxySettings(), "Proxy");
        cardsPanel.add(buildScannerSettings(), "Scanner");
        cardsPanel.add(buildIntruderSettings(), "Intruder");
        cardsPanel.add(buildRepeaterSettings(), "Repeater");
        cardsPanel.add(buildCollaboratorSettings(), "Collaborator");
        cardsPanel.add(buildConnectionSettings(), "Connections");
        cardsPanel.add(buildUiSettings(), "User Interface");
        cardsPanel.add(buildProjectSettings(), "Project");

        categoryList.addListSelectionListener(e -> {
            String selected = categoryList.getSelectedValue();
            if (selected != null) cardLayout.show(cardsPanel, selected);
        });

        JScrollPane listScroll = new JScrollPane(categoryList);
        listScroll.setPreferredSize(new Dimension(180, 0));

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, listScroll, cardsPanel);
        split.setDividerLocation(180);

        JPanel buttonPanel = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT));
        JButton ok = new JButton("OK");
        JButton cancel = new JButton("Cancel");
        ok.addActionListener(e -> { applySettings(); dispose(); });
        cancel.addActionListener(e -> dispose());
        buttonPanel.add(ok);
        buttonPanel.add(cancel);

        getContentPane().setLayout(new BorderLayout());
        getContentPane().add(split, BorderLayout.CENTER);
        getContentPane().add(buttonPanel, BorderLayout.SOUTH);
    }

    private JSpinner proxyPort;
    private JTextField proxyBind;
    private JCheckBox interceptRequests;
    private JCheckBox interceptResponses;

    private JPanel buildProxySettings() {
        JPanel p = new JPanel();
        p.setLayout(new javax.swing.BoxLayout(p, javax.swing.BoxLayout.Y_AXIS));
        p.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        addSectionHeader(p, "Proxy Listeners");
        JPanel listenerRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT));
        listenerRow.add(new JLabel("Bind address:"));
        proxyBind = new JTextField("127.0.0.1", 15);
        listenerRow.add(proxyBind);
        listenerRow.add(new JLabel("Port:"));
        proxyPort = new JSpinner(new SpinnerNumberModel(8080, 1, 65535, 1));
        listenerRow.add(proxyPort);
        p.add(listenerRow);

        addSectionHeader(p, "Intercept");
        interceptRequests = new JCheckBox("Intercept client requests", true);
        interceptResponses = new JCheckBox("Intercept server responses", false);
        p.add(interceptRequests);
        p.add(interceptResponses);

        addSectionHeader(p, "Response Modification");
        p.add(new JCheckBox("Remove all cookies in incoming requests", false));
        p.add(new JCheckBox("Remove cache headers from incoming requests", false));
        p.add(new JCheckBox("Set response header: X-Frame-Options: DENY", false));
        p.add(new JCheckBox("Convert HTTPS links to HTTP", false));

        p.add(javax.swing.Box.createVerticalGlue());
        return p;
    }

    private JCheckBox passiveScan;
    private JCheckBox activeScan;
    private JSpinner scanThreads;
    private JSpinner maxCrawlDepth;

    private JPanel buildScannerSettings() {
        JPanel p = new JPanel();
        p.setLayout(new javax.swing.BoxLayout(p, javax.swing.BoxLayout.Y_AXIS));
        p.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        addSectionHeader(p, "Scan Mode");
        passiveScan = new JCheckBox("Enable passive scanning", true);
        activeScan = new JCheckBox("Enable active scanning", true);
        p.add(passiveScan);
        p.add(activeScan);

        addSectionHeader(p, "Active Scan Engine");
        JPanel threadRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT));
        threadRow.add(new JLabel("Concurrent scan threads:"));
        scanThreads = new JSpinner(new SpinnerNumberModel(4, 1, 20, 1));
        threadRow.add(scanThreads);
        p.add(threadRow);

        JPanel depthRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT));
        depthRow.add(new JLabel("Max crawl depth:"));
        maxCrawlDepth = new JSpinner(new SpinnerNumberModel(3, 1, 10, 1));
        depthRow.add(maxCrawlDepth);
        p.add(depthRow);

        addSectionHeader(p, "Scan Checks");
        p.add(new JCheckBox("SQL injection (error-based)", true));
        p.add(new JCheckBox("SQL injection (time-based blind)", true));
        p.add(new JCheckBox("Cross-site scripting (reflected)", true));
        p.add(new JCheckBox("Cross-site scripting (stored/blind)", true));
        p.add(new JCheckBox("OS command injection", true));
        p.add(new JCheckBox("Path traversal", true));
        p.add(new JCheckBox("Server-side request forgery", true));
        p.add(new JCheckBox("Server-side template injection", true));
        p.add(new JCheckBox("XML external entity injection", true));
        p.add(new JCheckBox("Open redirect", true));

        p.add(javax.swing.Box.createVerticalGlue());
        return p;
    }

    private JPanel buildIntruderSettings() {
        JPanel p = new JPanel();
        p.setLayout(new javax.swing.BoxLayout(p, javax.swing.BoxLayout.Y_AXIS));
        p.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        addSectionHeader(p, "Attack Engine");
        JPanel threadRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT));
        threadRow.add(new JLabel("Number of threads:"));
        threadRow.add(new JSpinner(new SpinnerNumberModel(1, 1, 50, 1)));
        p.add(threadRow);

        JPanel retryRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT));
        retryRow.add(new JLabel("Number of retries on network failure:"));
        retryRow.add(new JSpinner(new SpinnerNumberModel(0, 0, 10, 1)));
        p.add(retryRow);

        JPanel delayRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT));
        delayRow.add(new JLabel("Throttle between requests (ms):"));
        delayRow.add(new JSpinner(new SpinnerNumberModel(0, 0, 10000, 100)));
        p.add(delayRow);

        addSectionHeader(p, "Payload Encoding");
        p.add(new JCheckBox("URL-encode payloads", true));
        p.add(new JCheckBox("Follow redirects", false));

        p.add(javax.swing.Box.createVerticalGlue());
        return p;
    }

    private JPanel buildRepeaterSettings() {
        JPanel p = new JPanel();
        p.setLayout(new javax.swing.BoxLayout(p, javax.swing.BoxLayout.Y_AXIS));
        p.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        addSectionHeader(p, "Request Handling");
        p.add(new JCheckBox("Follow redirects (up to 10)", false));
        p.add(new JCheckBox("Process cookies in redirects", true));
        p.add(new JCheckBox("Update Content-Length", true));
        p.add(new JCheckBox("Unpack gzip / deflate", true));

        addSectionHeader(p, "Display");
        p.add(new JCheckBox("Pretty-print JSON responses", true));
        p.add(new JCheckBox("Pretty-print XML responses", true));
        p.add(new JCheckBox("Syntax highlighting", true));

        p.add(javax.swing.Box.createVerticalGlue());
        return p;
    }

    private JTextField collabDomain;
    private JSpinner collabHttpPort;
    private JSpinner collabDnsPort;

    private JPanel buildCollaboratorSettings() {
        JPanel p = new JPanel();
        p.setLayout(new javax.swing.BoxLayout(p, javax.swing.BoxLayout.Y_AXIS));
        p.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        addSectionHeader(p, "Collaborator Server");
        JPanel domainRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT));
        domainRow.add(new JLabel("Collaborator domain:"));
        collabDomain = new JTextField("collab.sluice.local", 25);
        domainRow.add(collabDomain);
        p.add(domainRow);

        JPanel httpRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT));
        httpRow.add(new JLabel("HTTP port:"));
        collabHttpPort = new JSpinner(new SpinnerNumberModel(9090, 1, 65535, 1));
        httpRow.add(collabHttpPort);
        p.add(httpRow);

        JPanel dnsRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT));
        dnsRow.add(new JLabel("DNS port:"));
        collabDnsPort = new JSpinner(new SpinnerNumberModel(5353, 1, 65535, 1));
        dnsRow.add(collabDnsPort);
        p.add(dnsRow);

        JButton startCollab = new JButton("Start Collaborator Server");
        startCollab.addActionListener(e -> {
            JOptionPane.showMessageDialog(this,
                    "Collaborator server will start on " + collabDomain.getText()
                    + " (HTTP:" + collabHttpPort.getValue() + ", DNS:" + collabDnsPort.getValue() + ")",
                    "Collaborator", JOptionPane.INFORMATION_MESSAGE);
        });
        p.add(startCollab);

        addSectionHeader(p, "Polling");
        p.add(new JCheckBox("Auto-poll for interactions every 10 seconds", true));

        p.add(javax.swing.Box.createVerticalGlue());
        return p;
    }

    private JPanel buildConnectionSettings() {
        JPanel p = new JPanel();
        p.setLayout(new javax.swing.BoxLayout(p, javax.swing.BoxLayout.Y_AXIS));
        p.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        addSectionHeader(p, "Upstream Proxy");
        p.add(new JCheckBox("Use upstream proxy server", false));
        JPanel upstreamRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT));
        upstreamRow.add(new JLabel("Proxy host:"));
        upstreamRow.add(new JTextField("", 20));
        upstreamRow.add(new JLabel("Port:"));
        upstreamRow.add(new JSpinner(new SpinnerNumberModel(0, 0, 65535, 1)));
        p.add(upstreamRow);

        addSectionHeader(p, "Timeouts");
        JPanel connectRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT));
        connectRow.add(new JLabel("Connection timeout (s):"));
        connectRow.add(new JSpinner(new SpinnerNumberModel(10, 1, 120, 1)));
        p.add(connectRow);

        JPanel readRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT));
        readRow.add(new JLabel("Read timeout (s):"));
        readRow.add(new JSpinner(new SpinnerNumberModel(30, 1, 300, 1)));
        p.add(readRow);

        addSectionHeader(p, "TLS");
        p.add(new JCheckBox("Negotiate TLS 1.3 when available", true));
        p.add(new JCheckBox("Pass-through for unrecognised TLS hosts", false));

        p.add(javax.swing.Box.createVerticalGlue());
        return p;
    }

    private JPanel buildUiSettings() {
        JPanel p = new JPanel();
        p.setLayout(new javax.swing.BoxLayout(p, javax.swing.BoxLayout.Y_AXIS));
        p.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        addSectionHeader(p, "Theme");
        JPanel themeRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT));
        themeRow.add(new JLabel("Theme:"));
        javax.swing.JComboBox<String> themeBox = new javax.swing.JComboBox<>(new String[]{"Dark", "Light"});
        themeRow.add(themeBox);
        p.add(themeRow);

        addSectionHeader(p, "Font");
        JPanel fontRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT));
        fontRow.add(new JLabel("Editor font size:"));
        fontRow.add(new JSpinner(new SpinnerNumberModel(12, 8, 24, 1)));
        p.add(fontRow);

        addSectionHeader(p, "HTTP Message Display");
        p.add(new JCheckBox("Colorize HTTP methods", true));
        p.add(new JCheckBox("Highlight parameters in URL", true));
        p.add(new JCheckBox("Show response time", true));
        p.add(new JCheckBox("Word wrap in editors", false));

        p.add(javax.swing.Box.createVerticalGlue());
        return p;
    }

    private JPanel buildProjectSettings() {
        JPanel p = new JPanel();
        p.setLayout(new javax.swing.BoxLayout(p, javax.swing.BoxLayout.Y_AXIS));
        p.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        addSectionHeader(p, "Project File");
        JPanel pathRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT));
        pathRow.add(new JLabel("Location:"));
        JTextField pathField = new JTextField(30);
        pathField.setEditable(false);
        if (main.store() != null) {
            pathField.setText(main.store().toString());
        }
        pathRow.add(pathField);
        p.add(pathRow);

        addSectionHeader(p, "Data");
        JButton exportBtn = new JButton("Export Project Config...");
        JButton importBtn = new JButton("Import Project Config...");
        JButton snapshotBtn = new JButton("Save Project Copy...");
        p.add(exportBtn);
        p.add(importBtn);
        p.add(snapshotBtn);

        p.add(javax.swing.Box.createVerticalGlue());
        return p;
    }

    private void addSectionHeader(JPanel panel, String title) {
        panel.add(javax.swing.Box.createVerticalStrut(12));
        JLabel label = new JLabel(title);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 14f));
        label.setAlignmentX(0);
        panel.add(label);
        panel.add(javax.swing.Box.createVerticalStrut(4));
    }

    private void applySettings() {
        // Settings are applied when the dialog is confirmed
    }
}
