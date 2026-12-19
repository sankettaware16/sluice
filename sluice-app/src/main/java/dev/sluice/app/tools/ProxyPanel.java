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
import javax.swing.JPanel;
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
        add(toolbar, BorderLayout.NORTH);

        String[] cols = {"#", "Method", "URL", "Status", "Length", "Time"};
        historyModel = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        historyTable = new JTable(historyModel);
        historyTable.setAutoResizeMode(JTable.AUTO_RESIZE_LAST_COLUMN);
        historyTable.getSelectionModel().addListSelectionListener(e -> showSelected());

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
}
