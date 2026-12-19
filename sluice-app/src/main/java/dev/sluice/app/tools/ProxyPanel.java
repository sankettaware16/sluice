package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import dev.sluice.core.msg.MessageMetadata;
import dev.sluice.core.msg.WebSocketFrame;
import dev.sluice.core.proxy.TrafficSink;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.JToolBar;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

public final class ProxyPanel extends JPanel implements TrafficSink {
    private static final Color ACCENT = new Color(0xFF, 0x66, 0x33);
    private final MainWindow main;
    private final JTabbedPane subTabs = new JTabbedPane(JTabbedPane.TOP);

    // --- Intercept tab ---
    private final JToggleButton interceptToggle = new JToggleButton("Intercept off");
    private final JTextArea interceptView = new JTextArea();
    private final CardLayout interceptCards = new CardLayout();
    private final JPanel interceptBody = new JPanel(interceptCards);

    // --- HTTP history tab ---
    private final DefaultTableModel historyModel;
    private final JTable historyTable;
    private final HttpMessageEditor requestView = new HttpMessageEditor(false);
    private final HttpMessageEditor responseView = new HttpMessageEditor(false);
    private final java.util.List<HistoryEntry> entries = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final TableRowSorter<DefaultTableModel> rowSorter;
    private volatile int maxHistorySize = 10_000;

    // --- WebSocket history tab ---
    private final DefaultTableModel wsModel;
    private int wsCount = 0;

    private final java.util.Map<Integer, Color> rowHighlights = new java.util.concurrent.ConcurrentHashMap<>();

    public record HistoryEntry(HttpRequest req, HttpResponse resp, MessageMetadata meta) {}

    public ProxyPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout());

        // === HTTP History model ===
        String[] histCols = {"#", "Host", "Method", "URL", "Params", "Status", "Length", "MIME", "Ext", "TLS", "IP", "Time", "Notes"};
        historyModel = new DefaultTableModel(histCols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return c == 12; }
            @Override public Class<?> getColumnClass(int col) {
                return switch (col) {
                    case 0, 5, 6 -> Integer.class;
                    default -> String.class;
                };
            }
        };
        historyTable = new JTable(historyModel);
        rowSorter = new TableRowSorter<>(historyModel);
        historyTable.setRowSorter(rowSorter);

        // === WebSocket History model ===
        String[] wsCols = {"#", "URL", "Direction", "Opcode", "Length", "Time"};
        wsModel = new DefaultTableModel(wsCols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };

        subTabs.addTab("Intercept", buildInterceptTab());
        subTabs.addTab("HTTP history", buildHistoryTab());
        subTabs.addTab("WebSockets history", buildWsTab());
        subTabs.addTab("Match and replace", buildMatchReplaceTab());
        subTabs.addTab("Proxy settings", buildProxySettingsTab());

        add(subTabs, BorderLayout.CENTER);
    }

    // ==================== Intercept Tab ====================

    private JPanel buildInterceptTab() {
        JPanel panel = new JPanel(new BorderLayout());

        // Toolbar matching Burp layout: [Intercept off] [Forward ▾] [Drop ▾] ... glue ... [Open browser]
        JToolBar toolbar = new JToolBar();
        toolbar.setFloatable(false);
        toolbar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(0x3A, 0x3A, 0x3D)),
                BorderFactory.createEmptyBorder(4, 8, 4, 8)));

        interceptToggle.setText("◉ Intercept off");
        interceptToggle.setFont(interceptToggle.getFont().deriveFont(Font.BOLD, 12f));
        interceptToggle.setFocusPainted(false);
        interceptToggle.setBackground(new Color(0x3A, 0x3A, 0x3D));
        interceptToggle.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x55, 0x55, 0x58), 1, true),
                BorderFactory.createEmptyBorder(4, 12, 4, 12)));
        interceptToggle.addActionListener(e -> {
            boolean on = interceptToggle.isSelected();
            main.interceptQueue().setEnabled(on);
            interceptToggle.setText(on ? "◉ Intercept is on" : "◉ Intercept off");
            interceptToggle.setBackground(on ? ACCENT : new Color(0x3A, 0x3A, 0x3D));
            interceptToggle.setForeground(on ? Color.WHITE : new Color(0xCC, 0xCC, 0xCC));
            interceptCards.show(interceptBody, on ? "editor" : "off");
            if (on) refreshInterceptedView();
        });

        JButton forwardBtn = new JButton("→  Forward  ▾");
        forwardBtn.setToolTipText("Forward the intercepted request");
        forwardBtn.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x55, 0x55, 0x58), 1, true),
                BorderFactory.createEmptyBorder(4, 10, 4, 10)));
        forwardBtn.addActionListener(e -> forwardIntercepted());

        JButton dropBtn = new JButton("Drop  ▾");
        dropBtn.setToolTipText("Drop the intercepted request");
        dropBtn.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x55, 0x55, 0x58), 1, true),
                BorderFactory.createEmptyBorder(4, 10, 4, 10)));
        dropBtn.addActionListener(e -> dropIntercepted());

        JButton forwardAll = new JButton("Forward all");
        forwardAll.addActionListener(e -> {
            main.interceptQueue().releaseAllForwarding();
            interceptView.setText("");
        });

        JButton openBrowserBtn = new JButton("⊕  Open browser");
        openBrowserBtn.setBackground(ACCENT);
        openBrowserBtn.setForeground(Color.WHITE);
        openBrowserBtn.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ACCENT, 1, true),
                BorderFactory.createEmptyBorder(4, 12, 4, 12)));
        openBrowserBtn.addActionListener(e -> {
            try {
                var desktop = java.awt.Desktop.getDesktop();
                desktop.browse(java.net.URI.create("http://127.0.0.1:8080"));
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this,
                        "Configure your browser proxy to 127.0.0.1:8080",
                        "Open Browser", JOptionPane.INFORMATION_MESSAGE);
            }
        });

        toolbar.add(interceptToggle);
        toolbar.addSeparator(new Dimension(8, 0));
        toolbar.add(forwardBtn);
        toolbar.addSeparator(new Dimension(4, 0));
        toolbar.add(dropBtn);
        toolbar.addSeparator(new Dimension(8, 0));
        toolbar.add(forwardAll);
        toolbar.add(Box.createHorizontalGlue());
        toolbar.add(openBrowserBtn);

        panel.add(toolbar, BorderLayout.NORTH);

        // "Intercept is off" panel — matches Burp's centered layout
        JPanel offPanel = new JPanel(new GridBagLayout());
        JPanel offContent = new JPanel();
        offContent.setLayout(new BoxLayout(offContent, BoxLayout.Y_AXIS));
        offContent.setOpaque(false);

        JLabel offTitle = new JLabel("Intercept is off");
        offTitle.setFont(offTitle.getFont().deriveFont(Font.BOLD, 22f));
        offTitle.setForeground(new Color(0xCC, 0xCC, 0xCC));
        offTitle.setAlignmentX(0.5f);

        JLabel offDesc = new JLabel("<html><div style='text-align:center;width:400px'>"
                + "If you turn Intercept on, messages between Sluice's browser and your "
                + "target servers are held here.<br>This enables you to analyze and modify "
                + "these messages, before you forward them.</div></html>");
        offDesc.setFont(offDesc.getFont().deriveFont(Font.PLAIN, 13f));
        offDesc.setForeground(new Color(0x99, 0x99, 0x99));
        offDesc.setAlignmentX(0.5f);

        JPanel offButtons = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 0));
        offButtons.setOpaque(false);
        JButton learnMore = new JButton("Learn more");
        JButton openBrowser2 = new JButton("Open browser");
        openBrowser2.setBackground(ACCENT);
        openBrowser2.setForeground(Color.WHITE);
        openBrowser2.addActionListener(e -> openBrowserBtn.doClick());
        offButtons.add(learnMore);
        offButtons.add(openBrowser2);

        offContent.add(Box.createVerticalStrut(8));
        offContent.add(offTitle);
        offContent.add(Box.createVerticalStrut(16));
        offContent.add(offDesc);
        offContent.add(Box.createVerticalStrut(20));
        offContent.add(offButtons);
        offPanel.add(offContent, new GridBagConstraints());

        interceptView.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        interceptView.setLineWrap(false);

        interceptBody.add(offPanel, "off");
        interceptBody.add(new JScrollPane(interceptView), "editor");
        interceptCards.show(interceptBody, "off");

        panel.add(interceptBody, BorderLayout.CENTER);
        return panel;
    }

    private void forwardIntercepted() {
        var pending = main.interceptQueue().pendingRequests();
        if (!pending.isEmpty()) {
            var held = pending.get(0);
            String edited = interceptView.getText();
            HttpRequest req = parseRawRequest(edited);
            if (req != null) {
                held.forward(req);
            } else {
                held.forward();
            }
        }
        refreshInterceptedView();
    }

    private void dropIntercepted() {
        var pending = main.interceptQueue().pendingRequests();
        if (!pending.isEmpty()) {
            pending.get(0).drop();
        }
        refreshInterceptedView();
    }

    private void refreshInterceptedView() {
        var pending = main.interceptQueue().pendingRequests();
        if (pending.isEmpty()) {
            interceptView.setText("");
        } else {
            interceptView.setText(formatRequest(pending.get(0).original()));
        }
    }

    // ==================== HTTP History Tab ====================

    private JPanel buildHistoryTab() {
        JPanel panel = new JPanel(new BorderLayout());

        JToolBar toolbar = new JToolBar();
        toolbar.setFloatable(false);

        toolbar.add(new JLabel(" Filter: "));
        JTextField filterField = new JTextField(20);
        filterField.putClientProperty("JTextField.placeholderText", "URL, method, host, or status...");
        filterField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override public void insertUpdate(javax.swing.event.DocumentEvent e) { applyFilter(filterField.getText()); }
            @Override public void removeUpdate(javax.swing.event.DocumentEvent e) { applyFilter(filterField.getText()); }
            @Override public void changedUpdate(javax.swing.event.DocumentEvent e) { applyFilter(filterField.getText()); }
        });
        JButton clearFilter = new JButton("Clear");
        clearFilter.addActionListener(e -> filterField.setText(""));
        toolbar.add(filterField);
        toolbar.add(clearFilter);

        panel.add(toolbar, BorderLayout.NORTH);

        historyTable.setAutoResizeMode(JTable.AUTO_RESIZE_LAST_COLUMN);
        historyTable.getSelectionModel().addListSelectionListener(e -> showSelected());
        historyTable.setRowHeight(20);

        historyTable.getColumnModel().getColumn(5).setCellRenderer(new StatusCellRenderer());

        int[] widths = {40, 120, 55, 300, 45, 50, 60, 70, 40, 30, 100, 65, 100};
        for (int i = 0; i < widths.length && i < historyTable.getColumnCount(); i++) {
            historyTable.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }

        historyTable.setDefaultRenderer(Object.class, new HighlightRowRenderer());
        historyTable.setDefaultRenderer(Integer.class, new HighlightRowRenderer());

        JPopupMenu popup = buildContextMenu();
        historyTable.setComponentPopupMenu(popup);
        historyTable.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mousePressed(java.awt.event.MouseEvent e) {
                if (e.isPopupTrigger() || SwingUtilities.isRightMouseButton(e)) {
                    int row = historyTable.rowAtPoint(e.getPoint());
                    if (row >= 0) historyTable.setRowSelectionInterval(row, row);
                }
            }
        });

        JPanel reqPanel = new JPanel(new BorderLayout());
        reqPanel.add(makeSectionLabel("Request"), BorderLayout.NORTH);
        reqPanel.add(requestView, BorderLayout.CENTER);

        JPanel respPanel = new JPanel(new BorderLayout());
        respPanel.add(makeSectionLabel("Response"), BorderLayout.NORTH);
        respPanel.add(responseView, BorderLayout.CENTER);

        JSplitPane reqResp = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, reqPanel, respPanel);
        reqResp.setDividerLocation(500);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                new JScrollPane(historyTable), reqResp);
        split.setDividerLocation(300);
        panel.add(split, BorderLayout.CENTER);

        return panel;
    }

    private JLabel makeSectionLabel(String text) {
        JLabel label = new JLabel("  " + text);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 11f));
        label.setOpaque(true);
        label.setPreferredSize(new Dimension(0, 22));
        return label;
    }

    // ==================== WebSocket History Tab ====================

    private JPanel buildWsTab() {
        JPanel panel = new JPanel(new BorderLayout());
        JTable wsTable = new JTable(wsModel);
        wsTable.setRowHeight(20);
        panel.add(new JScrollPane(wsTable), BorderLayout.CENTER);
        return panel;
    }

    // ==================== Match and Replace Tab ====================

    private JPanel buildMatchReplaceTab() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JLabel header = new JLabel("Match and Replace Rules");
        header.setFont(header.getFont().deriveFont(Font.BOLD, 14f));
        header.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));

        String[] cols = {"Enabled", "Type", "Match", "Replace", "Comment"};
        DefaultTableModel mrModel = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return true; }
            @Override public Class<?> getColumnClass(int col) { return col == 0 ? Boolean.class : String.class; }
        };

        // Default rules matching Burp
        mrModel.addRow(new Object[]{true, "Request header", "^If-None-Match:.*$", "", "Remove If-None-Match"});
        mrModel.addRow(new Object[]{true, "Request header", "^If-Modified-Since:.*$", "", "Remove If-Modified-Since"});
        mrModel.addRow(new Object[]{false, "Response header", "^Content-Security-Policy:.*$", "", "Remove CSP header"});
        mrModel.addRow(new Object[]{false, "Response header", "^X-Frame-Options:.*$", "", "Remove X-Frame-Options"});
        mrModel.addRow(new Object[]{false, "Response body", "autocomplete=\"off\"", "autocomplete=\"on\"", "Enable autocomplete"});
        mrModel.addRow(new Object[]{false, "Request header", "^Sec-WebSocket-Version:.*$", "", "Remove WS version"});

        JTable mrTable = new JTable(mrModel);
        mrTable.setRowHeight(24);
        mrTable.setShowGrid(false);
        mrTable.getColumnModel().getColumn(0).setMaxWidth(60);
        mrTable.getColumnModel().getColumn(0).setMinWidth(60);
        mrTable.getColumnModel().getColumn(1).setPreferredWidth(130);
        mrTable.getColumnModel().getColumn(2).setPreferredWidth(250);
        mrTable.getColumnModel().getColumn(3).setPreferredWidth(200);
        mrTable.getColumnModel().getColumn(4).setPreferredWidth(180);

        // Type column combo box
        JComboBox<String> typeCombo = new JComboBox<>(new String[]{
                "Request header", "Request body", "Request first line",
                "Request param name", "Request param value",
                "Response header", "Response body", "Response first line"
        });
        mrTable.getColumnModel().getColumn(1).setCellEditor(new javax.swing.DefaultCellEditor(typeCombo));

        JPanel buttonBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        JButton addRule = new JButton("Add");
        addRule.setBackground(ACCENT);
        addRule.setForeground(Color.WHITE);
        addRule.addActionListener(e -> mrModel.addRow(new Object[]{true, "Request header", "", "", ""}));

        JButton removeRule = new JButton("Remove");
        removeRule.addActionListener(e -> {
            int row = mrTable.getSelectedRow();
            if (row >= 0) mrModel.removeRow(row);
        });

        JButton moveUp = new JButton("Up");
        moveUp.addActionListener(e -> {
            int row = mrTable.getSelectedRow();
            if (row > 0) {
                mrModel.moveRow(row, row, row - 1);
                mrTable.setRowSelectionInterval(row - 1, row - 1);
            }
        });

        JButton moveDown = new JButton("Down");
        moveDown.addActionListener(e -> {
            int row = mrTable.getSelectedRow();
            if (row >= 0 && row < mrModel.getRowCount() - 1) {
                mrModel.moveRow(row, row, row + 1);
                mrTable.setRowSelectionInterval(row + 1, row + 1);
            }
        });

        buttonBar.add(addRule);
        buttonBar.add(removeRule);
        buttonBar.add(moveUp);
        buttonBar.add(moveDown);

        JPanel top = new JPanel(new BorderLayout());
        top.add(header, BorderLayout.NORTH);
        top.add(buttonBar, BorderLayout.SOUTH);

        panel.add(top, BorderLayout.NORTH);
        panel.add(new JScrollPane(mrTable), BorderLayout.CENTER);
        return panel;
    }

    // ==================== Proxy Settings Tab ====================

    private JPanel buildProxySettingsTab() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        // Proxy listeners section
        JLabel listenersHeader = new JLabel("Proxy listeners");
        listenersHeader.setFont(listenersHeader.getFont().deriveFont(Font.BOLD, 14f));

        JLabel listenersDesc = new JLabel("Configure the proxy listeners that Sluice uses to receive incoming HTTP requests.");
        listenersDesc.setFont(listenersDesc.getFont().deriveFont(12f));
        listenersDesc.setForeground(new Color(0xAA, 0xAA, 0xAA));
        listenersDesc.setBorder(BorderFactory.createEmptyBorder(4, 0, 12, 0));

        String[] listenerCols = {"Running", "Interface", "Port", "Certificate"};
        DefaultTableModel listenerModel = new DefaultTableModel(listenerCols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return c == 0; }
            @Override public Class<?> getColumnClass(int col) { return col == 0 ? Boolean.class : String.class; }
        };
        listenerModel.addRow(new Object[]{true, "127.0.0.1", "8080", "Per-host certificates (Sluice CA)"});

        JTable listenerTable = new JTable(listenerModel);
        listenerTable.setRowHeight(24);
        listenerTable.setShowGrid(false);
        listenerTable.getColumnModel().getColumn(0).setMaxWidth(70);
        listenerTable.getColumnModel().getColumn(0).setMinWidth(70);
        listenerTable.getColumnModel().getColumn(1).setPreferredWidth(120);
        listenerTable.getColumnModel().getColumn(2).setPreferredWidth(60);
        listenerTable.getColumnModel().getColumn(3).setPreferredWidth(300);

        JPanel listenerButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        JButton addListener = new JButton("Add");
        addListener.setBackground(ACCENT);
        addListener.setForeground(Color.WHITE);
        addListener.addActionListener(e -> {
            String iface = JOptionPane.showInputDialog(this, "Bind address:", "127.0.0.1");
            if (iface != null) {
                String port = JOptionPane.showInputDialog(this, "Port:", "8081");
                if (port != null) {
                    listenerModel.addRow(new Object[]{false, iface, port, "Per-host certificates (Sluice CA)"});
                }
            }
        });
        JButton editListener = new JButton("Edit");
        JButton removeListener = new JButton("Remove");
        removeListener.addActionListener(e -> {
            int row = listenerTable.getSelectedRow();
            if (row >= 0 && listenerModel.getRowCount() > 1) listenerModel.removeRow(row);
        });
        listenerButtons.add(addListener);
        listenerButtons.add(editListener);
        listenerButtons.add(removeListener);

        JScrollPane listenerScroll = new JScrollPane(listenerTable);
        listenerScroll.setPreferredSize(new Dimension(0, 120));

        // Request handling section
        JPanel requestHandling = new JPanel();
        requestHandling.setLayout(new BoxLayout(requestHandling, BoxLayout.Y_AXIS));
        requestHandling.setBorder(BorderFactory.createEmptyBorder(16, 0, 0, 0));

        JLabel reqHeader = new JLabel("Request handling");
        reqHeader.setFont(reqHeader.getFont().deriveFont(Font.BOLD, 14f));
        reqHeader.setAlignmentX(0);
        requestHandling.add(reqHeader);
        requestHandling.add(Box.createVerticalStrut(8));

        JCheckBox unpackGzip = new JCheckBox("Unpack gzip / deflate in requests", false);
        JCheckBox updateContentLength = new JCheckBox("Update Content-Length header", true);
        JCheckBox stripProxyHeaders = new JCheckBox("Strip Proxy-* headers from requests", true);
        JCheckBox removeEncoding = new JCheckBox("Remove Accept-Encoding header from requests", false);
        JCheckBox stripSecHeaders = new JCheckBox("Strip Sec-WebSocket-Extensions header", false);

        unpackGzip.setAlignmentX(0);
        updateContentLength.setAlignmentX(0);
        stripProxyHeaders.setAlignmentX(0);
        removeEncoding.setAlignmentX(0);
        stripSecHeaders.setAlignmentX(0);

        requestHandling.add(unpackGzip);
        requestHandling.add(updateContentLength);
        requestHandling.add(stripProxyHeaders);
        requestHandling.add(removeEncoding);
        requestHandling.add(stripSecHeaders);

        // Response handling section
        requestHandling.add(Box.createVerticalStrut(16));
        JLabel respHeader = new JLabel("Response handling");
        respHeader.setFont(respHeader.getFont().deriveFont(Font.BOLD, 14f));
        respHeader.setAlignmentX(0);
        requestHandling.add(respHeader);
        requestHandling.add(Box.createVerticalStrut(8));

        JCheckBox unpackGzipResp = new JCheckBox("Unpack gzip / deflate in responses", false);
        unpackGzipResp.setAlignmentX(0);
        requestHandling.add(unpackGzipResp);

        // Performance section
        requestHandling.add(Box.createVerticalStrut(16));
        JLabel perfHeader = new JLabel("Performance");
        perfHeader.setFont(perfHeader.getFont().deriveFont(Font.BOLD, 14f));
        perfHeader.setAlignmentX(0);
        requestHandling.add(perfHeader);
        requestHandling.add(Box.createVerticalStrut(8));

        JPanel maxHistRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        maxHistRow.setOpaque(false);
        maxHistRow.setAlignmentX(0);
        maxHistRow.add(new JLabel("Max history entries:"));
        javax.swing.JSpinner maxHistSpinner = new javax.swing.JSpinner(
            new javax.swing.SpinnerNumberModel(maxHistorySize, 100, 100_000, 1000));
        maxHistSpinner.setPreferredSize(new Dimension(100, 24));
        maxHistSpinner.addChangeListener(e ->
            setMaxHistorySize((Integer) maxHistSpinner.getValue()));
        maxHistRow.add(maxHistSpinner);
        JLabel maxHistDesc = new JLabel("  (oldest entries are evicted when exceeded)");
        maxHistDesc.setFont(maxHistDesc.getFont().deriveFont(11f));
        maxHistDesc.setForeground(new Color(0xAA, 0xAA, 0xAA));
        maxHistRow.add(maxHistDesc);
        requestHandling.add(maxHistRow);

        // TLS pass through section
        requestHandling.add(Box.createVerticalStrut(16));
        JLabel tlsHeader = new JLabel("TLS pass through");
        tlsHeader.setFont(tlsHeader.getFont().deriveFont(Font.BOLD, 14f));
        tlsHeader.setAlignmentX(0);
        requestHandling.add(tlsHeader);
        requestHandling.add(Box.createVerticalStrut(4));

        JLabel tlsDesc = new JLabel("<html>Connections to these hosts will pass directly through without MitM interception.</html>");
        tlsDesc.setFont(tlsDesc.getFont().deriveFont(12f));
        tlsDesc.setForeground(new Color(0xAA, 0xAA, 0xAA));
        tlsDesc.setAlignmentX(0);
        requestHandling.add(tlsDesc);

        // Assemble
        JPanel top = new JPanel(new BorderLayout());
        JPanel headerPanel = new JPanel();
        headerPanel.setLayout(new BoxLayout(headerPanel, BoxLayout.Y_AXIS));
        listenersHeader.setAlignmentX(0);
        listenersDesc.setAlignmentX(0);
        headerPanel.add(listenersHeader);
        headerPanel.add(listenersDesc);
        headerPanel.add(listenerButtons);
        top.add(headerPanel, BorderLayout.NORTH);
        top.add(listenerScroll, BorderLayout.CENTER);

        JPanel all = new JPanel(new BorderLayout());
        all.add(top, BorderLayout.NORTH);
        all.add(new JScrollPane(requestHandling), BorderLayout.CENTER);

        panel.add(all, BorderLayout.CENTER);
        return panel;
    }

    // ==================== Context Menu ====================

    private JPopupMenu buildContextMenu() {
        JPopupMenu popup = new JPopupMenu();
        JMenuItem toRepeater = new JMenuItem("Send to Repeater");
        JMenuItem toIntruder = new JMenuItem("Send to Intruder");
        JMenuItem toOrganizer = new JMenuItem("Send to Organizer");
        JMenuItem toScope = new JMenuItem("Add to scope");
        JMenuItem copyUrl = new JMenuItem("Copy URL");
        JMenuItem copyAsCurl = new JMenuItem("Copy as cURL command");

        toRepeater.addActionListener(e -> {
            int row = getModelRow();
            if (row >= 0 && row < entries.size()) main.sendToRepeater(entries.get(row).req());
        });
        toIntruder.addActionListener(e -> {
            int row = getModelRow();
            if (row >= 0 && row < entries.size()) main.sendToIntruder(entries.get(row).req());
        });
        toOrganizer.addActionListener(e -> {
            int row = getModelRow();
            if (row >= 0 && row < entries.size()) main.sendToOrganizer(entries.get(row).req());
        });
        toScope.addActionListener(e -> {
            int row = getModelRow();
            if (row >= 0) {
                String url = getUrlForRow(row);
                if (main.targetPanel() != null) main.targetPanel().addToScope(url);
            }
        });
        copyUrl.addActionListener(e -> {
            int row = getModelRow();
            if (row >= 0) {
                String url = getUrlForRow(row);
                java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new java.awt.datatransfer.StringSelection(url), null);
            }
        });
        copyAsCurl.addActionListener(e -> {
            int row = getModelRow();
            if (row >= 0 && row < entries.size()) {
                HttpRequest req = entries.get(row).req();
                StringBuilder curl = new StringBuilder("curl");
                String url = getUrlForRow(row);
                curl.append(" '").append(url).append("'");
                if (!"GET".equals(req.method())) {
                    curl.append(" -X ").append(req.method());
                }
                req.headers().entries().forEach(h -> {
                    if (!h.name().equalsIgnoreCase("host"))
                        curl.append(" -H '").append(h.name()).append(": ").append(h.value()).append("'");
                });
                if (req.bodyUnsafe().length > 0) {
                    curl.append(" -d '").append(new String(req.bodyUnsafe(), StandardCharsets.UTF_8)).append("'");
                }
                java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new java.awt.datatransfer.StringSelection(curl.toString()), null);
            }
        });

        // Highlight submenu
        JMenu highlightMenu = new JMenu("Highlight");
        Color[][] colors = {
            {new Color(220, 50, 50), null}, {new Color(255, 140, 0), null},
            {new Color(230, 220, 50), null}, {new Color(50, 180, 50), null},
            {new Color(50, 200, 200), null}, {new Color(70, 130, 220), null},
            {new Color(220, 100, 180), null}, {new Color(140, 140, 140), null},
        };
        String[] colorNames = {"Red", "Orange", "Yellow", "Green", "Cyan", "Blue", "Pink", "Gray"};
        for (int ci = 0; ci < colorNames.length; ci++) {
            Color color = colors[ci][0];
            JMenuItem colorItem = new JMenuItem(colorNames[ci]);
            colorItem.setForeground(color);
            colorItem.addActionListener(ev -> {
                int modelRow = getModelRow();
                if (modelRow >= 0) {
                    rowHighlights.put(modelRow, color);
                    historyTable.repaint();
                }
            });
            highlightMenu.add(colorItem);
        }
        JMenuItem clearHighlight = new JMenuItem("None");
        clearHighlight.addActionListener(ev -> {
            int modelRow = getModelRow();
            if (modelRow >= 0) {
                rowHighlights.remove(modelRow);
                historyTable.repaint();
            }
        });
        highlightMenu.addSeparator();
        highlightMenu.add(clearHighlight);

        popup.add(toRepeater);
        popup.add(toIntruder);
        popup.add(toOrganizer);
        popup.addSeparator();
        popup.add(highlightMenu);
        popup.addSeparator();
        popup.add(toScope);
        popup.addSeparator();
        popup.add(copyUrl);
        popup.add(copyAsCurl);
        return popup;
    }

    private int getModelRow() {
        int viewRow = historyTable.getSelectedRow();
        if (viewRow < 0) return -1;
        return historyTable.convertRowIndexToModel(viewRow);
    }

    private String getUrlForRow(int modelRow) {
        return (String) historyModel.getValueAt(modelRow, 3);
    }

    // ==================== TrafficSink ====================

    @Override
    public void completed(HttpRequest request, Optional<HttpResponse> response, MessageMetadata metadata) {
        HttpResponse resp = response.orElse(null);
        entries.add(new HistoryEntry(request, resp, metadata));
        // Evict oldest entries when history exceeds the cap
        int excess = entries.size() - maxHistorySize;
        if (excess > 0) {
            for (int i = 0; i < excess; i++) {
                if (!entries.isEmpty()) entries.remove(0);
            }
            SwingUtilities.invokeLater(() -> {
                while (historyModel.getRowCount() > maxHistorySize) {
                    historyModel.removeRow(0);
                }
            });
        }
        String url = request.target();
        if (!url.contains("://") && metadata.remoteAddress() != null) {
            String scheme = metadata.tls().isPresent() ? "https" : "http";
            url = scheme + "://" + metadata.remoteAddress() + url;
        }
        String finalUrl = url;

        String host = request.headers().first("Host").orElse("-");
        boolean hasParams = request.target().contains("?") || request.bodyUnsafe().length > 0;
        int status = resp != null ? resp.status() : 0;
        int length = resp != null ? resp.bodyUnsafe().length : 0;
        String mime = resp != null ? resp.headers().first("Content-Type").orElse("-") : "-";
        if (mime.contains(";")) mime = mime.substring(0, mime.indexOf(';')).trim();
        String ext = extractExtension(request.target());
        boolean tls = metadata.tls().isPresent();
        String ip = metadata.remoteAddress() != null ? metadata.remoteAddress() : "-";
        if (ip.contains(":")) ip = ip.substring(0, ip.lastIndexOf(':'));
        String time = metadata.timestamp().toString().substring(11, 19);

        String fMime = mime;
        String fIp = ip;
        SwingUtilities.invokeLater(() -> {
            int n = entries.size();
            historyModel.addRow(new Object[]{
                n, host, request.method(), finalUrl,
                hasParams ? "✓" : "",
                status, length, fMime, ext,
                tls ? "✓" : "", fIp, time, ""
            });
        });

        main.incrementRequestCount();

        if (resp != null && main.cookieJar() != null) {
            String h = request.headers().first("Host").orElse("");
            resp.headers().all("Set-Cookie").forEach(sc -> main.cookieJar().store(h, sc));
        }
        final var fResp = resp;
        SwingUtilities.invokeLater(() -> {
            if (fResp != null && main.scanner() != null) {
                var issues = main.scanner().passiveScan(request, fResp, finalUrl);
                if (!issues.isEmpty() && main.scannerPanel() != null) {
                    main.scannerPanel().notifyPassiveResult(issues);
                }
            }
            if (main.targetPanel() != null) {
                main.targetPanel().siteMapPanel().addEntry(finalUrl, request, fResp);
            }
        });
    }

    @Override
    public void webSocketFrame(WebSocketFrame frame, String url, MessageMetadata metadata) {
        wsCount++;
        int n = wsCount;
        String dir = frame.direction() == WebSocketFrame.Direction.CLIENT_TO_SERVER ? "→" : "←";
        String time = metadata.timestamp().toString().substring(11, 19);
        SwingUtilities.invokeLater(() ->
            wsModel.addRow(new Object[]{n, url, dir, frame.opcode().name(), frame.payloadUnsafe().length, time})
        );
    }

    // ==================== Public API ====================

    public void refreshInterceptState() {
        boolean on = main.interceptQueue().enabled();
        interceptToggle.setSelected(on);
        interceptToggle.setText(on ? "Intercept is on" : "Intercept off");
        interceptCards.show(interceptBody, on ? "editor" : "off");
    }

    public int requestCount() {
        return entries.size();
    }

    public java.util.List<HistoryEntry> entries() {
        return java.util.List.copyOf(entries);
    }

    public JTable historyTable() {
        return historyTable;
    }

    public void setMaxHistorySize(int max) {
        this.maxHistorySize = Math.max(100, max);
    }

    public int maxHistorySize() {
        return maxHistorySize;
    }

    // ==================== Helpers ====================

    private void showSelected() {
        int modelRow = getModelRow();
        if (modelRow < 0 || modelRow >= entries.size()) return;
        HistoryEntry e = entries.get(modelRow);
        requestView.setText(formatRequest(e.req()));
        if (e.resp() != null) {
            String ct = e.resp().headers().first("Content-Type").orElse("");
            responseView.setContentType(ct);
            responseView.setText(formatResponse(e.resp()));
        } else {
            responseView.setText("(no response)");
        }
    }

    private static String formatRequest(HttpRequest r) {
        StringBuilder sb = new StringBuilder();
        sb.append(r.method()).append(" ").append(r.target()).append(" ").append(r.protocol()).append("\n");
        r.headers().entries().forEach(h -> sb.append(h.name()).append(": ").append(h.value()).append("\n"));
        sb.append("\n");
        if (r.bodyUnsafe().length > 0) sb.append(new String(r.bodyUnsafe(), StandardCharsets.UTF_8));
        return sb.toString();
    }

    private static String formatResponse(HttpResponse r) {
        StringBuilder sb = new StringBuilder();
        sb.append(r.protocol()).append(" ").append(r.status()).append(" ").append(r.reason()).append("\n");
        r.headers().entries().forEach(h -> sb.append(h.name()).append(": ").append(h.value()).append("\n"));
        sb.append("\n");
        if (r.bodyUnsafe().length > 0) sb.append(new String(r.bodyUnsafe(), StandardCharsets.UTF_8));
        return sb.toString();
    }

    private void applyFilter(String text) {
        if (text == null || text.isBlank()) {
            rowSorter.setRowFilter(null);
        } else {
            rowSorter.setRowFilter(javax.swing.RowFilter.regexFilter("(?i)" + java.util.regex.Pattern.quote(text)));
        }
    }

    private static String extractExtension(String target) {
        String path = target;
        int q = path.indexOf('?');
        if (q >= 0) path = path.substring(0, q);
        int slash = path.lastIndexOf('/');
        if (slash >= 0) path = path.substring(slash + 1);
        int dot = path.lastIndexOf('.');
        if (dot >= 0 && dot < path.length() - 1) {
            String ext = path.substring(dot + 1);
            if (ext.length() <= 10) return ext;
        }
        return "";
    }

    private static HttpRequest parseRawRequest(String raw) {
        try {
            String[] lines = raw.split("\n");
            if (lines.length == 0) return null;
            String[] parts = lines[0].split("\\s+", 3);
            if (parts.length < 2) return null;
            var headers = new java.util.ArrayList<dev.sluice.core.msg.HttpHeaders.Header>();
            int i = 1;
            for (; i < lines.length; i++) {
                String line = lines[i].trim();
                if (line.isEmpty()) { i++; break; }
                int colon = line.indexOf(':');
                if (colon > 0) headers.add(new dev.sluice.core.msg.HttpHeaders.Header(
                        line.substring(0, colon).trim(), line.substring(colon + 1).trim()));
            }
            StringBuilder body = new StringBuilder();
            for (; i < lines.length; i++) {
                if (body.length() > 0) body.append("\n");
                body.append(lines[i]);
            }
            return new HttpRequest(parts[0], parts[1], dev.sluice.core.msg.Protocol.HTTP_1_1,
                    new dev.sluice.core.msg.HttpHeaders(headers),
                    body.toString().getBytes(StandardCharsets.UTF_8), false);
        } catch (Exception e) {
            return null;
        }
    }

    // ==================== Cell Renderers ====================

    private static final class StatusCellRenderer extends DefaultTableCellRenderer {
        private static final Color GREEN = new Color(0, 180, 0);
        private static final Color BLUE = new Color(70, 130, 220);
        private static final Color ORANGE = new Color(220, 150, 0);
        private static final Color RED = new Color(220, 60, 60);

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                boolean isSelected, boolean hasFocus, int row, int column) {
            Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            if (!isSelected && value instanceof Integer status && status > 0) {
                if (status >= 200 && status < 300) c.setForeground(GREEN);
                else if (status >= 300 && status < 400) c.setForeground(BLUE);
                else if (status >= 400 && status < 500) c.setForeground(ORANGE);
                else if (status >= 500) c.setForeground(RED);
                else c.setForeground(table.getForeground());
            } else if (!isSelected) {
                c.setForeground(table.getForeground());
            }
            setHorizontalAlignment(SwingConstants.CENTER);
            return c;
        }
    }

    private final class HighlightRowRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                boolean isSelected, boolean hasFocus, int row, int column) {
            Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            if (!isSelected) {
                int modelRow = table.convertRowIndexToModel(row);
                Color hl = rowHighlights.get(modelRow);
                if (hl != null) {
                    c.setBackground(new Color(hl.getRed(), hl.getGreen(), hl.getBlue(), 50));
                    c.setForeground(hl);
                } else {
                    c.setBackground(table.getBackground());
                    c.setForeground(table.getForeground());
                }
            }
            return c;
        }
    }
}
