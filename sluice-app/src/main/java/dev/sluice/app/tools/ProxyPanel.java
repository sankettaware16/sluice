package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import dev.sluice.core.msg.MessageMetadata;
import dev.sluice.core.msg.WebSocketFrame;
import dev.sluice.core.proxy.TrafficSink;
import java.awt.BorderLayout;
import java.awt.Font;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTextField;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JToggleButton;
import javax.swing.JToolBar;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

public final class ProxyPanel extends JPanel implements TrafficSink {
    private final MainWindow main;
    private final DefaultTableModel historyModel;
    private final JTable historyTable;
    private final JTextArea requestView = new JTextArea();
    private final JTextArea responseView = new JTextArea();
    private final JToggleButton interceptToggle = new JToggleButton("Intercept Off");
    private final java.util.List<HistoryEntry> entries = new java.util.concurrent.CopyOnWriteArrayList<>();
    private javax.swing.RowSorter<? extends javax.swing.table.TableModel> sorter;

    record HistoryEntry(HttpRequest req, HttpResponse resp, MessageMetadata meta) { }

    public ProxyPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout());

        JToolBar toolbar = new JToolBar();
        toolbar.setFloatable(false);
        interceptToggle.addActionListener(e -> {
            boolean on = interceptToggle.isSelected();
            main.interceptQueue().setEnabled(on);
            interceptToggle.setText(on ? "Intercept On" : "Intercept Off");
        });
        JButton forwardAll = new JButton("Forward All");
        forwardAll.addActionListener(e -> main.interceptQueue().releaseAllForwarding());
        toolbar.add(interceptToggle);
        toolbar.addSeparator();
        toolbar.add(forwardAll);

        toolbar.addSeparator();
        toolbar.add(new JLabel(" Filter: "));
        JTextField filterField = new JTextField(20);
        filterField.putClientProperty("JTextField.placeholderText", "URL, method, or status...");
        filterField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override public void insertUpdate(javax.swing.event.DocumentEvent e) { applyFilter(filterField.getText()); }
            @Override public void removeUpdate(javax.swing.event.DocumentEvent e) { applyFilter(filterField.getText()); }
            @Override public void changedUpdate(javax.swing.event.DocumentEvent e) { applyFilter(filterField.getText()); }
        });
        JButton clearFilter = new JButton("Clear");
        clearFilter.addActionListener(e -> filterField.setText(""));
        toolbar.add(filterField);
        toolbar.add(clearFilter);

        add(toolbar, BorderLayout.NORTH);

        String[] cols = {"#", "Method", "URL", "Status", "Length", "Time"};
        historyModel = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        historyTable = new JTable(historyModel);
        historyTable.setAutoResizeMode(JTable.AUTO_RESIZE_LAST_COLUMN);
        historyTable.getSelectionModel().addListSelectionListener(e -> showSelected());

        javax.swing.table.TableRowSorter<DefaultTableModel> rowSorter = new javax.swing.table.TableRowSorter<>(historyModel);
        historyTable.setRowSorter(rowSorter);
        this.sorter = rowSorter;

        JPopupMenu popup = new JPopupMenu();
        JMenuItem toRepeater = new JMenuItem("Send to Repeater");
        JMenuItem toIntruder = new JMenuItem("Send to Intruder");
        JMenuItem toOrganizer = new JMenuItem("Send to Organizer");
        JMenuItem toScope = new JMenuItem("Add to Scope");
        JMenuItem copyUrl = new JMenuItem("Copy URL");
        JMenuItem copyAsCurl = new JMenuItem("Copy as cURL");

        toRepeater.addActionListener(e -> {
            int row = historyTable.getSelectedRow();
            if (row >= 0 && row < entries.size()) main.sendToRepeater(entries.get(row).req());
        });
        toIntruder.addActionListener(e -> {
            int row = historyTable.getSelectedRow();
            if (row >= 0 && row < entries.size()) main.sendToIntruder(entries.get(row).req());
        });
        toOrganizer.addActionListener(e -> {
            int row = historyTable.getSelectedRow();
            if (row >= 0 && row < entries.size()) main.sendToOrganizer(entries.get(row).req());
        });
        toScope.addActionListener(e -> {
            int row = historyTable.getSelectedRow();
            if (row >= 0 && row < entries.size()) {
                String url = (String) historyModel.getValueAt(row, 2);
                if (main.targetPanel() != null) main.targetPanel().addToScope(url);
            }
        });
        copyUrl.addActionListener(e -> {
            int row = historyTable.getSelectedRow();
            if (row >= 0) {
                String url = (String) historyModel.getValueAt(row, 2);
                java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new java.awt.datatransfer.StringSelection(url), null);
            }
        });
        copyAsCurl.addActionListener(e -> {
            int row = historyTable.getSelectedRow();
            if (row >= 0 && row < entries.size()) {
                HttpRequest req = entries.get(row).req();
                StringBuilder curl = new StringBuilder("curl");
                String url = (String) historyModel.getValueAt(row, 2);
                curl.append(" '").append(url).append("'");
                if (!"GET".equals(req.method())) {
                    curl.append(" -X ").append(req.method());
                }
                req.headers().entries().forEach(h -> {
                    if (!h.name().equalsIgnoreCase("host"))
                        curl.append(" -H '").append(h.name()).append(": ").append(h.value()).append("'");
                });
                if (req.bodyUnsafe().length > 0) {
                    curl.append(" -d '").append(new String(req.bodyUnsafe(), java.nio.charset.StandardCharsets.UTF_8)).append("'");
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

        historyTable.setComponentPopupMenu(popup);
        historyTable.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mousePressed(java.awt.event.MouseEvent e) {
                if (e.isPopupTrigger() || javax.swing.SwingUtilities.isRightMouseButton(e)) {
                    int row = historyTable.rowAtPoint(e.getPoint());
                    if (row >= 0) historyTable.setRowSelectionInterval(row, row);
                }
            }
        });

        JPanel detailPanel = new JPanel(new BorderLayout());
        requestView.setEditable(false);
        requestView.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        responseView.setEditable(false);
        responseView.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JSplitPane reqResp = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                new JScrollPane(requestView), new JScrollPane(responseView));
        reqResp.setDividerLocation(500);
        detailPanel.add(reqResp, BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                new JScrollPane(historyTable), detailPanel);
        split.setDividerLocation(300);
        add(split, BorderLayout.CENTER);
    }

    public void refreshInterceptState() {
        interceptToggle.setSelected(main.interceptQueue().enabled());
        interceptToggle.setText(main.interceptQueue().enabled() ? "Intercept On" : "Intercept Off");
    }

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
        SwingUtilities.invokeLater(() -> {
            int n = entries.size();
            historyModel.addRow(new Object[]{
                n, request.method(), finalUrl,
                resp != null ? resp.status() : "-",
                resp != null ? resp.bodyUnsafe().length : 0,
                metadata.timestamp().toString().substring(11, 19)
            });
        });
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
            String host = request.headers().first("Host").orElse("");
            resp.headers().all("Set-Cookie").forEach(sc -> main.cookieJar().store(host, sc));
        }
    }

    @Override
    public void webSocketFrame(WebSocketFrame frame, String url, MessageMetadata metadata) {
        // WebSocket frames logged but not shown in HTTP history table.
    }

    private void showSelected() {
        int row = historyTable.getSelectedRow();
        if (row < 0 || row >= entries.size()) return;
        HistoryEntry e = entries.get(row);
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
        @SuppressWarnings("unchecked")
        var rs = (javax.swing.table.TableRowSorter<DefaultTableModel>) historyTable.getRowSorter();
        if (text == null || text.isBlank()) {
            rs.setRowFilter(null);
        } else {
            rs.setRowFilter(javax.swing.RowFilter.regexFilter("(?i)" + java.util.regex.Pattern.quote(text)));
        }
    }
}
