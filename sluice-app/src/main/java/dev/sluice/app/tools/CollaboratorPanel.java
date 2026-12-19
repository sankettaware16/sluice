package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import dev.sluice.app.collab.CollaboratorServer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.io.IOException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.table.DefaultTableModel;
import javax.swing.JTable;

public final class CollaboratorPanel extends JPanel {
    private static final Color ACCENT = new Color(0xFF, 0x66, 0x33);
    private static final Font MONO = new Font(Font.MONOSPACED, Font.PLAIN, 13);
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final MainWindow main;
    private final DefaultTableModel interactionModel;
    private final JTextField payloadField = new JTextField(30);
    private final JTextArea requestDetail = new JTextArea();
    private final JTextArea responseDetail = new JTextArea();
    private final JLabel statusLabel = new JLabel("Idle — no polling active");
    private int interactionCounter = 0;

    private CollaboratorServer collaborator;
    private String currentIdPrefix;
    private final Set<String> seenInteractionKeys = new HashSet<>();
    private Timer autoPollTimer;

    public CollaboratorPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout());

        // Top section: controls
        JPanel controlPanel = new JPanel(new BorderLayout(0, 8));
        controlPanel.setBorder(BorderFactory.createEmptyBorder(12, 14, 8, 14));

        JLabel title = new JLabel("Collaborator client");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 16f));

        JPanel payloadRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        payloadRow.setOpaque(false);
        JLabel payloadLabel = new JLabel("Payload:");
        payloadLabel.setFont(payloadLabel.getFont().deriveFont(12f));
        payloadField.setFont(MONO.deriveFont(12f));
        payloadField.setEditable(false);

        JButton generateBtn = new JButton("Generate payload");
        generateBtn.setBackground(ACCENT);
        generateBtn.setForeground(Color.WHITE);
        generateBtn.setFocusPainted(false);
        generateBtn.setFont(generateBtn.getFont().deriveFont(Font.BOLD, 12f));
        generateBtn.addActionListener(e -> generatePayload());

        JButton copyBtn = new JButton("Copy to clipboard");
        copyBtn.setFont(copyBtn.getFont().deriveFont(12f));
        copyBtn.addActionListener(e -> {
            String payload = payloadField.getText();
            if (!payload.isEmpty()) {
                Toolkit.getDefaultToolkit().getSystemClipboard()
                        .setContents(new StringSelection(payload), null);
            }
        });

        payloadRow.add(payloadLabel);
        payloadRow.add(payloadField);
        payloadRow.add(generateBtn);
        payloadRow.add(copyBtn);

        JPanel pollRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        pollRow.setOpaque(false);

        JButton pollBtn = new JButton("Poll now");
        pollBtn.setFont(pollBtn.getFont().deriveFont(12f));
        pollBtn.addActionListener(e -> pollInteractions());

        JToggleButton autoPollBtn = new JToggleButton("Auto-poll (10s)");
        autoPollBtn.setFont(autoPollBtn.getFont().deriveFont(12f));
        autoPollBtn.addActionListener(e -> {
            if (autoPollBtn.isSelected()) {
                startAutoPoll();
            } else {
                stopAutoPoll();
            }
        });

        statusLabel.setFont(statusLabel.getFont().deriveFont(Font.ITALIC, 11f));
        statusLabel.setForeground(new Color(0xAA, 0xAA, 0xAA));

        pollRow.add(pollBtn);
        pollRow.add(autoPollBtn);
        pollRow.add(Box.createHorizontalStrut(12));
        pollRow.add(statusLabel);

        JPanel controlTop = new JPanel();
        controlTop.setLayout(new BoxLayout(controlTop, BoxLayout.Y_AXIS));
        controlTop.setOpaque(false);
        title.setAlignmentX(0);
        payloadRow.setAlignmentX(0);
        pollRow.setAlignmentX(0);
        controlTop.add(title);
        controlTop.add(Box.createVerticalStrut(8));
        controlTop.add(payloadRow);
        controlTop.add(Box.createVerticalStrut(4));
        controlTop.add(pollRow);
        controlPanel.add(controlTop, BorderLayout.CENTER);

        add(controlPanel, BorderLayout.NORTH);

        // Interactions table
        String[] cols = {"#", "Type", "Client IP", "Details", "Time"};
        interactionModel = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable table = new JTable(interactionModel);
        table.setRowHeight(22);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 0));
        table.setFont(table.getFont().deriveFont(12f));
        table.getColumnModel().getColumn(0).setPreferredWidth(40);
        table.getColumnModel().getColumn(0).setMaxWidth(50);
        table.getColumnModel().getColumn(1).setPreferredWidth(60);
        table.getColumnModel().getColumn(1).setMaxWidth(80);
        table.getColumnModel().getColumn(2).setPreferredWidth(120);
        table.getColumnModel().getColumn(3).setPreferredWidth(350);
        table.getColumnModel().getColumn(4).setPreferredWidth(80);

        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                int row = table.getSelectedRow();
                if (row >= 0) {
                    String type = (String) interactionModel.getValueAt(row, 1);
                    String details = (String) interactionModel.getValueAt(row, 3);
                    requestDetail.setText("Interaction type: " + type + "\n\n" + details);
                    responseDetail.setText("(Raw interaction data would appear here)");
                    requestDetail.setCaretPosition(0);
                }
            }
        });

        // Detail viewer
        requestDetail.setFont(MONO);
        requestDetail.setEditable(false);
        responseDetail.setFont(MONO);
        responseDetail.setEditable(false);

        JTabbedPane detailTabs = new JTabbedPane(JTabbedPane.TOP);
        detailTabs.setFont(detailTabs.getFont().deriveFont(12f));
        detailTabs.addTab("Request", new JScrollPane(requestDetail));
        detailTabs.addTab("Response", new JScrollPane(responseDetail));

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                new JScrollPane(table), detailTabs);
        split.setResizeWeight(0.55);
        split.setDividerLocation(280);
        add(split, BorderLayout.CENTER);
    }

    private void ensureCollaborator() {
        if (collaborator != null) return;
        try {
            collaborator = new CollaboratorServer("collab.sluice.local", 18099, 15353);
            collaborator.start();
        } catch (IOException ex) {
            statusLabel.setText("Failed to start Collaborator: " + ex.getMessage());
        }
    }

    private void generatePayload() {
        ensureCollaborator();
        if (collaborator == null) return;
        String payload = collaborator.generatePayload();
        payloadField.setText(payload);
        int dot = payload.indexOf('.');
        currentIdPrefix = dot > 0 ? payload.substring(0, dot) : payload;
        seenInteractionKeys.clear();
        statusLabel.setText("Payload generated — waiting for interactions");
    }

    private void pollInteractions() {
        if (collaborator == null || currentIdPrefix == null) {
            statusLabel.setText("Generate a payload first");
            return;
        }
        statusLabel.setText("Polling at " + LocalTime.now().format(TIME_FMT) + "...");
        List<CollaboratorServer.Interaction> hits = collaborator.pollInteractions(currentIdPrefix);
        int newCount = 0;
        for (var hit : hits) {
            String key = hit.id() + "|" + hit.type() + "|" + hit.timestamp();
            if (seenInteractionKeys.add(key)) {
                addInteraction(hit.type().name(), hit.clientIp(), hit.detail());
                newCount++;
            }
        }
        int fc = newCount;
        SwingUtilities.invokeLater(() ->
                statusLabel.setText("Poll complete — " + fc + " new interaction(s) at "
                        + LocalTime.now().format(TIME_FMT)
                        + " (" + interactionCounter + " total)"));
    }

    private void startAutoPoll() {
        if (autoPollTimer != null) autoPollTimer.stop();
        autoPollTimer = new Timer(10_000, e -> pollInteractions());
        autoPollTimer.setInitialDelay(0);
        autoPollTimer.start();
        statusLabel.setText("Auto-polling every 10s");
    }

    private void stopAutoPoll() {
        if (autoPollTimer != null) {
            autoPollTimer.stop();
            autoPollTimer = null;
        }
        statusLabel.setText("Auto-poll stopped");
    }

    public void addInteraction(String type, String clientIp, String details) {
        SwingUtilities.invokeLater(() -> {
            interactionCounter++;
            interactionModel.addRow(new Object[]{
                    interactionCounter, type, clientIp, details,
                    LocalTime.now().format(TIME_FMT)});
            statusLabel.setText(interactionCounter + " interaction(s) received");
        });
    }

    public CollaboratorServer collaborator() { return collaborator; }
}
