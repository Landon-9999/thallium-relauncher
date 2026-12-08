package me.eigenraven.lwjgl3ify.relauncher;

import java.awt.Component;
import java.awt.Image;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.Locale;

import javax.swing.ImageIcon;
import javax.swing.JDialog;
import javax.swing.JOptionPane;

public final class SwingForeground {

    private static final boolean WINDOWS = System.getProperty("os.name", "")
        .toLowerCase(Locale.ROOT)
        .startsWith("windows");

    private static final Image ICON = new ImageIcon(SwingForeground.class.getResource("/assets/lwjgl3ify/logo.png")).getImage();

    private SwingForeground() {}

    static void requestOnOpen(Window window) {
        window.setIconImage(ICON);
        if (!WINDOWS) return;
        window.addWindowListener(new WindowAdapter() {

            @Override
            public void windowOpened(WindowEvent event) {
                Window opened = event.getWindow();
                opened.removeWindowListener(this);
                if (opened.isShowing()) opened.toFront();
            }
        });
    }

    public static void showMessageDialog(Component parent, Object message, String title, int messageType) {
        JOptionPane pane = new JOptionPane(message, messageType, JOptionPane.DEFAULT_OPTION);
        JDialog dialog = pane.createDialog(parent, title);
        try {
            requestOnOpen(dialog);
            pane.selectInitialValue();
            dialog.setVisible(true);
        } finally {
            dialog.dispose();
        }
    }
}
