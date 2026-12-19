package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import dev.sluice.core.msg.HttpHeaders;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import dev.sluice.core.msg.Protocol;
import dev.sluice.core.msg.Target;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.JToolBar;
import javax.swing.SwingUtilities;

public final class RepeaterPanel extends JPanel {
    private final MainWindow main;
    private final JTabbedPane tabGroup = new JTabbedPane();

    public RepeaterPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout());
        add(tabGroup, BorderLayout.CENTER);
    }

    public void addRequest(HttpRequest req) {
        String host = req.headers().first("Host").orElse("target");
        if (host.contains(":")) host = host.substring(0, host.indexOf(':'));
        RepeaterTab tab = new RepeaterTab(main, req);
        tabGroup.addTab(host, tab);
        tabGroup.setSelectedComponent(tab);
    }

    private static final class RepeaterTab extends JPanel {
        private final MainWindow main;
        private final JTextArea requestEditor = new JTextArea();
        private final JTextArea responseView = new JTextArea();
        private final JTextField targetField = new JTextField(30);
        private final JLabel timeLabel = new JLabel("");
        private final JLabel sizeLabel = new JLabel("");
        private volatile Thread sendThread;
        private HttpResponse lastResponse;

        private enum ViewMode { PRETTY, RAW, HEX }
        private ViewMode currentView = ViewMode.RAW;

        RepeaterTab(MainWindow main, HttpRequest req) {
            this.main = main;
            setLayout(new BorderLayout());

            Target t = Target.parse(req.target(),
                    req.headers().first("Host").orElse("localhost"), false);
            targetField.setText(t.scheme() + "://" + t.host() + ":" + t.port());
            targetField.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));

            requestEditor.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
            requestEditor.setText(formatRequest(req));
            responseView.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
            responseView.setEditable(false);

            // Top toolbar: target + send/cancel
            JToolBar toolbar = new JToolBar();
            toolbar.setFloatable(false);
            toolbar.add(new JLabel(" Target: "));
            toolbar.add(targetField);
            toolbar.addSeparator();
            JButton send = new JButton("Send");
            JButton cancel = new JButton("Cancel");
            cancel.setEnabled(false);
            send.addActionListener(e -> {
                cancel.setEnabled(true);
                send.setEnabled(false);
                sendRequest(() -> SwingUtilities.invokeLater(() -> {
                    cancel.setEnabled(false);
                    send.setEnabled(true);
                }));
            });
            cancel.addActionListener(e -> {
                Thread t2 = sendThread;
                if (t2 != null) t2.interrupt();
            });
            toolbar.add(send);
            toolbar.add(cancel);
            add(toolbar, BorderLayout.NORTH);

            // Request panel
            JPanel reqPanel = new JPanel(new BorderLayout());
            reqPanel.setBorder(BorderFactory.createTitledBorder("Request"));
            reqPanel.add(new JScrollPane(requestEditor), BorderLayout.CENTER);

            // Response panel with view mode buttons
            JPanel respPanel = new JPanel(new BorderLayout());
            respPanel.setBorder(BorderFactory.createTitledBorder("Response"));

            JPanel respToolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 2));
            ButtonGroup viewGroup = new ButtonGroup();
            JToggleButton rawBtn = new JToggleButton("Raw", true);
            JToggleButton prettyBtn = new JToggleButton("Pretty");
            JToggleButton hexBtn = new JToggleButton("Hex");
            viewGroup.add(rawBtn);
            viewGroup.add(prettyBtn);
            viewGroup.add(hexBtn);
            rawBtn.addActionListener(e -> { currentView = ViewMode.RAW; refreshResponseView(); });
            prettyBtn.addActionListener(e -> { currentView = ViewMode.PRETTY; refreshResponseView(); });
            hexBtn.addActionListener(e -> { currentView = ViewMode.HEX; refreshResponseView(); });
            respToolbar.add(rawBtn);
            respToolbar.add(prettyBtn);
            respToolbar.add(hexBtn);
            respToolbar.add(new JLabel("  "));
            timeLabel.setFont(timeLabel.getFont().deriveFont(Font.BOLD, 12f));
            timeLabel.setForeground(new Color(100, 180, 100));
            respToolbar.add(timeLabel);
            respToolbar.add(new JLabel("  "));
            sizeLabel.setFont(sizeLabel.getFont().deriveFont(Font.PLAIN, 12f));
            respToolbar.add(sizeLabel);
            respPanel.add(respToolbar, BorderLayout.NORTH);
            respPanel.add(new JScrollPane(responseView), BorderLayout.CENTER);

            JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, reqPanel, respPanel);
            split.setResizeWeight(0.5);
            split.setDividerLocation(500);
            add(split, BorderLayout.CENTER);
        }

        private void sendRequest(Runnable onDone) {
            String raw = requestEditor.getText();
            HttpRequest req = parseRequest(raw);
            if (req == null) {
                responseView.setText("(invalid request)");
                onDone.run();
                return;
            }
            responseView.setText("Sending...");
            timeLabel.setText("");
            sizeLabel.setText("");

            String targetStr = targetField.getText().trim();
            String host;
            int port;
            boolean tls;
            try {
                java.net.URI uri = java.net.URI.create(targetStr);
                tls = "https".equalsIgnoreCase(uri.getScheme());
                host = uri.getHost();
                port = uri.getPort() > 0 ? uri.getPort() : (tls ? 443 : 80);
            } catch (Exception ex) {
                host = req.headers().first("Host").orElse("localhost");
                port = 80;
                tls = false;
            }

            String fHost = host;
            int fPort = port;
            boolean fTls = tls;

            sendThread = new Thread(() -> {
                long start = System.currentTimeMillis();
                try {
                    if (main.proxy() == null) {
                        SwingUtilities.invokeLater(() -> responseView.setText("(proxy not running)"));
                        return;
                    }
                    var loop = new io.netty.channel.nio.NioEventLoopGroup(1);
                    try {
                        var result = main.proxy().sendDirect(loop.next(), fHost, fPort, fTls, req).get();
                        long elapsed = System.currentTimeMillis() - start;
                        lastResponse = result.response();
                        SwingUtilities.invokeLater(() -> {
                            timeLabel.setText(elapsed + " ms");
                            int bodyLen = lastResponse.bodyUnsafe().length;
                            sizeLabel.setText(bodyLen + " bytes");
                            refreshResponseView();
                        });
                    } finally {
                        loop.shutdownGracefully().sync();
                    }
                } catch (InterruptedException ex) {
                    SwingUtilities.invokeLater(() -> responseView.setText("(cancelled)"));
                } catch (Exception ex) {
                    SwingUtilities.invokeLater(() -> responseView.setText("Error: " + ex.getMessage()));
                } finally {
                    sendThread = null;
                    onDone.run();
                }
            });
            sendThread.setDaemon(true);
            sendThread.start();
        }

        private void refreshResponseView() {
            if (lastResponse == null) return;
            switch (currentView) {
                case RAW -> responseView.setText(formatResponse(lastResponse));
                case PRETTY -> responseView.setText(prettyFormat(lastResponse));
                case HEX -> responseView.setText(hexDump(lastResponse));
            }
            responseView.setCaretPosition(0);
        }

        private static String prettyFormat(HttpResponse r) {
            StringBuilder sb = new StringBuilder();
            sb.append(r.protocol()).append(" ").append(r.status()).append(" ").append(r.reason()).append("\n");
            r.headers().entries().forEach(h -> sb.append(h.name()).append(": ").append(h.value()).append("\n"));
            sb.append("\n");
            String body = new String(r.bodyUnsafe(), StandardCharsets.UTF_8);
            String ct = r.headers().first("Content-Type").orElse("");
            if (ct.contains("json")) {
                sb.append(prettyJson(body));
            } else if (ct.contains("xml")) {
                sb.append(prettyXml(body));
            } else if (ct.contains("html")) {
                sb.append(prettyHtml(body));
            } else {
                sb.append(body);
            }
            return sb.toString();
        }

        private static String prettyJson(String json) {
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
                        case '{', '[' -> { sb.append(c).append('\n'); indent += 2; sb.append(" ".repeat(indent)); }
                        case '}', ']' -> { sb.append('\n'); indent = Math.max(0, indent - 2); sb.append(" ".repeat(indent)).append(c); }
                        case ',' -> { sb.append(c).append('\n').append(" ".repeat(indent)); }
                        case ':' -> sb.append(": ");
                        default -> sb.append(c);
                    }
                } else {
                    sb.append(c);
                }
            }
            return sb.toString();
        }

        private static String prettyXml(String xml) {
            StringBuilder sb = new StringBuilder();
            int indent = 0;
            String[] tokens = xml.split("(?=<)|(?<=>)");
            for (String token : tokens) {
                String t = token.trim();
                if (t.isEmpty()) continue;
                if (t.startsWith("</")) {
                    indent = Math.max(0, indent - 2);
                    sb.append(" ".repeat(indent)).append(t).append('\n');
                } else if (t.startsWith("<") && !t.endsWith("/>") && !t.startsWith("<?")) {
                    sb.append(" ".repeat(indent)).append(t).append('\n');
                    indent += 2;
                } else {
                    sb.append(" ".repeat(indent)).append(t).append('\n');
                }
            }
            return sb.toString();
        }

        private static String prettyHtml(String html) {
            return html.replaceAll("><", ">\n<");
        }

        private static String hexDump(HttpResponse r) {
            StringBuilder sb = new StringBuilder();
            sb.append(r.protocol()).append(" ").append(r.status()).append(" ").append(r.reason()).append("\n");
            r.headers().entries().forEach(h -> sb.append(h.name()).append(": ").append(h.value()).append("\n"));
            sb.append("\n--- Body Hex Dump ---\n\n");
            byte[] body = r.bodyUnsafe();
            for (int offset = 0; offset < body.length; offset += 16) {
                sb.append(String.format("%08x  ", offset));
                StringBuilder ascii = new StringBuilder();
                for (int i = 0; i < 16; i++) {
                    if (offset + i < body.length) {
                        int b = body[offset + i] & 0xFF;
                        sb.append(String.format("%02x ", b));
                        ascii.append(b >= 32 && b < 127 ? (char) b : '.');
                    } else {
                        sb.append("   ");
                        ascii.append(' ');
                    }
                    if (i == 7) sb.append(' ');
                }
                sb.append(" |").append(ascii).append("|\n");
            }
            return sb.toString();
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
