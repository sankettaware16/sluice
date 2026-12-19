package dev.sluice.app.tools;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultHighlighter;
import javax.swing.text.Highlighter;

public final class HttpMessageEditor extends JPanel {
    private static final Font MONO = new Font(Font.MONOSPACED, Font.PLAIN, 13);
    private static final Color LINE_NUM_FG = new Color(0x70, 0x70, 0x70);
    private static final Color LINE_NUM_BG = new Color(0x2A, 0x2A, 0x2D);
    private static final Color HIGHLIGHT_COLOR = new Color(0xFF, 0x99, 0x33, 100);

    private final boolean editable;
    private String rawText = "";
    private String contentType = "";

    private final JTabbedPane tabs = new JTabbedPane(JTabbedPane.BOTTOM);
    private final JTextArea prettyArea = createTextArea();
    private final JTextArea rawArea = createTextArea();
    private final JTextArea hexArea = createTextArea();

    private final JPanel searchBar = new JPanel(new BorderLayout(4, 0));
    private final JTextField searchField = new JTextField(20);
    private final JLabel matchLabel = new JLabel("0 matches");
    private boolean searchVisible = false;
    private final List<int[]> searchMatches = new ArrayList<>();
    private int currentMatch = -1;

    public HttpMessageEditor(boolean editable) {
        this.editable = editable;
        setLayout(new BorderLayout());

        rawArea.setEditable(editable);
        prettyArea.setEditable(editable);
        hexArea.setEditable(false);

        tabs.setTabPlacement(JTabbedPane.TOP);
        tabs.addTab("Pretty", wrapWithLineNumbers(prettyArea));
        tabs.addTab("Raw", wrapWithLineNumbers(rawArea));
        tabs.addTab("Hex", wrapWithLineNumbers(hexArea));
        tabs.setFont(MONO.deriveFont(Font.PLAIN, 11f));

        tabs.addChangeListener(e -> refreshActiveTab());

        add(tabs, BorderLayout.CENTER);

        buildSearchBar();
        add(searchBar, BorderLayout.SOUTH);
        searchBar.setVisible(false);

        registerKeyBindings();
    }

    public void setText(String text) {
        this.rawText = text != null ? text : "";
        refreshActiveTab();
    }

    public String getText() {
        int idx = tabs.getSelectedIndex();
        if (idx == 0) return prettyArea.getText();
        if (idx == 1) return rawArea.getText();
        return rawText;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType != null ? contentType : "";
    }

    private void refreshActiveTab() {
        int idx = tabs.getSelectedIndex();
        switch (idx) {
            case 0 -> prettyArea.setText(prettyFormat(rawText));
            case 1 -> rawArea.setText(rawText);
            case 2 -> hexArea.setText(hexDump(rawText.getBytes(StandardCharsets.UTF_8)));
        }
        JTextArea active = activeArea();
        if (active != null) {
            active.setCaretPosition(0);
        }
    }

    private JTextArea activeArea() {
        return switch (tabs.getSelectedIndex()) {
            case 0 -> prettyArea;
            case 1 -> rawArea;
            case 2 -> hexArea;
            default -> rawArea;
        };
    }

    private JTextArea createTextArea() {
        JTextArea ta = new JTextArea();
        ta.setFont(MONO);
        ta.setTabSize(2);
        ta.setLineWrap(false);
        ta.setMargin(new Insets(2, 4, 2, 4));
        return ta;
    }

    private JScrollPane wrapWithLineNumbers(JTextArea textArea) {
        JScrollPane scroll = new JScrollPane(textArea);
        LineNumberGutter gutter = new LineNumberGutter(textArea);
        scroll.setRowHeaderView(gutter);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        return scroll;
    }

    // ==================== Search Bar ====================

    private void buildSearchBar() {
        searchBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(0x55, 0x55, 0x58)),
                BorderFactory.createEmptyBorder(3, 6, 3, 6)));

        searchField.setFont(MONO.deriveFont(11f));
        searchField.putClientProperty("JTextField.placeholderText", "Search...");
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { doSearch(); }
            @Override public void removeUpdate(DocumentEvent e) { doSearch(); }
            @Override public void changedUpdate(DocumentEvent e) { doSearch(); }
        });

        JButton prev = new JButton("▲");
        JButton next = new JButton("▼");
        prev.setMargin(new Insets(1, 4, 1, 4));
        next.setMargin(new Insets(1, 4, 1, 4));
        prev.setFont(prev.getFont().deriveFont(9f));
        next.setFont(next.getFont().deriveFont(9f));
        prev.setFocusable(false);
        next.setFocusable(false);
        prev.addActionListener(e -> navigateMatch(-1));
        next.addActionListener(e -> navigateMatch(1));

        JButton close = new JButton("✕");
        close.setMargin(new Insets(1, 4, 1, 4));
        close.setFocusable(false);
        close.addActionListener(e -> toggleSearch());

        matchLabel.setFont(MONO.deriveFont(11f));
        matchLabel.setForeground(LINE_NUM_FG);

        JPanel left = new JPanel(new BorderLayout(4, 0));
        left.setOpaque(false);
        left.add(searchField, BorderLayout.CENTER);

        JPanel btns = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 2, 0));
        btns.setOpaque(false);
        btns.add(prev);
        btns.add(next);
        btns.add(matchLabel);

        searchBar.setOpaque(false);
        searchBar.add(left, BorderLayout.CENTER);
        searchBar.add(btns, BorderLayout.EAST);

        JPanel closePanel = new JPanel(new BorderLayout());
        closePanel.setOpaque(false);
        closePanel.add(close, BorderLayout.CENTER);
        btns.add(close);
    }

    private void toggleSearch() {
        searchVisible = !searchVisible;
        searchBar.setVisible(searchVisible);
        if (searchVisible) {
            searchField.requestFocusInWindow();
            searchField.selectAll();
        } else {
            clearHighlights();
        }
    }

    private void registerKeyBindings() {
        getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_F, KeyEvent.CTRL_DOWN_MASK), "toggleSearch");
        getActionMap().put("toggleSearch", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { toggleSearch(); }
        });
        searchField.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "closeSearch");
        searchField.getActionMap().put("closeSearch", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { if (searchVisible) toggleSearch(); }
        });
        searchField.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "nextMatch");
        searchField.getActionMap().put("nextMatch", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { navigateMatch(1); }
        });
    }

    private void doSearch() {
        clearHighlights();
        searchMatches.clear();
        currentMatch = -1;
        String query = searchField.getText();
        if (query.isEmpty()) {
            matchLabel.setText("0 matches");
            return;
        }
        JTextArea area = activeArea();
        String text = area.getText();
        String lowerText = text.toLowerCase();
        String lowerQuery = query.toLowerCase();
        Highlighter hl = area.getHighlighter();
        Highlighter.HighlightPainter painter = new DefaultHighlighter.DefaultHighlightPainter(HIGHLIGHT_COLOR);
        int idx = 0;
        while ((idx = lowerText.indexOf(lowerQuery, idx)) >= 0) {
            try {
                hl.addHighlight(idx, idx + query.length(), painter);
                searchMatches.add(new int[]{idx, idx + query.length()});
            } catch (BadLocationException ignored) {}
            idx += query.length();
        }
        matchLabel.setText(searchMatches.size() + " matches");
        if (!searchMatches.isEmpty()) {
            currentMatch = 0;
            scrollToMatch(0);
        }
    }

    private void navigateMatch(int dir) {
        if (searchMatches.isEmpty()) return;
        currentMatch = (currentMatch + dir + searchMatches.size()) % searchMatches.size();
        scrollToMatch(currentMatch);
        matchLabel.setText((currentMatch + 1) + " / " + searchMatches.size());
    }

    private void scrollToMatch(int idx) {
        if (idx < 0 || idx >= searchMatches.size()) return;
        JTextArea area = activeArea();
        int start = searchMatches.get(idx)[0];
        try {
            Rectangle rect = area.modelToView(start);
            if (rect != null) area.scrollRectToVisible(rect);
            area.setCaretPosition(start);
        } catch (BadLocationException ignored) {}
    }

    private void clearHighlights() {
        prettyArea.getHighlighter().removeAllHighlights();
        rawArea.getHighlighter().removeAllHighlights();
        hexArea.getHighlighter().removeAllHighlights();
    }

    // ==================== Pretty Formatting ====================

    private String prettyFormat(String text) {
        if (text == null || text.isEmpty()) return "";
        int headerEnd = text.indexOf("\n\n");
        if (headerEnd < 0) return text;
        String headers = text.substring(0, headerEnd + 2);
        String body = text.substring(headerEnd + 2);
        if (body.isEmpty()) return text;
        String ct = contentType.toLowerCase();
        if (ct.isEmpty()) {
            if (body.trim().startsWith("{") || body.trim().startsWith("[")) ct = "json";
            else if (body.trim().startsWith("<?xml") || body.trim().startsWith("<")) ct = "xml";
        }
        if (ct.contains("json") || ct.equals("json")) {
            return headers + prettyJson(body);
        } else if (ct.contains("xml")) {
            return headers + prettyXml(body);
        } else if (ct.contains("html")) {
            return headers + prettyHtml(body);
        }
        return text;
    }

    static String prettyJson(String json) {
        json = json.trim();
        StringBuilder sb = new StringBuilder();
        int indent = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            if (escaped) { sb.append(c); escaped = false; continue; }
            if (c == '\\' && inString) { sb.append(c); escaped = true; continue; }
            if (c == '"') { inString = !inString; sb.append(c); continue; }
            if (inString) { sb.append(c); continue; }
            switch (c) {
                case '{', '[' -> {
                    sb.append(c).append('\n');
                    indent++;
                    sb.append("  ".repeat(indent));
                }
                case '}', ']' -> {
                    sb.append('\n');
                    indent = Math.max(0, indent - 1);
                    sb.append("  ".repeat(indent)).append(c);
                }
                case ',' -> {
                    sb.append(",\n").append("  ".repeat(indent));
                }
                case ':' -> sb.append(": ");
                default -> { if (!Character.isWhitespace(c)) sb.append(c); }
            }
        }
        return sb.toString();
    }

    static String prettyXml(String xml) {
        xml = xml.trim();
        StringBuilder sb = new StringBuilder();
        int indent = 0;
        int i = 0;
        while (i < xml.length()) {
            if (xml.charAt(i) == '<') {
                int end = xml.indexOf('>', i);
                if (end < 0) { sb.append(xml.substring(i)); break; }
                String tag = xml.substring(i, end + 1);
                if (tag.startsWith("</")) {
                    indent = Math.max(0, indent - 1);
                    sb.append("  ".repeat(indent)).append(tag).append('\n');
                } else if (tag.endsWith("/>") || tag.startsWith("<?")) {
                    sb.append("  ".repeat(indent)).append(tag).append('\n');
                } else {
                    sb.append("  ".repeat(indent)).append(tag).append('\n');
                    indent++;
                }
                i = end + 1;
            } else {
                int next = xml.indexOf('<', i);
                if (next < 0) { sb.append(xml.substring(i)); break; }
                String text = xml.substring(i, next).trim();
                if (!text.isEmpty()) {
                    sb.append("  ".repeat(indent)).append(text).append('\n');
                }
                i = next;
            }
        }
        return sb.toString();
    }

    static String prettyHtml(String html) {
        return html.replace("><", ">\n<")
                   .replace("<br>", "<br>\n")
                   .replace("<br/>", "<br/>\n")
                   .replace("<br />", "<br />\n");
    }

    // ==================== Hex Dump ====================

    static String hexDump(byte[] data) {
        if (data.length == 0) return "";
        StringBuilder sb = new StringBuilder();
        for (int offset = 0; offset < data.length; offset += 16) {
            sb.append(String.format("%08x  ", offset));
            for (int j = 0; j < 16; j++) {
                if (offset + j < data.length) {
                    sb.append(String.format("%02x ", data[offset + j] & 0xFF));
                } else {
                    sb.append("   ");
                }
                if (j == 7) sb.append(' ');
            }
            sb.append(" |");
            for (int j = 0; j < 16; j++) {
                if (offset + j < data.length) {
                    int b = data[offset + j] & 0xFF;
                    sb.append(b >= 0x20 && b < 0x7F ? (char) b : '.');
                }
            }
            sb.append("|\n");
        }
        return sb.toString();
    }

    // ==================== Line Number Gutter ====================

    private static final class LineNumberGutter extends JPanel {
        private final JTextArea textArea;

        LineNumberGutter(JTextArea textArea) {
            this.textArea = textArea;
            setPreferredSize(new Dimension(48, 0));
            setBackground(LINE_NUM_BG);
            setFont(MONO.deriveFont(12f));
            textArea.getDocument().addDocumentListener(new DocumentListener() {
                @Override public void insertUpdate(DocumentEvent e) { repaint(); }
                @Override public void removeUpdate(DocumentEvent e) { repaint(); }
                @Override public void changedUpdate(DocumentEvent e) { repaint(); }
            });
            textArea.addPropertyChangeListener("font", evt -> repaint());
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            g.setFont(getFont());
            g.setColor(LINE_NUM_FG);
            FontMetrics fm = g.getFontMetrics();
            int fontHeight = fm.getHeight();
            int ascent = fm.getAscent();

            Rectangle clip = g.getClipBounds();
            Insets insets = textArea.getInsets();
            int startOffset;
            try {
                startOffset = textArea.viewToModel(new java.awt.Point(0, clip.y));
            } catch (Exception e) {
                startOffset = 0;
            }
            int startLine = 0;
            try {
                startLine = textArea.getLineOfOffset(startOffset);
            } catch (BadLocationException ignored) {}

            int totalLines = textArea.getLineCount();
            for (int line = startLine; line < totalLines; line++) {
                try {
                    int lineStart = textArea.getLineStartOffset(line);
                    Rectangle r = textArea.modelToView(lineStart);
                    if (r == null) continue;
                    int y = r.y + ascent;
                    if (y > clip.y + clip.height) break;
                    if (y + fontHeight < clip.y) continue;
                    String num = String.valueOf(line + 1);
                    int x = getWidth() - fm.stringWidth(num) - 6;
                    g.drawString(num, x, y);
                } catch (BadLocationException ignored) {}
            }
        }
    }
}
