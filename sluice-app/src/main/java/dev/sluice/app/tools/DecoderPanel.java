package dev.sluice.app.tools;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

public final class DecoderPanel extends JPanel {
    private static final Font MONO = new Font(Font.MONOSPACED, Font.PLAIN, 13);
    private static final Color ACCENT = new Color(0xFF, 0x66, 0x33);

    private final JTextArea inputRaw = new JTextArea();
    private final JTextArea outputRaw = new JTextArea();
    private final JTextArea inputHex = new JTextArea();
    private final JTextArea outputHex = new JTextArea();
    private final JTextField inputSearch = new JTextField();
    private final JTextField outputSearch = new JTextField();
    private final JLabel inputHighlights = new JLabel("0 highlights");
    private final JLabel outputHighlights = new JLabel("0 highlights");

    private final DefaultListModel<String> stepsModel = new DefaultListModel<>();
    private final JList<String> stepsList = new JList<>(stepsModel);
    private final List<String> stepOps = new ArrayList<>();

    public DecoderPanel() {
        setLayout(new BorderLayout());

        JPanel editorStack = buildEditorStack();
        JPanel recipePanel = buildRecipePanel();

        JSplitPane mainSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, editorStack, recipePanel);
        mainSplit.setResizeWeight(0.75);
        mainSplit.setDividerLocation(700);
        add(mainSplit, BorderLayout.CENTER);

        inputRaw.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { applyPipeline(); }
            @Override public void removeUpdate(DocumentEvent e) { applyPipeline(); }
            @Override public void changedUpdate(DocumentEvent e) { applyPipeline(); }
        });
    }

    private JPanel buildEditorStack() {
        JPanel stack = new JPanel(new BorderLayout());

        JPanel inputPanel = buildEditorSection("Input", inputRaw, inputHex, inputSearch, inputHighlights, true);
        JPanel outputPanel = buildEditorSection("Output", outputRaw, outputHex, outputSearch, outputHighlights, false);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, inputPanel, outputPanel);
        split.setResizeWeight(0.5);
        split.setDividerLocation(280);
        stack.add(split, BorderLayout.CENTER);
        return stack;
    }

    private JPanel buildEditorSection(String title, JTextArea rawArea, JTextArea hexArea,
                                       JTextField searchField, JLabel highlightLabel, boolean editable) {
        JPanel panel = new JPanel(new BorderLayout());

        // Header with title
        JPanel header = new JPanel(new BorderLayout());
        JLabel titleLabel = new JLabel("  " + title);
        titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD, 12f));
        titleLabel.setPreferredSize(new Dimension(0, 24));
        header.add(titleLabel, BorderLayout.CENTER);

        // Tabs: Pretty | Raw | Hex
        JTabbedPane viewTabs = new JTabbedPane(JTabbedPane.TOP);
        viewTabs.setFont(viewTabs.getFont().deriveFont(12f));

        rawArea.setFont(MONO);
        rawArea.setEditable(editable);
        rawArea.setLineWrap(true);
        rawArea.setWrapStyleWord(true);

        JTextArea prettyArea = new JTextArea();
        prettyArea.setFont(MONO);
        prettyArea.setEditable(editable);
        prettyArea.setLineWrap(true);
        prettyArea.setWrapStyleWord(true);

        hexArea.setFont(MONO);
        hexArea.setEditable(false);

        JScrollPane prettyScroll = new JScrollPane(prettyArea);
        JScrollPane rawScroll = new JScrollPane(rawArea);
        JScrollPane hexScroll = new JScrollPane(hexArea);

        viewTabs.addTab("Pretty", prettyScroll);
        viewTabs.addTab("Raw", rawScroll);
        viewTabs.addTab("Hex", hexScroll);
        viewTabs.setSelectedIndex(1); // Default to Raw

        // Sync pretty and raw with guard to prevent infinite loop
        if (editable) {
            final boolean[] syncing = {false};
            rawArea.getDocument().addDocumentListener(new DocumentListener() {
                @Override public void insertUpdate(DocumentEvent e) { doSync(); }
                @Override public void removeUpdate(DocumentEvent e) { doSync(); }
                @Override public void changedUpdate(DocumentEvent e) { doSync(); }
                private void doSync() {
                    if (syncing[0]) return;
                    syncing[0] = true;
                    try { syncToOthers(rawArea, prettyArea, hexArea); } finally { syncing[0] = false; }
                }
            });
            prettyArea.getDocument().addDocumentListener(new DocumentListener() {
                @Override public void insertUpdate(DocumentEvent e) { sync(); }
                @Override public void removeUpdate(DocumentEvent e) { sync(); }
                @Override public void changedUpdate(DocumentEvent e) { sync(); }
                private void sync() {
                    if (syncing[0]) return;
                    syncing[0] = true;
                    SwingUtilities.invokeLater(() -> {
                        try {
                            if (viewTabs.getSelectedIndex() == 0) {
                                rawArea.setText(prettyArea.getText());
                            }
                        } finally { syncing[0] = false; }
                    });
                }
            });
        }

        // Search bar at bottom
        JPanel searchBar = new JPanel(new BorderLayout(4, 0));
        searchBar.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));
        searchBar.setPreferredSize(new Dimension(0, 26));

        JPanel searchLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        searchLeft.setOpaque(false);
        searchField.setColumns(20);
        searchField.putClientProperty("JTextField.placeholderText", "Search");
        searchLeft.add(searchField);
        highlightLabel.setFont(highlightLabel.getFont().deriveFont(11f));
        highlightLabel.setForeground(new Color(140, 140, 140));
        searchLeft.add(highlightLabel);

        searchBar.add(searchLeft, BorderLayout.CENTER);

        panel.add(header, BorderLayout.NORTH);
        panel.add(viewTabs, BorderLayout.CENTER);
        panel.add(searchBar, BorderLayout.SOUTH);

        return panel;
    }

    private void syncToOthers(JTextArea raw, JTextArea pretty, JTextArea hex) {
        SwingUtilities.invokeLater(() -> {
            String text = raw.getText();
            if (!pretty.getText().equals(text)) {
                pretty.setText(prettyFormat(text));
            }
            hex.setText(toHexDump(text.getBytes(StandardCharsets.UTF_8)));
        });
    }

    private JPanel buildRecipePanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 1, 0, 0, new Color(0x55, 0x55, 0x58)),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)));
        panel.setPreferredSize(new Dimension(220, 0));

        // Title
        JLabel recipeTitle = new JLabel("Recipe");
        recipeTitle.setFont(recipeTitle.getFont().deriveFont(Font.BOLD, 14f));

        // Buttons
        JButton addStep = new JButton("+ Add step");
        addStep.setBackground(ACCENT);
        addStep.setForeground(Color.WHITE);
        addStep.setFocusPainted(false);
        addStep.setFont(addStep.getFont().deriveFont(Font.BOLD, 12f));
        addStep.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        addStep.setAlignmentX(Component.LEFT_ALIGNMENT);
        addStep.addActionListener(e -> showAddStepMenu(addStep));

        JButton smartDecode = new JButton("Smart decode");
        smartDecode.setBackground(ACCENT);
        smartDecode.setForeground(Color.WHITE);
        smartDecode.setFocusPainted(false);
        smartDecode.setFont(smartDecode.getFont().deriveFont(Font.BOLD, 12f));
        smartDecode.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        smartDecode.setAlignmentX(Component.LEFT_ALIGNMENT);
        smartDecode.addActionListener(e -> autoDecodeChain());

        // Steps list
        stepsList.setFont(stepsList.getFont().deriveFont(12f));
        stepsList.setCellRenderer(new StepCellRenderer());
        JScrollPane stepsScroll = new JScrollPane(stepsList);
        stepsScroll.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPopupMenu stepsPopup = new JPopupMenu();
        JMenuItem removeItem = new JMenuItem("Remove step");
        removeItem.addActionListener(e -> {
            int idx = stepsList.getSelectedIndex();
            if (idx >= 0) {
                stepsModel.remove(idx);
                stepOps.remove(idx);
                applyPipeline();
            }
        });
        JMenuItem clearAll = new JMenuItem("Clear all steps");
        clearAll.addActionListener(e -> {
            stepsModel.clear();
            stepOps.clear();
            applyPipeline();
        });
        stepsPopup.add(removeItem);
        stepsPopup.add(clearAll);
        stepsList.setComponentPopupMenu(stepsPopup);

        // Placeholder when empty
        JLabel noSteps = new JLabel("No steps");
        noSteps.setForeground(new Color(120, 120, 120));
        noSteps.setFont(noSteps.getFont().deriveFont(Font.ITALIC, 12f));
        noSteps.setAlignmentX(Component.LEFT_ALIGNMENT);

        // Apply from library button
        JButton applyLibrary = new JButton("Apply from library");
        applyLibrary.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
        applyLibrary.setAlignmentX(Component.LEFT_ALIGNMENT);
        applyLibrary.addActionListener(e -> showLibraryMenu(applyLibrary));

        // Layout
        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        top.setOpaque(false);
        recipeTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        top.add(recipeTitle);
        top.add(Box.createVerticalStrut(10));
        top.add(addStep);
        top.add(Box.createVerticalStrut(6));
        top.add(smartDecode);
        top.add(Box.createVerticalStrut(10));

        panel.add(top, BorderLayout.NORTH);
        panel.add(stepsScroll, BorderLayout.CENTER);

        JPanel bottom = new JPanel();
        bottom.setLayout(new BoxLayout(bottom, BoxLayout.Y_AXIS));
        bottom.setOpaque(false);
        bottom.add(Box.createVerticalStrut(8));
        bottom.add(applyLibrary);
        panel.add(bottom, BorderLayout.SOUTH);

        return panel;
    }

    private void showAddStepMenu(Component anchor) {
        JPopupMenu menu = new JPopupMenu();

        JMenu decode = new JMenu("Decode as...");
        addStepItem(decode, "Base64 Decode", "Base64 Decode");
        addStepItem(decode, "URL Decode", "URL Decode");
        addStepItem(decode, "HTML Decode", "HTML Decode");
        addStepItem(decode, "Hex Decode", "Hex Decode");
        menu.add(decode);

        JMenu encode = new JMenu("Encode as...");
        addStepItem(encode, "Base64 Encode", "Base64 Encode");
        addStepItem(encode, "URL Encode", "URL Encode");
        addStepItem(encode, "HTML Encode", "HTML Encode");
        addStepItem(encode, "Hex Encode", "Hex Encode");
        menu.add(encode);

        JMenu hashMenu = new JMenu("Hash");
        addStepItem(hashMenu, "MD5", "MD5");
        addStepItem(hashMenu, "SHA-1", "SHA-1");
        addStepItem(hashMenu, "SHA-256", "SHA-256");
        addStepItem(hashMenu, "SHA-512", "SHA-512");
        menu.add(hashMenu);

        menu.show(anchor, 0, anchor.getHeight());
    }

    private void addStepItem(JMenu parent, String label, String op) {
        JMenuItem item = new JMenuItem(label);
        item.addActionListener(e -> {
            stepOps.add(op);
            stepsModel.addElement(label);
            applyPipeline();
        });
        parent.add(item);
    }

    private void showLibraryMenu(Component anchor) {
        JPopupMenu menu = new JPopupMenu();

        JMenuItem urlDec = new JMenuItem("URL decode then Base64 decode");
        urlDec.addActionListener(e -> {
            stepOps.add("URL Decode");
            stepsModel.addElement("URL Decode");
            stepOps.add("Base64 Decode");
            stepsModel.addElement("Base64 Decode");
            applyPipeline();
        });
        menu.add(urlDec);

        JMenuItem doubleUrl = new JMenuItem("Double URL decode");
        doubleUrl.addActionListener(e -> {
            stepOps.add("URL Decode");
            stepsModel.addElement("URL Decode");
            stepOps.add("URL Decode");
            stepsModel.addElement("URL Decode");
            applyPipeline();
        });
        menu.add(doubleUrl);

        JMenuItem htmlB64 = new JMenuItem("HTML decode then Base64 decode");
        htmlB64.addActionListener(e -> {
            stepOps.add("HTML Decode");
            stepsModel.addElement("HTML Decode");
            stepOps.add("Base64 Decode");
            stepsModel.addElement("Base64 Decode");
            applyPipeline();
        });
        menu.add(htmlB64);

        menu.show(anchor, 0, anchor.getHeight());
    }

    private void applyPipeline() {
        String current = inputRaw.getText();
        for (String op : stepOps) {
            current = transformSingle(current, op);
        }
        String result = current;
        SwingUtilities.invokeLater(() -> {
            outputRaw.setText(result);
            outputHex.setText(toHexDump(result.getBytes(StandardCharsets.UTF_8)));
        });
    }

    private String transformSingle(String in, String op) {
        try {
            return switch (op) {
                case "Base64 Encode" -> Base64.getEncoder().encodeToString(in.getBytes(StandardCharsets.UTF_8));
                case "Base64 Decode" -> new String(Base64.getDecoder().decode(in.trim()), StandardCharsets.UTF_8);
                case "URL Encode" -> java.net.URLEncoder.encode(in, StandardCharsets.UTF_8);
                case "URL Decode" -> java.net.URLDecoder.decode(in, StandardCharsets.UTF_8);
                case "HTML Encode" -> htmlEncode(in);
                case "HTML Decode" -> htmlDecode(in);
                case "Hex Encode" -> hexEncode(in.getBytes(StandardCharsets.UTF_8));
                case "Hex Decode" -> new String(hexDecode(in.trim()), StandardCharsets.UTF_8);
                case "SHA-256" -> hash(in, "SHA-256");
                case "SHA-1" -> hash(in, "SHA-1");
                case "SHA-512" -> hash(in, "SHA-512");
                case "MD5" -> hash(in, "MD5");
                default -> in;
            };
        } catch (Exception ex) {
            return "Error: " + ex.getMessage();
        }
    }

    private void autoDecodeChain() {
        stepsModel.clear();
        stepOps.clear();

        String current = inputRaw.getText();
        for (int i = 0; i < 10; i++) {
            String decoded = tryDecode(current);
            if (decoded.equals(current)) break;
            String encoding = detectEncoding(current);
            String op = encoding + " Decode";
            stepOps.add(op);
            stepsModel.addElement(encoding + " Decode (auto)");
            current = decoded;
        }
        outputRaw.setText(current);
        outputHex.setText(toHexDump(current.getBytes(StandardCharsets.UTF_8)));
    }

    private static String tryDecode(String s) {
        String trimmed = s.trim();
        if (trimmed.matches("[A-Za-z0-9+/=]+") && trimmed.length() > 3) {
            try { return new String(Base64.getDecoder().decode(trimmed), StandardCharsets.UTF_8); }
            catch (Exception ignored) { }
        }
        if (trimmed.contains("%")) {
            try { return java.net.URLDecoder.decode(trimmed, StandardCharsets.UTF_8); }
            catch (Exception ignored) { }
        }
        if (trimmed.contains("&amp;") || trimmed.contains("&lt;") || trimmed.contains("&gt;")) {
            return htmlDecode(trimmed);
        }
        return s;
    }

    private static String detectEncoding(String s) {
        if (s.trim().matches("[A-Za-z0-9+/=]+")) return "Base64";
        if (s.contains("%")) return "URL";
        if (s.contains("&amp;")) return "HTML";
        return "Unknown";
    }

    private static String prettyFormat(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            try {
                return indentJson(trimmed);
            } catch (Exception ignored) { }
        }
        if (trimmed.startsWith("<")) {
            return trimmed.replaceAll("><", ">\n<");
        }
        return text;
    }

    private static String indentJson(String json) {
        StringBuilder sb = new StringBuilder();
        int indent = 0;
        boolean inString = false;
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '"' && (i == 0 || json.charAt(i - 1) != '\\')) {
                inString = !inString;
                sb.append(c);
            } else if (!inString) {
                switch (c) {
                    case '{', '[' -> { sb.append(c).append('\n'); indent++; addIndent(sb, indent); }
                    case '}', ']' -> { sb.append('\n'); indent--; addIndent(sb, indent); sb.append(c); }
                    case ',' -> { sb.append(c).append('\n'); addIndent(sb, indent); }
                    case ':' -> sb.append(": ");
                    default -> { if (!Character.isWhitespace(c)) sb.append(c); }
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static void addIndent(StringBuilder sb, int level) {
        sb.append("  ".repeat(Math.max(0, level)));
    }

    private static String toHexDump(byte[] data) {
        StringBuilder sb = new StringBuilder();
        for (int offset = 0; offset < data.length; offset += 16) {
            sb.append(String.format("%08x  ", offset));
            int end = Math.min(offset + 16, data.length);
            for (int i = offset; i < offset + 16; i++) {
                if (i < end) sb.append(String.format("%02x ", data[i]));
                else sb.append("   ");
                if (i == offset + 7) sb.append(' ');
            }
            sb.append(" |");
            for (int i = offset; i < end; i++) {
                char ch = (char) (data[i] & 0xFF);
                sb.append(ch >= 32 && ch < 127 ? ch : '.');
            }
            sb.append("|\n");
        }
        return sb.toString();
    }

    private static String htmlEncode(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static String htmlDecode(String s) {
        return s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&#39;", "'");
    }

    private static String hexEncode(byte[] data) {
        StringBuilder sb = new StringBuilder();
        for (byte b : data) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    private static byte[] hexDecode(String hex) {
        hex = hex.replaceAll("\\s+", "");
        byte[] data = new byte[hex.length() / 2];
        for (int i = 0; i < data.length; i++) {
            data[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return data;
    }

    private static String hash(String input, String algo) throws Exception {
        byte[] h = java.security.MessageDigest.getInstance(algo)
                .digest(input.getBytes(StandardCharsets.UTF_8));
        return hexEncode(h);
    }

    private static final class StepCellRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value,
                int index, boolean isSelected, boolean cellHasFocus) {
            Component c = super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            if (!isSelected) {
                String text = value != null ? value.toString() : "";
                if (text.contains("Decode")) setForeground(new Color(0x66, 0xBB, 0x6A));
                else if (text.contains("Encode")) setForeground(new Color(0x64, 0xB5, 0xF6));
                else if (text.contains("MD5") || text.contains("SHA")) setForeground(new Color(0xFF, 0xA7, 0x26));
            }
            setText("  " + (index + 1) + ". " + value);
            return c;
        }
    }
}
