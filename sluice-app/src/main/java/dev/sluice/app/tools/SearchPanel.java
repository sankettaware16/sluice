package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

/**
 * Global search across all tools — Pro-only in Burp Suite, free in Sluice.
 */
public final class SearchPanel extends JPanel {
    private static final Color ACCENT = new Color(0xFF, 0x66, 0x33);
    private static final Font MONO = new Font(Font.MONOSPACED, Font.PLAIN, 12);

    private final MainWindow main;
    private final JTextField searchField = new JTextField(40);
    private final JCheckBox regexToggle = new JCheckBox("Regex", false);
    private final JCheckBox caseSensitive = new JCheckBox("Case sensitive", false);
    private final JCheckBox searchRequests = new JCheckBox("Requests", true);
    private final JCheckBox searchResponses = new JCheckBox("Responses", true);
    private final JCheckBox searchHeaders = new JCheckBox("Headers", true);
    private final JCheckBox searchBody = new JCheckBox("Body", true);
    private final JLabel statusLabel = new JLabel("Ready");

    private final DefaultTableModel resultsModel;
    private final JTable resultsTable;
    private final JTextArea contextView = new JTextArea();

    public SearchPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout());

        // Top: search bar
        JPanel searchBar = new JPanel(new BorderLayout(8, 0));
        searchBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(0x3A, 0x3A, 0x3D)),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));

        JPanel searchRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        searchRow.setOpaque(false);
        JLabel titleLabel = new JLabel("Search");
        titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD, 14f));
        titleLabel.setForeground(ACCENT);
        searchRow.add(titleLabel);

        JLabel proLabel = new JLabel("[PRO feature — free in Sluice]");
        proLabel.setFont(proLabel.getFont().deriveFont(Font.ITALIC, 11f));
        proLabel.setForeground(new Color(0x88, 0x88, 0x88));
        searchRow.add(proLabel);

        searchRow.add(searchField);
        searchField.putClientProperty("JTextField.placeholderText", "Enter search term...");

        JButton searchBtn = new JButton("Search");
        searchBtn.setBackground(ACCENT);
        searchBtn.setForeground(Color.WHITE);
        searchBtn.addActionListener(e -> performSearch());
        searchRow.add(searchBtn);

        searchField.addActionListener(e -> performSearch());

        // Options row
        JPanel optionsRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        optionsRow.setOpaque(false);
        optionsRow.add(regexToggle);
        optionsRow.add(caseSensitive);
        optionsRow.add(new JLabel("  Search in:"));
        optionsRow.add(searchRequests);
        optionsRow.add(searchResponses);
        optionsRow.add(searchHeaders);
        optionsRow.add(searchBody);
        optionsRow.add(statusLabel);
        statusLabel.setFont(statusLabel.getFont().deriveFont(11f));
        statusLabel.setForeground(new Color(0xAA, 0xAA, 0xAA));

        JPanel searchPanel = new JPanel(new BorderLayout());
        searchPanel.setOpaque(false);
        searchPanel.add(searchRow, BorderLayout.NORTH);
        searchPanel.add(optionsRow, BorderLayout.SOUTH);
        searchBar.add(searchPanel, BorderLayout.CENTER);
        add(searchBar, BorderLayout.NORTH);

        // Results table
        String[] cols = {"#", "Source", "Host", "Method", "URL", "Match Location", "Match"};
        resultsModel = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        resultsTable = new JTable(resultsModel);
        resultsTable.setFont(resultsTable.getFont().deriveFont(12f));
        resultsTable.setRowHeight(22);
        resultsTable.setShowGrid(false);
        resultsTable.getColumnModel().getColumn(0).setPreferredWidth(40);
        resultsTable.getColumnModel().getColumn(1).setPreferredWidth(70);
        resultsTable.getColumnModel().getColumn(2).setPreferredWidth(120);
        resultsTable.getColumnModel().getColumn(3).setPreferredWidth(55);
        resultsTable.getColumnModel().getColumn(4).setPreferredWidth(250);
        resultsTable.getColumnModel().getColumn(5).setPreferredWidth(100);
        resultsTable.getColumnModel().getColumn(6).setPreferredWidth(200);

        resultsTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    int row = resultsTable.getSelectedRow();
                    if (row >= 0) {
                        String source = (String) resultsModel.getValueAt(row, 1);
                        main.selectNavByName(source);
                    }
                }
            }
        });

        resultsTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                int row = resultsTable.getSelectedRow();
                if (row >= 0) {
                    contextView.setText((String) resultsModel.getValueAt(row, 6));
                    contextView.setCaretPosition(0);
                }
            }
        });

        // Context view
        contextView.setFont(MONO);
        contextView.setEditable(false);
        contextView.setLineWrap(true);
        contextView.setWrapStyleWord(true);

        JPanel contextPanel = new JPanel(new BorderLayout());
        contextPanel.setBorder(BorderFactory.createTitledBorder("Match Context"));
        contextPanel.add(new JScrollPane(contextView), BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                new JScrollPane(resultsTable), contextPanel);
        split.setResizeWeight(0.65);
        split.setDividerLocation(300);
        add(split, BorderLayout.CENTER);
    }

    public void setSearchQuery(String query) {
        searchField.setText(query);
        performSearch();
    }

    private void performSearch() {
        String query = searchField.getText();
        if (query.isEmpty()) return;

        resultsModel.setRowCount(0);
        contextView.setText("");

        Pattern pattern;
        try {
            if (regexToggle.isSelected()) {
                int flags = caseSensitive.isSelected() ? 0 : Pattern.CASE_INSENSITIVE;
                pattern = Pattern.compile(query, flags);
            } else {
                int flags = caseSensitive.isSelected() ? 0 : Pattern.CASE_INSENSITIVE;
                pattern = Pattern.compile(Pattern.quote(query), flags);
            }
        } catch (Exception ex) {
            statusLabel.setText("Invalid regex: " + ex.getMessage());
            return;
        }

        int matchCount = 0;

        // Search proxy history
        try {
            var proxyField = main.getClass().getDeclaredField("proxyPanel");
            proxyField.setAccessible(true);
            ProxyPanel proxyPanel = (ProxyPanel) proxyField.get(main);
            if (proxyPanel != null) {
                JTable histTable = proxyPanel.historyTable();
                var model = histTable.getModel();
                for (int r = 0; r < model.getRowCount(); r++) {
                    String host = str(model.getValueAt(r, 1));
                    String method = str(model.getValueAt(r, 2));
                    String url = str(model.getValueAt(r, 3));

                    // Search URL
                    if (searchRequests.isSelected()) {
                        Matcher m = pattern.matcher(url);
                        if (m.find()) {
                            matchCount++;
                            String context = getMatchContext(url, m.start(), m.end());
                            resultsModel.addRow(new Object[]{matchCount, "Proxy", host, method, url,
                                    "URL", context});
                        }
                    }

                    // Search host
                    if (searchHeaders.isSelected()) {
                        Matcher m = pattern.matcher(host);
                        if (m.find()) {
                            matchCount++;
                            resultsModel.addRow(new Object[]{matchCount, "Proxy", host, method, url,
                                    "Host header", host});
                        }
                    }
                }
            }
        } catch (Exception ignored) {}

        // Search scanner issues
        try {
            var issues = main.scanner().issues();
            for (var issue : issues) {
                String name = issue.name();
                String issueUrl = issue.url();
                Matcher m = pattern.matcher(name);
                if (m.find()) {
                    matchCount++;
                    resultsModel.addRow(new Object[]{matchCount, "Scanner", "", "", issueUrl,
                            "Issue name", name});
                }
                m = pattern.matcher(issueUrl);
                if (m.find()) {
                    matchCount++;
                    resultsModel.addRow(new Object[]{matchCount, "Scanner", "", "", issueUrl,
                            "Issue URL", issueUrl});
                }
            }
        } catch (Exception ignored) {}

        statusLabel.setText(matchCount + " matches found");
    }

    private static String getMatchContext(String text, int start, int end) {
        int contextStart = Math.max(0, start - 40);
        int contextEnd = Math.min(text.length(), end + 40);
        StringBuilder sb = new StringBuilder();
        if (contextStart > 0) sb.append("...");
        sb.append(text, contextStart, start);
        sb.append("[>>").append(text, start, end).append("<<]");
        sb.append(text, end, contextEnd);
        if (contextEnd < text.length()) sb.append("...");
        return sb.toString();
    }

    private static String str(Object o) {
        return o != null ? o.toString() : "";
    }
}
