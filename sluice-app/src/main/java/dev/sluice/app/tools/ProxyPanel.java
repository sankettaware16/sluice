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
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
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
    private final MainWindow main;
    private final JTabbedPane subTabs = new JTabbedPane(JTabbedPane.TOP);

    // --- Intercept tab ---
    private final JToggleButton interceptToggle = new JToggleButton("Intercept is off");
    private final JTextArea interceptView = new JTextArea();
    private final CardLayout interceptCards = new CardLayout();
    private final JPanel interceptBody = new JPanel(interceptCards);

    // --- HTTP history tab ---
    private final DefaultTableModel historyModel;
    private final JTable historyTable;
    private final JTextArea requestView = new JTextArea();
    private final JTextArea responseView = new JTextArea();
    private final java.util.List<HistoryEntry> entries = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final TableRowSorter<DefaultTableModel> rowSorter;

    // --- WebSocket history tab ---
    private final DefaultTableModel wsModel;
    private int wsCount = 0;

    record HistoryEntry(HttpRequest req, HttpResponse resp, MessageMetadata meta) {}

    public ProxyPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout());

        // === HTTP History model (created first so rowSorter field can be final) ===
        String[] histCols = {"#", "Host", "Method", "URL", "Params", "Status", "Length", "MIME", "Ext", "TLS", "IP", "Time"};
        historyModel = new DefaultTableModel(histCols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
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

        add(subTabs, BorderLayout.CENTER);
    }

    // ==================== Intercept Tab ====================

    private JPanel buildInterceptTab() {
        JPanel panel = new JPanel(new BorderLayout());

        JToolBar toolbar = new JToolBar();
        toolbar.setFloatable(false);

        JButton forwardBtn = new JButton("Forward");
        forwardBtn.setToolTipText("Forward the intercepted request");
        forwardBtn.addActionListener(e -> forwardIntercepted());

        JButton dropBtn = new JButton("Drop");
        dropBtn.setToolTipText("Drop the intercepted request");
        dropBtn.addActionListener(e -> dropIntercepted());

        interceptToggle.setFont(interceptToggle.getFont().deriveFont(Font.BOLD, 13f));
        interceptToggle.setFocusPainted(false);
        interceptToggle.addActionListener(e -> {
            boolean on = interceptToggle.isSelected();
            main.interceptQueue().setEnabled(on);
            interceptToggle.setText(on ? "Intercept is on" : "Intercept is off");
            interceptCards.show(interceptBody, on ? "editor" : "off");
            if (on) refreshInterceptedView();
        });

        JButton forwardAll = new JButton("Forward all");
        forwardAll.addActionListener(e -> {
            main.interceptQueue().releaseAllForwarding();
            interceptView.setText("");
        });

        toolbar.add(forwardBtn);
        toolbar.add(dropBtn);
        toolbar.addSeparator();
        toolbar.add(interceptToggle);
        toolbar.addSeparator();
        toolbar.add(forwardAll);

        panel.add(toolbar, BorderLayout.NORTH);

        JPanel offPanel = new JPanel(new GridBagLayout());
        JLabel offLabel = new JLabel("Intercept is off");
        offLabel.setFont(offLabel.getFont().deriveFont(Font.PLAIN, 18f));
        offLabel.setForeground(new Color(140, 140, 140));
        offPanel.add(offLabel, new GridBagConstraints());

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

        int[] widths = {40, 120, 55, 300, 45, 50, 60, 70, 40, 30, 100, 65};
        for (int i = 0; i < widths.length && i < historyTable.getColumnCount(); i++) {
            historyTable.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }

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

        requestView.setEditable(false);
        requestView.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        responseView.setEditable(false);
        responseView.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));

        JPanel reqPanel = new JPanel(new BorderLayout());
        reqPanel.add(makeSectionLabel("Request"), BorderLayout.NORTH);
        reqPanel.add(new JScrollPane(requestView), BorderLayout.CENTER);

        JPanel respPanel = new JPanel(new BorderLayout());
        respPanel.add(makeSectionLabel("Response"), BorderLayout.NORTH);
        respPanel.add(new JScrollPane(responseView), BorderLayout.CENTER);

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

        popup.add(toRepeater);
        popup.add(toIntruder);
        popup.add(toOrganizer);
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
                tls ? "✓" : "", fIp, time
            });
        });

        main.incrementRequestCount();

        if (resp != null && main.scanner() != null) {
            var issues = main.scanner().passiveScan(request, resp, finalUrl);
            if (!issues.isEmpty() && main.scannerPanel() != null) {
                main.scannerPanel().notifyPassiveResult(issues);
            }
        }
        if (main.targetPanel() != null) {
            main.targetPanel().siteMapPanel().addEntry(finalUrl, request, resp);
        }
        if (resp != null && main.cookieJar() != null) {
            String h = request.headers().first("Host").orElse("");
            resp.headers().all("Set-Cookie").forEach(sc -> main.cookieJar().store(h, sc));
        }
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
        interceptToggle.setText(on ? "Intercept is on" : "Intercept is off");
        interceptCards.show(interceptBody, on ? "editor" : "off");
    }

    public int requestCount() {
        return entries.size();
    }

    // ==================== Helpers ====================

    private void showSelected() {
        int modelRow = getModelRow();
        if (modelRow < 0 || modelRow >= entries.size()) return;
        HistoryEntry e = entries.get(modelRow);
        requestView.setText(formatRequest(e.req()));
        responseView.setText(e.resp() != null ? formatResponse(e.resp()) : "(no response)");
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
}
