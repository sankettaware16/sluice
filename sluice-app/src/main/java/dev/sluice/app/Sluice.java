package dev.sluice.app;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/** Sluice entry point. Launches to the project selection dialog. */
public final class Sluice {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            FlatDarkLaf.setup();
            UIManager.put("TitlePane.unifiedBackground", true);
            new ProjectSelectionDialog().setVisible(true);
        });
    }
}
