package dev.sluice.app.tools;

import dev.sluice.api.scanner.ScanIssue;
import dev.sluice.app.MainWindow;
import dev.sluice.app.scanner.Crawler;
import dev.sluice.app.scanner.Scanner;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import dev.sluice.core.msg.HttpHeaders;
import dev.sluice.core.msg.Protocol;
import dev.sluice.core.store.ProjectStore;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JToolBar;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

public final class ScannerPanel extends JPanel {
    private final MainWindow main;
    private final Scanner scanner;
    private final DefaultTableModel model;
    private final JTable table;
    private final JTextArea detailArea = new JTextArea();
    private final JLabel statusLabel = new JLabel("Idle");
    private final JProgressBar progressBar = new JProgressBar();
    private final AtomicBoolean scanning = new AtomicBoolean();
    private final DefaultTableModel queueModel;
    private final JTextArea requestDetail = new JTextArea();
    private final JTextArea responseDetail = new JTextArea();

    public ScannerPanel(MainWindow main, Scanner scanner) {
        this.main = main;
        this.scanner = scanner;
        setLayout(new BorderLayout());

        JToolBar toolbar = new JToolBar();
        toolbar.setFloatable(false);
        JButton scanBtn = new JButton("Active Scan Selection");
        JButton crawlBtn = new JButton("Crawl & Scan");
        JButton exportBtn = new JButton("Export Report");
        JButton clearBtn = new JButton("Clear");
        scanBtn.addActionListener(e -> startActiveScan());
        crawlBtn.addActionListener(e -> startCrawlAndScan());
        exportBtn.addActionListener(e -> exportReport());
        clearBtn.addActionListener(e -> clearIssues());
        toolbar.add(scanBtn);
        toolbar.add(crawlBtn);
        toolbar.add(exportBtn);
        toolbar.add(clearBtn);
        toolbar.addSeparator();
        toolbar.add(statusLabel);
        toolbar.addSeparator();
        progressBar.setIndeterminate(false);
        progressBar.setVisible(false);
        progressBar.setStringPainted(true);
        toolbar.add(progressBar);
        add(toolbar, BorderLayout.NORTH);

        String[] cols = {"Severity", "Confidence", "Issue", "URL", "Type"};
        model = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        table = new JTable(model);
        table.getSelectionModel().addListSelectionListener(e -> showDetail());

        table.getColumnModel().getColumn(0).setCellRenderer(new SeverityCellRenderer());
        table.getColumnModel().getColumn(0).setPreferredWidth(90);
        table.getColumnModel().getColumn(0).setMaxWidth(110);
        table.getColumnModel().getColumn(1).setCellRenderer(new ConfidenceCellRenderer());
        table.getColumnModel().getColumn(1).setPreferredWidth(90);
        table.getColumnModel().getColumn(1).setMaxWidth(110);
        table.getColumnModel().getColumn(2).setPreferredWidth(220);
        table.getColumnModel().getColumn(3).setPreferredWidth(300);
        table.setRowHeight(22);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 0));

        // Detail tabs: Advisory | Request | Response
        detailArea.setEditable(false);
        detailArea.setLineWrap(true);
        detailArea.setWrapStyleWord(true);
        detailArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));

        requestDetail.setEditable(false);
        requestDetail.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        responseDetail.setEditable(false);
        responseDetail.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));

        JTabbedPane detailTabs = new JTabbedPane();
        detailTabs.addTab("Advisory", new JScrollPane(detailArea));
        detailTabs.addTab("Request", new JScrollPane(requestDetail));
        detailTabs.addTab("Response", new JScrollPane(responseDetail));

        // Scan queue
        String[] queueCols = {"#", "Host", "Status", "Issues", "Progress"};
        queueModel = new DefaultTableModel(queueCols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable queueTable = new JTable(queueModel);
        queueTable.setRowHeight(20);
        queueTable.getColumnModel().getColumn(0).setPreferredWidth(30);
        queueTable.getColumnModel().getColumn(1).setPreferredWidth(200);
        queueTable.getColumnModel().getColumn(2).setPreferredWidth(80);
        queueTable.getColumnModel().getColumn(3).setPreferredWidth(60);
        queueTable.getColumnModel().getColumn(4).setPreferredWidth(80);

        JPanel queuePanel = new JPanel(new BorderLayout());
        JLabel queueTitle = new JLabel("  Scan queue");
        queueTitle.setFont(queueTitle.getFont().deriveFont(Font.BOLD, 11f));
        queueTitle.setOpaque(true);
        queueTitle.setPreferredSize(new Dimension(0, 22));
        queuePanel.add(queueTitle, BorderLayout.NORTH);
        queuePanel.add(new JScrollPane(queueTable), BorderLayout.CENTER);

        // Issues table on left, scan queue on right (top)
        JSplitPane topSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                new JScrollPane(table), queuePanel);
        topSplit.setResizeWeight(0.7);
        topSplit.setDividerLocation(700);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                topSplit, detailTabs);
        split.setDividerLocation(300);
        add(split, BorderLayout.CENTER);
    }

    public void addIssues(List<ScanIssue> issues) {
        SwingUtilities.invokeLater(() -> {
            for (ScanIssue i : issues) {
                model.addRow(new Object[]{i.severity().name(), i.confidence().name(), i.name(), i.url(), i.issueType()});
                persistIssue(i);
                if (main != null) {
                    var dash = getDashboard();
                    if (dash != null) dash.addIssue(i.severity().name(), i.name(), i.url());
                }
            }
            statusLabel.setText("Issues: " + model.getRowCount());
        });
    }

    private DashboardPanel getDashboard() {
        try {
            var field = MainWindow.class.getDeclaredField("dashboard");
            field.setAccessible(true);
            return (DashboardPanel) field.get(main);
        } catch (Exception e) {
            return null;
        }
    }

    private void persistIssue(ScanIssue issue) {
        ProjectStore store = main.store();
        if (store == null) return;
        try {
            store.insertScanIssue(new ProjectStore.ScanIssueRow(0, issue.url(), issue.name(),
                    issue.severity().name(), issue.confidence().name(),
                    issue.detail(), issue.remediation(), issue.issueType(), null));
        } catch (Exception ignored) { }
    }

    public void notifyPassiveResult(List<ScanIssue> issues) {
        if (!issues.isEmpty()) addIssues(issues);
    }

    private void startActiveScan() {
        if (scanning.get()) return;
        var historyEntries = main.proxyPanel().entries();
        if (historyEntries.isEmpty()) {
            JOptionPane.showMessageDialog(this, "No proxy history entries to scan.\nBrowse a target first to populate history.", "Active Scan", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        scanning.set(true);
        statusLabel.setText("Scanning...");
        progressBar.setVisible(true);
        progressBar.setIndeterminate(false);
        progressBar.setMaximum(historyEntries.size());
        progressBar.setValue(0);
        new Thread(() -> {
            try {
                Scanner.RequestSender sender = req -> {
                    try {
                        String target = req.target();
                        java.net.URI uri = target.startsWith("http") ? java.net.URI.create(target)
                                : java.net.URI.create("http://127.0.0.1" + target);
                        var builder = java.net.http.HttpRequest.newBuilder()
                                .uri(uri)
                                .timeout(java.time.Duration.ofSeconds(15));
                        String method = req.method();
                        byte[] body = req.bodyUnsafe();
                        if (body.length > 0) {
                            builder.method(method, java.net.http.HttpRequest.BodyPublishers.ofByteArray(body));
                        } else if ("POST".equalsIgnoreCase(method)) {
                            builder.POST(java.net.http.HttpRequest.BodyPublishers.noBody());
                        } else {
                            builder.method(method, java.net.http.HttpRequest.BodyPublishers.noBody());
                        }
                        for (var h : req.headers().entries()) {
                            String name = h.name();
                            if (name.equalsIgnoreCase("host") || name.equalsIgnoreCase("content-length")) continue;
                            try { builder.header(name, h.value()); } catch (Exception ignored) {}
                        }
                        var client = java.net.http.HttpClient.newBuilder()
                                .followRedirects(java.net.http.HttpClient.Redirect.NEVER)
                                .connectTimeout(java.time.Duration.ofSeconds(10))
                                .build();
                        var resp = client.send(builder.build(), java.net.http.HttpResponse.BodyHandlers.ofByteArray());
                        var headers = new java.util.ArrayList<HttpHeaders.Header>();
                        resp.headers().map().forEach((k, v) -> {
                            if (k != null) v.forEach(val -> headers.add(new HttpHeaders.Header(k, val)));
                        });
                        return new HttpResponse(resp.statusCode(), "OK", Protocol.HTTP_1_1,
                                new HttpHeaders(headers), resp.body(), false);
                    } catch (Exception e) {
                        return null;
                    }
                };
                int done = 0;
                int issuesBefore = scanner.issues().size();
                for (var entry : historyEntries) {
                    if (!scanning.get()) break;
                    HttpRequest req = entry.req();
                    HttpResponse resp = entry.resp();
                    if (resp == null) { done++; continue; }

                    String url = req.target();
                    if (!url.contains("://") && entry.meta() != null && entry.meta().remoteAddress() != null) {
                        String scheme = entry.meta().tls().isPresent() ? "https" : "http";
                        url = scheme + "://" + entry.meta().remoteAddress() + url;
                    }

                    int queueRow = done;
                    String host = req.headers().first("Host").orElse("-");
                    addScanQueueEntry(host, "Scanning");

                    var found = scanner.activeScan(req, resp, url, sender);
                    if (!found.isEmpty()) addIssues(found);

                    int issuesFound = scanner.issues().size() - issuesBefore;
                    updateScanQueueEntry(queueRow, "Done", found.size(), "100%");

                    done++;
                    int fdone = done;
                    SwingUtilities.invokeLater(() -> {
                        progressBar.setValue(fdone);
                        statusLabel.setText("Scanning " + fdone + "/" + historyEntries.size() + " — Issues: " + model.getRowCount());
                    });
                }
            } finally {
                scanning.set(false);
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText("Done — Issues: " + model.getRowCount());
                    progressBar.setVisible(false);
                    progressBar.setIndeterminate(false);
                });
            }
        }).start();
    }

    private void startCrawlAndScan() {
        if (scanning.get()) return;
        String seedUrl = JOptionPane.showInputDialog(this, "Seed URL:", "Crawl & Scan", JOptionPane.PLAIN_MESSAGE);
        if (seedUrl == null || seedUrl.isBlank()) return;
        scanning.set(true);
        statusLabel.setText("Crawling...");
        progressBar.setVisible(true);
        progressBar.setIndeterminate(true);
        new Thread(() -> {
            try {
                Crawler crawler = new Crawler(url -> true, 2);
                Crawler.CrawlResult result = crawler.crawl(seedUrl.trim());
                int total = result.discoveredUrls().size();
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText("Crawled " + total + " URLs, scanning...");
                    progressBar.setIndeterminate(false);
                    progressBar.setMaximum(total);
                    progressBar.setValue(0);
                });
                int done = 0;
                for (String url : result.discoveredUrls()) {
                    if (!scanning.get()) break;
                    done++;
                    int fdone = done;
                    try {
                        var client = java.net.http.HttpClient.newHttpClient();
                        var req = java.net.http.HttpRequest.newBuilder()
                                .uri(java.net.URI.create(url))
                                .timeout(java.time.Duration.ofSeconds(10))
                                .build();
                        var resp = client.send(req, java.net.http.HttpResponse.BodyHandlers.ofString());
                        var headers = new java.util.ArrayList<dev.sluice.core.msg.HttpHeaders.Header>();
                        resp.headers().map().forEach((k, v) -> {
                            if (k != null) v.forEach(val -> headers.add(new dev.sluice.core.msg.HttpHeaders.Header(k, val)));
                        });
                        var coreResp = new dev.sluice.core.msg.HttpResponse(
                                resp.statusCode(), "OK", dev.sluice.core.msg.Protocol.HTTP_1_1,
                                new dev.sluice.core.msg.HttpHeaders(headers),
                                resp.body().getBytes(java.nio.charset.StandardCharsets.UTF_8), false);
                        var coreReq = new dev.sluice.core.msg.HttpRequest(
                                "GET", url, dev.sluice.core.msg.Protocol.HTTP_1_1,
                                new dev.sluice.core.msg.HttpHeaders(List.of(
                                        new dev.sluice.core.msg.HttpHeaders.Header("Host", java.net.URI.create(url).getHost()))),
                                new byte[0], false);
                        var issues = scanner.passiveScan(coreReq, coreResp, url);
                        if (!issues.isEmpty()) addIssues(issues);
                    } catch (Exception ignored) { }
                    SwingUtilities.invokeLater(() -> progressBar.setValue(fdone));
                }
            } finally {
                scanning.set(false);
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText("Issues: " + model.getRowCount());
                    progressBar.setVisible(false);
                });
            }
        }).start();
    }

    private void exportReport() {
        var issues = scanner.issues();
        if (issues.isEmpty()) {
            JOptionPane.showMessageDialog(this, "No issues to export.", "Export", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        javax.swing.JFileChooser fc = new javax.swing.JFileChooser();
        fc.setDialogTitle("Export Scan Report");
        if (fc.showSaveDialog(this) == javax.swing.JFileChooser.APPROVE_OPTION) {
            try {
                java.nio.file.Path path = fc.getSelectedFile().toPath();
                if (path.toString().endsWith(".xml")) {
                    dev.sluice.app.scanner.ReportGenerator.writeXml(issues, path);
                } else {
                    dev.sluice.app.scanner.ReportGenerator.writeHtml(issues, path);
                }
                JOptionPane.showMessageDialog(this, "Report exported to " + path, "Export", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Export failed: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void clearIssues() {
        model.setRowCount(0);
        detailArea.setText("");
        statusLabel.setText("Idle");
    }

    private void showDetail() {
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) return;
        int modelRow = table.convertRowIndexToModel(viewRow);
        List<ScanIssue> all = scanner.issues();
        if (modelRow >= all.size()) return;
        ScanIssue issue = all.get(modelRow);
        StringBuilder sb = new StringBuilder();
        sb.append("Issue: ").append(issue.name()).append("\n");
        sb.append("━".repeat(60)).append("\n\n");
        sb.append("Severity:    ").append(issue.severity()).append("\n");
        sb.append("Confidence:  ").append(issue.confidence()).append("\n");
        sb.append("URL:         ").append(issue.url()).append("\n");
        sb.append("Type:        ").append(issue.issueType()).append("\n\n");
        sb.append("─── Issue Detail ───\n").append(issue.detail()).append("\n\n");
        if (issue.remediation() != null && !issue.remediation().isEmpty()) {
            sb.append("─── Remediation ───\n").append(issue.remediation()).append("\n\n");
        }
        if (issue.background() != null && !issue.background().isEmpty()) {
            sb.append("─── Background ───\n").append(issue.background()).append("\n\n");
        }
        sb.append("─── References ───\n");
        sb.append("• OWASP Testing Guide\n");
        sb.append("• CWE: ").append(issue.issueType()).append("\n");
        detailArea.setText(sb.toString());
        detailArea.setCaretPosition(0);

        if (issue.evidence() != null && !issue.evidence().isEmpty()) {
            requestDetail.setText(issue.evidence().get(0).toString());
        } else {
            requestDetail.setText("(no request data captured for this issue)");
        }
        responseDetail.setText("(response data shown when available)");
    }

    public void addScanQueueEntry(String host, String status) {
        SwingUtilities.invokeLater(() -> {
            int num = queueModel.getRowCount() + 1;
            queueModel.addRow(new Object[]{num, host, status, "0", ""});
        });
    }

    public void updateScanQueueEntry(int row, String status, int issues, String progress) {
        SwingUtilities.invokeLater(() -> {
            if (row < queueModel.getRowCount()) {
                queueModel.setValueAt(status, row, 2);
                queueModel.setValueAt(String.valueOf(issues), row, 3);
                queueModel.setValueAt(progress, row, 4);
            }
        });
    }

    private static final class SeverityCellRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                boolean isSelected, boolean hasFocus, int row, int column) {
            Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            if (!isSelected && value != null) {
                String sev = value.toString().toUpperCase();
                switch (sev) {
                    case "HIGH" -> { c.setBackground(new Color(180, 40, 40)); c.setForeground(Color.WHITE); }
                    case "MEDIUM" -> { c.setBackground(new Color(200, 120, 20)); c.setForeground(Color.WHITE); }
                    case "LOW" -> { c.setBackground(new Color(50, 100, 180)); c.setForeground(Color.WHITE); }
                    case "INFORMATION", "INFO" -> { c.setBackground(new Color(100, 100, 100)); c.setForeground(Color.WHITE); }
                    default -> { c.setBackground(table.getBackground()); c.setForeground(table.getForeground()); }
                }
            } else if (!isSelected) {
                c.setBackground(table.getBackground());
                c.setForeground(table.getForeground());
            }
            return c;
        }
    }

    private static final class ConfidenceCellRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                boolean isSelected, boolean hasFocus, int row, int column) {
            Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            if (!isSelected && value != null) {
                String conf = value.toString().toUpperCase();
                switch (conf) {
                    case "CERTAIN" -> c.setForeground(Color.WHITE);
                    case "FIRM" -> c.setForeground(new Color(180, 180, 180));
                    case "TENTATIVE" -> c.setForeground(new Color(120, 120, 120));
                    default -> c.setForeground(table.getForeground());
                }
            }
            return c;
        }
    }
}
