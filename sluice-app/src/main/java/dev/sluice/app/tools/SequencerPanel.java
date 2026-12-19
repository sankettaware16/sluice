package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import dev.sluice.core.msg.HttpHeaders;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.Protocol;
import java.awt.BorderLayout;
import java.awt.Font;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JToolBar;
import javax.swing.SwingUtilities;

/** Captures and analyses token randomness from repeated requests. */
public final class SequencerPanel extends JPanel {
    private final MainWindow main;
    private final JTextArea requestEditor = new JTextArea();
    private final JTextField tokenField = new JTextField("Set-Cookie");
    private final JTextArea results = new JTextArea();
    private final JLabel statusLabel = new JLabel("Ready");
    private volatile boolean running;
    private final List<String> tokens = new ArrayList<>();

    public SequencerPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout());

        JToolBar toolbar = new JToolBar();
        toolbar.setFloatable(false);
        toolbar.add(new JLabel("Extract from header: "));
        tokenField.setColumns(20);
        toolbar.add(tokenField);
        JButton start = new JButton("Start Capture");
        JButton stop = new JButton("Stop");
        JButton analyse = new JButton("Analyse");
        start.addActionListener(e -> startCapture());
        stop.addActionListener(e -> running = false);
        analyse.addActionListener(e -> analyseTokens());
        toolbar.add(start);
        toolbar.add(stop);
        toolbar.add(analyse);
        toolbar.addSeparator();
        toolbar.add(statusLabel);
        add(toolbar, BorderLayout.NORTH);

        requestEditor.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        requestEditor.setText("GET / HTTP/1.1\nHost: example.com\n\n");
        results.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        results.setEditable(false);

        var split = new javax.swing.JSplitPane(javax.swing.JSplitPane.VERTICAL_SPLIT,
                new JScrollPane(requestEditor), new JScrollPane(results));
        split.setDividerLocation(200);
        add(split, BorderLayout.CENTER);
    }

    private void startCapture() {
        if (running) return;
        tokens.clear();
        running = true;
        new Thread(() -> {
            try {
                String header = tokenField.getText().trim();
                for (int i = 0; i < 100 && running; i++) {
                    HttpRequest req = parseSimpleRequest(requestEditor.getText());
                    if (req == null) break;
                    var host = req.headers().first("Host").orElse("localhost");
                    var t = dev.sluice.core.msg.Target.parse(req.target(), host, false);
                    var loop = new io.netty.channel.nio.NioEventLoopGroup(1);
                    try {
                        var result = main.proxy().sendDirect(loop.next(), t.host(), t.port(),
                                t.scheme().equals("https"), req).get();
                        result.response().headers().first(header).ifPresent(tokens::add);
                    } finally {
                        loop.shutdownGracefully().sync();
                    }
                    int n = tokens.size();
                    SwingUtilities.invokeLater(() -> statusLabel.setText("Captured: " + n + " tokens"));
                }
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> statusLabel.setText("Error: " + ex.getMessage()));
            } finally {
                running = false;
            }
        }).start();
    }

    private void analyseTokens() {
        if (tokens.isEmpty()) { results.setText("No tokens captured."); return; }
        StringBuilder sb = new StringBuilder();
        sb.append("Token count: ").append(tokens.size()).append("\n\n");

        // Character-level entropy analysis
        int maxLen = tokens.stream().mapToInt(String::length).max().orElse(0);
        sb.append("Character-position analysis:\n");
        for (int pos = 0; pos < Math.min(maxLen, 64); pos++) {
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
            sb.append(String.format("  Position %2d: %.2f bits (unique chars: %d)\n", pos, entropy,
                    (int) java.util.Arrays.stream(freq).filter(f -> f > 0).count()));
        }

        sb.append("\nOverall effective entropy estimate: ");
        double total = tokens.stream().mapToInt(String::length).average().orElse(0) *
                (tokens.size() > 1 ? Math.log(tokens.stream().distinct().count()) / Math.log(2) /
                        (Math.log(tokens.size()) / Math.log(2)) * 8 : 0);
        sb.append(String.format("%.1f bits\n", total));

        sb.append("\nSample tokens:\n");
        tokens.stream().limit(20).forEach(t -> sb.append("  ").append(t).append("\n"));
        results.setText(sb.toString());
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
