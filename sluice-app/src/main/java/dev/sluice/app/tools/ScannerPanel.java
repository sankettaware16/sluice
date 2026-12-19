package dev.sluice.app.tools;

import dev.sluice.api.scanner.ScanIssue;
import dev.sluice.app.MainWindow;
import dev.sluice.app.scanner.Crawler;
import dev.sluice.app.scanner.Scanner;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import dev.sluice.core.store.ProjectStore;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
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

        // Color-coded severity column
        table.getColumnModel().getColumn(0).setCellRenderer(new SeverityCellRenderer());
        table.getColumnModel().getColumn(0).setPreferredWidth(90);
        table.getColumnModel().getColumn(0).setMaxWidth(110);
        table.getColumnModel().getColumn(1).setPreferredWidth(90);
        table.getColumnModel().getColumn(1).setMaxWidth(110);

        detailArea.setEditable(false);
        detailArea.setLineWrap(true);
        detailArea.setWrapStyleWord(true);
        detailArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        detailArea.setBackground(new Color(
                detailArea.getBackground().getRed() - 10,
                detailArea.getBackground().getGreen() - 10,
                detailArea.getBackground().getBlue() - 5));
        detailArea.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder("Issue detail"),
                BorderFactory.createEmptyBorder(6, 8, 6, 8)));

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                new JScrollPane(table), new JScrollPane(detailArea));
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
        scanning.set(true);
        statusLabel.setText("Scanning...");
        progressBar.setVisible(true);
        progressBar.setIndeterminate(true);
        new Thread(() -> {
            try {
                var proxy = main.proxy();
            } finally {
                scanning.set(false);
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText("Issues: " + model.getRowCount());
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
        int row = table.getSelectedRow();
        if (row < 0) return;
        List<ScanIssue> all = scanner.issues();
        if (row >= all.size()) return;
        ScanIssue issue = all.get(row);
        StringBuilder sb = new StringBuilder();
        sb.append("Issue: ").append(issue.name()).append("\n\n");
        sb.append("Severity: ").append(issue.severity()).append("\n");
        sb.append("Confidence: ").append(issue.confidence()).append("\n");
        sb.append("URL: ").append(issue.url()).append("\n");
        sb.append("Type: ").append(issue.issueType()).append("\n\n");
        sb.append("Detail:\n").append(issue.detail()).append("\n\n");
        if (issue.remediation() != null && !issue.remediation().isEmpty()) {
            sb.append("Remediation:\n").append(issue.remediation()).append("\n\n");
        }
        if (issue.background() != null && !issue.background().isEmpty()) {
            sb.append("Background:\n").append(issue.background()).append("\n");
        }
        detailArea.setText(sb.toString());
        detailArea.setCaretPosition(0);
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
}
