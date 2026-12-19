package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import dev.sluice.core.msg.HttpHeaders;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import dev.sluice.core.msg.Protocol;
import dev.sluice.core.msg.Target;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextField;
import javax.swing.JToolBar;
import javax.swing.SwingUtilities;

public final class RepeaterPanel extends JPanel {
    private final MainWindow main;
    private final JTabbedPane tabGroup = new JTabbedPane();
    private int tabCounter = 0;

    public RepeaterPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout());
        tabGroup.setTabPlacement(JTabbedPane.TOP);
        add(tabGroup, BorderLayout.CENTER);

        addPlusTab();
    }

    public void addRequest(HttpRequest req) {
        String host = req.headers().first("Host").orElse("target");
        if (host.contains(":")) host = host.substring(0, host.indexOf(':'));
        tabCounter++;
        RepeaterTab tab = new RepeaterTab(main, req);
        int insertIdx = Math.max(0, tabGroup.getTabCount() - 1);
        tabGroup.insertTab(null, null, tab, null, insertIdx);
        tabGroup.setTabComponentAt(insertIdx, makeTabHeader(tabCounter + " " + host, insertIdx));
        tabGroup.setSelectedIndex(insertIdx);
    }

    private void addPlusTab() {
        JPanel dummy = new JPanel();
        tabGroup.addTab(null, dummy);
        JLabel plus = new JLabel(" + ");
        plus.setFont(plus.getFont().deriveFont(Font.BOLD, 14f));
        plus.setForeground(new Color(0xFF, 0x66, 0x33));
        tabGroup.setTabComponentAt(tabGroup.getTabCount() - 1, plus);
        tabGroup.addChangeListener(e -> {
            if (tabGroup.getSelectedComponent() == dummy && tabGroup.getTabCount() > 1) {
                addEmptyTab();
            }
        });
    }

    private void addEmptyTab() {
        tabCounter++;
        HttpRequest emptyReq = new HttpRequest("GET", "/", Protocol.HTTP_1_1,
                new HttpHeaders(List.of(
                        new HttpHeaders.Header("Host", "example.com"),
                        new HttpHeaders.Header("User-Agent", "Sluice/0.1"),
                        new HttpHeaders.Header("Accept", "*/*"))),
                new byte[0], false);
        RepeaterTab tab = new RepeaterTab(main, emptyReq);
        int insertIdx = Math.max(0, tabGroup.getTabCount() - 1);
        tabGroup.insertTab(null, null, tab, null, insertIdx);
        tabGroup.setTabComponentAt(insertIdx, makeTabHeader(String.valueOf(tabCounter), insertIdx));
        tabGroup.setSelectedIndex(insertIdx);
    }

    private JPanel makeTabHeader(String title, int index) {
        JPanel header = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        header.setOpaque(false);
        JLabel label = new JLabel(title);
        label.setFont(label.getFont().deriveFont(12f));
        JLabel close = new JLabel("×");
        close.setFont(close.getFont().deriveFont(Font.BOLD, 14f));
        close.setForeground(new Color(140, 140, 140));
        close.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        close.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                int idx = tabGroup.indexOfTabComponent(header);
                if (idx >= 0) tabGroup.removeTabAt(idx);
            }
            @Override public void mouseEntered(MouseEvent e) {
                close.setForeground(new Color(0xFF, 0x66, 0x33));
            }
            @Override public void mouseExited(MouseEvent e) {
                close.setForeground(new Color(140, 140, 140));
            }
        });
        header.add(label);
        header.add(close);
        return header;
    }

    private static final class RepeaterTab extends JPanel {
        private final MainWindow main;
        private final HttpMessageEditor requestEditor;
        private final HttpMessageEditor responseEditor;
        private final JTextField targetField = new JTextField(30);
        private final JLabel timeLabel = new JLabel("");
        private final JLabel sizeLabel = new JLabel("");
        private final JCheckBox followRedirects = new JCheckBox("Follow redirects", false);
        private final JCheckBox updateContentLength = new JCheckBox("Update Content-Length", true);
        private volatile Thread sendThread;

        RepeaterTab(MainWindow main, HttpRequest req) {
            this.main = main;
            setLayout(new BorderLayout());

            requestEditor = new HttpMessageEditor(true);
            responseEditor = new HttpMessageEditor(false);

            Target t = Target.parse(req.target(),
                    req.headers().first("Host").orElse("localhost"), false);
            targetField.setText(t.scheme() + "://" + t.host() + ":" + t.port());
            targetField.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));

            requestEditor.setText(formatRequest(req));

            // Top toolbar
            JToolBar toolbar = new JToolBar();
            toolbar.setFloatable(false);
            toolbar.setBorder(BorderFactory.createEmptyBorder(2, 4, 2, 4));
            toolbar.add(new JLabel(" Target: "));
            toolbar.add(targetField);
            toolbar.addSeparator();
            JButton send = new JButton("Send");
            send.setBackground(new Color(0xFF, 0x66, 0x33));
            send.setForeground(Color.WHITE);
            send.setFocusPainted(false);
            send.setFont(send.getFont().deriveFont(Font.BOLD));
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
            toolbar.addSeparator();
            toolbar.add(cancel);
            toolbar.addSeparator();
            timeLabel.setFont(timeLabel.getFont().deriveFont(Font.BOLD, 12f));
            timeLabel.setForeground(new Color(100, 180, 100));
            toolbar.add(timeLabel);
            toolbar.add(new JLabel("  "));
            sizeLabel.setFont(sizeLabel.getFont().deriveFont(Font.PLAIN, 12f));
            toolbar.add(sizeLabel);
            toolbar.addSeparator();
            followRedirects.setFont(followRedirects.getFont().deriveFont(11f));
            followRedirects.setFocusable(false);
            updateContentLength.setFont(updateContentLength.getFont().deriveFont(11f));
            updateContentLength.setFocusable(false);
            toolbar.add(followRedirects);
            toolbar.add(updateContentLength);
            add(toolbar, BorderLayout.NORTH);

            // Request panel with label
            JPanel reqPanel = new JPanel(new BorderLayout());
            JLabel reqLabel = new JLabel("  Request");
            reqLabel.setFont(reqLabel.getFont().deriveFont(Font.BOLD, 11f));
            reqLabel.setOpaque(true);
            reqLabel.setPreferredSize(new Dimension(0, 22));
            reqPanel.add(reqLabel, BorderLayout.NORTH);
            reqPanel.add(requestEditor, BorderLayout.CENTER);

            // Response panel with label
            JPanel respPanel = new JPanel(new BorderLayout());
            JLabel respLabel = new JLabel("  Response");
            respLabel.setFont(respLabel.getFont().deriveFont(Font.BOLD, 11f));
            respLabel.setOpaque(true);
            respLabel.setPreferredSize(new Dimension(0, 22));
            respPanel.add(respLabel, BorderLayout.NORTH);
            respPanel.add(responseEditor, BorderLayout.CENTER);

            JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, reqPanel, respPanel);
            split.setResizeWeight(0.5);
            split.setDividerLocation(500);
            add(split, BorderLayout.CENTER);
        }

        private void sendRequest(Runnable onDone) {
            String raw = requestEditor.getText();
            HttpRequest req = parseRequest(raw);
            if (req == null) {
                responseEditor.setText("(invalid request)");
                onDone.run();
                return;
            }
            HttpRequest finalReq;
            if (updateContentLength.isSelected()) {
                var newHeaders = new ArrayList<>(req.headers().entries());
                newHeaders.removeIf(h -> h.name().equalsIgnoreCase("Content-Length"));
                if (req.bodyUnsafe().length > 0) {
                    newHeaders.add(new HttpHeaders.Header("Content-Length", String.valueOf(req.bodyUnsafe().length)));
                }
                finalReq = new HttpRequest(req.method(), req.target(), req.protocol(),
                        new HttpHeaders(newHeaders), req.bodyUnsafe(), req.streaming());
            } else {
                finalReq = req;
            }
            responseEditor.setText("Sending...");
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
                        SwingUtilities.invokeLater(() -> responseEditor.setText("(proxy not running)"));
                        return;
                    }
                    var loop = new io.netty.channel.nio.NioEventLoopGroup(1);
                    try {
                        var result = main.proxy().sendDirect(loop.next(), fHost, fPort, fTls, finalReq).get();
                        long elapsed = System.currentTimeMillis() - start;
                        HttpResponse resp = result.response();
                        String ct = resp.headers().first("Content-Type").orElse("");
                        SwingUtilities.invokeLater(() -> {
                            timeLabel.setText(elapsed + " ms");
                            int bodyLen = resp.bodyUnsafe().length;
                            sizeLabel.setText(bodyLen + " bytes");
                            responseEditor.setContentType(ct);
                            responseEditor.setText(formatResponse(resp));
                        });
                    } finally {
                        loop.shutdownGracefully().sync();
                    }
                } catch (InterruptedException ex) {
                    SwingUtilities.invokeLater(() -> responseEditor.setText("(cancelled)"));
                } catch (Exception ex) {
                    SwingUtilities.invokeLater(() -> responseEditor.setText("Error: " + ex.getMessage()));
                } finally {
                    sendThread = null;
                    onDone.run();
                }
            });
            sendThread.setDaemon(true);
            sendThread.start();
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
