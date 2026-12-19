package dev.sluice.app.tools;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.nio.charset.StandardCharsets;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextPane;
import javax.swing.JToolBar;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;

public final class ComparerPanel extends JPanel {
    private static final Font MONO = new Font(Font.MONOSPACED, Font.PLAIN, 13);
    private static final Color ACCENT = new Color(0xFF, 0x66, 0x33);
    private static final Color DEL_COLOR = new Color(0xFF, 0x52, 0x52);
    private static final Color ADD_COLOR = new Color(0x66, 0xBB, 0x6A);

    private final JTextArea leftRaw = new JTextArea();
    private final JTextArea rightRaw = new JTextArea();
    private final JTextArea leftHex = new JTextArea();
    private final JTextArea rightHex = new JTextArea();
    private final JTextPane diff = new JTextPane();
    private final JLabel summaryLabel = new JLabel("No comparison performed");

    public ComparerPanel() {
        setLayout(new BorderLayout());

        // Toolbar
        JToolBar toolbar = new JToolBar();
        toolbar.setFloatable(false);
        toolbar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(0x3A, 0x3A, 0x3D)),
                BorderFactory.createEmptyBorder(4, 8, 4, 8)));

        JButton words = new JButton("Compare (Words)");
        words.setBackground(ACCENT);
        words.setForeground(Color.WHITE);
        words.setFocusPainted(false);
        words.setFont(words.getFont().deriveFont(Font.BOLD, 12f));

        JButton bytes = new JButton("Compare (Bytes)");
        bytes.setBackground(ACCENT);
        bytes.setForeground(Color.WHITE);
        bytes.setFocusPainted(false);
        bytes.setFont(bytes.getFont().deriveFont(Font.BOLD, 12f));

        words.addActionListener(e -> compareWords());
        bytes.addActionListener(e -> compareBytes());
        toolbar.add(words);
        toolbar.addSeparator(new Dimension(8, 0));
        toolbar.add(bytes);
        toolbar.addSeparator(new Dimension(16, 0));
        summaryLabel.setFont(summaryLabel.getFont().deriveFont(12f));
        summaryLabel.setForeground(new Color(0xAA, 0xAA, 0xAA));
        toolbar.add(summaryLabel);
        add(toolbar, BorderLayout.NORTH);

        // Input panels
        JPanel leftPanel = buildInputSection("Item 1", leftRaw, leftHex);
        JPanel rightPanel = buildInputSection("Item 2", rightRaw, rightHex);
        JSplitPane inputs = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftPanel, rightPanel);
        inputs.setResizeWeight(0.5);
        inputs.setDividerLocation(450);

        // Diff output
        JPanel diffPanel = new JPanel(new BorderLayout());
        JLabel diffHeader = new JLabel("  Comparison Result");
        diffHeader.setFont(diffHeader.getFont().deriveFont(Font.BOLD, 13f));
        diffHeader.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 1, 0, new Color(0x3A, 0x3A, 0x3D)),
                BorderFactory.createEmptyBorder(4, 6, 4, 6)));
        diffPanel.add(diffHeader, BorderLayout.NORTH);
        diff.setFont(MONO);
        diff.setEditable(false);
        diffPanel.add(new JScrollPane(diff), BorderLayout.CENTER);

        JSplitPane main = new JSplitPane(JSplitPane.VERTICAL_SPLIT, inputs, diffPanel);
        main.setResizeWeight(0.6);
        main.setDividerLocation(300);
        add(main, BorderLayout.CENTER);
    }

    private JPanel buildInputSection(String title, JTextArea raw, JTextArea hex) {
        JPanel panel = new JPanel(new BorderLayout());
        JLabel header = new JLabel("  " + title);
        header.setFont(header.getFont().deriveFont(Font.BOLD, 13f));
        header.setPreferredSize(new Dimension(0, 26));
        panel.add(header, BorderLayout.NORTH);

        raw.setFont(MONO);
        raw.setLineWrap(true);
        raw.setWrapStyleWord(true);
        hex.setFont(MONO);
        hex.setEditable(false);

        JTabbedPane tabs = new JTabbedPane(JTabbedPane.TOP);
        tabs.setFont(tabs.getFont().deriveFont(12f));
        tabs.addTab("Raw", new JScrollPane(raw));
        tabs.addTab("Hex", new JScrollPane(hex));
        panel.add(tabs, BorderLayout.CENTER);

        raw.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override public void insertUpdate(javax.swing.event.DocumentEvent e) { syncHex(raw, hex); }
            @Override public void removeUpdate(javax.swing.event.DocumentEvent e) { syncHex(raw, hex); }
            @Override public void changedUpdate(javax.swing.event.DocumentEvent e) { syncHex(raw, hex); }
        });

        return panel;
    }

    private void syncHex(JTextArea raw, JTextArea hex) {
        byte[] data = raw.getText().getBytes(StandardCharsets.UTF_8);
        hex.setText(toHexDump(data));
    }

    public void setItems(String a, String b) {
        leftRaw.setText(a);
        rightRaw.setText(b);
    }

    private void compareWords() {
        String[] lLines = leftRaw.getText().split("\n", -1);
        String[] rLines = rightRaw.getText().split("\n", -1);
        int max = Math.max(lLines.length, rLines.length);
        StyledDocument doc = diff.getStyledDocument();
        try { doc.remove(0, doc.getLength()); } catch (BadLocationException ignored) {}

        SimpleAttributeSet normal = new SimpleAttributeSet();
        StyleConstants.setFontFamily(normal, Font.MONOSPACED);
        StyleConstants.setFontSize(normal, 13);

        SimpleAttributeSet deleted = new SimpleAttributeSet(normal);
        StyleConstants.setForeground(deleted, DEL_COLOR);

        SimpleAttributeSet added = new SimpleAttributeSet(normal);
        StyleConstants.setForeground(added, ADD_COLOR);

        int diffs = 0;
        try {
            for (int i = 0; i < max; i++) {
                String l = i < lLines.length ? lLines[i] : "";
                String r = i < rLines.length ? rLines[i] : "";
                if (l.equals(r)) {
                    doc.insertString(doc.getLength(), "  " + l + "\n", normal);
                } else {
                    doc.insertString(doc.getLength(), "- " + l + "\n", deleted);
                    doc.insertString(doc.getLength(), "+ " + r + "\n", added);
                    diffs++;
                }
            }
        } catch (BadLocationException ignored) {}
        summaryLabel.setText(diffs + " difference" + (diffs != 1 ? "s" : "") + " found (word comparison)");
    }

    private void compareBytes() {
        byte[] lb = leftRaw.getText().getBytes(StandardCharsets.UTF_8);
        byte[] rb = rightRaw.getText().getBytes(StandardCharsets.UTF_8);
        StyledDocument doc = diff.getStyledDocument();
        try { doc.remove(0, doc.getLength()); } catch (BadLocationException ignored) {}

        SimpleAttributeSet normal = new SimpleAttributeSet();
        StyleConstants.setFontFamily(normal, Font.MONOSPACED);
        StyleConstants.setFontSize(normal, 13);

        SimpleAttributeSet highlight = new SimpleAttributeSet(normal);
        StyleConstants.setForeground(highlight, ACCENT);

        int diffs = 0;
        int max = Math.max(lb.length, rb.length);
        try {
            doc.insertString(doc.getLength(),
                    "Left: " + lb.length + " bytes, Right: " + rb.length + " bytes\n\n", normal);
            for (int i = 0; i < max; i++) {
                int a = i < lb.length ? (lb[i] & 0xFF) : -1;
                int b = i < rb.length ? (rb[i] & 0xFF) : -1;
                if (a != b) {
                    doc.insertString(doc.getLength(), String.format("Offset %04x: %s vs %s\n", i,
                            a >= 0 ? String.format("%02x", a) : "--",
                            b >= 0 ? String.format("%02x", b) : "--"), highlight);
                    diffs++;
                }
            }
        } catch (BadLocationException ignored) {}
        summaryLabel.setText(diffs + " byte difference" + (diffs != 1 ? "s" : "") + " found");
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
}
