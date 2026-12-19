package dev.sluice.app;

import com.formdev.flatlaf.FlatDarkLaf;
import java.awt.Color;
import java.awt.Font;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

public final class Sluice {
    private static final Color ACCENT = new Color(0xFF, 0x66, 0x33);
    private static final Color ACCENT_DARK = new Color(0xCC, 0x52, 0x29);
    private static final Color ROW_ALT = new Color(0x2D, 0x2D, 0x30);

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            FlatDarkLaf.setup();

            UIManager.put("TitlePane.unifiedBackground", true);

            UIManager.put("Component.focusColor", ACCENT);
            UIManager.put("Component.focusWidth", 1);
            UIManager.put("Button.arc", 6);
            UIManager.put("Component.arc", 6);
            UIManager.put("TextComponent.arc", 6);
            UIManager.put("ProgressBar.arc", 6);
            UIManager.put("CheckBox.arc", 4);

            UIManager.put("Component.accentColor", ACCENT);
            UIManager.put("Button.default.background", ACCENT);
            UIManager.put("Button.default.foreground", Color.WHITE);
            UIManager.put("Button.default.focusedBackground", ACCENT_DARK);
            UIManager.put("Button.default.hoverBackground", ACCENT_DARK);

            UIManager.put("TabbedPane.selectedBackground", new Color(0x3C, 0x3C, 0x3E));
            UIManager.put("TabbedPane.underlineColor", ACCENT);
            UIManager.put("TabbedPane.hoverColor", new Color(0x45, 0x45, 0x48));
            UIManager.put("TabbedPane.showTabSeparators", true);

            UIManager.put("Table.alternateRowColor", ROW_ALT);
            UIManager.put("Table.showHorizontalLines", false);
            UIManager.put("Table.showVerticalLines", false);
            UIManager.put("Table.intercellSpacing", new java.awt.Dimension(0, 0));
            UIManager.put("TableHeader.separatorColor", new Color(0x55, 0x55, 0x58));

            UIManager.put("List.selectionBackground", ACCENT_DARK);
            UIManager.put("List.selectionForeground", Color.WHITE);
            UIManager.put("Tree.selectionBackground", ACCENT_DARK);
            UIManager.put("Tree.selectionForeground", Color.WHITE);
            UIManager.put("Table.selectionBackground", ACCENT_DARK);
            UIManager.put("Table.selectionForeground", Color.WHITE);

            UIManager.put("ToggleButton.selectedBackground", ACCENT);
            UIManager.put("ToggleButton.selectedForeground", Color.WHITE);

            UIManager.put("ScrollBar.thumbArc", 999);
            UIManager.put("ScrollBar.thumbInsets", new java.awt.Insets(2, 2, 2, 2));
            UIManager.put("ScrollBar.width", 10);

            UIManager.put("ToolBar.separatorColor", new Color(0x55, 0x55, 0x58));

            UIManager.put("defaultFont", new Font("SansSerif", Font.PLAIN, 13));

            new ProjectSelectionDialog().setVisible(true);
        });
    }
}
