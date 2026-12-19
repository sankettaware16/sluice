package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.RowFilter;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

public final class ExtensionsPanel extends JPanel {
    private static final Color ACCENT = new Color(0xFF, 0x66, 0x33);
    private final MainWindow main;
    private DefaultTableModel extModel;
    private final JTextArea outputArea = new JTextArea();
    private final JTextArea errorsArea = new JTextArea();

    public ExtensionsPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout());

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Installed", buildInstalledTab());
        tabs.addTab("BApp Store", buildStoreTab());
        tabs.addTab("APIs", buildApisTab());

        add(tabs, BorderLayout.CENTER);
    }

    // ==================== Installed Tab ====================

    private JPanel buildInstalledTab() {
        JPanel panel = new JPanel(new BorderLayout());

        String[] cols = {"", "Name", "Type", "File", "Status"};
        extModel = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return c == 0; }
            @Override public Class<?> getColumnClass(int col) { return col == 0 ? Boolean.class : String.class; }
        };

        JTable table = new JTable(extModel);
        table.getColumnModel().getColumn(0).setMaxWidth(30);
        table.getColumnModel().getColumn(0).setMinWidth(30);
        table.getColumnModel().getColumn(1).setPreferredWidth(200);
        table.getColumnModel().getColumn(2).setPreferredWidth(80);
        table.getColumnModel().getColumn(3).setPreferredWidth(250);
        table.getColumnModel().getColumn(4).setPreferredWidth(80);
        table.getColumnModel().getColumn(4).setCellRenderer(new StatusRenderer());
        table.setRowHeight(24);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 0));

        JPanel buttonBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        JButton add = new JButton("Add");
        add.setBackground(ACCENT);
        add.setForeground(Color.WHITE);
        add.addActionListener(e -> addExtension(extModel));

        JButton remove = new JButton("Remove");
        remove.addActionListener(e -> {
            int row = table.getSelectedRow();
            if (row >= 0) extModel.removeRow(row);
        });

        JButton up = new JButton("Up");
        up.addActionListener(e -> moveRow(table, extModel, -1));
        JButton down = new JButton("Down");
        down.addActionListener(e -> moveRow(table, extModel, 1));

        buttonBar.add(add);
        buttonBar.add(remove);
        buttonBar.add(up);
        buttonBar.add(down);

        JTabbedPane detailTabs = new JTabbedPane();
        outputArea.setEditable(false);
        outputArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        errorsArea.setEditable(false);
        errorsArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        errorsArea.setForeground(new Color(220, 60, 60));
        detailTabs.addTab("Output", new JScrollPane(outputArea));
        detailTabs.addTab("Errors", new JScrollPane(errorsArea));

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                new JScrollPane(table), detailTabs);
        split.setResizeWeight(0.6);
        split.setDividerLocation(250);

        panel.add(buttonBar, BorderLayout.NORTH);
        panel.add(split, BorderLayout.CENTER);

        return panel;
    }

    // ==================== BApp Store Tab ====================

    private record BAppEntry(String name, String author, String rating, int popularity,
                             String lastUpdated, String description) {}

    private static final BAppEntry[] BAPP_ENTRIES = {
        new BAppEntry("MCP Server", "Daniel S, PortSwigger & Daniel Allen", "★★★★☆", 95,
                "Dec 17, 2026", "Built-in MCP server for AI client integration with Sluice tools."),
        new BAppEntry("JWT Editor", "Dolph Flynn, Fraser Winterborn", "★★★★☆", 90,
                "Sep 7, 2026", "Edit, sign, verify, encrypt, and decrypt JWTs in HTTP messages."),
        new BAppEntry("JS Miner", "Mina M. Edwar", "★★★★☆", 85,
                "Jul 20, 2023", "Finds interesting stuff inside static JS files — secrets, endpoints, subdomains."),
        new BAppEntry("JSON Web Tokens", "Oussama Zgheb", "★★★★☆", 80,
                "Jun 13, 2025", "Decode and manipulate JSON Web Tokens on the fly."),
        new BAppEntry("Param Miner", "James Kettle, PortSwigger", "★★★★★", 92,
                "Aug 6, 2026", "Identifies hidden, unlinked parameters and headers for cache poisoning."),
        new BAppEntry("Autorize", "Barak Tawily, AppSec Labs", "★★★★★", 93,
                "Feb 24, 2026", "Automatic authorization enforcement detection — IDOR and privilege escalation."),
        new BAppEntry("Active Scan++", "James Kettle, PortSwigger", "★★★★★", 88,
                "Oct 22, 2026", "Extends active scanning with additional host-header attacks and edge cases."),
        new BAppEntry("Retire.js", "Philippe Arteau", "★★★★★", 82,
                "Dec 14, 2021", "Integrates Retire.js to find known-vulnerable JavaScript libraries."),
        new BAppEntry("Turbo Intruder", "James Kettle, PortSwigger", "★★★★★", 91,
                "Oct 7, 2026", "Scriptable, high-speed HTTP fuzzer for race conditions and brute force."),
        new BAppEntry("Logger++", "Corey Arthur, NCC Group", "★★★★☆", 87,
                "Jul 6, 2023", "Advanced multithreaded logging extension with filtering and export."),
        new BAppEntry("HTTP Request Smuggler", "James Kettle, PortSwigger", "★★★★☆", 84,
                "Aug 6, 2026", "Detects HTTP request smuggling vulnerabilities (CL.TE, TE.CL, TE.TE)."),
        new BAppEntry("Content Type Converter", "Eric Gruber", "★★★★★", 75,
                "Jan 23, 2017", "Converts POST body between URL-encoded, JSON, and multipart."),
        new BAppEntry("Hackvertor", "Gareth Heyes, PortSwigger", "★★★★★", 89,
                "Nov 25, 2026", "Tag-based encoding/decoding/conversion tool with custom tags."),
        new BAppEntry("InQL - GraphQL Scanner", "Doyensec", "★★★☆☆", 72,
                "Feb 16, 2026", "GraphQL introspection, query analysis, and batch attack testing."),
        new BAppEntry("Auth Analyzer", "Simon Reinhart", "★★★★★", 86,
                "May 8, 2024", "Automated detection of authorization issues across multiple user sessions."),
        new BAppEntry("JS Link Finder", "InitRoot", "★★★☆☆", 68,
                "Sep 5, 2019", "Passively discovers endpoint links in JavaScript files."),
        new BAppEntry("Backslash Powered Scanner", "James Kettle, PortSwigger", "★★★★★", 83,
                "Apr 30, 2025", "Finds unknown injection vulnerabilities using novel diffing-based approach."),
        new BAppEntry("403 Bypasser", "Gil Nothmann", "★★★★☆", 78,
                "Sep 27, 2022", "Attempts to bypass 403 Forbidden responses using various techniques."),
        new BAppEntry("JWT Scanner", "Daniel Caluzi / Cyrill Bannwart", "★★★★☆", 74,
                "Nov 19, 2026", "Active scanner checks for common JWT implementation vulnerabilities."),
        new BAppEntry("IIS Tilde Enumeration Scanner", "Michele 'cyberaz0r' Di Bonaventura", "★★★★★", 65,
                "Jul 20, 2023", "Exploits IIS tilde/8.3 filename enumeration vulnerability."),
        new BAppEntry("Software Vulnerability Scanner", "Vulners.com", "★★★★☆", 70,
                "Oct 21, 2025", "Detects software versions and correlates with known CVEs."),
        new BAppEntry("Sensitive Discoverer", "CYS4", "★★★★★", 77,
                "Nov 15, 2024", "Discovers sensitive information in HTTP responses using regex patterns."),
        new BAppEntry("Bypass Bot Detection", "Zakhar Fedotkin, PortSwigger", "★★★★★", 81,
                "Jan 29, 2025", "Bypasses common bot detection mechanisms during scanning."),
        new BAppEntry("GraphQL Raider", "Dennis Kniep", "★★★★★", 69,
                "Aug 12, 2019", "GraphQL testing tool with custom tab and scanner integration."),
        new BAppEntry("Bypass WAF", "Josh Berry", "★★★★☆", 64,
                "Mar 29, 2017", "Adds headers to bypass WAF and CDN detection."),
        new BAppEntry("Collaborator Everywhere", "Andreas Brombach, Compass Security", "★★★★★", 79,
                "Aug 29, 2025", "Injects Collaborator payloads into all outbound traffic."),
        new BAppEntry("JSON Web Token Attacker", "Dennis Detering", "★★★★☆", 66,
                "Feb 4, 2022", "Tests JWT implementations for known vulnerabilities (alg:none, key confusion)."),
        new BAppEntry("Server-Side Prototype Pollution", "Gareth Heyes, PortSwigger", "★★★★★", 76,
                "Mar 13, 2023", "Scanner for server-side prototype pollution in Node.js apps."),
        new BAppEntry("Java Deserialization Scanner", "Federico Dotta", "★★★★★", 73,
                "Feb 4, 2022", "Detects Java deserialization vulnerabilities using multiple payloads."),
        new BAppEntry("ViewState Editor", "PortSwigger Web Security", "★★★★★", 60,
                "Mar 10, 2021", "Decode and edit ASP.NET ViewState parameters."),
        new BAppEntry("Software Version Reporter", "August Detlefsen", "★★★★★", 62,
                "Apr 22, 2021", "Passively reports detected software version numbers."),
        new BAppEntry("CSRF Scanner", "Adrian Hayter", "★★★★☆", 67,
                "Feb 4, 2022", "Active scanner for Cross-Site Request Forgery vulnerabilities."),
        new BAppEntry("Highlighter And Extractor", "gh0stkey", "★★★★☆", 63,
                "Jul 23, 2026", "Automatically highlights and extracts data from HTTP traffic."),
        new BAppEntry("XSS Cheatsheet", "Kai Mannion", "★★★★☆", 71,
                "Oct 17, 2023", "Quick reference for XSS payloads and bypass techniques."),
        new BAppEntry("J2EEScan", "Enrico Milanese", "★★★★★", 74,
                "Aug 25, 2021", "Active scanner for J2EE application security vulnerabilities."),
        new BAppEntry("Error Message Checks", "August Detlefsen", "★★★★★", 61,
                "Aug 15, 2023", "Passively reports detailed server error messages."),
        new BAppEntry("GAP (Get All Parameters)", "XNL-h4ck3r", "★★★★★", 80,
                "Jan 7, 2026", "Extracts URLs, parameters, and custom header values from all traffic."),
        new BAppEntry("XSS Validator", "John Poulin", "★★★★★", 68,
                "Feb 10, 2022", "Validates XSS findings using PhantomJS/headless browser."),
        new BAppEntry("Wsdler", "Eric Gruber", "★★★★★", 55,
                "Nov 1, 2016", "Parses WSDL files and creates SOAP requests for testing."),
        new BAppEntry("BurpFox For Chromium", "Maksym Vatsyk", "★★★★☆", 58,
                "Dec 17, 2026", "Chromium-based browser extension for proxy integration."),
        new BAppEntry("IP Rotate", "Dave Yesland, Rhino Security", "★★★★★", 82,
                "Sep 14, 2024", "Routes traffic through AWS API Gateway for IP rotation."),
        new BAppEntry("SAML Raider", "Roland Bischofberger, Emanuel Duss", "★★★★★", 71,
                "Nov 8, 2023", "SAML message editor and automatic signature manipulation."),
        new BAppEntry("Upload Scanner", "Modzero, Floyd", "★★★★★", 75,
                "May 2, 2024", "Active scanner for file upload vulnerabilities."),
        new BAppEntry("Flow", "Pronto4, PortSwigger", "★★★★☆", 65,
                "Jun 10, 2025", "Graph-based HTTP history visualization."),
        new BAppEntry("Reflected Parameters", "PortSwigger", "★★★★★", 70,
                "Apr 15, 2021", "Monitors traffic for parameters reflected in responses."),
        new BAppEntry("Freddy, Deserialization Bug Finder", "Nicky Bloor, NCC Group", "★★★★★", 76,
                "Mar 22, 2023", "Detects deserialization issues in Java and .NET."),
        new BAppEntry("CORS Turbo Intruder", "James Kettle, PortSwigger", "★★★★☆", 73,
                "Jul 19, 2026", "Tests CORS misconfigurations at scale."),
        new BAppEntry("Distribute Damage", "PortSwigger", "★★★★☆", 56,
                "Jan 12, 2020", "Distributes Intruder attacks across multiple targets evenly."),
    };

    private JPanel buildStoreTab() {
        JPanel panel = new JPanel(new BorderLayout());

        // --- Columns: Name, Author, Rating, Popularity, Installed, Last updated, Detail ---
        String[] cols = {"Name", "Author", "Rating", "Popularity", "Installed", "Last updated", "Detail"};
        DefaultTableModel storeModel = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
            @Override public Class<?> getColumnClass(int col) { return col == 3 ? Integer.class : String.class; }
        };

        for (BAppEntry entry : BAPP_ENTRIES) {
            storeModel.addRow(new Object[]{
                entry.name(), entry.author(), entry.rating(),
                entry.popularity(), "", entry.lastUpdated(), "Requires..."
            });
        }

        JTable storeTable = new JTable(storeModel);
        storeTable.setRowHeight(24);
        storeTable.setShowGrid(false);
        storeTable.setIntercellSpacing(new Dimension(0, 1));
        storeTable.getColumnModel().getColumn(0).setPreferredWidth(180);
        storeTable.getColumnModel().getColumn(1).setPreferredWidth(180);
        storeTable.getColumnModel().getColumn(2).setPreferredWidth(80);
        storeTable.getColumnModel().getColumn(3).setPreferredWidth(100);
        storeTable.getColumnModel().getColumn(4).setPreferredWidth(60);
        storeTable.getColumnModel().getColumn(5).setPreferredWidth(100);
        storeTable.getColumnModel().getColumn(6).setPreferredWidth(70);

        storeTable.getColumnModel().getColumn(2).setCellRenderer(new RatingRenderer());
        storeTable.getColumnModel().getColumn(3).setCellRenderer(new PopularityRenderer());

        TableRowSorter<DefaultTableModel> sorter = new TableRowSorter<>(storeModel);
        storeTable.setRowSorter(sorter);

        // --- Filter bar ---
        JPanel filterBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        filterBar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(0x3A, 0x3A, 0x3D)));

        JLabel filterIcon = new JLabel("⊙ Filter");
        filterIcon.setFont(filterIcon.getFont().deriveFont(12f));
        filterBar.add(filterIcon);

        JButton featuredBtn = makeFilterChip("Featured", true);
        JButton recentBtn = makeFilterChip("Recently updated", false);
        JButton portSwiggerBtn = makeFilterChip("PortSwigger", false);
        filterBar.add(featuredBtn);
        filterBar.add(recentBtn);
        filterBar.add(portSwiggerBtn);

        filterBar.add(Box.createHorizontalStrut(12));

        JTextField searchField = new JTextField(16);
        searchField.setMaximumSize(new Dimension(180, 26));
        searchField.putClientProperty("JTextField.placeholderText", "Search");
        searchField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override public void insertUpdate(javax.swing.event.DocumentEvent e) { applyStoreFilter(sorter, searchField.getText()); }
            @Override public void removeUpdate(javax.swing.event.DocumentEvent e) { applyStoreFilter(sorter, searchField.getText()); }
            @Override public void changedUpdate(javax.swing.event.DocumentEvent e) { applyStoreFilter(sorter, searchField.getText()); }
        });
        filterBar.add(searchField);

        featuredBtn.addActionListener(e -> { sorter.setRowFilter(null); searchField.setText(""); });
        recentBtn.addActionListener(e -> sorter.setSortKeys(List.of(new javax.swing.RowSorter.SortKey(5, javax.swing.SortOrder.DESCENDING))));
        portSwiggerBtn.addActionListener(e -> applyStoreFilter(sorter, "PortSwigger"));

        // --- Detail panel (right side) ---
        JPanel detailPanel = new JPanel(new BorderLayout());
        detailPanel.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        detailPanel.setPreferredSize(new Dimension(340, 0));

        JLabel detailName = new JLabel("Select an extension");
        detailName.setFont(detailName.getFont().deriveFont(Font.BOLD, 16f));
        JLabel detailAuthor = new JLabel("");
        detailAuthor.setFont(detailAuthor.getFont().deriveFont(12f));
        detailAuthor.setForeground(new Color(0xAA, 0xAA, 0xAA));
        JLabel detailRating = new JLabel("");
        detailRating.setFont(detailRating.getFont().deriveFont(13f));
        detailRating.setForeground(ACCENT);
        JTextArea detailDesc = new JTextArea();
        detailDesc.setEditable(false);
        detailDesc.setLineWrap(true);
        detailDesc.setWrapStyleWord(true);
        detailDesc.setFont(detailDesc.getFont().deriveFont(13f));
        detailDesc.setOpaque(false);

        JPanel detailHeader = new JPanel();
        detailHeader.setLayout(new BoxLayout(detailHeader, BoxLayout.Y_AXIS));
        detailHeader.setOpaque(false);
        detailName.setAlignmentX(0);
        detailAuthor.setAlignmentX(0);
        detailRating.setAlignmentX(0);
        detailHeader.add(detailName);
        detailHeader.add(Box.createVerticalStrut(4));
        detailHeader.add(detailAuthor);
        detailHeader.add(Box.createVerticalStrut(4));
        detailHeader.add(detailRating);
        detailHeader.add(Box.createVerticalStrut(12));

        JButton installBtn = new JButton("Install");
        installBtn.setBackground(ACCENT);
        installBtn.setForeground(Color.WHITE);
        installBtn.setAlignmentX(0);
        installBtn.addActionListener(e -> {
            int viewRow = storeTable.getSelectedRow();
            if (viewRow >= 0) {
                int modelRow = storeTable.convertRowIndexToModel(viewRow);
                String name = BAPP_ENTRIES[modelRow].name();
                JOptionPane.showMessageDialog(this,
                        name + " would be installed from the extension repository.\n"
                        + "(Extension installation is a placeholder in this version.)",
                        "Install Extension", JOptionPane.INFORMATION_MESSAGE);
            }
        });

        detailPanel.add(detailHeader, BorderLayout.NORTH);
        detailPanel.add(new JScrollPane(detailDesc), BorderLayout.CENTER);
        JPanel installBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 8));
        installBar.setOpaque(false);
        installBar.add(installBtn);
        detailPanel.add(installBar, BorderLayout.SOUTH);

        storeTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                int viewRow = storeTable.getSelectedRow();
                if (viewRow >= 0) {
                    int modelRow = storeTable.convertRowIndexToModel(viewRow);
                    if (modelRow < BAPP_ENTRIES.length) {
                        BAppEntry entry = BAPP_ENTRIES[modelRow];
                        detailName.setText(entry.name());
                        detailAuthor.setText(entry.author());
                        detailRating.setText("Rating: " + entry.rating() + "    Popularity: " + entry.popularity() + "%");
                        detailDesc.setText(entry.description()
                                + "\n\nLast updated: " + entry.lastUpdated());
                        detailDesc.setCaretPosition(0);
                    }
                }
            }
        });

        // --- Layout: filter on top, table+detail split in center ---
        JSplitPane storeSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                new JScrollPane(storeTable), detailPanel);
        storeSplit.setResizeWeight(0.65);
        storeSplit.setDividerLocation(700);

        panel.add(filterBar, BorderLayout.NORTH);
        panel.add(storeSplit, BorderLayout.CENTER);
        return panel;
    }

    private static JButton makeFilterChip(String text, boolean selected) {
        JButton btn = new JButton(text);
        btn.setFont(btn.getFont().deriveFont(11f));
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        if (selected) {
            btn.setBackground(ACCENT);
            btn.setForeground(Color.WHITE);
        }
        btn.setMargin(new Insets(2, 8, 2, 8));
        return btn;
    }

    private static void applyStoreFilter(TableRowSorter<DefaultTableModel> sorter, String text) {
        if (text == null || text.isBlank()) {
            sorter.setRowFilter(null);
        } else {
            sorter.setRowFilter(RowFilter.regexFilter("(?i)" + java.util.regex.Pattern.quote(text)));
        }
    }

    // ==================== APIs Tab ====================

    private JPanel buildApisTab() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JLabel header = new JLabel("Extension APIs");
        header.setFont(header.getFont().deriveFont(Font.BOLD, 16f));

        JTextArea apiInfo = new JTextArea();
        apiInfo.setEditable(false);
        apiInfo.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        apiInfo.setLineWrap(true);
        apiInfo.setWrapStyleWord(true);
        apiInfo.setText("""
                Sluice Extension API (dev.sluice.api)

                Extensions can be written in Java and loaded as JAR files.
                The API provides interfaces for:

                  - IScannerCheck: Custom passive and active scan checks
                  - IHttpListener: Intercept and modify HTTP traffic
                  - ISessionHandlingAction: Custom session handling rules
                  - IContextMenuFactory: Add custom context menu items
                  - ITab: Add custom tabs to the UI
                  - IMessageEditorTabFactory: Custom message editor tabs
                  - IExtensionStateListener: React to extension load/unload

                All extensions implement ISluiceExtender
                and receive callback interfaces on registration.

                See the sluice-api module for full interface definitions.
                """);

        panel.add(header, BorderLayout.NORTH);
        panel.add(new JScrollPane(apiInfo), BorderLayout.CENTER);
        return panel;
    }

    // ==================== Helpers ====================

    private void addExtension(DefaultTableModel model) {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("JAR Files", "jar"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            File f = chooser.getSelectedFile();
            String name = f.getName().replace(".jar", "");
            model.addRow(new Object[]{true, name, "Java", f.getAbsolutePath(), "Loaded"});
            outputArea.append("Extension loaded: " + f.getName() + "\n");
        }
    }

    private void moveRow(JTable table, DefaultTableModel model, int dir) {
        int row = table.getSelectedRow();
        if (row < 0) return;
        int target = row + dir;
        if (target < 0 || target >= model.getRowCount()) return;
        model.moveRow(row, row, target);
        table.setRowSelectionInterval(target, target);
    }

    // ==================== Cell Renderers ====================

    private static final class StatusRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                boolean isSelected, boolean hasFocus, int row, int column) {
            Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            if (!isSelected && value != null) {
                String status = value.toString();
                if ("Loaded".equalsIgnoreCase(status)) {
                    c.setForeground(new Color(0, 180, 0));
                } else if ("Error".equalsIgnoreCase(status)) {
                    c.setForeground(new Color(220, 60, 60));
                } else {
                    c.setForeground(new Color(140, 140, 140));
                }
            }
            return c;
        }
    }

    private static final class RatingRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                boolean isSelected, boolean hasFocus, int row, int column) {
            Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            if (c instanceof JLabel label) {
                label.setForeground(ACCENT);
                label.setFont(label.getFont().deriveFont(13f));
            }
            return c;
        }
    }

    private static final class PopularityRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                boolean isSelected, boolean hasFocus, int row, int column) {
            super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            setText("");
            return new PopularityBar(value instanceof Integer v ? v : 0, isSelected, table);
        }
    }

    private static final class PopularityBar extends JPanel {
        private final int pct;
        private final boolean selected;
        private final JTable table;

        PopularityBar(int pct, boolean selected, JTable table) {
            this.pct = pct;
            this.selected = selected;
            this.table = table;
            setOpaque(true);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            int w = getWidth();
            int h = getHeight();

            g2.setColor(selected ? table.getSelectionBackground() : table.getBackground());
            g2.fillRect(0, 0, w, h);

            int barH = 8;
            int y = (h - barH) / 2;
            int margin = 6;
            int barW = w - margin * 2;

            g2.setColor(new Color(0x3A, 0x3A, 0x3D));
            g2.fillRoundRect(margin, y, barW, barH, 4, 4);

            int filled = (int) (barW * (pct / 100.0));
            if (filled > 0) {
                g2.setColor(ACCENT);
                g2.fillRoundRect(margin, y, filled, barH, 4, 4);
            }

            g2.dispose();
        }
    }
}
