package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

public final class DiscoverPanel extends JPanel {
    private static final Color ACCENT = new Color(0xFF, 0x66, 0x33);
    private static final Font MONO = new Font(Font.MONOSPACED, Font.PLAIN, 13);
    private static final Pattern TITLE_RE = Pattern.compile("<title[^>]*>([^<]+)</title>",
            Pattern.CASE_INSENSITIVE);

    private static final List<String> DEFAULT_WORDLIST = List.of(
            "admin", "administrator", "api", "app", "application",
            "assets", "auth", "backup", "backups", "bin",
            "cache", "cgi-bin", "client", "cms", "config",
            "console", "core", "cpanel", "cron", "css",
            "dashboard", "data", "database", "db", "debug",
            "default", "demo", "deploy", "dev", "dist",
            "doc", "docs", "download", "downloads", "dump",
            "editor", "email", "error", "errors", "export",
            "feed", "file", "files", "fonts", "forum",
            "gateway", "git", "graphql", "health", "healthcheck",
            "help", "hidden", "home", "homepage", "html",
            "images", "img", "import", "include", "includes",
            "index", "info", "install", "internal", "js",
            "json", "lib", "library", "log", "login",
            "logout", "logs", "mail", "main", "manage",
            "manager", "media", "metrics", "mobile", "module",
            "monitor", "new", "node_modules", "notify", "oauth",
            "old", "panel", "password", "php", "phpmyadmin",
            "ping", "plugin", "plugins", "portal", "preview",
            "private", "proc", "profile", "public", "register",
            "release", "remote", "report", "reports", "reset",
            "resources", "rest", "root", "rss", "run",
            "script", "scripts", "search", "secret", "secure",
            "security", "server", "server-info", "server-status", "service",
            "services", "settings", "setup", "shell", "signin",
            "signup", "site", "sitemap", "smtp", "source",
            "sql", "src", "sso", "staging", "start",
            "static", "stats", "status", "storage", "store",
            "support", "swagger", "sys", "system", "temp",
            "template", "templates", "test", "testing", "tmp",
            "token", "tools", "trace", "trunk", "update",
            "upgrade", "upload", "uploads", "user", "users",
            "util", "utils", "v1", "v2", "v3",
            "vendor", "version", "web", "webmail", "widget",
            "wordpress", "wp", "wp-admin", "wp-content", "wp-includes",
            "wp-login.php", "xml", "xmlrpc.php",
            ".env", ".git", ".git/HEAD", ".git/config", ".gitignore",
            ".htaccess", ".htpasswd", ".svn", ".svn/entries",
            ".DS_Store", ".well-known/security.txt",
            "robots.txt", "sitemap.xml", "crossdomain.xml", "favicon.ico",
            "web.config", "package.json", "composer.json",
            "Makefile", "Dockerfile", "docker-compose.yml",
            "README.md", "LICENSE", "CHANGELOG.md",
            "phpinfo.php", "info.php", "test.php", "wp-config.php.bak",
            "elmah.axd", "trace.axd"
    );

    private final MainWindow main;
    private final JTextField targetField = new JTextField(40);
    private final JTextArea wordlistArea = new JTextArea();
    private final JProgressBar progressBar = new JProgressBar(0, 100);
    private final JLabel statusLabel = new JLabel("Ready");
    private final DefaultTableModel resultModel = new DefaultTableModel(
            new String[]{"#", "URL", "Status", "Length", "Content-Type", "Title"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private volatile boolean running = false;
    private final JSpinner threadSpinner;
    private final JTextField extField;
    private final JComboBox<String> statusFilter;

    public DiscoverPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout());

        JPanel configPanel = new JPanel();
        configPanel.setLayout(new BoxLayout(configPanel, BoxLayout.Y_AXIS));
        configPanel.setBorder(BorderFactory.createEmptyBorder(12, 14, 8, 14));

        JLabel title = new JLabel("Discover");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 16f));
        title.setAlignmentX(0);
        JLabel subtitle = new JLabel("Content Discovery — find hidden files and directories");
        subtitle.setFont(subtitle.getFont().deriveFont(Font.PLAIN, 12f));
        subtitle.setForeground(new Color(0xAA, 0xAA, 0xAA));
        subtitle.setAlignmentX(0);

        configPanel.add(title);
        configPanel.add(Box.createVerticalStrut(2));
        configPanel.add(subtitle);
        configPanel.add(Box.createVerticalStrut(12));

        JPanel targetRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        targetRow.setOpaque(false);
        targetRow.setAlignmentX(0);
        targetRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        JLabel targetLabel = new JLabel("Target URL:");
        targetLabel.setFont(targetLabel.getFont().deriveFont(12f));
        targetField.setFont(MONO.deriveFont(12f));
        targetField.putClientProperty("JTextField.placeholderText", "http://127.0.0.1:4280/");
        targetRow.add(targetLabel);
        targetRow.add(targetField);
        configPanel.add(targetRow);
        configPanel.add(Box.createVerticalStrut(6));

        JPanel optRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        optRow.setOpaque(false);
        optRow.setAlignmentX(0);
        optRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        optRow.add(new JLabel("Threads:"));
        threadSpinner = new JSpinner(new SpinnerNumberModel(10, 1, 50, 1));
        optRow.add(threadSpinner);
        optRow.add(Box.createHorizontalStrut(12));
        optRow.add(new JLabel("Extensions:"));
        extField = new JTextField(".php,.html,.js,.txt,.bak,.old,.zip", 25);
        extField.setFont(extField.getFont().deriveFont(12f));
        optRow.add(extField);
        optRow.add(Box.createHorizontalStrut(12));
        optRow.add(new JLabel("Status filter:"));
        statusFilter = new JComboBox<>(new String[]{"Non-404", "All", "2xx only", "3xx+", "Custom"});
        optRow.add(statusFilter);
        configPanel.add(optRow);
        configPanel.add(Box.createVerticalStrut(8));

        JPanel actionRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        actionRow.setOpaque(false);
        actionRow.setAlignmentX(0);
        actionRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));

        JButton startBtn = new JButton("Start discovery");
        startBtn.setBackground(ACCENT);
        startBtn.setForeground(Color.WHITE);
        startBtn.setFocusPainted(false);
        startBtn.setFont(startBtn.getFont().deriveFont(Font.BOLD, 12f));

        JButton stopBtn = new JButton("Stop");
        stopBtn.setEnabled(false);

        JButton clearBtn = new JButton("Clear results");
        clearBtn.addActionListener(e -> resultModel.setRowCount(0));

        startBtn.addActionListener(e -> {
            String base = targetField.getText().trim();
            if (base.isEmpty()) {
                statusLabel.setText("Enter a target URL");
                return;
            }
            if (!base.startsWith("http://") && !base.startsWith("https://")) {
                base = "http://" + base;
                targetField.setText(base);
            }
            if (base.endsWith("/")) base = base.substring(0, base.length() - 1);

            String[] words = wordlistArea.getText().split("\\R+");
            if (words.length == 0 || (words.length == 1 && words[0].isBlank())) {
                statusLabel.setText("Wordlist is empty");
                return;
            }

            String extensions = extField.getText().trim();
            int threads = (Integer) threadSpinner.getValue();
            String filter = (String) statusFilter.getSelectedItem();

            running = true;
            startBtn.setEnabled(false);
            stopBtn.setEnabled(true);
            progressBar.setValue(0);
            progressBar.setIndeterminate(false);

            List<String> wordList = buildWordList(words, extensions);
            progressBar.setMaximum(wordList.size());

            String baseUrl = base;
            new Thread(() -> runDiscovery(baseUrl, wordList, threads, filter,
                    startBtn, stopBtn), "sluice-discover").start();
        });

        stopBtn.addActionListener(e -> {
            running = false;
            startBtn.setEnabled(true);
            stopBtn.setEnabled(false);
            statusLabel.setText("Stopped");
        });

        actionRow.add(startBtn);
        actionRow.add(stopBtn);
        actionRow.add(clearBtn);
        actionRow.add(Box.createHorizontalStrut(12));
        statusLabel.setFont(statusLabel.getFont().deriveFont(Font.ITALIC, 11f));
        statusLabel.setForeground(new Color(0xAA, 0xAA, 0xAA));
        actionRow.add(statusLabel);
        configPanel.add(actionRow);
        configPanel.add(Box.createVerticalStrut(4));

        progressBar.setStringPainted(false);
        progressBar.setPreferredSize(new Dimension(0, 4));
        progressBar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 4));
        progressBar.setAlignmentX(0);
        configPanel.add(progressBar);

        add(configPanel, BorderLayout.NORTH);

        JTable resultTable = new JTable(resultModel);
        resultTable.setRowHeight(22);
        resultTable.setShowGrid(false);
        resultTable.setIntercellSpacing(new Dimension(0, 0));
        resultTable.setFont(resultTable.getFont().deriveFont(12f));
        resultTable.getColumnModel().getColumn(0).setPreferredWidth(40);
        resultTable.getColumnModel().getColumn(0).setMaxWidth(50);
        resultTable.getColumnModel().getColumn(1).setPreferredWidth(350);
        resultTable.getColumnModel().getColumn(2).setPreferredWidth(60);
        resultTable.getColumnModel().getColumn(3).setPreferredWidth(70);
        resultTable.getColumnModel().getColumn(4).setPreferredWidth(120);
        resultTable.getColumnModel().getColumn(5).setPreferredWidth(200);

        resultTable.getColumnModel().getColumn(2).setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object value,
                    boolean sel, boolean focus, int row, int col) {
                Component c = super.getTableCellRendererComponent(t, value, sel, focus, row, col);
                if (!sel && value != null) {
                    try {
                        int code = Integer.parseInt(value.toString());
                        if (code >= 200 && code < 300) c.setForeground(new Color(0x66, 0xBB, 0x6A));
                        else if (code >= 300 && code < 400) c.setForeground(new Color(0x64, 0xB5, 0xF6));
                        else if (code >= 400 && code < 500) c.setForeground(ACCENT);
                        else if (code >= 500) c.setForeground(new Color(0xFF, 0x52, 0x52));
                        else c.setForeground(null);
                    } catch (NumberFormatException ignored) { c.setForeground(null); }
                }
                return c;
            }
        });

        JPanel wordlistPanel = new JPanel(new BorderLayout());
        wordlistPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 1, 0, 0, new Color(0x3A, 0x3A, 0x3D)),
                BorderFactory.createEmptyBorder(6, 10, 6, 10)));
        wordlistPanel.setPreferredSize(new Dimension(220, 0));

        JLabel wlTitle = new JLabel("Wordlist");
        wlTitle.setFont(wlTitle.getFont().deriveFont(Font.BOLD, 13f));
        JPanel wlHeader = new JPanel(new BorderLayout());
        wlHeader.setOpaque(false);
        wlHeader.add(wlTitle, BorderLayout.WEST);

        JButton loadWl = new JButton("Load file...");
        loadWl.setFont(loadWl.getFont().deriveFont(11f));
        loadWl.addActionListener(e -> {
            javax.swing.JFileChooser chooser = new javax.swing.JFileChooser();
            if (chooser.showOpenDialog(this) == javax.swing.JFileChooser.APPROVE_OPTION) {
                try {
                    wordlistArea.setText(java.nio.file.Files.readString(
                            chooser.getSelectedFile().toPath()));
                } catch (Exception ignored) {}
            }
        });
        wlHeader.add(loadWl, BorderLayout.EAST);

        wordlistArea.setFont(MONO.deriveFont(11f));
        wordlistArea.setText(String.join("\n", DEFAULT_WORDLIST));

        wordlistPanel.add(wlHeader, BorderLayout.NORTH);
        wordlistPanel.add(new JScrollPane(wordlistArea), BorderLayout.CENTER);

        JSplitPane mainSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                new JScrollPane(resultTable), wordlistPanel);
        mainSplit.setResizeWeight(0.78);
        add(mainSplit, BorderLayout.CENTER);
    }

    private List<String> buildWordList(String[] baseWords, String extensions) {
        List<String> result = new ArrayList<>();
        String[] exts = extensions.isEmpty() ? new String[0] :
                Arrays.stream(extensions.split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .toArray(String[]::new);

        for (String word : baseWords) {
            String w = word.trim();
            if (w.isEmpty() || w.startsWith("#")) continue;
            result.add(w);
            if (!w.contains(".") && exts.length > 0) {
                for (String ext : exts) {
                    String e = ext.startsWith(".") ? ext : "." + ext;
                    result.add(w + e);
                }
            }
        }
        return result;
    }

    private void runDiscovery(String baseUrl, List<String> words, int threads,
                              String filter, JButton startBtn, JButton stopBtn) {
        AtomicInteger progress = new AtomicInteger(0);
        AtomicInteger found = new AtomicInteger(0);
        int total = words.size();

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            for (String word : words) {
                if (!running) break;
                pool.submit(() -> {
                    if (!running) return;
                    String url = baseUrl + "/" + word;
                    try {
                        HttpRequest req = HttpRequest.newBuilder()
                                .uri(URI.create(url))
                                .timeout(Duration.ofSeconds(10))
                                .GET()
                                .build();
                        HttpResponse<String> resp = client.send(req,
                                HttpResponse.BodyHandlers.ofString());

                        int status = resp.statusCode();
                        if (shouldShow(status, filter)) {
                            String body = resp.body();
                            int length = body != null ? body.length() : 0;
                            String ct = resp.headers().firstValue("content-type").orElse("");
                            String pageTitle = extractTitle(body);
                            int f = found.incrementAndGet();
                            SwingUtilities.invokeLater(() ->
                                    resultModel.addRow(new Object[]{f, url, status, length, ct, pageTitle}));
                        }
                    } catch (Exception ignored) {}

                    int done = progress.incrementAndGet();
                    if (done % 5 == 0 || done == total) {
                        SwingUtilities.invokeLater(() -> {
                            progressBar.setValue(done);
                            statusLabel.setText(String.format("Tested %d/%d — Found %d",
                                    done, total, found.get()));
                        });
                    }
                });
            }

            pool.shutdown();
            pool.awaitTermination(300, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        } finally {
            pool.shutdownNow();
            SwingUtilities.invokeLater(() -> {
                running = false;
                startBtn.setEnabled(true);
                stopBtn.setEnabled(false);
                progressBar.setValue(progress.get());
                statusLabel.setText(String.format("Complete — %d found in %d tested",
                        found.get(), progress.get()));
            });
        }
    }

    private boolean shouldShow(int status, String filter) {
        return switch (filter) {
            case "Non-404" -> status != 404;
            case "2xx only" -> status >= 200 && status < 300;
            case "3xx+" -> status >= 300;
            case "All" -> true;
            default -> status != 404;
        };
    }

    private String extractTitle(String body) {
        if (body == null || body.isEmpty()) return "";
        Matcher m = TITLE_RE.matcher(body);
        if (m.find()) {
            String t = m.group(1).trim();
            return t.length() > 80 ? t.substring(0, 77) + "..." : t;
        }
        return "";
    }

    public void addResult(String url, int status, int length, String contentType, String pageTitle) {
        SwingUtilities.invokeLater(() -> {
            int row = resultModel.getRowCount() + 1;
            resultModel.addRow(new Object[]{row, url, status, length, contentType, pageTitle});
        });
    }
}
