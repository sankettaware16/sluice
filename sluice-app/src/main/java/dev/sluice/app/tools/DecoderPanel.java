package dev.sluice.app.tools;

import java.awt.BorderLayout;
import java.awt.Font;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JToolBar;

public final class DecoderPanel extends JPanel {
    private final JTextArea input = new JTextArea();
    private final JTextArea output = new JTextArea();

    public DecoderPanel() {
        setLayout(new BorderLayout());
        input.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        output.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        output.setEditable(false);

        String[] ops = {"Base64 Encode", "Base64 Decode", "URL Encode", "URL Decode",
                "HTML Encode", "HTML Decode", "Hex Encode", "Hex Decode",
                "SHA-256", "SHA-1", "MD5"};
        JComboBox<String> opBox = new JComboBox<>(ops);
        JButton apply = new JButton("Apply");
        JButton smartDecode = new JButton("Smart Decode");

        JToolBar toolbar = new JToolBar();
        toolbar.setFloatable(false);
        toolbar.add(opBox);
        toolbar.add(apply);
        toolbar.addSeparator();
        toolbar.add(smartDecode);
        add(toolbar, BorderLayout.NORTH);

        apply.addActionListener(e -> transform((String) opBox.getSelectedItem()));
        smartDecode.addActionListener(e -> autoDecodeChain());

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                new JScrollPane(input), new JScrollPane(output));
        split.setDividerLocation(200);
        add(split, BorderLayout.CENTER);
    }

    private void transform(String op) {
        String in = input.getText();
        try {
            String result = switch (op) {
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
                case "MD5" -> hash(in, "MD5");
                default -> in;
            };
            output.setText(result);
        } catch (Exception ex) {
            output.setText("Error: " + ex.getMessage());
        }
    }

    private void autoDecodeChain() {
        String current = input.getText();
        StringBuilder log = new StringBuilder();
        for (int i = 0; i < 10; i++) {
            String decoded = tryDecode(current);
            if (decoded.equals(current)) break;
            log.append("Step ").append(i + 1).append(": ").append(detectEncoding(current)).append("\n");
            current = decoded;
        }
        log.append("\n").append(current);
        output.setText(log.toString());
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
        return "unknown";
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
}
