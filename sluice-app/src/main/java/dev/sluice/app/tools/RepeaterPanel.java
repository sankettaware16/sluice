package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import dev.sluice.core.msg.HttpHeaders;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import dev.sluice.core.msg.Protocol;
import dev.sluice.core.msg.Target;
import dev.sluice.proxy.ProxyServer;
import java.awt.BorderLayout;
import java.awt.Font;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JToolBar;
import javax.swing.SwingUtilities;

public final class RepeaterPanel extends JPanel {
    private final MainWindow main;
    private final JTabbedPane tabGroup = new JTabbedPane();
    private int tabCounter = 0;

    public RepeaterPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout());
        add(tabGroup, BorderLayout.CENTER);
    }

    public void addRequest(HttpRequest req) {
        tabCounter++;
        RepeaterTab tab = new RepeaterTab(main, req);
        tabGroup.addTab("Tab " + tabCounter, tab);
        tabGroup.setSelectedComponent(tab);
    }

    private static final class RepeaterTab extends JPanel {
        private final MainWindow main;
        private final JTextArea requestEditor = new JTextArea();
        private final JTextArea responseView = new JTextArea();
        private String targetHost;
        private int targetPort;
        private boolean targetTls;

        RepeaterTab(MainWindow main, HttpRequest req) {
            this.main = main;
            setLayout(new BorderLayout());

            Target t = Target.parse(req.target(),
                    req.headers().first("Host").orElse("localhost"), false);
            targetHost = t.host();
            targetPort = t.port();
            targetTls = t.scheme().equals("https");

            requestEditor.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
            requestEditor.setText(formatRequest(req));
            responseView.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
            responseView.setEditable(false);

            JToolBar toolbar = new JToolBar();
            toolbar.setFloatable(false);
            JButton send = new JButton("Send");
            send.addActionListener(e -> sendRequest());
            toolbar.add(send);
            add(toolbar, BorderLayout.NORTH);

            JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                    new JScrollPane(requestEditor), new JScrollPane(responseView));
            split.setDividerLocation(500);
            add(split, BorderLayout.CENTER);
        }

        private void sendRequest() {
            String raw = requestEditor.getText();
            HttpRequest req = parseRequest(raw);
            if (req == null) { responseView.setText("(invalid request)"); return; }
            responseView.setText("Sending...");
            new Thread(() -> {
                try {
                    if (main.proxy() == null) {
                        SwingUtilities.invokeLater(() -> responseView.setText("(proxy not running)"));
                        return;
                    }
                    var loop = new io.netty.channel.nio.NioEventLoopGroup(1);
                    try {
                        var result = main.proxy().sendDirect(loop.next(), targetHost, targetPort, targetTls, req).get();
                        SwingUtilities.invokeLater(() -> responseView.setText(formatResponse(result.response())));
                    } finally {
                        loop.shutdownGracefully().sync();
                    }
                } catch (Exception ex) {
                    SwingUtilities.invokeLater(() -> responseView.setText("Error: " + ex.getMessage()));
                }
            }).start();
        }

        private static HttpRequest parseRequest(String raw) {
            String[] lines = raw.split("\n");
            if (lines.length == 0) return null;
            String[] parts = lines[0].split("\\s+", 3);
            if (parts.length < 2) return null;
            String method = parts[0];
            String target = parts[1];
            List<HttpHeaders.Header> headers = new ArrayList<>();
            int i = 1;
            for (; i < lines.length; i++) {
                String line = lines[i].trim();
                if (line.isEmpty()) { i++; break; }
                int colon = line.indexOf(':');
                if (colon > 0) {
                    headers.add(new HttpHeaders.Header(line.substring(0, colon).trim(), line.substring(colon + 1).trim()));
                }
            }
            StringBuilder body = new StringBuilder();
            for (; i < lines.length; i++) {
                if (body.length() > 0) body.append("\n");
                body.append(lines[i]);
            }
            return new HttpRequest(method, target, Protocol.HTTP_1_1,
                    new HttpHeaders(headers), body.toString().getBytes(StandardCharsets.UTF_8), false);
        }

        private static String formatRequest(HttpRequest r) {
            StringBuilder sb = new StringBuilder();
            sb.append(r.method()).append(" ").append(r.target()).append(" ").append(r.protocol()).append("\n");
            r.headers().entries().forEach(h -> sb.append(h.name()).append(": ").append(h.value()).append("\n"));
            sb.append("\n");
            if (r.bodyUnsafe().length > 0) sb.append(new String(r.bodyUnsafe(), StandardCharsets.UTF_8));
            return sb.toString();
        }

        private static String formatResponse(HttpResponse r) {
            StringBuilder sb = new StringBuilder();
            sb.append(r.protocol()).append(" ").append(r.status()).append(" ").append(r.reason()).append("\n");
            r.headers().entries().forEach(h -> sb.append(h.name()).append(": ").append(h.value()).append("\n"));
            sb.append("\n");
            if (r.bodyUnsafe().length > 0) sb.append(new String(r.bodyUnsafe(), StandardCharsets.UTF_8));
            return sb.toString();
        }
    }
}
