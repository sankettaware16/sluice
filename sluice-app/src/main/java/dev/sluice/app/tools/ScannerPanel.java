package dev.sluice.app.tools;

import dev.sluice.api.scanner.ScanIssue;
import dev.sluice.app.MainWindow;
import dev.sluice.app.scanner.Scanner;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import java.awt.BorderLayout;
import java.awt.Color;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JToolBar;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

public final class ScannerPanel extends JPanel {
    private final MainWindow main;
    private final Scanner scanner;
    private final DefaultTableModel model;
    private final JTable table;
    private final JTextArea detailArea = new JTextArea();
    private final JLabel statusLabel = new JLabel("Idle");
    private final AtomicBoolean scanning = new AtomicBoolean();

    public ScannerPanel(MainWindow main, Scanner scanner) {
        this.main = main;
        this.scanner = scanner;
        setLayout(new BorderLayout());

        JToolBar toolbar = new JToolBar();
        toolbar.setFloatable(false);
        JButton scanBtn = new JButton("Active Scan Selection");
        JButton clearBtn = new JButton("Clear");
        scanBtn.addActionListener(e -> startActiveScan());
        clearBtn.addActionListener(e -> clearIssues());
        toolbar.add(scanBtn);
        toolbar.add(clearBtn);
        toolbar.addSeparator();
        toolbar.add(statusLabel);
        add(toolbar, BorderLayout.NORTH);

        String[] cols = {"Severity", "Confidence", "Issue", "URL", "Type"};
        model = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        table = new JTable(model);
        table.getSelectionModel().addListSelectionListener(e -> showDetail());

        detailArea.setEditable(false);
        detailArea.setLineWrap(true);
        detailArea.setWrapStyleWord(true);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                new JScrollPane(table), new JScrollPane(detailArea));
        split.setDividerLocation(300);
        add(split, BorderLayout.CENTER);
    }

    public void addIssues(List<ScanIssue> issues) {
        SwingUtilities.invokeLater(() -> {
            for (ScanIssue i : issues) {
                model.addRow(new Object[]{i.severity(), i.confidence(), i.name(), i.url(), i.issueType()});
            }
            statusLabel.setText("Issues: " + model.getRowCount());
        });
    }

    public void notifyPassiveResult(List<ScanIssue> issues) {
        if (!issues.isEmpty()) addIssues(issues);
    }

    private void startActiveScan() {
        if (scanning.get()) return;
        scanning.set(true);
        statusLabel.setText("Scanning...");
        new Thread(() -> {
            try {
                // Scan all history items
                var proxy = main.proxy();
                // The proxy panel collects exchanges; for now we scan nothing here
                // Active scanning is triggered per-request via "Scan" context menu or programmatically
            } finally {
                scanning.set(false);
                SwingUtilities.invokeLater(() -> statusLabel.setText("Issues: " + model.getRowCount()));
            }
        }).start();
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
}
