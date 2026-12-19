package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JToolBar;
import javax.swing.RowFilter;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

public final class LoggerPanel extends JPanel {
    private static final Font MONO = new Font(Font.MONOSPACED, Font.PLAIN, 13);
    private static final Color ACCENT = new Color(0xFF, 0x66, 0x33);
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final MainWindow main;
    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"#", "Tool", "Time", "Method", "URL", "Status", "Length", "MIME", "Comment"}, 0) {
        @Override public boolean isCellEditable(int row, int col) { return col == 8; }
    };
    private final JTable table;
    private final TableRowSorter<DefaultTableModel> sorter;
    private final JTextArea requestView = new JTextArea();
    private final JTextArea responseView = new JTextArea();
    private final JLabel countLabel = new JLabel("0 items");
    private final List<String[]> rawData = new ArrayList<>();

    public LoggerPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout());

        // Toolbar with filter
        JToolBar toolbar = new JToolBar();
        toolbar.setFloatable(false);
        toolbar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(0x3A, 0x3A, 0x3D)),
                BorderFactory.createEmptyBorder(4, 8, 4, 8)));

        JCheckBox captureEnabled = new JCheckBox("Capture", true);
        captureEnabled.setFont(captureEnabled.getFont().deriveFont(12f));
        toolbar.add(captureEnabled);
        toolbar.addSeparator(new Dimension(12, 0));

        JLabel filterLabel = new JLabel("Filter: ");
        filterLabel.setFont(filterLabel.getFont().deriveFont(12f));
        toolbar.add(filterLabel);
        JTextField filterField = new JTextField(30);
        filterField.putClientProperty("JTextField.placeholderText", "Regex filter...");
        filterField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override public void insertUpdate(javax.swing.event.DocumentEvent e) { applyFilter(filterField.getText()); }
            @Override public void removeUpdate(javax.swing.event.DocumentEvent e) { applyFilter(filterField.getText()); }
            @Override public void changedUpdate(javax.swing.event.DocumentEvent e) { applyFilter(filterField.getText()); }
        });
        toolbar.add(filterField);
        toolbar.addSeparator(new Dimension(12, 0));

        JButton clearBtn = new JButton("Clear");
        clearBtn.addActionListener(e -> { model.setRowCount(0); rawData.clear(); countLabel.setText("0 items"); });
        toolbar.add(clearBtn);
        toolbar.addSeparator(new Dimension(12, 0));
        countLabel.setForeground(new Color(0xAA, 0xAA, 0xAA));
        countLabel.setFont(countLabel.getFont().deriveFont(12f));
        toolbar.add(countLabel);

        add(toolbar, BorderLayout.NORTH);

        // Table
        table = new JTable(model);
        table.setFont(table.getFont().deriveFont(12f));
        table.setRowHeight(22);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 0));
        table.getColumnModel().getColumn(0).setPreferredWidth(40);
        table.getColumnModel().getColumn(1).setPreferredWidth(60);
        table.getColumnModel().getColumn(2).setPreferredWidth(70);
        table.getColumnModel().getColumn(3).setPreferredWidth(55);
        table.getColumnModel().getColumn(4).setPreferredWidth(350);
        table.getColumnModel().getColumn(5).setPreferredWidth(50);
        table.getColumnModel().getColumn(6).setPreferredWidth(60);
        table.getColumnModel().getColumn(7).setPreferredWidth(70);
        table.getColumnModel().getColumn(8).setPreferredWidth(120);

        sorter = new TableRowSorter<>(model);
        table.setRowSorter(sorter);

        table.getColumnModel().getColumn(5).setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object value,
                    boolean sel, boolean focus, int row, int col) {
                Component c = super.getTableCellRendererComponent(t, value, sel, focus, row, col);
                if (!sel && value != null) {
                    String s = value.toString();
                    try {
                        int code = Integer.parseInt(s);
                        if (code >= 200 && code < 300) c.setForeground(new Color(0x66, 0xBB, 0x6A));
                        else if (code >= 300 && code < 400) c.setForeground(new Color(0x64, 0xB5, 0xF6));
                        else if (code >= 400 && code < 500) c.setForeground(ACCENT);
                        else if (code >= 500) c.setForeground(new Color(0xFF, 0x52, 0x52));
                        else c.setForeground(null);
                    } catch (NumberFormatException ignored) { c.setForeground(null); }
                }
                return c;
            }
        });

        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                int viewRow = table.getSelectedRow();
                if (viewRow >= 0) {
                    int modelRow = table.convertRowIndexToModel(viewRow);
                    if (modelRow < rawData.size()) {
                        requestView.setText(rawData.get(modelRow)[0]);
                        responseView.setText(rawData.get(modelRow)[1]);
                        requestView.setCaretPosition(0);
                        responseView.setCaretPosition(0);
                    }
                }
            }
        });

        // Request/Response viewer
        requestView.setFont(MONO);
        requestView.setEditable(false);
        responseView.setFont(MONO);
        responseView.setEditable(false);

        JTabbedPane viewerTabs = new JTabbedPane(JTabbedPane.TOP);
        viewerTabs.setFont(viewerTabs.getFont().deriveFont(12f));
        viewerTabs.addTab("Request", new JScrollPane(requestView));
        viewerTabs.addTab("Response", new JScrollPane(responseView));

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                new JScrollPane(table), viewerTabs);
        split.setResizeWeight(0.6);
        split.setDividerLocation(350);
        add(split, BorderLayout.CENTER);
    }

    public void append(String line) {
        SwingUtilities.invokeLater(() -> {
            int row = model.getRowCount() + 1;
            model.addRow(new Object[]{row, "Proxy", LocalTime.now().format(TIME_FMT),
                    "", line, "", "", "", ""});
            rawData.add(new String[]{line, ""});
            countLabel.setText(model.getRowCount() + " items");
        });
    }

    public void logExchange(String tool, String method, String url, int status,
                            int length, String mime, String rawRequest, String rawResponse) {
        SwingUtilities.invokeLater(() -> {
            int row = model.getRowCount() + 1;
            model.addRow(new Object[]{row, tool, LocalTime.now().format(TIME_FMT),
                    method, url, status > 0 ? String.valueOf(status) : "",
                    length > 0 ? String.valueOf(length) : "", mime != null ? mime : "", ""});
            rawData.add(new String[]{
                    rawRequest != null ? rawRequest : "",
                    rawResponse != null ? rawResponse : ""});
            countLabel.setText(model.getRowCount() + " items");
        });
    }

    private void applyFilter(String regex) {
        try {
            if (regex == null || regex.isEmpty()) {
                sorter.setRowFilter(null);
            } else {
                sorter.setRowFilter(RowFilter.regexFilter("(?i)" + java.util.regex.Pattern.quote(regex)));
            }
        } catch (java.util.regex.PatternSyntaxException ignored) {}
    }
}
