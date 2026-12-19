package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import dev.sluice.core.msg.HttpHeaders;
import dev.sluice.core.msg.HttpRequest;
import dev.sluice.core.msg.HttpResponse;
import dev.sluice.core.msg.Protocol;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.List;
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
    private final JLabel urlCountLabel = new JLabel("0 URLs");
    private final JTextField filterField = new JTextField(20);

    record SiteEntry(String url, HttpRequest req, HttpResponse resp) {}

    public SiteMapPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout());

        // Toolbar
        JToolBar toolbar = new JToolBar();
        toolbar.setFloatable(false);
        toolbar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(0x3A, 0x3A, 0x3D)),
                BorderFactory.createEmptyBorder(3, 8, 3, 8)));

        JLabel filterLabel = new JLabel("Filter: ");
        filterLabel.setFont(filterLabel.getFont().deriveFont(12f));
        filterField.putClientProperty("JTextField.placeholderText", "Filter URLs...");
        filterField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override public void insertUpdate(javax.swing.event.DocumentEvent e) { applyFilter(); }
            @Override public void removeUpdate(javax.swing.event.DocumentEvent e) { applyFilter(); }
            @Override public void changedUpdate(javax.swing.event.DocumentEvent e) { applyFilter(); }
        });
        toolbar.add(filterLabel);
        toolbar.add(filterField);
        toolbar.addSeparator(new Dimension(12, 0));

        JButton expandAll = new JButton("Expand All");
        expandAll.setFont(expandAll.getFont().deriveFont(11f));
        expandAll.addActionListener(e -> expandOrCollapseAll(true));
        JButton collapseAll = new JButton("Collapse All");
        collapseAll.setFont(collapseAll.getFont().deriveFont(11f));
        collapseAll.addActionListener(e -> expandOrCollapseAll(false));
        toolbar.add(expandAll);
        toolbar.add(collapseAll);
        toolbar.addSeparator(new Dimension(12, 0));

        urlCountLabel.setFont(urlCountLabel.getFont().deriveFont(Font.BOLD, 12f));
        urlCountLabel.setForeground(new Color(0xAA, 0xAA, 0xAA));
        toolbar.add(urlCountLabel);

        add(toolbar, BorderLayout.NORTH);

        // Tree on left
        tree.setRootVisible(true);
        tree.setShowsRootHandles(true);
        tree.addTreeSelectionListener(e -> showSelected());

        // Context menu
        tree.addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { maybeShowPopup(e); }
            @Override public void mouseReleased(MouseEvent e) { maybeShowPopup(e); }
            private void maybeShowPopup(MouseEvent e) {
                if (!e.isPopupTrigger()) return;
                TreePath path = tree.getPathForLocation(e.getX(), e.getY());
                if (path == null) return;
                tree.setSelectionPath(path);
                showContextMenu(e.getComponent(), e.getX(), e.getY(), path);
            }
        });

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
        SwingUtilities.invokeLater(() -> {
            insertIntoTree(url);
            urlCountLabel.setText(urlMap.size() + " URLs");
        });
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

    private void showContextMenu(Component comp, int x, int y, TreePath path) {
        DefaultMutableTreeNode node = (DefaultMutableTreeNode) path.getLastPathComponent();
        String url = resolveUrl(node);

        JPopupMenu menu = new JPopupMenu();

        JMenuItem copyUrl = new JMenuItem("Copy URL");
        copyUrl.setEnabled(url != null);
        copyUrl.addActionListener(e -> {
            if (url != null) {
                Toolkit.getDefaultToolkit().getSystemClipboard()
                        .setContents(new StringSelection(url), null);
            }
        });
        menu.add(copyUrl);

        menu.addSeparator();

        JMenuItem toRepeater = new JMenuItem("Send to Repeater");
        toRepeater.setEnabled(url != null);
        toRepeater.addActionListener(e -> {
            if (url == null) return;
            SiteEntry entry = urlMap.get(url);
            if (entry != null) {
                main.sendToRepeater(entry.req());
            } else {
                main.sendToRepeater(buildGetRequest(url));
            }
        });
        menu.add(toRepeater);

        JMenuItem toIntruder = new JMenuItem("Send to Intruder");
        toIntruder.setEnabled(url != null);
        toIntruder.addActionListener(e -> {
            if (url == null) return;
            SiteEntry entry = urlMap.get(url);
            if (entry != null) {
                main.sendToIntruder(entry.req());
            } else {
                main.sendToIntruder(buildGetRequest(url));
            }
        });
        menu.add(toIntruder);

        menu.addSeparator();

        JMenuItem addScope = new JMenuItem("Add to Scope");
        addScope.setEnabled(url != null);
        addScope.addActionListener(e -> {
            if (url != null && main.targetPanel() != null) {
                main.targetPanel().addToScope(url);
            }
        });
        menu.add(addScope);

        menu.show(comp, x, y);
    }

    private String resolveUrl(DefaultMutableTreeNode node) {
        Object obj = node.getUserObject();
        if (obj instanceof TreeNodeData data && data.url() != null) return data.url();
        // Walk children to find any URL
        for (int i = 0; i < node.getChildCount(); i++) {
            String url = resolveUrl((DefaultMutableTreeNode) node.getChildAt(i));
            if (url != null) return url;
        }
        return null;
    }

    private static HttpRequest buildGetRequest(String url) {
        String host = "localhost";
        String path = url;
        try {
            URI uri = URI.create(url);
            if (uri.getHost() != null) host = uri.getHost();
            path = uri.getRawPath() != null ? uri.getRawPath() : "/";
            if (uri.getRawQuery() != null) path += "?" + uri.getRawQuery();
        } catch (Exception ignored) {}
        return new HttpRequest("GET", path, Protocol.HTTP_1_1,
                new HttpHeaders(List.of(new HttpHeaders.Header("Host", host))),
                new byte[0], false);
    }

    private void applyFilter() {
        String filter = filterField.getText().trim().toLowerCase();
        if (filter.isEmpty()) {
            tree.setModel(treeModel);
            return;
        }
        // Rebuild a filtered tree model
        DefaultMutableTreeNode filteredRoot = new DefaultMutableTreeNode("Sites");
        copyFiltered(root, filteredRoot, filter);
        tree.setModel(new DefaultTreeModel(filteredRoot));
        expandOrCollapseAll(true);
    }

    private boolean copyFiltered(DefaultMutableTreeNode source, DefaultMutableTreeNode dest, String filter) {
        boolean hasMatch = false;
        Object obj = source.getUserObject();
        if (obj instanceof TreeNodeData data && data.url() != null
                && data.url().toLowerCase().contains(filter)) {
            hasMatch = true;
        }
        for (int i = 0; i < source.getChildCount(); i++) {
            DefaultMutableTreeNode sourceChild = (DefaultMutableTreeNode) source.getChildAt(i);
            DefaultMutableTreeNode destChild = new DefaultMutableTreeNode(sourceChild.getUserObject());
            if (copyFiltered(sourceChild, destChild, filter)) {
                dest.add(destChild);
                hasMatch = true;
            }
        }
        String name = obj instanceof TreeNodeData d ? d.name() : obj.toString();
        if (name.toLowerCase().contains(filter)) hasMatch = true;
        return hasMatch;
    }

    private void expandOrCollapseAll(boolean expand) {
        TreeModel m = tree.getModel();
        Object r = m.getRoot();
        if (r == null) return;
        expandOrCollapse(new TreePath(r), expand);
    }

    private void expandOrCollapse(TreePath parent, boolean expand) {
        TreeModel m = tree.getModel();
        Object node = parent.getLastPathComponent();
        for (int i = 0; i < m.getChildCount(node); i++) {
            Object child = m.getChild(node, i);
            expandOrCollapse(parent.pathByAddingChild(child), expand);
        }
        if (expand) tree.expandPath(parent);
        else tree.collapsePath(parent);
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
