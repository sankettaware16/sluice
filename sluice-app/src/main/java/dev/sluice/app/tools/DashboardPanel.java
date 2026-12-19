package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

public final class DashboardPanel extends JPanel {
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final JLabel statusLabel = new JLabel("Starting...");
    private final JTextArea eventLog = new JTextArea();
    private final DefaultTableModel issueModel;
    private final JLabel issueCountLabel = new JLabel("Issues found: 0");
    private final DefaultTableModel taskModel;

    public DashboardPanel(MainWindow main) {
        setLayout(new BorderLayout(0, 6));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        // Top header
        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("Dashboard");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 18f));
        top.add(title);
        statusLabel.setFont(statusLabel.getFont().deriveFont(Font.PLAIN, 13f));
        top.add(statusLabel);
        add(top, BorderLayout.NORTH);

        // Left: Issue activity
        JPanel issuePanel = new JPanel(new BorderLayout(0, 4));
        issuePanel.setBorder(BorderFactory.createTitledBorder("Issue activity"));
        issueCountLabel.setFont(issueCountLabel.getFont().deriveFont(Font.PLAIN, 11f));
        issuePanel.add(issueCountLabel, BorderLayout.NORTH);

        String[] issueCols = {"Severity", "Issue name", "URL"};
        issueModel = new DefaultTableModel(issueCols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable issueTable = new JTable(issueModel);
        issueTable.getColumnModel().getColumn(0).setPreferredWidth(80);
        issueTable.getColumnModel().getColumn(0).setMaxWidth(100);
        issueTable.getColumnModel().getColumn(1).setPreferredWidth(200);
        issueTable.getColumnModel().getColumn(2).setPreferredWidth(250);
        issueTable.setDefaultRenderer(Object.class, new SeverityCellRenderer());
        issuePanel.add(new JScrollPane(issueTable), BorderLayout.CENTER);

        // Center: Event log
        JPanel logPanel = new JPanel(new BorderLayout(0, 4));
        logPanel.setBorder(BorderFactory.createTitledBorder("Event log"));
        eventLog.setEditable(false);
        eventLog.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        logPanel.add(new JScrollPane(eventLog), BorderLayout.CENTER);

        // Right: Task activity
        JPanel taskPanel = new JPanel(new BorderLayout(0, 4));
        taskPanel.setBorder(BorderFactory.createTitledBorder("Task activity"));
        String[] taskCols = {"Task", "Status", "Progress"};
        taskModel = new DefaultTableModel(taskCols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable taskTable = new JTable(taskModel);
        taskTable.getColumnModel().getColumn(0).setPreferredWidth(180);
        taskTable.getColumnModel().getColumn(1).setPreferredWidth(80);
        taskTable.getColumnModel().getColumn(2).setPreferredWidth(80);
        taskPanel.add(new JScrollPane(taskTable), BorderLayout.CENTER);

        // Add default tasks
        taskModel.addRow(new Object[]{"Live passive crawl", "Running", ""});
        taskModel.addRow(new Object[]{"Live audit", "Waiting", ""});

        // Split: issue | log | tasks
        JSplitPane rightSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, logPanel, taskPanel);
        rightSplit.setResizeWeight(0.6);
        JSplitPane mainSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, issuePanel, rightSplit);
        mainSplit.setResizeWeight(0.35);

        // Set minimum sizes
        issuePanel.setMinimumSize(new Dimension(200, 100));
        logPanel.setMinimumSize(new Dimension(200, 100));
        taskPanel.setMinimumSize(new Dimension(180, 100));

        add(mainSplit, BorderLayout.CENTER);
    }

    public void setStatus(String text) {
        SwingUtilities.invokeLater(() -> statusLabel.setText(text));
    }

    public void log(String line) {
        SwingUtilities.invokeLater(() -> {
            String ts = "[" + LocalTime.now().format(TIME_FMT) + "] ";
            eventLog.append(ts + line + "\n");
            eventLog.setCaretPosition(eventLog.getDocument().getLength());
        });
    }

    public void addIssue(String severity, String name, String url) {
        SwingUtilities.invokeLater(() -> {
            issueModel.addRow(new Object[]{severity, name, url});
            issueCountLabel.setText("Issues found: " + issueModel.getRowCount());
        });
    }

    public void setTaskStatus(String taskName, String status, String progress) {
        SwingUtilities.invokeLater(() -> {
            for (int i = 0; i < taskModel.getRowCount(); i++) {
                if (taskName.equals(taskModel.getValueAt(i, 0))) {
                    taskModel.setValueAt(status, i, 1);
                    taskModel.setValueAt(progress, i, 2);
                    return;
                }
            }
            taskModel.addRow(new Object[]{taskName, status, progress});
        });
    }

    private static final class SeverityCellRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                boolean isSelected, boolean hasFocus, int row, int column) {
            Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            if (!isSelected && column == 0 && value != null) {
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
