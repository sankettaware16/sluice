package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

public final class DashboardPanel extends JPanel {
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final Color ACCENT = new Color(0xFF, 0x66, 0x33);
    private static final Color CARD_BG = new Color(0x2D, 0x2D, 0x30);
    private static final Color CARD_BORDER = new Color(0x50, 0x50, 0x55);

    private final MainWindow main;
    private final JLabel statusLabel = new JLabel("Starting...");
    private final JTextArea eventLog = new JTextArea();
    private final DefaultTableModel issueModel;
    private final JLabel issueCountLabel = new JLabel("Issues found: 0");
    private final DefaultTableModel taskModel;
    private final JPanel taskListPanel = new JPanel();
    private final List<TaskCard> taskCards = new ArrayList<>();
    private final JPanel detailPanel = new JPanel(new CardLayout());
    private final JLabel detailTitle = new JLabel("Select a task");

    // Task detail components
    private final JLabel taskTypeLabel = new JLabel("—");
    private final JLabel taskScopeLabel = new JLabel("—");
    private final JLabel taskConfigLabel = new JLabel("—");
    private final JToggleButton capturingToggle = new JToggleButton("Capturing");
    private final JLabel siteMapItemsLabel = new JLabel("0");
    private final JLabel responsesProcessedLabel = new JLabel("0");
    private final JLabel responsesQueuedLabel = new JLabel("0");
    private final JTextArea taskLog = new JTextArea();
    private final DefaultTableModel siteMapModel;

    // Issue detail for items added to site map
    private final JTable siteMapTable;

    public DashboardPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout(0, 0));

        // --- Left side: Tasks list ---
        JPanel leftPanel = new JPanel(new BorderLayout());
        leftPanel.setMinimumSize(new Dimension(260, 0));

        // Header: "Tasks" title + buttons
        JPanel headerPanel = new JPanel(new BorderLayout());
        headerPanel.setBorder(BorderFactory.createEmptyBorder(10, 12, 8, 12));

        JLabel tasksTitle = new JLabel("Tasks");
        tasksTitle.setFont(tasksTitle.getFont().deriveFont(Font.BOLD, 16f));

        JPanel headerButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        headerButtons.setOpaque(false);

        JButton newScan = new JButton("New scan");
        newScan.setBackground(new Color(0x44, 0x44, 0x48));
        newScan.setForeground(Color.WHITE);
        newScan.setFont(newScan.getFont().deriveFont(12f));
        newScan.setFocusPainted(false);

        JButton newLiveTask = new JButton("New live task");
        newLiveTask.setBackground(ACCENT);
        newLiveTask.setForeground(Color.WHITE);
        newLiveTask.setFont(newLiveTask.getFont().deriveFont(Font.BOLD, 12f));
        newLiveTask.setFocusPainted(false);

        headerButtons.add(newScan);
        headerButtons.add(newLiveTask);

        headerPanel.add(tasksTitle, BorderLayout.WEST);
        headerPanel.add(headerButtons, BorderLayout.EAST);
        leftPanel.add(headerPanel, BorderLayout.NORTH);

        // Filter and search bar
        JPanel filterBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        filterBar.setBorder(BorderFactory.createEmptyBorder(0, 12, 4, 12));
        JLabel filterIcon = new JLabel("▼ Filter");
        filterIcon.setFont(filterIcon.getFont().deriveFont(11f));
        filterIcon.setForeground(new Color(0xAA, 0xAA, 0xAA));
        javax.swing.JTextField searchField = new javax.swing.JTextField(16);
        searchField.putClientProperty("JTextField.placeholderText", "Search");
        searchField.setFont(searchField.getFont().deriveFont(12f));
        filterBar.add(filterIcon);
        filterBar.add(searchField);
        leftPanel.add(filterBar, BorderLayout.CENTER);

        // Task cards area
        taskListPanel.setLayout(new BoxLayout(taskListPanel, BoxLayout.Y_AXIS));
        JScrollPane taskScroll = new JScrollPane(taskListPanel);
        taskScroll.setBorder(null);
        taskScroll.getVerticalScrollBar().setUnitIncrement(16);
        leftPanel.add(taskScroll, BorderLayout.SOUTH);

        // Add a wrapper to put filterBar above taskScroll
        JPanel leftContent = new JPanel(new BorderLayout());
        leftContent.add(filterBar, BorderLayout.NORTH);
        leftContent.add(taskScroll, BorderLayout.CENTER);
        leftPanel.remove(filterBar);
        leftPanel.add(leftContent, BorderLayout.CENTER);

        // --- Right side: Task detail + Site map table ---
        JPanel rightPanel = new JPanel(new BorderLayout());
        rightPanel.setMinimumSize(new Dimension(400, 0));

        // Detail header with breadcrumb
        JPanel detailHeader = new JPanel(new BorderLayout());
        detailHeader.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, CARD_BORDER),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));
        detailTitle.setFont(detailTitle.getFont().deriveFont(Font.PLAIN, 14f));
        detailHeader.add(detailTitle, BorderLayout.CENTER);
        rightPanel.add(detailHeader, BorderLayout.NORTH);

        // Detail body: site map table (left) + task config (right)
        // Site map items table
        String[] siteMapCols = {"Host", "Method", "URL", "Status code", "MIME type"};
        siteMapModel = new DefaultTableModel(siteMapCols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        siteMapTable = new JTable(siteMapModel);
        siteMapTable.getColumnModel().getColumn(0).setPreferredWidth(120);
        siteMapTable.getColumnModel().getColumn(1).setPreferredWidth(60);
        siteMapTable.getColumnModel().getColumn(2).setPreferredWidth(250);
        siteMapTable.getColumnModel().getColumn(3).setPreferredWidth(80);
        siteMapTable.getColumnModel().getColumn(4).setPreferredWidth(80);
        siteMapTable.setRowHeight(22);
        siteMapTable.setShowGrid(false);
        siteMapTable.setIntercellSpacing(new Dimension(0, 0));

        JPanel siteMapPanel = new JPanel(new BorderLayout());
        JPanel siteMapHeader = new JPanel(new BorderLayout());
        siteMapHeader.setBorder(BorderFactory.createEmptyBorder(8, 12, 4, 12));
        JLabel siteMapTitle = new JLabel("Items added to site map");
        siteMapTitle.setFont(siteMapTitle.getFont().deriveFont(Font.PLAIN, 12f));
        JLabel viewSiteMap = new JLabel("View site map");
        viewSiteMap.setForeground(new Color(0x64, 0xB5, 0xF6));
        viewSiteMap.setFont(viewSiteMap.getFont().deriveFont(12f));
        viewSiteMap.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        viewSiteMap.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) { main.selectNavByName("Target"); }
        });
        siteMapHeader.add(siteMapTitle, BorderLayout.WEST);
        siteMapHeader.add(viewSiteMap, BorderLayout.EAST);
        siteMapPanel.add(siteMapHeader, BorderLayout.NORTH);
        siteMapPanel.add(new JScrollPane(siteMapTable), BorderLayout.CENTER);

        // Empty state for site map
        JPanel emptyState = new JPanel(new BorderLayout());
        emptyState.setBorder(BorderFactory.createEmptyBorder(60, 20, 20, 20));
        JLabel emptyLabel = new JLabel("No items to show", JLabel.CENTER);
        emptyLabel.setFont(emptyLabel.getFont().deriveFont(Font.PLAIN, 14f));
        emptyLabel.setForeground(new Color(0x88, 0x88, 0x88));
        JLabel emptyDesc = new JLabel("Items found in the crawl will display here.", JLabel.CENTER);
        emptyDesc.setFont(emptyDesc.getFont().deriveFont(Font.PLAIN, 12f));
        emptyDesc.setForeground(new Color(0x66, 0x66, 0x66));
        JPanel emptyContent = new JPanel();
        emptyContent.setLayout(new BoxLayout(emptyContent, BoxLayout.Y_AXIS));
        emptyLabel.setAlignmentX(0.5f);
        emptyDesc.setAlignmentX(0.5f);
        emptyContent.add(emptyLabel);
        emptyContent.add(Box.createVerticalStrut(6));
        emptyContent.add(emptyDesc);
        emptyState.add(emptyContent, BorderLayout.CENTER);

        // Right-side config panel
        JPanel configPanel = new JPanel();
        configPanel.setLayout(new BoxLayout(configPanel, BoxLayout.Y_AXIS));
        configPanel.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));
        configPanel.setMinimumSize(new Dimension(300, 0));

        // Task configuration section
        addConfigSection(configPanel, "⊙ Task configuration", "View configuration");
        addConfigRow(configPanel, "Task type:", taskTypeLabel);
        addConfigRow(configPanel, "Scope:", taskScopeLabel);
        addConfigRow(configPanel, "Configuration:", taskConfigLabel);

        JPanel capturingRow = new JPanel(new BorderLayout(8, 0));
        capturingRow.setOpaque(false);
        capturingRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        capturingRow.setAlignmentX(0);
        JLabel capLabel = new JLabel("Capturing:");
        capLabel.setFont(capLabel.getFont().deriveFont(12f));
        capturingToggle.setSelected(true);
        capturingToggle.setFont(capturingToggle.getFont().deriveFont(11f));
        capturingRow.add(capLabel, BorderLayout.WEST);
        capturingRow.add(capturingToggle, BorderLayout.CENTER);
        configPanel.add(capturingRow);
        configPanel.add(Box.createVerticalStrut(16));

        // Task progress section
        addConfigSection(configPanel, "⊙ Task progress", null);
        addConfigRow(configPanel, "Site map items added:", siteMapItemsLabel);
        addConfigRow(configPanel, "Responses processed:", responsesProcessedLabel);
        addConfigRow(configPanel, "Responses queued:", responsesQueuedLabel);
        configPanel.add(Box.createVerticalStrut(16));

        // Task log section
        addConfigSection(configPanel, "⊙ Task log", null);
        taskLog.setEditable(false);
        taskLog.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        taskLog.setRows(6);
        JScrollPane logScroll = new JScrollPane(taskLog);
        logScroll.setAlignmentX(0);
        logScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, 150));
        configPanel.add(logScroll);
        configPanel.add(Box.createVerticalGlue());

        // Split: site map table + config
        JSplitPane detailSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                siteMapPanel, new JScrollPane(configPanel));
        detailSplit.setResizeWeight(0.5);
        detailSplit.setDividerLocation(500);
        rightPanel.add(detailSplit, BorderLayout.CENTER);

        // Summary tab strip at bottom of detail
        JPanel summaryTabs = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        summaryTabs.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, CARD_BORDER));
        JLabel summaryTab = new JLabel("  Summary  ");
        summaryTab.setFont(summaryTab.getFont().deriveFont(12f));
        summaryTab.setForeground(ACCENT);
        summaryTab.setBorder(BorderFactory.createMatteBorder(0, 0, 2, 0, ACCENT));
        summaryTabs.add(summaryTab);
        rightPanel.add(summaryTabs, BorderLayout.SOUTH);

        // Main split
        JSplitPane mainSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftPanel, rightPanel);
        mainSplit.setDividerLocation(360);
        mainSplit.setResizeWeight(0.3);
        add(mainSplit, BorderLayout.CENTER);

        // Issue table setup (hidden, used for data)
        String[] issueCols = {"Severity", "Issue name", "URL"};
        issueModel = new DefaultTableModel(issueCols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };

        // Task model
        String[] taskCols = {"Task", "Status", "Progress"};
        taskModel = new DefaultTableModel(taskCols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };

        // Add default live passive crawl task
        addTaskCard("Live passive crawl from Proxy (all traffic)",
                "Live passive crawl", "Proxy (all traffic)",
                "Add links. Add item itself, same domain and URLs in suite scope.",
                true);

        // Wire buttons
        newScan.addActionListener(e -> main.selectNavByName("Scanner"));
        newLiveTask.addActionListener(e -> addTaskCard(
                "New live task",
                "Live passive crawl", "Proxy (all traffic)",
                "Add links. Add item itself, same domain and URLs in suite scope.",
                true));
    }

    private void addConfigSection(JPanel panel, String title, String link) {
        JPanel section = new JPanel(new BorderLayout());
        section.setOpaque(false);
        section.setMaximumSize(new Dimension(Integer.MAX_VALUE, 24));
        section.setAlignmentX(0);
        JLabel sectionTitle = new JLabel(title);
        sectionTitle.setFont(sectionTitle.getFont().deriveFont(Font.BOLD, 12f));
        section.add(sectionTitle, BorderLayout.WEST);
        if (link != null) {
            JLabel linkLabel = new JLabel(link);
            linkLabel.setForeground(new Color(0x64, 0xB5, 0xF6));
            linkLabel.setFont(linkLabel.getFont().deriveFont(12f));
            linkLabel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            section.add(linkLabel, BorderLayout.EAST);
        }
        panel.add(section);
        panel.add(Box.createVerticalStrut(6));
    }

    private void addConfigRow(JPanel panel, String label, JLabel valueLabel) {
        JPanel row = new JPanel(new BorderLayout(8, 0));
        row.setOpaque(false);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
        row.setAlignmentX(0);
        JLabel lbl = new JLabel(label);
        lbl.setFont(lbl.getFont().deriveFont(12f));
        lbl.setForeground(new Color(0xAA, 0xAA, 0xAA));
        valueLabel.setFont(valueLabel.getFont().deriveFont(12f));
        row.add(lbl, BorderLayout.WEST);
        row.add(valueLabel, BorderLayout.CENTER);
        panel.add(row);
    }

    private void addTaskCard(String displayTitle, String taskType, String scope,
                              String config, boolean capturing) {
        int num = taskCards.size() + 1;
        TaskCard card = new TaskCard(num, displayTitle, taskType, scope, config, capturing);
        taskCards.add(card);
        taskListPanel.add(card);
        taskListPanel.add(Box.createVerticalStrut(2));
        taskListPanel.revalidate();
        taskListPanel.repaint();
        selectTask(card);
    }

    private void selectTask(TaskCard card) {
        for (TaskCard tc : taskCards) tc.setSelected(false);
        card.setSelected(true);
        detailTitle.setText("← " + card.displayTitle);
        taskTypeLabel.setText(card.taskType);
        taskScopeLabel.setText(card.scope);
        taskConfigLabel.setText("<html>" + card.config + "</html>");
        capturingToggle.setSelected(card.capturing);
    }

    public void setStatus(String text) {
        SwingUtilities.invokeLater(() -> statusLabel.setText(text));
    }

    public void log(String line) {
        SwingUtilities.invokeLater(() -> {
            String ts = "[" + LocalTime.now().format(TIME_FMT) + "] ";
            taskLog.append(ts + line + "\n");
            taskLog.setCaretPosition(taskLog.getDocument().getLength());
            eventLog.append(ts + line + "\n");
        });
    }

    public void addIssue(String severity, String name, String url) {
        SwingUtilities.invokeLater(() -> {
            issueModel.addRow(new Object[]{severity, name, url});
            issueCountLabel.setText("Issues found: " + issueModel.getRowCount());
            main.incrementIssueCount();
        });
    }

    public void addSiteMapItem(String host, String method, String url, int status, String mime) {
        SwingUtilities.invokeLater(() -> {
            siteMapModel.addRow(new Object[]{host, method, url, status, mime});
            siteMapItemsLabel.setText(String.valueOf(siteMapModel.getRowCount()));
        });
    }

    private final java.util.concurrent.atomic.AtomicInteger responsesProcessedCount = new java.util.concurrent.atomic.AtomicInteger(0);
    public void incrementResponsesProcessed() {
        int val = responsesProcessedCount.incrementAndGet();
        SwingUtilities.invokeLater(() -> responsesProcessedLabel.setText(String.valueOf(val)));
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

    // --- Task Card inner class (matches Burp's card UI) ---

    private final class TaskCard extends JPanel {
        final String displayTitle;
        final String taskType;
        final String scope;
        final String config;
        final boolean capturing;
        private boolean selected;

        TaskCard(int num, String displayTitle, String taskType, String scope,
                 String config, boolean capturing) {
            this.displayTitle = displayTitle;
            this.taskType = taskType;
            this.scope = scope;
            this.config = config;
            this.capturing = capturing;

            setLayout(new BorderLayout(8, 4));
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(CARD_BORDER, 1),
                    BorderFactory.createEmptyBorder(10, 12, 10, 12)));
            setBackground(CARD_BG);
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 90));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

            // Title row
            JLabel title = new JLabel(num + ". " + displayTitle);
            title.setFont(title.getFont().deriveFont(Font.BOLD, 13f));

            // Description
            JLabel desc = new JLabel("<html>" + config + "</html>");
            desc.setFont(desc.getFont().deriveFont(12f));
            desc.setForeground(new Color(0xAA, 0xAA, 0xAA));

            // Capturing indicator
            JPanel bottomRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
            bottomRow.setOpaque(false);
            JLabel capLabel = new JLabel("Capturing");
            capLabel.setFont(capLabel.getFont().deriveFont(11f));
            JLabel capDot = new JLabel(capturing ? "●" : "○");
            capDot.setForeground(capturing ? new Color(0x00, 0xC8, 0x53) : new Color(0x88, 0x88, 0x88));
            capDot.setFont(capDot.getFont().deriveFont(10f));
            bottomRow.add(capLabel);
            bottomRow.add(capDot);

            // Settings/pause/close icons
            JPanel icons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
            icons.setOpaque(false);

            add(title, BorderLayout.NORTH);

            JPanel body = new JPanel(new BorderLayout());
            body.setOpaque(false);
            body.add(desc, BorderLayout.CENTER);
            body.add(bottomRow, BorderLayout.SOUTH);
            add(body, BorderLayout.CENTER);

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    selectTask(TaskCard.this);
                }
            });
        }

        void setSelected(boolean sel) {
            this.selected = sel;
            if (sel) {
                setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(ACCENT, 2),
                        BorderFactory.createEmptyBorder(9, 11, 9, 11)));
            } else {
                setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(CARD_BORDER, 1),
                        BorderFactory.createEmptyBorder(10, 12, 10, 12)));
            }
            repaint();
        }
    }
}
