package dev.sluice.app.tools;

import dev.sluice.app.MainWindow;
import java.awt.BorderLayout;
import java.awt.Font;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

public final class DashboardPanel extends JPanel {
    private final JLabel statusLabel = new JLabel("Starting...");
    private final JTextArea eventLog = new JTextArea();

    public DashboardPanel(MainWindow main) {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("Dashboard");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 18f));
        top.add(title);
        statusLabel.setFont(statusLabel.getFont().deriveFont(Font.PLAIN, 13f));
        top.add(statusLabel);
        add(top, BorderLayout.NORTH);

        eventLog.setEditable(false);
        eventLog.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        add(new JScrollPane(eventLog), BorderLayout.CENTER);
    }

    public void setStatus(String text) { statusLabel.setText(text); }

    public void log(String line) {
        eventLog.append(line + "\n");
        eventLog.setCaretPosition(eventLog.getDocument().getLength());
    }
}
