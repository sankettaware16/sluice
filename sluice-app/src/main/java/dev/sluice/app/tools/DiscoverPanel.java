package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

public final class DiscoverPanel extends JPanel {
    private static final Color ACCENT = new Color(0xFF, 0x66, 0x33);
    private static final Font MONO = new Font(Font.MONOSPACED, Font.PLAIN, 13);

    private final MainWindow main;
    private final JTextField targetField = new JTextField(40);
    private final JTextArea wordlistArea = new JTextArea();
    private final JProgressBar progressBar = new JProgressBar(0, 100);
    private final JLabel statusLabel = new JLabel("Ready");
    private final DefaultTableModel resultModel = new DefaultTableModel(
            new String[]{"#", "URL", "Status", "Length", "Content-Type", "Title"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private volatile boolean running = false;

    public DiscoverPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout());

        // Top config section
        JPanel configPanel = new JPanel();
        configPanel.setLayout(new BoxLayout(configPanel, BoxLayout.Y_AXIS));
        configPanel.setBorder(BorderFactory.createEmptyBorder(12, 14, 8, 14));

        JLabel title = new JLabel("Discover");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 16f));
        title.setAlignmentX(0);
        JLabel subtitle = new JLabel("Content Discovery — find hidden files and directories");
        subtitle.setFont(subtitle.getFont().deriveFont(Font.PLAIN, 12f));
        subtitle.setForeground(new Color(0xAA, 0xAA, 0xAA));
        subtitle.setAlignmentX(0);

        configPanel.add(title);
        configPanel.add(Box.createVerticalStrut(2));
        configPanel.add(subtitle);
        configPanel.add(Box.createVerticalStrut(12));

        // Target URL row
        JPanel targetRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        targetRow.setOpaque(false);
        targetRow.setAlignmentX(0);
        targetRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        JLabel targetLabel = new JLabel("Target URL:");
        targetLabel.setFont(targetLabel.getFont().deriveFont(12f));
        targetField.setFont(MONO.deriveFont(12f));
        targetField.putClientProperty("JTextField.placeholderText", "https://example.com/");
        targetRow.add(targetLabel);
        targetRow.add(targetField);
        configPanel.add(targetRow);
        configPanel.add(Box.createVerticalStrut(6));

        // Options row
        JPanel optRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        optRow.setOpaque(false);
        optRow.setAlignmentX(0);
        optRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        optRow.add(new JLabel("Threads:"));
        javax.swing.JSpinner threadSpinner = new javax.swing.JSpinner(
                new javax.swing.SpinnerNumberModel(10, 1, 50, 1));
        optRow.add(threadSpinner);
        optRow.add(Box.createHorizontalStrut(12));
        optRow.add(new JLabel("Extensions:"));
        JTextField extField = new JTextField(".php,.html,.js,.txt,.bak,.old,.zip", 25);
        extField.setFont(extField.getFont().deriveFont(12f));
        optRow.add(extField);
        optRow.add(Box.createHorizontalStrut(12));
        optRow.add(new JLabel("Status filter:"));
        JComboBox<String> statusFilter = new JComboBox<>(
                new String[]{"All", "2xx only", "Non-404", "Custom"});
        optRow.add(statusFilter);
        configPanel.add(optRow);
        configPanel.add(Box.createVerticalStrut(8));

        // Buttons + progress
        JPanel actionRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        actionRow.setOpaque(false);
        actionRow.setAlignmentX(0);
        actionRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));

        JButton startBtn = new JButton("Start discovery");
        startBtn.setBackground(ACCENT);
        startBtn.setForeground(Color.WHITE);
        startBtn.setFocusPainted(false);
        startBtn.setFont(startBtn.getFont().deriveFont(Font.BOLD, 12f));

        JButton stopBtn = new JButton("Stop");
        stopBtn.setEnabled(false);

        JButton clearBtn = new JButton("Clear results");
        clearBtn.addActionListener(e -> resultModel.setRowCount(0));

        startBtn.addActionListener(e -> {
            running = true;
            startBtn.setEnabled(false);
            stopBtn.setEnabled(true);
            statusLabel.setText("Discovering...");
            progressBar.setValue(0);
            progressBar.setIndeterminate(true);
        });
        stopBtn.addActionListener(e -> {
            running = false;
            startBtn.setEnabled(true);
            stopBtn.setEnabled(false);
            statusLabel.setText("Stopped");
            progressBar.setIndeterminate(false);
        });

        actionRow.add(startBtn);
        actionRow.add(stopBtn);
        actionRow.add(clearBtn);
        actionRow.add(Box.createHorizontalStrut(12));
        statusLabel.setFont(statusLabel.getFont().deriveFont(Font.ITALIC, 11f));
        statusLabel.setForeground(new Color(0xAA, 0xAA, 0xAA));
        actionRow.add(statusLabel);
        configPanel.add(actionRow);
        configPanel.add(Box.createVerticalStrut(4));

        progressBar.setStringPainted(false);
        progressBar.setPreferredSize(new Dimension(0, 4));
        progressBar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 4));
        progressBar.setAlignmentX(0);
        configPanel.add(progressBar);

        add(configPanel, BorderLayout.NORTH);

        // Results table + wordlist split
        JTable resultTable = new JTable(resultModel);
        resultTable.setRowHeight(22);
        resultTable.setShowGrid(false);
        resultTable.setIntercellSpacing(new Dimension(0, 0));
        resultTable.setFont(resultTable.getFont().deriveFont(12f));
        resultTable.getColumnModel().getColumn(0).setPreferredWidth(40);
        resultTable.getColumnModel().getColumn(0).setMaxWidth(50);
        resultTable.getColumnModel().getColumn(1).setPreferredWidth(350);
        resultTable.getColumnModel().getColumn(2).setPreferredWidth(60);
        resultTable.getColumnModel().getColumn(3).setPreferredWidth(70);
        resultTable.getColumnModel().getColumn(4).setPreferredWidth(120);
        resultTable.getColumnModel().getColumn(5).setPreferredWidth(200);

        resultTable.getColumnModel().getColumn(2).setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object value,
                    boolean sel, boolean focus, int row, int col) {
                Component c = super.getTableCellRendererComponent(t, value, sel, focus, row, col);
                if (!sel && value != null) {
                    try {
                        int code = Integer.parseInt(value.toString());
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

        // Wordlist panel
        JPanel wordlistPanel = new JPanel(new BorderLayout());
        wordlistPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 1, 0, 0, new Color(0x3A, 0x3A, 0x3D)),
                BorderFactory.createEmptyBorder(6, 10, 6, 10)));
        wordlistPanel.setPreferredSize(new Dimension(220, 0));

        JLabel wlTitle = new JLabel("Wordlist");
        wlTitle.setFont(wlTitle.getFont().deriveFont(Font.BOLD, 13f));
        JPanel wlHeader = new JPanel(new BorderLayout());
        wlHeader.setOpaque(false);
        wlHeader.add(wlTitle, BorderLayout.WEST);

        JButton loadWl = new JButton("Load file...");
        loadWl.setFont(loadWl.getFont().deriveFont(11f));
        loadWl.addActionListener(e -> {
            javax.swing.JFileChooser chooser = new javax.swing.JFileChooser();
            if (chooser.showOpenDialog(this) == javax.swing.JFileChooser.APPROVE_OPTION) {
                try {
                    wordlistArea.setText(java.nio.file.Files.readString(
                            chooser.getSelectedFile().toPath()));
                } catch (Exception ignored) {}
            }
        });
        wlHeader.add(loadWl, BorderLayout.EAST);

        wordlistArea.setFont(MONO.deriveFont(11f));
        wordlistArea.setText(String.join("\n", List.of(
                "admin", "api", "backup", "config", "dashboard",
                "db", "debug", "dev", "docs", "download",
                "files", "graphql", "health", "hidden", "internal",
                "login", "logs", "metrics", "old", "phpmyadmin",
                "private", "robots.txt", "secret", "server-status",
                "staging", "static", "status", "swagger", "test",
                "tmp", "upload", "users", "v1", "v2", "wp-admin")));

        wordlistPanel.add(wlHeader, BorderLayout.NORTH);
        wordlistPanel.add(new JScrollPane(wordlistArea), BorderLayout.CENTER);

        JSplitPane mainSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                new JScrollPane(resultTable), wordlistPanel);
        mainSplit.setResizeWeight(0.78);
        add(mainSplit, BorderLayout.CENTER);
    }

    public void addResult(String url, int status, int length, String contentType, String pageTitle) {
        SwingUtilities.invokeLater(() -> {
            int row = resultModel.getRowCount() + 1;
            resultModel.addRow(new Object[]{row, url, status, length, contentType, pageTitle});
        });
    }
}
