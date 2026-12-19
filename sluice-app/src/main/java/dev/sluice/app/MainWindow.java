package dev.sluice.app;

import dev.sluice.app.scanner.Scanner;
import dev.sluice.app.tools.*;
import dev.sluice.core.http.CookieJar;
import dev.sluice.core.proxy.InterceptGate;
import dev.sluice.core.proxy.InterceptQueue;
import dev.sluice.core.proxy.Rewriter;
import dev.sluice.core.proxy.WebSocketGate;
import dev.sluice.core.store.ProjectStore;
import dev.sluice.proxy.CertificateAuthority;
import dev.sluice.proxy.ProxyServer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenuBar;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSeparator;
import javax.swing.JTabbedPane;
import javax.swing.SwingConstants;
import javax.swing.Timer;

public final class MainWindow extends JFrame {
    private final Path projectPath;
    private ProjectStore store;
    private CertificateAuthority ca;
    private ProxyServer proxy;
    private final InterceptQueue interceptQueue = new InterceptQueue();
    private final CookieJar cookieJar = new CookieJar();
    private final JTabbedPane tabs = new JTabbedPane();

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

    // Status bar
    private final JLabel proxyStatusLabel = new JLabel("Proxy: starting...");
    private final JLabel requestCountLabel = new JLabel("Requests: 0");
    private final JLabel memoryLabel = new JLabel("Memory: 0 MB");
    private final AtomicInteger requestCount = new AtomicInteger();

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
        buildTabs();
        buildStatusBar();
        startProxy();
        startMemoryTimer();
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
        JMenuItem about = new JMenuItem("About Sluice");
        about.addActionListener(e -> JOptionPane.showMessageDialog(this,
                "Sluice 0.1.0\nOpen Source Security Testing Suite\nApache-2.0\nhttps://github.com/sluice-project/sluice",
                "About Sluice", JOptionPane.INFORMATION_MESSAGE));
        sluice.add(prefs);
        sluice.addSeparator();
        sluice.add(about);

        JMenu project = new JMenu("Project");
        JMenuItem save = new JMenuItem("Save Copy...");
        JMenuItem importCfg = new JMenuItem("Import Config...");
        JMenuItem exportCfg = new JMenuItem("Export Config...");
        project.add(save);
        project.add(importCfg);
        project.add(exportCfg);

        JMenu proxyMenu = new JMenu("Proxy");
        JMenuItem intercept = new JMenuItem("Toggle Intercept");
        intercept.addActionListener(e -> {
            interceptQueue.setEnabled(!interceptQueue.enabled());
            if (proxyPanel != null) proxyPanel.refreshInterceptState();
        });
        JMenuItem exportCa = new JMenuItem("Export CA Certificate...");
        proxyMenu.add(intercept);
        proxyMenu.add(exportCa);

        bar.add(sluice);
        bar.add(project);
        bar.add(proxyMenu);
        setJMenuBar(bar);
    }

    private void buildTabs() {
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

        // Burp Suite tab order
        tabs.addTab("Dashboard", dashboard);       // 0
        tabs.addTab("Target", targetPanel);         // 1
        tabs.addTab("Proxy", proxyPanel);           // 2
        tabs.addTab("Scanner", scannerPanel);       // 3
        tabs.addTab("Intruder", intruder);          // 4
        tabs.addTab("Repeater", repeater);          // 5
        tabs.addTab("Sequencer", sequencer);        // 6
        tabs.addTab("Decoder", decoder);            // 7
        tabs.addTab("Comparer", comparer);          // 8
        tabs.addTab("Logger", logger);              // 9
        tabs.addTab("Organizer", organizer);        // 10

        getContentPane().add(tabs, BorderLayout.CENTER);

        javax.swing.InputMap inputMap = tabs.getInputMap(javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW);
        javax.swing.ActionMap actionMap = tabs.getActionMap();

        inputMap.put(javax.swing.KeyStroke.getKeyStroke("ctrl shift D"), "gotoDashboard");
        actionMap.put("gotoDashboard", new javax.swing.AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) { tabs.setSelectedIndex(0); }
        });

        inputMap.put(javax.swing.KeyStroke.getKeyStroke("ctrl shift T"), "gotoTarget");
        actionMap.put("gotoTarget", new javax.swing.AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) { tabs.setSelectedIndex(1); }
        });

        inputMap.put(javax.swing.KeyStroke.getKeyStroke("ctrl shift P"), "gotoProxy");
        actionMap.put("gotoProxy", new javax.swing.AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) { tabs.setSelectedIndex(2); }
        });

        inputMap.put(javax.swing.KeyStroke.getKeyStroke("ctrl shift I"), "gotoIntruder");
        actionMap.put("gotoIntruder", new javax.swing.AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) { tabs.setSelectedIndex(4); }
        });

        inputMap.put(javax.swing.KeyStroke.getKeyStroke("ctrl shift R"), "gotoRepeater");
        actionMap.put("gotoRepeater", new javax.swing.AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) { tabs.setSelectedIndex(5); }
        });
    }

    private void buildStatusBar() {
        JPanel statusBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 2));
        statusBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(0x55, 0x55, 0x58)),
                BorderFactory.createEmptyBorder(2, 8, 2, 8)));

        Font statusFont = new Font("SansSerif", Font.PLAIN, 11);
        proxyStatusLabel.setFont(statusFont);
        requestCountLabel.setFont(statusFont);
        memoryLabel.setFont(statusFont);

        Color dimText = new Color(0xAA, 0xAA, 0xAA);
        proxyStatusLabel.setForeground(dimText);
        requestCountLabel.setForeground(dimText);
        memoryLabel.setForeground(dimText);

        JSeparator sep1 = new JSeparator(SwingConstants.VERTICAL);
        sep1.setPreferredSize(new Dimension(1, 16));
        JSeparator sep2 = new JSeparator(SwingConstants.VERTICAL);
        sep2.setPreferredSize(new Dimension(1, 16));

        statusBar.add(proxyStatusLabel);
        statusBar.add(Box.createHorizontalStrut(12));
        statusBar.add(sep1);
        statusBar.add(Box.createHorizontalStrut(12));
        statusBar.add(requestCountLabel);
        statusBar.add(Box.createHorizontalStrut(12));
        statusBar.add(sep2);
        statusBar.add(Box.createHorizontalStrut(12));
        statusBar.add(memoryLabel);

        getContentPane().add(statusBar, BorderLayout.SOUTH);
    }

    private void startMemoryTimer() {
        Timer memTimer = new Timer(2000, e -> {
            Runtime rt = Runtime.getRuntime();
            long used = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
            long max = rt.maxMemory() / (1024 * 1024);
            memoryLabel.setText("Memory: " + used + " MB / " + max + " MB");
        });
        memTimer.setRepeats(true);
        memTimer.start();
    }

    public void incrementRequestCount() {
        int count = requestCount.incrementAndGet();
        javax.swing.SwingUtilities.invokeLater(() -> requestCountLabel.setText("Requests: " + count));
    }

    private void startProxy() {
        try {
            proxy = new ProxyServer(
                new ProxyServer.Config("127.0.0.1", 8080, false, true),
                ca, proxyPanel, interceptQueue, Rewriter.IDENTITY,
                (s, h, p, pa) -> true).start();
            if (dashboard != null) dashboard.setStatus("Proxy running on 127.0.0.1:" + proxy.port());
            proxyStatusLabel.setText("Proxy: 127.0.0.1:" + proxy.port());
            proxyStatusLabel.setForeground(new Color(0x66, 0xBB, 0x6A));
        } catch (Exception ex) {
            if (dashboard != null) dashboard.setStatus("Proxy failed: " + ex.getMessage());
            proxyStatusLabel.setText("Proxy: failed");
            proxyStatusLabel.setForeground(new Color(0xEF, 0x53, 0x50));
        }
    }

    public ProjectStore store() { return store; }
    public InterceptQueue interceptQueue() { return interceptQueue; }
    public ProxyServer proxy() { return proxy; }
    public CertificateAuthority ca() { return ca; }
    public Scanner scanner() { return scanner; }
    public ScannerPanel scannerPanel() { return scannerPanel; }
    public TargetPanel targetPanel() { return targetPanel; }
    public CookieJar cookieJar() { return cookieJar; }
    public DashboardPanel dashboard() { return dashboard; }

    public void sendToRepeater(dev.sluice.core.msg.HttpRequest req) {
        repeater.addRequest(req);
        tabs.setSelectedComponent(repeater);
    }

    public void sendToIntruder(dev.sluice.core.msg.HttpRequest req) {
        intruder.addRequest(req);
        tabs.setSelectedComponent(intruder);
    }

    public void sendToOrganizer(dev.sluice.core.msg.HttpRequest req) {
        organizer.addItem(req.target());
        tabs.setSelectedComponent(organizer);
    }

    private void shutdown() {
        try {
            if (proxy != null) proxy.close();
            if (store != null) store.close();
        } catch (Exception ignored) { }
        dispose();
        System.exit(0);
    }
}
