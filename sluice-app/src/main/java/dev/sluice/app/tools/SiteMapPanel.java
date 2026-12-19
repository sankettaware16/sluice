package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import java.awt.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import javax.swing.*;
import javax.swing.tree.*;

public final class SiteMapPanel extends JPanel {
    private final MainWindow main;
    private final DefaultMutableTreeNode root = new DefaultMutableTreeNode("Sites");
    private final DefaultTreeModel treeModel = new DefaultTreeModel(root);
    private final JTree tree = new JTree(treeModel);
    private final JTextArea requestView = new JTextArea();
    private final JTextArea responseView = new JTextArea();
    private final Map<String, SiteEntry> urlMap = new ConcurrentHashMap<>();

    record SiteEntry(String url, HttpRequest req, HttpResponse resp) {}

    public SiteMapPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout());

        // Tree on left
        tree.setRootVisible(true);
        tree.setShowsRootHandles(true);
        tree.addTreeSelectionListener(e -> showSelected());

        // Detail on right
        requestView.setEditable(false);
        requestView.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        responseView.setEditable(false);
        responseView.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JSplitPane reqResp = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                new JScrollPane(requestView), new JScrollPane(responseView));
        reqResp.setDividerLocation(500);

        // Tree + Detail split
        JSplitPane mainSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                new JScrollPane(tree), reqResp);
        mainSplit.setDividerLocation(300);
        add(mainSplit, BorderLayout.CENTER);
    }

    /** Called from ProxyPanel when traffic completes. */
    public void addEntry(String url, HttpRequest req, HttpResponse resp) {
        urlMap.put(url, new SiteEntry(url, req, resp));
        SwingUtilities.invokeLater(() -> insertIntoTree(url));
    }

    private void insertIntoTree(String url) {
        try {
            URI uri = URI.create(url);
            String host = uri.getHost();
            if (host == null) return;
            int port = uri.getPort();
            String siteKey = host + (port > 0 && port != 80 && port != 443 ? ":" + port : "");
            String path = uri.getPath();
            if (path == null || path.isEmpty()) path = "/";

            DefaultMutableTreeNode hostNode = findOrCreateChild(root, siteKey);

            String[] segments = path.split("/");
            DefaultMutableTreeNode current = hostNode;
            for (String seg : segments) {
                if (seg.isEmpty()) continue;
                current = findOrCreateChild(current, seg);
            }

            String leafName = "/";
            for (int i = segments.length - 1; i >= 0; i--) {
                if (!segments[i].isEmpty()) { leafName = segments[i]; break; }
            }
            current.setUserObject(new TreeNodeData(leafName, url));
            treeModel.nodeChanged(current);

        } catch (Exception ignored) {}
    }

    private DefaultMutableTreeNode findOrCreateChild(DefaultMutableTreeNode parent, String name) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            DefaultMutableTreeNode child = (DefaultMutableTreeNode) parent.getChildAt(i);
            Object obj = child.getUserObject();
            String childName = (obj instanceof TreeNodeData d) ? d.name() : obj.toString();
            if (childName.equals(name)) return child;
        }
        DefaultMutableTreeNode node = new DefaultMutableTreeNode(new TreeNodeData(name, null));
        int idx = parent.getChildCount();
        parent.add(node);
        treeModel.nodesWereInserted(parent, new int[]{idx});
        return node;
    }

    record TreeNodeData(String name, String url) {
        @Override public String toString() { return name; }
    }

    private void showSelected() {
        TreePath sel = tree.getSelectionPath();
        if (sel == null) return;
        DefaultMutableTreeNode node = (DefaultMutableTreeNode) sel.getLastPathComponent();
        Object obj = node.getUserObject();
        if (obj instanceof TreeNodeData data && data.url() != null) {
            SiteEntry entry = urlMap.get(data.url());
            if (entry != null) {
                requestView.setText(formatRequest(entry.req()));
                responseView.setText(entry.resp() != null ? formatResponse(entry.resp()) : "(no response)");
                return;
            }
        }
        requestView.setText("");
        responseView.setText("");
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
