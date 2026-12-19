package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

/**
 * Engagement tool that analyzes the attack surface of a target.
 * Pro-only in Burp Suite — free in Sluice.
 */
public final class TargetAnalyzerPanel extends JPanel {
    private static final Color ACCENT = new Color(0xFF, 0x66, 0x33);
    private final MainWindow main;

    // Summary labels
    private final JLabel totalRequestsLabel = new JLabel("0");
    private final JLabel uniqueUrlsLabel = new JLabel("0");
    private final JLabel totalParamsLabel = new JLabel("0");
    private final JLabel dynamicRatioLabel = new JLabel("0%");
    private final JLabel staticPagesLabel = new JLabel("0");
    private final JLabel dynamicPagesLabel = new JLabel("0");

    // Content type breakdown
    private final DefaultTableModel contentTypeModel;
    // Parameter inventory
    private final DefaultTableModel paramModel;

    // Tracking
    private final Set<String> uniqueUrls = new HashSet<>();
    private final Map<String, Integer> contentTypes = new HashMap<>();
    private final Map<String, String> paramTypes = new HashMap<>();
    private int totalRequests = 0;
    private int dynamicPages = 0;
    private int staticPages = 0;

    public TargetAnalyzerPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout());

        // Header
        JPanel header = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(0x3A, 0x3A, 0x3D)),
                BorderFactory.createEmptyBorder(4, 8, 4, 8)));
        JLabel title = new JLabel("Target Analyzer");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 16f));
        title.setForeground(ACCENT);
        JLabel proLabel = new JLabel("[PRO feature — free in Sluice]");
        proLabel.setFont(proLabel.getFont().deriveFont(Font.ITALIC, 11f));
        proLabel.setForeground(new Color(0x88, 0x88, 0x88));
        header.add(title);
        header.add(proLabel);

        JTextField targetFilter = new JTextField(30);
        targetFilter.putClientProperty("JTextField.placeholderText", "Filter by host (e.g. example.com)...");
        header.add(targetFilter);

        JButton analyzeBtn = new JButton("Analyze");
        analyzeBtn.setBackground(ACCENT);
        analyzeBtn.setForeground(Color.WHITE);
        analyzeBtn.addActionListener(e -> runAnalysis(targetFilter.getText().trim()));
        header.add(analyzeBtn);

        JButton clearBtn = new JButton("Clear");
        clearBtn.addActionListener(e -> clearAnalysis());
        header.add(clearBtn);

        add(header, BorderLayout.NORTH);

        // Summary cards
        JPanel summaryPanel = new JPanel();
        summaryPanel.setLayout(new BoxLayout(summaryPanel, BoxLayout.X_AXIS));
        summaryPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        summaryPanel.add(createSummaryCard("Total Requests", totalRequestsLabel));
        summaryPanel.add(Box.createHorizontalStrut(10));
        summaryPanel.add(createSummaryCard("Unique URLs", uniqueUrlsLabel));
        summaryPanel.add(Box.createHorizontalStrut(10));
        summaryPanel.add(createSummaryCard("Parameters", totalParamsLabel));
        summaryPanel.add(Box.createHorizontalStrut(10));
        summaryPanel.add(createSummaryCard("Dynamic Content", dynamicRatioLabel));
        summaryPanel.add(Box.createHorizontalStrut(10));
        summaryPanel.add(createSummaryCard("Static Pages", staticPagesLabel));
        summaryPanel.add(Box.createHorizontalStrut(10));
        summaryPanel.add(createSummaryCard("Dynamic Pages", dynamicPagesLabel));

        // Content type table
        String[] ctCols = {"Content Type", "Count", "Percentage"};
        contentTypeModel = new DefaultTableModel(ctCols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable ctTable = new JTable(contentTypeModel);
        ctTable.setRowHeight(22);
        JPanel ctPanel = new JPanel(new BorderLayout());
        ctPanel.setBorder(BorderFactory.createTitledBorder("Content Type Breakdown"));
        ctPanel.add(new JScrollPane(ctTable), BorderLayout.CENTER);

        // Parameters table
        String[] paramCols = {"Parameter Name", "Type", "URLs Found In", "Values Seen"};
        paramModel = new DefaultTableModel(paramCols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable paramTable = new JTable(paramModel);
        paramTable.setRowHeight(22);
        paramTable.getColumnModel().getColumn(0).setPreferredWidth(180);
        paramTable.getColumnModel().getColumn(1).setPreferredWidth(80);
        paramTable.getColumnModel().getColumn(2).setPreferredWidth(60);
        paramTable.getColumnModel().getColumn(3).setPreferredWidth(60);
        JPanel paramPanel = new JPanel(new BorderLayout());
        paramPanel.setBorder(BorderFactory.createTitledBorder("Discovered Parameters"));
        paramPanel.add(new JScrollPane(paramTable), BorderLayout.CENTER);

        JSplitPane tablesSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, ctPanel, paramPanel);
        tablesSplit.setResizeWeight(0.4);

        JPanel body = new JPanel(new BorderLayout());
        body.add(summaryPanel, BorderLayout.NORTH);
        body.add(tablesSplit, BorderLayout.CENTER);
        add(body, BorderLayout.CENTER);
    }

    private JPanel createSummaryCard(String label, JLabel valueLabel) {
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x50, 0x50, 0x55), 1),
                BorderFactory.createEmptyBorder(10, 16, 10, 16)));
        card.setMinimumSize(new Dimension(120, 60));

        valueLabel.setFont(valueLabel.getFont().deriveFont(Font.BOLD, 24f));
        valueLabel.setForeground(ACCENT);
        valueLabel.setAlignmentX(0.5f);

        JLabel lbl = new JLabel(label);
        lbl.setFont(lbl.getFont().deriveFont(11f));
        lbl.setForeground(new Color(0xAA, 0xAA, 0xAA));
        lbl.setAlignmentX(0.5f);

        card.add(valueLabel);
        card.add(Box.createVerticalStrut(4));
        card.add(lbl);
        return card;
    }

    private void clearAnalysis() {
        totalRequests = 0;
        dynamicPages = 0;
        staticPages = 0;
        uniqueUrls.clear();
        contentTypes.clear();
        paramTypes.clear();
        contentTypeModel.setRowCount(0);
        paramModel.setRowCount(0);
        updateSummary();
    }

    private void runAnalysis(String hostFilter) {
        clearAnalysis();

        // Analyze proxy history from the proxy panel
        var proxyPanel = findProxyPanel();
        if (proxyPanel == null) return;

        javax.swing.JTable histTable = proxyPanel.historyTable();
        if (histTable == null) return;

        var model = histTable.getModel();
        int rowCount = model.getRowCount();

        Map<String, Set<String>> paramUrlCount = new HashMap<>();
        Map<String, Set<String>> paramValues = new HashMap<>();

        for (int r = 0; r < rowCount; r++) {
            String host = str(model.getValueAt(r, 1));
            if (!hostFilter.isEmpty() && !host.contains(hostFilter)) continue;

            totalRequests++;
            String method = str(model.getValueAt(r, 2));
            String url = str(model.getValueAt(r, 3));
            String mime = str(model.getValueAt(r, 7));
            boolean hasParams = "✓".equals(str(model.getValueAt(r, 4)));

            uniqueUrls.add(host + url);
            contentTypes.merge(mime.isEmpty() ? "unknown" : mime, 1, Integer::sum);

            if (hasParams) {
                dynamicPages++;
                extractUrlParams(url, paramUrlCount, paramValues, host + url);
            } else {
                staticPages++;
            }
        }

        // Populate content type table
        int total = contentTypes.values().stream().mapToInt(Integer::intValue).sum();
        contentTypes.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .forEach(e -> {
                    double pct = total > 0 ? (e.getValue() * 100.0 / total) : 0;
                    contentTypeModel.addRow(new Object[]{e.getKey(), e.getValue(),
                            String.format("%.1f%%", pct)});
                });

        // Populate parameters table
        for (var entry : paramUrlCount.entrySet()) {
            String name = entry.getKey();
            String type = paramTypes.getOrDefault(name, "URL");
            int urlCount = entry.getValue().size();
            int valueCount = paramValues.containsKey(name) ? paramValues.get(name).size() : 0;
            paramModel.addRow(new Object[]{name, type, urlCount, valueCount});
        }

        updateSummary();
    }

    private void extractUrlParams(String url, Map<String, Set<String>> paramUrlCount,
                                   Map<String, Set<String>> paramValues, String fullUrl) {
        int qIdx = url.indexOf('?');
        if (qIdx < 0) return;
        String query = url.substring(qIdx + 1);
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            String name = eq > 0 ? pair.substring(0, eq) : pair;
            String value = eq > 0 ? pair.substring(eq + 1) : "";
            try {
                name = java.net.URLDecoder.decode(name, java.nio.charset.StandardCharsets.UTF_8);
                value = java.net.URLDecoder.decode(value, java.nio.charset.StandardCharsets.UTF_8);
            } catch (Exception ignored) {}
            paramUrlCount.computeIfAbsent(name, k -> new HashSet<>()).add(fullUrl);
            paramValues.computeIfAbsent(name, k -> new HashSet<>()).add(value);
            paramTypes.putIfAbsent(name, "URL");
        }
    }

    private void updateSummary() {
        SwingUtilities.invokeLater(() -> {
            totalRequestsLabel.setText(String.valueOf(totalRequests));
            uniqueUrlsLabel.setText(String.valueOf(uniqueUrls.size()));
            totalParamsLabel.setText(String.valueOf(paramTypes.size()));
            int totalPages = dynamicPages + staticPages;
            dynamicRatioLabel.setText(totalPages > 0
                    ? String.format("%.0f%%", dynamicPages * 100.0 / totalPages) : "0%");
            staticPagesLabel.setText(String.valueOf(staticPages));
            dynamicPagesLabel.setText(String.valueOf(dynamicPages));
        });
    }

    private ProxyPanel findProxyPanel() {
        // Access via reflection-free approach: main exposes proxy panel
        try {
            var field = main.getClass().getDeclaredField("proxyPanel");
            field.setAccessible(true);
            return (ProxyPanel) field.get(main);
        } catch (Exception e) {
            return null;
        }
    }

    private static String str(Object o) {
        return o != null ? o.toString() : "";
    }
}
