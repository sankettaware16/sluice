package dev.sluice.app;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Image;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;
import javax.swing.filechooser.FileNameExtensionFilter;

final class ProjectSelectionDialog extends JDialog {
    private static final Path PROJECTS_DIR = Path.of(System.getProperty("user.home"), ".sluice", "projects");
    private final DefaultListModel<String> model = new DefaultListModel<>();
    private final JList<String> list = new JList<>(model);

    ProjectSelectionDialog() {
        setTitle("Sluice — Project Selection");
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setModal(false);
        setMinimumSize(new Dimension(520, 440));
        setLocationRelativeTo(null);
        buildUi();
        refreshProjects();
    }

    private void buildUi() {
        JPanel content = new JPanel(new BorderLayout(12, 12));
        content.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));

        JPanel header = new JPanel();
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));

        // Brand logo (transparent background, no watermark)
        try {
            var iconUrl = getClass().getResource("/dev/sluice/app/sluice-icon.png");
            if (iconUrl != null) {
                setIconImage(new ImageIcon(iconUrl).getImage());
            }
            var logoUrl = getClass().getResource("/dev/sluice/app/sluice-icon.png");
            if (logoUrl != null) {
                ImageIcon raw = new ImageIcon(logoUrl);
                Image scaled = raw.getImage().getScaledInstance(80, 80, Image.SCALE_SMOOTH);
                JLabel logoLabel = new JLabel(new ImageIcon(scaled));
                logoLabel.setAlignmentX(0);
                header.add(logoLabel);
                header.add(Box.createVerticalStrut(8));
            }
        } catch (Exception ignored) { }

        JLabel title = new JLabel("Sluice");
        title.setFont(new Font("SansSerif", Font.BOLD, 28));
        title.setForeground(new Color(0xFF, 0x66, 0x33));
        header.add(title);
        header.add(Box.createVerticalStrut(4));

        JLabel tagline = new JLabel("Open Source Security Testing Suite");
        tagline.setFont(new Font("SansSerif", Font.PLAIN, 14));
        tagline.setForeground(new Color(0xAA, 0xAA, 0xAA));
        header.add(tagline);
        header.add(Box.createVerticalStrut(2));

        JLabel version = new JLabel("v0.2.0 — Apache-2.0");
        version.setFont(new Font("SansSerif", Font.PLAIN, 11));
        version.setForeground(new Color(0x88, 0x88, 0x88));
        header.add(version);
        header.add(Box.createVerticalStrut(16));

        JLabel recentLabel = new JLabel("Recent Projects");
        recentLabel.setFont(new Font("SansSerif", Font.BOLD, 13));
        header.add(recentLabel);
        header.add(Box.createVerticalStrut(6));

        content.add(header, BorderLayout.NORTH);

        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setFont(new Font("SansSerif", Font.PLAIN, 14));
        list.setFixedCellHeight(28);
        JScrollPane scroll = new JScrollPane(list);
        scroll.setPreferredSize(new Dimension(470, 220));
        scroll.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x55, 0x55, 0x58), 1),
                BorderFactory.createEmptyBorder(4, 4, 4, 4)));
        content.add(scroll, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));
        JButton tempBtn = new JButton("Temporary Project");
        JButton newBtn = new JButton("New Project");
        JButton openBtn = new JButton("Open");

        newBtn.addActionListener(e -> newProject());
        openBtn.addActionListener(e -> openSelected());
        tempBtn.addActionListener(e -> openTemporary());
        list.addListSelectionListener(e -> openBtn.setEnabled(list.getSelectedIndex() >= 0));
        list.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) openSelected();
            }
        });
        openBtn.setEnabled(false);

        buttons.add(tempBtn);
        buttons.add(newBtn);
        buttons.add(openBtn);
        content.add(buttons, BorderLayout.SOUTH);

        setContentPane(content);
        pack();
    }

    private void refreshProjects() {
        model.clear();
        try {
            if (Files.isDirectory(PROJECTS_DIR)) {
                try (var stream = Files.list(PROJECTS_DIR)) {
                    stream.filter(p -> p.toString().endsWith(".sluice"))
                          .sorted()
                          .forEach(p -> model.addElement(p.getFileName().toString()));
                }
            }
        } catch (Exception ignored) { }
    }

    private void newProject() {
        JFileChooser fc = new JFileChooser(PROJECTS_DIR.toFile());
        fc.setDialogTitle("Create New Sluice Project");
        fc.setFileFilter(new FileNameExtensionFilter("Sluice Project (*.sluice)", "sluice"));
        if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            File f = fc.getSelectedFile();
            if (!f.getName().endsWith(".sluice")) f = new File(f.getParentFile(), f.getName() + ".sluice");
            try {
                Files.createDirectories(PROJECTS_DIR);
                launchMainWindow(f.toPath());
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Failed to create project: " + ex.getMessage(),
                        "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void openSelected() {
        String name = list.getSelectedValue();
        if (name == null) return;
        launchMainWindow(PROJECTS_DIR.resolve(name));
    }

    private void openTemporary() {
        try {
            Path tmp = Files.createTempFile("sluice-temp-", ".sluice");
            launchMainWindow(tmp);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Failed to create temporary project: " + ex.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void launchMainWindow(Path projectPath) {
        dispose();
        new MainWindow(projectPath).setVisible(true);
    }
}
