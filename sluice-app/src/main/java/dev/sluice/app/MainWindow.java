package dev.sluice.app;

import dev.sluice.app.scanner.Scanner;
import dev.sluice.app.tools.*;
import dev.sluice.core.http.CookieJar;
import dev.sluice.core.proxy.InterceptQueue;
import dev.sluice.core.proxy.Rewriter;
import dev.sluice.core.store.ProjectStore;
import dev.sluice.proxy.CertificateAuthority;
import dev.sluice.proxy.ProxyServer;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Image;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenuBar;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSeparator;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

public final class MainWindow extends JFrame {
    private final Path projectPath;
    private ProjectStore store;
    private CertificateAuthority ca;
    private ProxyServer proxy;
    private final InterceptQueue interceptQueue = new InterceptQueue();
    private final CookieJar cookieJar = new CookieJar();

    private static final Color ACCENT = new Color(0xFF, 0x66, 0x33);
    private static final Color SIDEBAR_BG = new Color(0x25, 0x25, 0x28);
    private static final Color SIDEBAR_HOVER = new Color(0x35, 0x35, 0x38);
    private static final Color SIDEBAR_SELECTED_BG = new Color(0xFF, 0x66, 0x33, 0x30);
    private static final Color SIDEBAR_TEXT = new Color(0xCC, 0xCC, 0xCC);
    private static final Color SIDEBAR_TEXT_SELECTED = Color.WHITE;
    private static final Color STATUS_DIM = new Color(0xAA, 0xAA, 0xAA);

    // Sidebar + content
    private final CardLayout cardLayout = new CardLayout();
    private final JPanel contentPanel = new JPanel(cardLayout);
    private final List<NavItem> navItems = new ArrayList<>();
    private NavItem selectedNav;

    // Tool panels
    private DashboardPanel dashboard;
    private ProxyPanel proxyPanel;
    private RepeaterPanel repeater;
    private IntruderPanel intruder;
    private Scanner scanner;
    private ScannerPanel scannerPanel;
    private DecoderPanel decoder;
    private ComparerPanel comparer;
    private SequencerPanel sequencer;
    private OrganizerPanel organizer;
    private LoggerPanel logger;
    private TargetPanel targetPanel;
    private ExtensionsPanel extensionsPanel;
    private CollaboratorPanel collaboratorPanel;
    private DiscoverPanel discoverPanel;
    private SearchPanel searchPanel;
    private TargetAnalyzerPanel targetAnalyzerPanel;
    private SessionHandlingPanel sessionHandlingPanel;
    private dev.sluice.app.mcp.McpServer mcpServer;

    // Status bar
    private final JLabel eventLogLabel = new JLabel("Event log (0)");
    private final JLabel allIssuesLabel = new JLabel("All issues");
    private final JLabel memoryLabel = new JLabel("Memory: 0 MB");
    private final AtomicInteger requestCount = new AtomicInteger();
    private int issueCount = 0;
    private int eventCount = 0;

    MainWindow(Path projectPath) {
        this.projectPath = projectPath;
        setTitle("Sluice — " + projectPath.getFileName());
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(1200, 800));
        setLocationRelativeTo(null);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { shutdown(); }
        });
        initProject();
        buildMenu();
        buildSidebar();
        buildStatusBar();
        startProxy();
        startMcpServer();
        startMemoryTimer();
        registerKeyboardShortcuts();
    }

    private void initProject() {
        try {
            Path caDir = Path.of(System.getProperty("user.home"), ".sluice", "ca");
            Files.createDirectories(caDir);
            Path p12 = caDir.resolve("sluice-ca.p12");
            if (Files.exists(p12)) {
                ca = CertificateAuthority.load(p12);
            } else {
                ca = CertificateAuthority.generate("Sluice CA");
                ca.save(p12);
            }
            store = ProjectStore.open(projectPath);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Failed to initialize: " + ex.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void buildMenu() {
        JMenuBar bar = new JMenuBar();

        JMenu sluice = new JMenu("Sluice");
        JMenuItem prefs = new JMenuItem("Settings...");
        prefs.addActionListener(e -> new SettingsDialog(this).setVisible(true));
        sluice.add(prefs);
        sluice.addSeparator();
        JMenuItem about = new JMenuItem("About Sluice");
        about.addActionListener(e -> {
            ImageIcon aboutIcon = null;
            try {
                var iconUrl = getClass().getResource("/dev/sluice/app/sluice-icon.png");
                if (iconUrl != null) {
                    Image img = new ImageIcon(iconUrl).getImage().getScaledInstance(64, 64, Image.SCALE_SMOOTH);
                    aboutIcon = new ImageIcon(img);
                }
            } catch (Exception ignored) {}
            JOptionPane.showMessageDialog(this,
                    "Sluice 0.2.0\nOpen Source Security Testing Suite\nApache-2.0\n\nFree & open-source alternative to Burp Suite Professional.\nAll Pro features included — no paywall.",
                    "About Sluice", JOptionPane.INFORMATION_MESSAGE, aboutIcon);
        });
        sluice.add(about);

        JMenu project = new JMenu("Project");
        project.add(new JMenuItem("Save Copy..."));
        project.add(new JMenuItem("Import Config..."));
        project.add(new JMenuItem("Export Config..."));

        JMenu proxyMenu = new JMenu("Proxy");
        JMenuItem intercept = new JMenuItem("Toggle Intercept");
        intercept.addActionListener(e -> {
            interceptQueue.setEnabled(!interceptQueue.enabled());
            if (proxyPanel != null) proxyPanel.refreshInterceptState();
        });
        proxyMenu.add(intercept);
        proxyMenu.add(new JMenuItem("Export CA Certificate..."));

        JMenu intruderMenu = new JMenu("Intruder");
        intruderMenu.add(new JMenuItem("New Attack Tab"));

        JMenu repeaterMenu = new JMenu("Repeater");
        repeaterMenu.add(new JMenuItem("New Tab"));

        JMenu view = new JMenu("View");
        String[] viewItems = {"Dashboard", "Target", "Proxy", "Intruder", "Repeater", "Scanner"};
        for (String v : viewItems) {
            JMenuItem mi = new JMenuItem(v);
            mi.addActionListener(e -> selectNavByName(v));
            view.add(mi);
        }

        JMenu help = new JMenu("Help");
        JMenuItem aboutHelp = new JMenuItem("About Sluice");
        aboutHelp.addActionListener(e -> about.doClick());
        help.add(aboutHelp);

        bar.add(sluice);
        bar.add(project);
        bar.add(proxyMenu);
        bar.add(intruderMenu);
        bar.add(repeaterMenu);
        bar.add(view);
        bar.add(help);

        bar.add(Box.createHorizontalGlue());

        JTextField searchField = new JTextField(16);
        searchField.setMaximumSize(new Dimension(200, 26));
        searchField.putClientProperty("JTextField.placeholderText", "🔍 Search");
        searchField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x55, 0x55, 0x55), 1, true),
                BorderFactory.createEmptyBorder(2, 6, 2, 6)));
        searchField.addActionListener(e -> {
            selectNavByName("Search");
            if (searchPanel != null) searchPanel.setSearchQuery(searchField.getText());
        });
        bar.add(searchField);
        bar.add(Box.createHorizontalStrut(8));

        JLabel settingsIcon = new JLabel("⚙");
        settingsIcon.setFont(new Font("SansSerif", Font.PLAIN, 18));
        settingsIcon.setForeground(SIDEBAR_TEXT);
        settingsIcon.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        settingsIcon.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) { new SettingsDialog(MainWindow.this).setVisible(true); }
            @Override public void mouseEntered(MouseEvent e) { settingsIcon.setForeground(ACCENT); }
            @Override public void mouseExited(MouseEvent e) { settingsIcon.setForeground(SIDEBAR_TEXT); }
        });
        bar.add(settingsIcon);
        bar.add(Box.createHorizontalStrut(8));

        setJMenuBar(bar);
    }

    private void buildSidebar() {
        dashboard = new DashboardPanel(this);
        proxyPanel = new ProxyPanel(this);
        targetPanel = new TargetPanel(this);
        repeater = new RepeaterPanel(this);
        intruder = new IntruderPanel(this);
        scanner = new Scanner();
        scannerPanel = new ScannerPanel(this, scanner);
        decoder = new DecoderPanel();
        comparer = new ComparerPanel();
        sequencer = new SequencerPanel(this);
        organizer = new OrganizerPanel(this);
        logger = new LoggerPanel(this);
        extensionsPanel = new ExtensionsPanel(this);
        collaboratorPanel = new CollaboratorPanel(this);
        discoverPanel = new DiscoverPanel(this);
        searchPanel = new SearchPanel(this);
        targetAnalyzerPanel = new TargetAnalyzerPanel(this);
        sessionHandlingPanel = new SessionHandlingPanel(this);

        // Sidebar panel
        JPanel sideBar = new JPanel();
        sideBar.setLayout(new BoxLayout(sideBar, BoxLayout.Y_AXIS));
        sideBar.setBackground(SIDEBAR_BG);
        sideBar.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, new Color(0x3A, 0x3A, 0x3D)));
        sideBar.setPreferredSize(new Dimension(180, 0));
        sideBar.setMinimumSize(new Dimension(180, 0));
        sideBar.setMaximumSize(new Dimension(180, Integer.MAX_VALUE));

        // Branded header with logo
        JPanel brandPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        brandPanel.setOpaque(false);
        brandPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 6, 10));
        brandPanel.setMaximumSize(new Dimension(180, 48));
        try {
            var iconUrl = getClass().getResource("/dev/sluice/app/sluice-icon.png");
            if (iconUrl != null) {
                ImageIcon rawIcon = new ImageIcon(iconUrl);
                setIconImage(rawIcon.getImage());
            }
            var sidebarUrl = getClass().getResource("/dev/sluice/app/sluice-icon-sidebar.png");
            if (sidebarUrl != null) {
                brandPanel.add(new JLabel(new ImageIcon(sidebarUrl)));
            }
        } catch (Exception ignored) { }
        JLabel brandLabel = new JLabel("SLUICE");
        brandLabel.setFont(new Font("SansSerif", Font.BOLD, 16));
        brandLabel.setForeground(ACCENT);
        brandPanel.add(brandLabel);
        JLabel versionLabel = new JLabel("v0.2.0");
        versionLabel.setFont(new Font("SansSerif", Font.PLAIN, 10));
        versionLabel.setForeground(new Color(0x77, 0x77, 0x77));
        brandPanel.add(versionLabel);
        sideBar.add(brandPanel);

        JSeparator brandSep = new JSeparator(SwingConstants.HORIZONTAL);
        brandSep.setMaximumSize(new Dimension(180, 1));
        brandSep.setForeground(new Color(0x3A, 0x3A, 0x3D));
        sideBar.add(brandSep);
        sideBar.add(Box.createVerticalStrut(4));

        // Nav items matching Burp Suite order
        String[][] items = {
            {"▣", "Dashboard"},
            {"◎", "Target"},
            {"⇄", "Proxy"},
            {"✥", "Scanner"},
            {"§", "Intruder"},
            {"↻", "Repeater"},
            {"◈", "Collaborator"},
            {"≋", "Sequencer"},
            {"≡", "Decoder"},
            {"⇔", "Comparer"},
            {"☰", "Logger"},
            {"⊞", "Organizer"},
            {"⚙", "Extensions"},
            {"⊕", "Discover"},
            {"🔍", "Search"},
            {"📊", "Analyzer"},
            {"🔑", "Sessions"},
        };

        JPanel[] panels = {
            dashboard, targetPanel, proxyPanel, scannerPanel, intruder, repeater,
            collaboratorPanel,
            sequencer, decoder, comparer, logger, organizer,
            extensionsPanel, discoverPanel,
            searchPanel, targetAnalyzerPanel, sessionHandlingPanel
        };

        for (int i = 0; i < items.length; i++) {
            String icon = items[i][0];
            String name = items[i][1];
            JPanel panel = (i < panels.length && panels[i] != null) ? panels[i] : new JPanel();
            contentPanel.add(panel, name);
            NavItem nav = new NavItem(icon, name);
            navItems.add(nav);
            sideBar.add(nav);
        }

        sideBar.add(Box.createVerticalGlue());

        // Select Dashboard by default
        if (!navItems.isEmpty()) {
            selectNav(navItems.get(0));
        }

        // Layout: sidebar on left, content on right
        JPanel mainPanel = new JPanel(new BorderLayout());
        mainPanel.add(sideBar, BorderLayout.WEST);
        mainPanel.add(contentPanel, BorderLayout.CENTER);
        getContentPane().add(mainPanel, BorderLayout.CENTER);
    }

    private void buildStatusBar() {
        JPanel statusBar = new JPanel(new BorderLayout());
        statusBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(0x3A, 0x3A, 0x3D)),
                BorderFactory.createEmptyBorder(3, 10, 3, 10)));

        Font statusFont = new Font("SansSerif", Font.PLAIN, 11);

        // Left side: event log + all issues
        JPanel leftStatus = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        leftStatus.setOpaque(false);

        eventLogLabel.setFont(statusFont);
        eventLogLabel.setForeground(STATUS_DIM);
        eventLogLabel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        eventLogLabel.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) { selectNavByName("Dashboard"); }
            @Override public void mouseEntered(MouseEvent e) { eventLogLabel.setForeground(ACCENT); }
            @Override public void mouseExited(MouseEvent e) { eventLogLabel.setForeground(STATUS_DIM); }
        });

        allIssuesLabel.setFont(statusFont);
        allIssuesLabel.setForeground(STATUS_DIM);
        allIssuesLabel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        allIssuesLabel.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) { selectNavByName("Dashboard"); }
            @Override public void mouseEntered(MouseEvent e) { allIssuesLabel.setForeground(ACCENT); }
            @Override public void mouseExited(MouseEvent e) { allIssuesLabel.setForeground(STATUS_DIM); }
        });

        leftStatus.add(eventLogLabel);
        leftStatus.add(Box.createHorizontalStrut(16));
        JSeparator sep = new JSeparator(SwingConstants.VERTICAL);
        sep.setPreferredSize(new Dimension(1, 14));
        leftStatus.add(sep);
        leftStatus.add(Box.createHorizontalStrut(16));
        leftStatus.add(allIssuesLabel);

        // Right side: memory
        JPanel rightStatus = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        rightStatus.setOpaque(false);
        memoryLabel.setFont(statusFont);
        memoryLabel.setForeground(STATUS_DIM);
        rightStatus.add(memoryLabel);

        statusBar.add(leftStatus, BorderLayout.WEST);
        statusBar.add(rightStatus, BorderLayout.EAST);

        getContentPane().add(statusBar, BorderLayout.SOUTH);
    }

    private void registerKeyboardShortcuts() {
        javax.swing.InputMap inputMap = getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        javax.swing.ActionMap actionMap = getRootPane().getActionMap();

        inputMap.put(javax.swing.KeyStroke.getKeyStroke("ctrl shift D"), "gotoDashboard");
        actionMap.put("gotoDashboard", new javax.swing.AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) { selectNavByName("Dashboard"); }
        });
        inputMap.put(javax.swing.KeyStroke.getKeyStroke("ctrl shift T"), "gotoTarget");
        actionMap.put("gotoTarget", new javax.swing.AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) { selectNavByName("Target"); }
        });
        inputMap.put(javax.swing.KeyStroke.getKeyStroke("ctrl shift P"), "gotoProxy");
        actionMap.put("gotoProxy", new javax.swing.AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) { selectNavByName("Proxy"); }
        });
        inputMap.put(javax.swing.KeyStroke.getKeyStroke("ctrl shift I"), "gotoIntruder");
        actionMap.put("gotoIntruder", new javax.swing.AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) { selectNavByName("Intruder"); }
        });
        inputMap.put(javax.swing.KeyStroke.getKeyStroke("ctrl shift R"), "gotoRepeater");
        actionMap.put("gotoRepeater", new javax.swing.AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) { selectNavByName("Repeater"); }
        });
    }

    private void startMemoryTimer() {
        Timer memTimer = new Timer(2000, e -> {
            Runtime rt = Runtime.getRuntime();
            long used = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
            long max = rt.maxMemory() / (1024 * 1024);
            memoryLabel.setText("⦾ Memory: " + used + "MB of " + String.format("%.2f", max / 1024.0) + "GB");
        });
        memTimer.setRepeats(true);
        memTimer.start();
    }

    public void incrementRequestCount() {
        requestCount.incrementAndGet();
    }

    public void incrementEventCount() {
        eventCount++;
        SwingUtilities.invokeLater(() -> eventLogLabel.setText("Event log (" + eventCount + ")"));
    }

    public void incrementIssueCount() {
        issueCount++;
        SwingUtilities.invokeLater(() -> allIssuesLabel.setText("All issues (" + issueCount + ")"));
    }

    private void startProxy() {
        try {
            proxy = new ProxyServer(
                new ProxyServer.Config("127.0.0.1", 8080, false, true),
                ca, proxyPanel, interceptQueue, Rewriter.IDENTITY,
                (s, h, p, pa) -> true).start();
            if (dashboard != null) {
                dashboard.setStatus("Proxy running on 127.0.0.1:" + proxy.port());
                dashboard.log("Proxy listener started on 127.0.0.1:" + proxy.port());
            }
            incrementEventCount();
        } catch (Exception ex) {
            if (dashboard != null) dashboard.setStatus("Proxy failed: " + ex.getMessage());
        }
    }

    private void startMcpServer() {
        mcpServer = new dev.sluice.app.mcp.McpServer(this);
        if (System.getenv("SLUICE_MCP") != null || System.getProperty("sluice.mcp") != null) {
            mcpServer.start();
            if (dashboard != null) dashboard.log("MCP server started on stdio");
        }
    }

    public dev.sluice.app.mcp.McpServer mcpServer() { return mcpServer; }

    // --- Sidebar navigation ---

    void selectNav(NavItem item) {
        if (selectedNav != null) selectedNav.setSelected(false);
        selectedNav = item;
        item.setSelected(true);
        cardLayout.show(contentPanel, item.navName);
    }

    public void selectNavByName(String name) {
        for (NavItem nav : navItems) {
            if (nav.navName.equals(name)) {
                selectNav(nav);
                return;
            }
        }
    }

    // --- Public API (keep all existing accessors) ---

    public ProjectStore store() { return store; }
    public InterceptQueue interceptQueue() { return interceptQueue; }
    public ProxyServer proxy() { return proxy; }
    public CertificateAuthority ca() { return ca; }
    public Scanner scanner() { return scanner; }
    public ScannerPanel scannerPanel() { return scannerPanel; }
    public TargetPanel targetPanel() { return targetPanel; }
    public CookieJar cookieJar() { return cookieJar; }
    public DashboardPanel dashboard() { return dashboard; }
    public ProxyPanel proxyPanel() { return proxyPanel; }
    public SessionHandlingPanel sessionPanel() { return sessionHandlingPanel; }
    public LoggerPanel logger() { return logger; }

    public void sendToRepeater(dev.sluice.core.msg.HttpRequest req) {
        repeater.addRequest(req);
        selectNavByName("Repeater");
    }

    public void sendToIntruder(dev.sluice.core.msg.HttpRequest req) {
        intruder.addRequest(req);
        selectNavByName("Intruder");
    }

    public void sendToOrganizer(dev.sluice.core.msg.HttpRequest req) {
        organizer.addItem(req.target());
        selectNavByName("Organizer");
    }

    private void shutdown() {
        try {
            if (mcpServer != null) mcpServer.stop();
            if (proxy != null) proxy.close();
            if (store != null) store.close();
        } catch (Exception ignored) { }
        dispose();
        System.exit(0);
    }

    // --- NavItem inner class ---

    final class NavItem extends JPanel {
        final String navName;
        private boolean selected;
        private boolean hovered;
        private final JLabel iconLabel;
        private final JLabel textLabel;

        NavItem(String icon, String name) {
            this.navName = name;
            setLayout(new BorderLayout());
            setOpaque(true);
            setBackground(SIDEBAR_BG);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setMaximumSize(new Dimension(180, 32));
            setPreferredSize(new Dimension(180, 32));
            setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));

            JPanel inner = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
            inner.setOpaque(false);
            inner.setBorder(BorderFactory.createEmptyBorder(6, 14, 6, 8));

            iconLabel = new JLabel(icon);
            iconLabel.setFont(new Font("SansSerif", Font.PLAIN, 13));
            iconLabel.setForeground(SIDEBAR_TEXT);
            iconLabel.setPreferredSize(new Dimension(22, 20));
            iconLabel.setHorizontalAlignment(SwingConstants.CENTER);

            textLabel = new JLabel(name);
            textLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));
            textLabel.setForeground(SIDEBAR_TEXT);

            inner.add(iconLabel);
            inner.add(Box.createHorizontalStrut(8));
            inner.add(textLabel);
            add(inner, BorderLayout.CENTER);

            addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent e) { selectNav(NavItem.this); }
                @Override public void mouseEntered(MouseEvent e) { hovered = true; updateAppearance(); }
                @Override public void mouseExited(MouseEvent e) { hovered = false; updateAppearance(); }
            });
        }

        void setSelected(boolean sel) {
            this.selected = sel;
            updateAppearance();
        }

        private void updateAppearance() {
            if (selected) {
                setBackground(SIDEBAR_SELECTED_BG);
                setBorder(BorderFactory.createMatteBorder(0, 3, 0, 0, ACCENT));
                textLabel.setForeground(SIDEBAR_TEXT_SELECTED);
                textLabel.setFont(textLabel.getFont().deriveFont(Font.BOLD));
                iconLabel.setForeground(ACCENT);
            } else if (hovered) {
                setBackground(SIDEBAR_HOVER);
                setBorder(BorderFactory.createEmptyBorder(0, 3, 0, 0));
                textLabel.setForeground(SIDEBAR_TEXT);
                textLabel.setFont(textLabel.getFont().deriveFont(Font.PLAIN));
                iconLabel.setForeground(SIDEBAR_TEXT);
            } else {
                setBackground(SIDEBAR_BG);
                setBorder(BorderFactory.createEmptyBorder(0, 3, 0, 0));
                textLabel.setForeground(SIDEBAR_TEXT);
                textLabel.setFont(textLabel.getFont().deriveFont(Font.PLAIN));
                iconLabel.setForeground(SIDEBAR_TEXT);
            }
            repaint();
        }
    }
}
