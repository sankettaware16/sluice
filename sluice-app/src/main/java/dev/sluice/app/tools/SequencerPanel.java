package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import dev.sluice.core.msg.HttpHeaders;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.Protocol;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

public final class SequencerPanel extends JPanel {
    private static final Color ACCENT = new Color(0xFF, 0x66, 0x33);

    private final MainWindow main;
    private final JTextArea requestEditor = new JTextArea();
    private final JTextArea results = new JTextArea();
    private final JLabel statusLabel = new JLabel("Ready");
    private volatile boolean running;
    private final List<String> tokens = new ArrayList<>();

    // Manual load results (field so analyseTokens can target it)
    private final JTextArea manualResults = new JTextArea();

    // Live capture controls
    private final DefaultTableModel captureModel;
    private final JTextField headerField = new JTextField("Set-Cookie", 20);
    private final JComboBox<String> cookieCombo = new JComboBox<>();
    private final JComboBox<String> formCombo = new JComboBox<>();
    private final JTextField customLocation = new JTextField(20);

    public SequencerPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout());

        String[] capCols = {"#", "Host", "Request"};
        captureModel = new DefaultTableModel(capCols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Live capture", buildLiveCaptureTab());
        tabs.addTab("Manual load", buildManualLoadTab());
        tabs.addTab("Sequencer settings", buildSettingsTab());
        add(tabs, BorderLayout.CENTER);
    }

    // ==================== Live Capture Tab ====================

    private JPanel buildLiveCaptureTab() {
        JPanel panel = new JPanel(new BorderLayout());

        JPanel topSection = new JPanel();
        topSection.setLayout(new BoxLayout(topSection, BoxLayout.Y_AXIS));
        topSection.setBorder(BorderFactory.createEmptyBorder(12, 16, 8, 16));

        // Section 1: Select live capture request
        JPanel selectSection = new JPanel(new BorderLayout(8, 4));
        selectSection.setBorder(BorderFactory.createEmptyBorder(0, 0, 12, 0));

        JLabel selectTitle = new JLabel("Select live capture request");
        selectTitle.setFont(selectTitle.getFont().deriveFont(Font.BOLD, 14f));

        JLabel selectDesc = new JLabel("<html>Send requests here from other tools to use, configure the other options below, then click \"Start live capture\".</html>");
        selectDesc.setFont(selectDesc.getFont().deriveFont(12f));
        selectDesc.setForeground(new Color(0xAA, 0xAA, 0xAA));

        JPanel selectHeader = new JPanel(new BorderLayout());
        selectHeader.setOpaque(false);
        selectHeader.add(selectTitle, BorderLayout.NORTH);
        selectHeader.add(selectDesc, BorderLayout.SOUTH);

        // Capture request table
        JTable captureTable = new JTable(captureModel);
        captureTable.setRowHeight(22);
        captureTable.getColumnModel().getColumn(0).setPreferredWidth(40);
        captureTable.getColumnModel().getColumn(1).setPreferredWidth(120);
        captureTable.getColumnModel().getColumn(2).setPreferredWidth(300);

        JPanel tableButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        JButton removeBtn = new JButton("Remove");
        removeBtn.addActionListener(e -> {
            int row = captureTable.getSelectedRow();
            if (row >= 0) captureModel.removeRow(row);
        });
        JButton clearBtn = new JButton("Clear");
        clearBtn.addActionListener(e -> captureModel.setRowCount(0));
        tableButtons.add(removeBtn);
        tableButtons.add(clearBtn);

        JPanel tablePanel = new JPanel(new BorderLayout());
        tablePanel.add(tableButtons, BorderLayout.NORTH);
        JScrollPane tableScroll = new JScrollPane(captureTable);
        tableScroll.setPreferredSize(new Dimension(0, 100));
        tablePanel.add(tableScroll, BorderLayout.CENTER);

        selectSection.add(selectHeader, BorderLayout.NORTH);
        selectSection.add(tablePanel, BorderLayout.CENTER);

        JButton startCapture = new JButton("Start live capture");
        startCapture.setBackground(ACCENT);
        startCapture.setForeground(Color.WHITE);
        startCapture.addActionListener(e -> startCapture());
        JPanel startPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 4));
        startPanel.setOpaque(false);
        startPanel.add(startCapture);
        selectSection.add(startPanel, BorderLayout.SOUTH);

        // Section 2: Token location within response
        JPanel tokenSection = new JPanel(new GridBagLayout());
        tokenSection.setBorder(BorderFactory.createEmptyBorder(12, 0, 0, 0));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.anchor = GridBagConstraints.WEST;
        gbc.insets = new Insets(3, 0, 3, 8);

        JLabel tokenTitle = new JLabel("Token location within response");
        tokenTitle.setFont(tokenTitle.getFont().deriveFont(Font.BOLD, 14f));
        gbc.gridx = 0; gbc.gridy = 0; gbc.gridwidth = 3;
        tokenSection.add(tokenTitle, gbc);

        JLabel tokenDesc = new JLabel("Select the location in the response where the token appears.");
        tokenDesc.setFont(tokenDesc.getFont().deriveFont(12f));
        tokenDesc.setForeground(new Color(0xAA, 0xAA, 0xAA));
        gbc.gridy = 1;
        tokenSection.add(tokenDesc, gbc);

        gbc.gridwidth = 1;
        JRadioButton cookieRadio = new JRadioButton("Cookie:");
        JRadioButton formRadio = new JRadioButton("Form field:");
        JRadioButton customRadio = new JRadioButton("Custom location:");
        customRadio.setSelected(true);

        ButtonGroup bg = new ButtonGroup();
        bg.add(cookieRadio);
        bg.add(formRadio);
        bg.add(customRadio);

        gbc.gridy = 2; gbc.gridx = 0;
        tokenSection.add(cookieRadio, gbc);
        gbc.gridx = 1; gbc.gridwidth = 2;
        cookieCombo.setPreferredSize(new Dimension(200, 24));
        tokenSection.add(cookieCombo, gbc);

        gbc.gridy = 3; gbc.gridx = 0; gbc.gridwidth = 1;
        tokenSection.add(formRadio, gbc);
        gbc.gridx = 1; gbc.gridwidth = 2;
        formCombo.setPreferredSize(new Dimension(200, 24));
        tokenSection.add(formCombo, gbc);

        gbc.gridy = 4; gbc.gridx = 0; gbc.gridwidth = 1;
        tokenSection.add(customRadio, gbc);
        gbc.gridx = 1;
        tokenSection.add(customLocation, gbc);
        JButton configureBtn = new JButton("Configure");
        gbc.gridx = 2;
        tokenSection.add(configureBtn, gbc);

        // Add filler
        gbc.gridy = 5; gbc.gridx = 0; gbc.weighty = 1; gbc.fill = GridBagConstraints.BOTH;
        tokenSection.add(Box.createVerticalGlue(), gbc);

        topSection.add(selectSection);
        topSection.add(tokenSection);

        // Bottom: results area
        results.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        results.setEditable(false);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                new JScrollPane(topSection), new JScrollPane(results));
        split.setDividerLocation(360);
        split.setResizeWeight(0.5);
        panel.add(split, BorderLayout.CENTER);

        // Status bar
        JPanel statusBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        statusBar.add(statusLabel);
        panel.add(statusBar, BorderLayout.SOUTH);

        return panel;
    }

    // ==================== Manual Load Tab ====================

    private JPanel buildManualLoadTab() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));

        JLabel title = new JLabel("Manual load");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 14f));
        title.setAlignmentX(0);
        top.add(title);
        top.add(Box.createVerticalStrut(6));

        JLabel desc = new JLabel("<html>Paste or load token samples to analyze their randomness without performing live capture. "
                + "Enter one token per line in the text area below.</html>");
        desc.setFont(desc.getFont().deriveFont(12f));
        desc.setForeground(new Color(0xAA, 0xAA, 0xAA));
        desc.setAlignmentX(0);
        top.add(desc);
        top.add(Box.createVerticalStrut(12));

        JPanel buttonBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        buttonBar.setOpaque(false);
        buttonBar.setAlignmentX(0);
        JButton loadFile = new JButton("Load from file...");
        JButton analyseBtn = new JButton("Analyse");
        analyseBtn.setBackground(ACCENT);
        analyseBtn.setForeground(Color.WHITE);
        JButton clearBtn = new JButton("Clear");

        JTextArea manualInput = new JTextArea();
        manualInput.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        manualInput.setRows(10);

        analyseBtn.addActionListener(e -> {
            tokens.clear();
            String text = manualInput.getText();
            for (String line : text.split("\n")) {
                String t = line.trim();
                if (!t.isEmpty()) tokens.add(t);
            }
            analyseTokens(manualResults);
        });
        clearBtn.addActionListener(e -> manualInput.setText(""));
        loadFile.addActionListener(e -> {
            var fc = new javax.swing.JFileChooser();
            if (fc.showOpenDialog(this) == javax.swing.JFileChooser.APPROVE_OPTION) {
                try {
                    String content = java.nio.file.Files.readString(fc.getSelectedFile().toPath());
                    manualInput.setText(content);
                } catch (Exception ex) {
                    manualInput.setText("Error: " + ex.getMessage());
                }
            }
        });

        buttonBar.add(loadFile);
        buttonBar.add(analyseBtn);
        buttonBar.add(clearBtn);
        top.add(buttonBar);
        top.add(Box.createVerticalStrut(8));

        panel.add(top, BorderLayout.NORTH);

        manualResults.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        manualResults.setEditable(false);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                new JScrollPane(manualInput), new JScrollPane(manualResults));
        split.setDividerLocation(200);
        panel.add(split, BorderLayout.CENTER);

        return panel;
    }

    // ==================== Settings Tab ====================

    private JPanel buildSettingsTab() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JPanel content = new JPanel();
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));

        JLabel title = new JLabel("Token analysis settings");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 14f));
        title.setAlignmentX(0);
        content.add(title);
        content.add(Box.createVerticalStrut(16));

        // Token handling
        JLabel handlingLabel = new JLabel("Token handling");
        handlingLabel.setFont(handlingLabel.getFont().deriveFont(Font.BOLD, 12f));
        handlingLabel.setAlignmentX(0);
        content.add(handlingLabel);
        content.add(Box.createVerticalStrut(6));

        JCheckBox padTokens = new JCheckBox("Pad short tokens (treat as fixed length)", true);
        padTokens.setAlignmentX(0);
        content.add(padTokens);

        JPanel tokenLenPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        tokenLenPanel.setOpaque(false);
        tokenLenPanel.setAlignmentX(0);
        tokenLenPanel.add(new JLabel("Minimum token length:"));
        tokenLenPanel.add(new JSpinner(new SpinnerNumberModel(1, 1, 999, 1)));
        content.add(tokenLenPanel);
        content.add(Box.createVerticalStrut(16));

        // Analysis options
        JLabel analysisLabel = new JLabel("Analysis options");
        analysisLabel.setFont(analysisLabel.getFont().deriveFont(Font.BOLD, 12f));
        analysisLabel.setAlignmentX(0);
        content.add(analysisLabel);
        content.add(Box.createVerticalStrut(6));

        JCheckBox charLevel = new JCheckBox("Character-level analysis", true);
        charLevel.setAlignmentX(0);
        content.add(charLevel);
        JCheckBox bitLevel = new JCheckBox("Bit-level analysis", true);
        bitLevel.setAlignmentX(0);
        content.add(bitLevel);
        JCheckBox fips = new JCheckBox("FIPS 140-2 tests", true);
        fips.setAlignmentX(0);
        content.add(fips);
        content.add(Box.createVerticalStrut(16));

        // Live capture options
        JLabel captureLabel = new JLabel("Live capture options");
        captureLabel.setFont(captureLabel.getFont().deriveFont(Font.BOLD, 12f));
        captureLabel.setAlignmentX(0);
        content.add(captureLabel);
        content.add(Box.createVerticalStrut(6));

        JPanel numTokens = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        numTokens.setOpaque(false);
        numTokens.setAlignmentX(0);
        numTokens.add(new JLabel("Number of tokens to capture:"));
        numTokens.add(new JSpinner(new SpinnerNumberModel(100, 10, 10000, 10)));
        content.add(numTokens);

        JPanel threadPool = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        threadPool.setOpaque(false);
        threadPool.setAlignmentX(0);
        threadPool.add(new JLabel("Threads:"));
        threadPool.add(new JSpinner(new SpinnerNumberModel(1, 1, 20, 1)));
        content.add(threadPool);

        JCheckBox throttle = new JCheckBox("Throttle between requests (ms):", false);
        throttle.setAlignmentX(0);
        content.add(throttle);

        content.add(Box.createVerticalGlue());

        panel.add(new JScrollPane(content), BorderLayout.CENTER);
        return panel;
    }

    // ==================== Capture Logic ====================

    private void startCapture() {
        if (running) return;
        tokens.clear();
        running = true;
        new Thread(() -> {
            var loop = new io.netty.channel.nio.NioEventLoopGroup(1);
            try {
                for (int i = 0; i < 100 && running; i++) {
                    HttpRequest req = parseSimpleRequest(requestEditor.getText().isEmpty()
                            ? "GET / HTTP/1.1\nHost: example.com\n\n" : requestEditor.getText());
                    if (req == null) break;
                    var host = req.headers().first("Host").orElse("localhost");
                    var t = dev.sluice.core.msg.Target.parse(req.target(), host, false);
                    var result = main.proxy().sendDirect(loop.next(), t.host(), t.port(),
                            t.scheme().equals("https"), req).get();
                    result.response().headers().first("Set-Cookie").ifPresent(tokens::add);
                    int n = tokens.size();
                    SwingUtilities.invokeLater(() -> statusLabel.setText("Captured: " + n + " tokens"));
                }
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> statusLabel.setText("Error: " + ex.getMessage()));
            } finally {
                loop.shutdownGracefully();
                running = false;
                SwingUtilities.invokeLater(() -> analyseTokens(results));
            }
        }).start();
    }

    private void analyseTokens(JTextArea target) {
        if (tokens.isEmpty()) { target.setText("No tokens captured."); return; }
        StringBuilder sb = new StringBuilder();
        sb.append("═══════════════════════════════════════════════════\n");
        sb.append("         SLUICE TOKEN ANALYSIS REPORT\n");
        sb.append("═══════════════════════════════════════════════════\n\n");
        sb.append("Token count: ").append(tokens.size()).append("\n");
        sb.append("Unique tokens: ").append(tokens.stream().distinct().count()).append("\n");
        int avgLen = (int) tokens.stream().mapToInt(String::length).average().orElse(0);
        sb.append("Average length: ").append(avgLen).append(" characters\n\n");

        int maxLen = tokens.stream().mapToInt(String::length).max().orElse(0);
        double totalEntropy = 0;
        int positions = Math.min(maxLen, 64);
        for (int pos = 0; pos < positions; pos++) {
            int[] freq = new int[256];
            int count = 0;
            for (String tok : tokens) {
                if (pos < tok.length()) { freq[tok.charAt(pos) & 0xFF]++; count++; }
            }
            if (count == 0) continue;
            double entropy = 0;
            for (int f : freq) {
                if (f > 0) {
                    double p = (double) f / count;
                    entropy -= p * (Math.log(p) / Math.log(2));
                }
            }
            totalEntropy += entropy;
        }

        sb.append("╔═══════════════════════════════════════════════╗\n");
        sb.append(String.format("║  OVERALL ENTROPY: %.1f bits", totalEntropy));
        int pad = 47 - String.format("  OVERALL ENTROPY: %.1f bits", totalEntropy).length() - 1;
        sb.append(" ".repeat(Math.max(0, pad))).append("║\n");
        String reliability;
        if (totalEntropy >= 128) reliability = "EXCELLENT";
        else if (totalEntropy >= 64) reliability = "GOOD";
        else if (totalEntropy >= 32) reliability = "FAIR";
        else reliability = "POOR";
        String relLine = "  Reliability: " + reliability;
        int relPad = 47 - relLine.length() - 1;
        sb.append("║").append(relLine).append(" ".repeat(Math.max(0, relPad))).append("║\n");
        sb.append("╚═══════════════════════════════════════════════╝\n\n");

        // FIPS 140-2 tests
        sb.append("───────── FIPS 140-2 Randomness Tests ─────────\n\n");
        byte[] bitStream = buildBitStream();
        int n = bitStream.length;

        int ones = 0;
        for (byte b : bitStream) if (b == 1) ones++;
        int zeros = n - ones;
        double monobitStat = n > 0 ? Math.abs(ones - zeros) / Math.sqrt(n) : 0;
        boolean monobitPass = monobitStat < 1.96;
        sb.append(String.format("  Monobit test:        %s  (1s=%d, 0s=%d, z=%.3f)\n",
                monobitPass ? "PASS" : "FAIL", ones, zeros, monobitStat));

        int runs = 1;
        for (int i = 1; i < n; i++) if (bitStream[i] != bitStream[i - 1]) runs++;
        boolean runsPass;
        double runsStat = 0;
        if (ones == 0 || zeros == 0 || n <= 1) {
            runsPass = false;
        } else {
            double expectedRuns = (2.0 * ones * zeros) / n + 1;
            double runsVariance = (2.0 * ones * zeros * (2.0 * ones * zeros - n)) / ((double) n * n * (n - 1));
            runsStat = runsVariance > 0 ? (runs - expectedRuns) / Math.sqrt(runsVariance) : 0;
            runsPass = Math.abs(runsStat) < 1.96;
        }
        sb.append(String.format("  Runs test:           %s  (runs=%d, z=%.3f)\n",
                runsPass ? "PASS" : "FAIL", runs, runsStat));

        int maxRun = 0, currentRun = 1;
        for (int i = 1; i < n; i++) {
            if (bitStream[i] == bitStream[i - 1]) { currentRun++; }
            else { maxRun = Math.max(maxRun, currentRun); currentRun = 1; }
        }
        maxRun = Math.max(maxRun, currentRun);
        boolean longRunPass = maxRun <= 26;
        sb.append(String.format("  Long runs test:      %s  (longest=%d, limit=26)\n",
                longRunPass ? "PASS" : "FAIL", maxRun));

        int shift = 1;
        int matches = 0;
        for (int i = 0; i < n - shift; i++) if (bitStream[i] == bitStream[i + shift]) matches++;
        double autoCorr = n > shift ? (double) matches / (n - shift) : 0.5;
        double autoCorrDev = Math.abs(autoCorr - 0.5) * Math.sqrt(n - shift);
        boolean autoPass = autoCorrDev < 1.96;
        sb.append(String.format("  Autocorrelation:     %s  (corr=%.4f, z=%.3f)\n",
                autoPass ? "PASS" : "FAIL", autoCorr, autoCorrDev));

        int passed = (monobitPass ? 1 : 0) + (runsPass ? 1 : 0) + (longRunPass ? 1 : 0) + (autoPass ? 1 : 0);
        sb.append(String.format("\n  Result: %d/4 core tests passed\n\n", passed));

        // Character-level analysis
        sb.append("───────── Character-Level Analysis ─────────\n\n");
        sb.append(String.format("  %-6s  %-8s  %-10s  %s\n", "Pos", "Entropy", "Unique", "Reliability"));
        sb.append("  " + "-".repeat(44) + "\n");
        for (int pos = 0; pos < positions; pos++) {
            int[] freq = new int[256];
            int count = 0;
            for (String tok : tokens) {
                if (pos < tok.length()) { freq[tok.charAt(pos) & 0xFF]++; count++; }
            }
            if (count == 0) continue;
            double entropy = 0;
            for (int f : freq) {
                if (f > 0) {
                    double p = (double) f / count;
                    entropy -= p * (Math.log(p) / Math.log(2));
                }
            }
            long unique = java.util.Arrays.stream(freq).filter(f -> f > 0).count();
            String charReliability;
            if (entropy >= 6) charReliability = "Excellent";
            else if (entropy >= 4) charReliability = "Good";
            else if (entropy >= 2) charReliability = "Fair";
            else charReliability = "Poor";
            sb.append(String.format("  %-6d  %-8.2f  %-10d  %s\n", pos, entropy, unique, charReliability));
        }

        sb.append("\n───────── Sample Tokens ─────────\n\n");
        tokens.stream().limit(20).forEach(t -> sb.append("  ").append(t).append("\n"));
        target.setText(sb.toString());
        target.setCaretPosition(0);
    }

    private byte[] buildBitStream() {
        StringBuilder bits = new StringBuilder();
        for (String tok : tokens) {
            for (char c : tok.toCharArray()) {
                for (int i = 7; i >= 0; i--) {
                    bits.append((c >> i) & 1);
                }
            }
        }
        byte[] result = new byte[bits.length()];
        for (int i = 0; i < bits.length(); i++) {
            result[i] = (byte) (bits.charAt(i) - '0');
        }
        return result;
    }

    private static HttpRequest parseSimpleRequest(String raw) {
        String[] lines = raw.split("\n");
        if (lines.length == 0) return null;
        String[] parts = lines[0].split("\\s+", 3);
        if (parts.length < 2) return null;
        List<HttpHeaders.Header> headers = new ArrayList<>();
        int i = 1;
        for (; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) break;
            int colon = line.indexOf(':');
            if (colon > 0) headers.add(new HttpHeaders.Header(line.substring(0, colon).trim(), line.substring(colon + 1).trim()));
        }
        return new HttpRequest(parts[0], parts[1], Protocol.HTTP_1_1, new HttpHeaders(headers), new byte[0], false);
    }
}
