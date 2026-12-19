package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.Hashtable;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.SpinnerNumberModel;

public final class ActiveScanConfigPanel extends JPanel {
    private static final Color ACCENT = new Color(0xFF, 0x66, 0x33);
    private final MainWindow main;

    public ActiveScanConfigPanel(MainWindow main) {
        this.main = main;
        setLayout(new BorderLayout());

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Scan Configuration", buildScanConfig());
        tabs.addTab("Insertion Points", buildInsertionPoints());
        tabs.addTab("Issues", buildIssueTypes());
        tabs.addTab("Resource Pool", buildResourcePool());
        add(tabs, BorderLayout.CENTER);
    }

    private JScrollPane buildScanConfig() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        addSectionHeader(panel, "Scan Speed");
        JPanel speedRow = new JPanel(new BorderLayout(8, 0));
        speedRow.setOpaque(false);
        speedRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 60));
        speedRow.setAlignmentX(0);

        JSlider speedSlider = new JSlider(1, 5, 3);
        speedSlider.setMajorTickSpacing(1);
        speedSlider.setPaintTicks(true);
        speedSlider.setPaintLabels(true);
        speedSlider.setSnapToTicks(true);
        Hashtable<Integer, JLabel> labels = new Hashtable<>();
        labels.put(1, makeSliderLabel("Thorough"));
        labels.put(2, makeSliderLabel("Normal"));
        labels.put(3, makeSliderLabel("Default"));
        labels.put(4, makeSliderLabel("Fast"));
        labels.put(5, makeSliderLabel("Fastest"));
        speedSlider.setLabelTable(labels);
        speedRow.add(speedSlider, BorderLayout.CENTER);
        panel.add(speedRow);
        panel.add(Box.createVerticalStrut(8));

        JLabel speedDesc = new JLabel("<html><i>Thorough: more payloads, slower. Fast: fewer payloads, quicker results.</i></html>");
        speedDesc.setFont(speedDesc.getFont().deriveFont(11f));
        speedDesc.setForeground(new Color(0x99, 0x99, 0x99));
        speedDesc.setAlignmentX(0);
        panel.add(speedDesc);
        panel.add(Box.createVerticalStrut(16));

        addSectionHeader(panel, "Scan Accuracy");
        JPanel accuracyRow = new JPanel(new BorderLayout(8, 0));
        accuracyRow.setOpaque(false);
        accuracyRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 60));
        accuracyRow.setAlignmentX(0);

        JSlider accuracySlider = new JSlider(1, 3, 2);
        accuracySlider.setMajorTickSpacing(1);
        accuracySlider.setPaintTicks(true);
        accuracySlider.setPaintLabels(true);
        accuracySlider.setSnapToTicks(true);
        Hashtable<Integer, JLabel> accLabels = new Hashtable<>();
        accLabels.put(1, makeSliderLabel("Minimize false negatives"));
        accLabels.put(2, makeSliderLabel("Normal"));
        accLabels.put(3, makeSliderLabel("Minimize false positives"));
        accuracySlider.setLabelTable(accLabels);
        accuracyRow.add(accuracySlider, BorderLayout.CENTER);
        panel.add(accuracyRow);
        panel.add(Box.createVerticalStrut(16));

        addSectionHeader(panel, "Handling of Application Errors");
        panel.add(makeCheckbox("Skip remaining insertion points if many errors detected", true));
        panel.add(makeCheckbox("Pause scan task if too many errors detected", true));
        panel.add(makeCheckbox("Follow redirects during scanning", true));
        panel.add(Box.createVerticalStrut(16));

        addSectionHeader(panel, "Scan Optimization");
        panel.add(makeCheckbox("Consolidate frequently occurring passive issues", true));
        panel.add(makeCheckbox("Skip checks in known safe scenarios", true));
        panel.add(makeCheckbox("Automatically maintain session during scan", true));

        panel.add(Box.createVerticalGlue());
        return new JScrollPane(panel);
    }

    private JScrollPane buildInsertionPoints() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        addSectionHeader(panel, "Insertion Point Types");
        JLabel desc = new JLabel("<html>Select which parts of requests should be tested with payloads during active scanning.</html>");
        desc.setFont(desc.getFont().deriveFont(12f));
        desc.setForeground(new Color(0xAA, 0xAA, 0xAA));
        desc.setAlignmentX(0);
        panel.add(desc);
        panel.add(Box.createVerticalStrut(8));

        panel.add(makeCheckbox("URL parameter values", true));
        panel.add(makeCheckbox("Body parameter values", true));
        panel.add(makeCheckbox("Cookie values", true));
        panel.add(makeCheckbox("URL path folders", true));
        panel.add(makeCheckbox("URL path filename", true));
        panel.add(makeCheckbox("HTTP header values", false));
        panel.add(makeCheckbox("AMF parameter values", false));
        panel.add(makeCheckbox("XML element body", true));
        panel.add(makeCheckbox("XML element attribute values", true));
        panel.add(makeCheckbox("JSON values", true));
        panel.add(makeCheckbox("Multipart parameter values", true));
        panel.add(makeCheckbox("Entire body", false));
        panel.add(Box.createVerticalStrut(16));

        addSectionHeader(panel, "Nested Insertion Points");
        panel.add(makeCheckbox("URL-decode parameter values before analysis", true));
        panel.add(makeCheckbox("Base64-decode parameter values before analysis", true));
        panel.add(makeCheckbox("Parse JSON within parameter values", true));
        panel.add(makeCheckbox("Parse XML within parameter values", true));
        panel.add(Box.createVerticalStrut(16));

        addSectionHeader(panel, "Insertion Point Locations per Request");
        JPanel maxRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        maxRow.setOpaque(false);
        maxRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        maxRow.setAlignmentX(0);
        maxRow.add(new JLabel("Maximum insertion points per request:"));
        maxRow.add(new JSpinner(new SpinnerNumberModel(50, 1, 500, 5)));
        panel.add(maxRow);

        panel.add(Box.createVerticalGlue());
        return new JScrollPane(panel);
    }

    private JScrollPane buildIssueTypes() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        addSectionHeader(panel, "SQL Injection");
        panel.add(makeCheckbox("Error-based SQL injection", true));
        panel.add(makeCheckbox("Boolean-based blind SQL injection", true));
        panel.add(makeCheckbox("Time-based blind SQL injection", true));
        panel.add(makeCheckbox("UNION-based SQL injection", true));
        panel.add(makeCheckbox("Stacked queries SQL injection", true));
        panel.add(Box.createVerticalStrut(8));

        addSectionHeader(panel, "Cross-Site Scripting (XSS)");
        panel.add(makeCheckbox("Reflected XSS", true));
        panel.add(makeCheckbox("Stored XSS", true));
        panel.add(makeCheckbox("DOM-based XSS", true));
        panel.add(makeCheckbox("XSS in HTTP headers", true));
        panel.add(Box.createVerticalStrut(8));

        addSectionHeader(panel, "Command Injection");
        panel.add(makeCheckbox("OS command injection", true));
        panel.add(makeCheckbox("OS command injection (blind)", true));
        panel.add(Box.createVerticalStrut(8));

        addSectionHeader(panel, "File Path Traversal");
        panel.add(makeCheckbox("File path traversal", true));
        panel.add(makeCheckbox("File inclusion (local)", true));
        panel.add(makeCheckbox("File inclusion (remote)", true));
        panel.add(Box.createVerticalStrut(8));

        addSectionHeader(panel, "XML/XXE");
        panel.add(makeCheckbox("XML external entity injection", true));
        panel.add(makeCheckbox("XML injection", true));
        panel.add(Box.createVerticalStrut(8));

        addSectionHeader(panel, "Server-Side");
        panel.add(makeCheckbox("Server-side request forgery (SSRF)", true));
        panel.add(makeCheckbox("Server-side template injection (SSTI)", true));
        panel.add(makeCheckbox("Server-side code injection", true));
        panel.add(makeCheckbox("Expression language injection", true));
        panel.add(Box.createVerticalStrut(8));

        addSectionHeader(panel, "HTTP / Protocol");
        panel.add(makeCheckbox("HTTP header injection", true));
        panel.add(makeCheckbox("HTTP request smuggling", true));
        panel.add(makeCheckbox("HTTP response splitting", true));
        panel.add(Box.createVerticalStrut(8));

        addSectionHeader(panel, "Client-Side / Other");
        panel.add(makeCheckbox("Open redirect", true));
        panel.add(makeCheckbox("Cross-origin resource sharing", true));
        panel.add(makeCheckbox("Clickjacking", true));
        panel.add(makeCheckbox("Content type mismatch", true));
        panel.add(makeCheckbox("Input validation issues", true));
        panel.add(makeCheckbox("Information disclosure", true));

        // Select All / Deselect All
        JPanel selectBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        selectBar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
        selectBar.setAlignmentX(0);
        JButton selectAll = new JButton("Select All");
        selectAll.addActionListener(e -> setAllCheckboxes(panel, true));
        JButton deselectAll = new JButton("Deselect All");
        deselectAll.addActionListener(e -> setAllCheckboxes(panel, false));
        selectBar.add(selectAll);
        selectBar.add(deselectAll);
        panel.add(Box.createVerticalStrut(8));
        panel.add(selectBar);

        panel.add(Box.createVerticalGlue());
        return new JScrollPane(panel);
    }

    private JScrollPane buildResourcePool() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        addSectionHeader(panel, "Resource Pool Configuration");
        JLabel desc = new JLabel("<html>Configure how Sluice manages concurrent connections during scanning to avoid overloading the target.</html>");
        desc.setFont(desc.getFont().deriveFont(12f));
        desc.setForeground(new Color(0xAA, 0xAA, 0xAA));
        desc.setAlignmentX(0);
        panel.add(desc);
        panel.add(Box.createVerticalStrut(12));

        addSpinnerRow(panel, "Maximum concurrent requests:", 10, 1, 100);
        addSpinnerRow(panel, "Delay between requests (ms):", 0, 0, 10000);
        addSpinnerRow(panel, "Number of retries on network failure:", 2, 0, 10);
        addSpinnerRow(panel, "Timeout per request (seconds):", 30, 1, 300);
        panel.add(Box.createVerticalStrut(16));

        addSectionHeader(panel, "Throttle");
        panel.add(makeCheckbox("Throttle requests when errors detected", true));
        panel.add(makeCheckbox("Automatically adjust request rate based on target speed", true));
        panel.add(Box.createVerticalStrut(16));

        addSectionHeader(panel, "Connection Settings");
        panel.add(makeCheckbox("Use HTTP keep-alive", true));
        panel.add(makeCheckbox("Pipeline requests where possible", false));
        panel.add(makeCheckbox("Follow redirects (up to 10)", true));

        panel.add(Box.createVerticalGlue());
        return new JScrollPane(panel);
    }

    private void addSectionHeader(JPanel panel, String title) {
        panel.add(Box.createVerticalStrut(8));
        JLabel label = new JLabel(title);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 13f));
        label.setAlignmentX(0);
        panel.add(label);
        panel.add(Box.createVerticalStrut(4));
    }

    private JCheckBox makeCheckbox(String text, boolean selected) {
        JCheckBox cb = new JCheckBox(text, selected);
        cb.setFont(cb.getFont().deriveFont(12f));
        cb.setAlignmentX(0);
        cb.setMaximumSize(new Dimension(Integer.MAX_VALUE, 24));
        return cb;
    }

    private JLabel makeSliderLabel(String text) {
        JLabel l = new JLabel(text);
        l.setFont(l.getFont().deriveFont(10f));
        return l;
    }

    private void addSpinnerRow(JPanel panel, String label, int value, int min, int max) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        row.setOpaque(false);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        row.setAlignmentX(0);
        JLabel lbl = new JLabel(label);
        lbl.setFont(lbl.getFont().deriveFont(12f));
        row.add(lbl);
        row.add(new JSpinner(new SpinnerNumberModel(value, min, max, 1)));
        panel.add(row);
    }

    private void setAllCheckboxes(JPanel panel, boolean selected) {
        for (java.awt.Component c : panel.getComponents()) {
            if (c instanceof JCheckBox cb) cb.setSelected(selected);
        }
    }
}
