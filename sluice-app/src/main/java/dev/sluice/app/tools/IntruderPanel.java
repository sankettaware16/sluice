package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import dev.sluice.core.msg.HttpHeaders;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.Protocol;
import dev.sluice.core.msg.Target;
import java.awt.BorderLayout;
import java.awt.Font;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JToolBar;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

public final class IntruderPanel extends JPanel {
    private final MainWindow main;
    private final JTabbedPane attackTabs = new JTabbedPane();
    private int tabCounter = 0;

    public IntruderPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout());
        add(attackTabs, BorderLayout.CENTER);
    }

    public void addRequest(HttpRequest req) {
        tabCounter++;
        AttackTab tab = new AttackTab(main, req);
        attackTabs.addTab("Attack " + tabCounter, tab);
        attackTabs.setSelectedComponent(tab);
    }

    /** Attack types: Sniper, Battering Ram, Pitchfork, Cluster Bomb */
    public enum AttackType { SNIPER, BATTERING_RAM, PITCHFORK, CLUSTER_BOMB }

    public static final class AttackTab extends JPanel {
        private final MainWindow main;
        private final JTextArea templateEditor = new JTextArea();
        private final JTextArea payloads1 = new JTextArea("admin\ntest\nroot\n");
        private final JTextArea payloads2 = new JTextArea("password\n123456\nadmin\n");
        private final JComboBox<AttackType> attackType = new JComboBox<>(AttackType.values());
        private final DefaultTableModel resultsModel;
        private final JTable resultsTable;
        private final AtomicBoolean running = new AtomicBoolean();
        private final JLabel statusLabel = new JLabel("Ready");
        private String targetHost;
        private int targetPort;
        private boolean targetTls;

        AttackTab(MainWindow main, HttpRequest req) {
            this.main = main;
            setLayout(new BorderLayout());

            Target t = Target.parse(req.target(), req.headers().first("Host").orElse("localhost"), false);
            targetHost = t.host();
            targetPort = t.port();
            targetTls = t.scheme().equals("https");

            templateEditor.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
            templateEditor.setText(formatWithMarkers(req));

            JToolBar toolbar = new JToolBar();
            toolbar.setFloatable(false);
            toolbar.add(new JLabel("Attack type: "));
            toolbar.add(attackType);
            JButton start = new JButton("Start Attack");
            JButton stop = new JButton("Stop");
            start.addActionListener(e -> startAttack());
            stop.addActionListener(e -> running.set(false));
            toolbar.add(start);
            toolbar.add(stop);
            toolbar.addSeparator();
            toolbar.add(statusLabel);
            add(toolbar, BorderLayout.NORTH);

            // Payloads panel
            JPanel payloadPanel = new JPanel(new BorderLayout());
            JTabbedPane payloadTabs = new JTabbedPane();
            payloadTabs.addTab("Payload Set 1", new JScrollPane(payloads1));
            payloadTabs.addTab("Payload Set 2", new JScrollPane(payloads2));
            payloadPanel.add(payloadTabs, BorderLayout.CENTER);

            // Template + payloads
            JSplitPane configSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                    new JScrollPane(templateEditor), payloadPanel);
            configSplit.setDividerLocation(500);

            // Results
            String[] cols = {"#", "Payload", "Status", "Length", "Error"};
            resultsModel = new DefaultTableModel(cols, 0) {
                @Override public boolean isCellEditable(int r, int c) { return false; }
            };
            resultsTable = new JTable(resultsModel);

            JSplitPane mainSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                    configSplit, new JScrollPane(resultsTable));
            mainSplit.setDividerLocation(350);
            add(mainSplit, BorderLayout.CENTER);
        }

        private void startAttack() {
            if (running.get()) return;
            running.set(true);
            resultsModel.setRowCount(0);
            AttackType type = (AttackType) attackType.getSelectedItem();
            String template = templateEditor.getText();
            List<String> set1 = parsePayloads(payloads1.getText());
            List<String> set2 = parsePayloads(payloads2.getText());
            List<int[]> positions = findPositions(template);

            new Thread(() -> {
                try {
                    List<String[]> combos = generateCombinations(type, positions, set1, set2);
                    int n = 0;
                    for (String[] combo : combos) {
                        if (!running.get()) break;
                        n++;
                        String filled = fillTemplate(template, positions, combo);
                        HttpRequest req = parseFilledRequest(filled);
                        int num = n;
                        String payloadStr = String.join(", ", combo);
                        try {
                            var loop = new io.netty.channel.nio.NioEventLoopGroup(1);
                            try {
                                var result = main.proxy().sendDirect(loop.next(), targetHost, targetPort,
                                        targetTls, req).get();
                                int status = result.response().status();
                                int len = result.response().bodyUnsafe().length;
                                SwingUtilities.invokeLater(() ->
                                        resultsModel.addRow(new Object[]{num, payloadStr, status, len, ""}));
                            } finally {
                                loop.shutdownGracefully().sync();
                            }
                        } catch (Exception ex) {
                            SwingUtilities.invokeLater(() ->
                                    resultsModel.addRow(new Object[]{num, payloadStr, "-", 0, ex.getMessage()}));
                        }
                        int fn = n;
                        SwingUtilities.invokeLater(() -> statusLabel.setText("Completed: " + fn + "/" + combos.size()));
                    }
                } finally {
                    running.set(false);
                    SwingUtilities.invokeLater(() -> statusLabel.setText("Finished"));
                }
            }).start();
        }

        private static String formatWithMarkers(HttpRequest r) {
            StringBuilder sb = new StringBuilder();
            sb.append(r.method()).append(" ").append(r.target()).append(" HTTP/1.1\n");
            r.headers().entries().forEach(h -> sb.append(h.name()).append(": ").append(h.value()).append("\n"));
            sb.append("\n");
            if (r.bodyUnsafe().length > 0) sb.append(new String(r.bodyUnsafe(), StandardCharsets.UTF_8));
            return sb.toString();
        }

        public static List<int[]> findPositions(String template) {
            List<int[]> pos = new ArrayList<>();
            int i = 0;
            while (i < template.length()) {
                int start = template.indexOf('§', i);
                if (start < 0) break;
                int end = template.indexOf('§', start + 1);
                if (end < 0) break;
                pos.add(new int[]{start, end + 1});
                i = end + 1;
            }
            return pos;
        }

        public static List<String[]> generateCombinations(AttackType type, List<int[]> positions,
                                                     List<String> set1, List<String> set2) {
            List<String[]> result = new ArrayList<>();
            if (positions.isEmpty()) return result;
            switch (type) {
                case SNIPER -> {
                    for (int p = 0; p < positions.size(); p++) {
                        for (String payload : set1) {
                            String[] combo = new String[positions.size()];
                            for (int j = 0; j < positions.size(); j++) combo[j] = "";
                            combo[p] = payload;
                            result.add(combo);
                        }
                    }
                }
                case BATTERING_RAM -> {
                    for (String payload : set1) {
                        String[] combo = new String[positions.size()];
                        java.util.Arrays.fill(combo, payload);
                        result.add(combo);
                    }
                }
                case PITCHFORK -> {
                    int len = Math.min(set1.size(), set2.size());
                    for (int i = 0; i < len; i++) {
                        String[] combo = new String[positions.size()];
                        combo[0] = set1.get(i);
                        if (positions.size() > 1) combo[1] = i < set2.size() ? set2.get(i) : "";
                        for (int j = 2; j < positions.size(); j++) combo[j] = "";
                        result.add(combo);
                    }
                }
                case CLUSTER_BOMB -> {
                    for (String p1 : set1) {
                        for (String p2 : set2) {
                            String[] combo = new String[positions.size()];
                            combo[0] = p1;
                            if (positions.size() > 1) combo[1] = p2;
                            for (int j = 2; j < positions.size(); j++) combo[j] = "";
                            result.add(combo);
                        }
                    }
                }
            }
            return result;
        }

        public static String fillTemplate(String template, List<int[]> positions, String[] payloads) {
            StringBuilder sb = new StringBuilder(template);
            for (int i = positions.size() - 1; i >= 0; i--) {
                int[] pos = positions.get(i);
                sb.replace(pos[0], pos[1], payloads[i]);
            }
            return sb.toString();
        }

        private static HttpRequest parseFilledRequest(String raw) {
            String[] lines = raw.split("\n");
            if (lines.length == 0) return new HttpRequest("GET", "/", Protocol.HTTP_1_1, new HttpHeaders(List.of()), new byte[0], false);
            String[] parts = lines[0].split("\\s+", 3);
            List<HttpHeaders.Header> headers = new ArrayList<>();
            int i = 1;
            for (; i < lines.length; i++) {
                String line = lines[i].trim();
                if (line.isEmpty()) { i++; break; }
                int colon = line.indexOf(':');
                if (colon > 0) headers.add(new HttpHeaders.Header(line.substring(0, colon).trim(), line.substring(colon + 1).trim()));
            }
            StringBuilder body = new StringBuilder();
            for (; i < lines.length; i++) {
                if (body.length() > 0) body.append("\n");
                body.append(lines[i]);
            }
            return new HttpRequest(parts[0], parts.length > 1 ? parts[1] : "/", Protocol.HTTP_1_1,
                    new HttpHeaders(headers), body.toString().getBytes(StandardCharsets.UTF_8), false);
        }

        private static List<String> parsePayloads(String text) {
            List<String> list = new ArrayList<>();
            for (String line : text.split("\n")) {
                if (!line.isBlank()) list.add(line);
            }
            return list;
        }
    }
}
