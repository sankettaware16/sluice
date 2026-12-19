package dev.sluice.app.tools;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JToolBar;

public final class ComparerPanel extends JPanel {
    private final JTextArea left = new JTextArea();
    private final JTextArea right = new JTextArea();
    private final JTextArea diff = new JTextArea();

    public ComparerPanel() {
        setLayout(new BorderLayout());
        Font mono = new Font(Font.MONOSPACED, Font.PLAIN, 12);
        left.setFont(mono);
        right.setFont(mono);
        diff.setFont(mono);
        diff.setEditable(false);

        JToolBar toolbar = new JToolBar();
        toolbar.setFloatable(false);
        JButton words = new JButton("Compare (Words)");
        JButton bytes = new JButton("Compare (Bytes)");
        words.addActionListener(e -> compareWords());
        bytes.addActionListener(e -> compareBytes());
        toolbar.add(words);
        toolbar.add(bytes);
        add(toolbar, BorderLayout.NORTH);

        JSplitPane inputs = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                new JScrollPane(left), new JScrollPane(right));
        inputs.setDividerLocation(400);

        JSplitPane main = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                inputs, new JScrollPane(diff));
        main.setDividerLocation(300);
        add(main, BorderLayout.CENTER);
    }

    public void setItems(String a, String b) {
        left.setText(a);
        right.setText(b);
    }

    private void compareWords() {
        String[] lLines = left.getText().split("\n", -1);
        String[] rLines = right.getText().split("\n", -1);
        int max = Math.max(lLines.length, rLines.length);
        StringBuilder sb = new StringBuilder();
        int diffs = 0;
        for (int i = 0; i < max; i++) {
            String l = i < lLines.length ? lLines[i] : "";
            String r = i < rLines.length ? rLines[i] : "";
            if (l.equals(r)) {
                sb.append("  ").append(l).append("\n");
            } else {
                sb.append("- ").append(l).append("\n");
                sb.append("+ ").append(r).append("\n");
                diffs++;
            }
        }
        sb.insert(0, "Differences: " + diffs + " lines\n\n");
        diff.setText(sb.toString());
    }

    private void compareBytes() {
        byte[] lb = left.getText().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] rb = right.getText().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        StringBuilder sb = new StringBuilder();
        int diffs = 0;
        int max = Math.max(lb.length, rb.length);
        for (int i = 0; i < max; i++) {
            int a = i < lb.length ? (lb[i] & 0xFF) : -1;
            int b = i < rb.length ? (rb[i] & 0xFF) : -1;
            if (a != b) {
                sb.append(String.format("Offset %04x: %s vs %s\n", i,
                        a >= 0 ? String.format("%02x", a) : "--",
                        b >= 0 ? String.format("%02x", b) : "--"));
                diffs++;
            }
        }
        sb.insert(0, "Byte differences: " + diffs + ", Left: " + lb.length + " bytes, Right: " + rb.length + " bytes\n\n");
        diff.setText(sb.toString());
    }
}
