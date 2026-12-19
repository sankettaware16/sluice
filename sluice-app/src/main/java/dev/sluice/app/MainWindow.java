package dev.sluice.app;

import dev.sluice.app.scanner.Scanner;
import dev.sluice.app.tools.*;
import dev.sluice.core.proxy.InterceptGate;
import dev.sluice.core.proxy.InterceptQueue;
import dev.sluice.core.proxy.Rewriter;
import dev.sluice.core.proxy.WebSocketGate;
import dev.sluice.core.store.ProjectStore;
import dev.sluice.proxy.CertificateAuthority;
import dev.sluice.proxy.ProxyServer;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.swing.JFrame;
import javax.swing.JMenuBar;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JTabbedPane;

/** Main application window with tool tabs. */
public final class MainWindow extends JFrame {
    private final Path projectPath;
    private ProjectStore store;
    private CertificateAuthority ca;
    private ProxyServer proxy;
    private final InterceptQueue interceptQueue = new InterceptQueue();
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
        startProxy();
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
        JMenuItem about = new JMenuItem("About Sluice");
        about.addActionListener(e -> JOptionPane.showMessageDialog(this,
                "Sluice 0.1.0\nWeb Security Testing Suite\nApache-2.0",
                "About", JOptionPane.INFORMATION_MESSAGE));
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

        JMenu proxy = new JMenu("Proxy");
        JMenuItem intercept = new JMenuItem("Toggle Intercept");
        intercept.addActionListener(e -> {
            interceptQueue.setEnabled(!interceptQueue.enabled());
            if (proxyPanel != null) proxyPanel.refreshInterceptState();
        });
        JMenuItem exportCa = new JMenuItem("Export CA Certificate...");
        proxy.add(intercept);
        proxy.add(exportCa);

        bar.add(sluice);
        bar.add(project);
        bar.add(proxy);
        setJMenuBar(bar);
    }

    private void buildTabs() {
        dashboard = new DashboardPanel(this);
        proxyPanel = new ProxyPanel(this);
        repeater = new RepeaterPanel(this);
        intruder = new IntruderPanel(this);
        scanner = new Scanner();
        scannerPanel = new ScannerPanel(this, scanner);
        decoder = new DecoderPanel();
        comparer = new ComparerPanel();
        sequencer = new SequencerPanel(this);
        organizer = new OrganizerPanel(this);
        logger = new LoggerPanel(this);

        tabs.addTab("Dashboard", dashboard);
        tabs.addTab("Proxy", proxyPanel);
        tabs.addTab("Scanner", scannerPanel);
        tabs.addTab("Repeater", repeater);
        tabs.addTab("Intruder", intruder);
        tabs.addTab("Decoder", decoder);
        tabs.addTab("Comparer", comparer);
        tabs.addTab("Sequencer", sequencer);
        tabs.addTab("Logger", logger);
        tabs.addTab("Organizer", organizer);

        getContentPane().add(tabs, BorderLayout.CENTER);
    }

    private void startProxy() {
        try {
            proxy = new ProxyServer(
                new ProxyServer.Config("127.0.0.1", 8080, false, true),
                ca, proxyPanel, interceptQueue, Rewriter.IDENTITY,
                (s, h, p, pa) -> true).start();
            if (dashboard != null) dashboard.setStatus("Proxy running on 127.0.0.1:" + proxy.port());
        } catch (Exception ex) {
            if (dashboard != null) dashboard.setStatus("Proxy failed: " + ex.getMessage());
        }
    }

    public ProjectStore store() { return store; }
    public InterceptQueue interceptQueue() { return interceptQueue; }
    public ProxyServer proxy() { return proxy; }
    public CertificateAuthority ca() { return ca; }
    public Scanner scanner() { return scanner; }
    public ScannerPanel scannerPanel() { return scannerPanel; }

    void sendToRepeater(dev.sluice.core.msg.HttpRequest req) {
        repeater.addRequest(req);
        tabs.setSelectedComponent(repeater);
    }

    void sendToIntruder(dev.sluice.core.msg.HttpRequest req) {
        intruder.addRequest(req);
        tabs.setSelectedComponent(intruder);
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
