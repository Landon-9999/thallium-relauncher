package me.eigenraven.lwjgl3ify.relauncher;

import java.awt.BasicStroke;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.net.URI;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import org.apache.commons.lang3.StringUtils;

import com.github.weisj.darklaf.LafManager;
import com.github.weisj.darklaf.theme.spec.ColorToneRule;
import com.github.weisj.darklaf.theme.spec.ContrastRule;
import com.github.weisj.darklaf.theme.spec.PreferredThemeStyle;
import com.google.common.base.Throwables;

public class RelauncherUserInterface {

    private final Relauncher relauncher;
    private boolean swingInitialized = false;
    public boolean runClicked = false;

    public RelauncherUserInterface(Relauncher relauncher) {
        this.relauncher = relauncher;
    }

    static JButton browserLink(String text, String title, String url) {
        JButton link = browserButton("<html><u>" + text + "</u></html>", title, url);
        link.setBorder(BorderFactory.createEmptyBorder(2, 5, 2, 5));
        link.setContentAreaFilled(false);
        link.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return link;
    }

    static JButton wikiButton(String topic, String url) {
        JButton wiki = browserButton("Wiki", "Wiki: " + topic, url);
        wiki.setIcon(BookIcon.INSTANCE);
        return wiki;
    }

    private enum BookIcon implements Icon {
        INSTANCE;

        private final int[] xPoints = { 9, 6, 2, 2, 6, 9, 12, 16, 16, 12, 9, 9 };
        private final int[] yPoints = { 5, 3, 3, 14, 14, 16, 14, 14, 3, 3, 5, 16 };
        private final BasicStroke stroke = new BasicStroke(1.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);

        @Override
        public int getIconWidth() {
            return 18;
        }

        @Override
        public int getIconHeight() {
            return 18;
        }

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(component.getForeground());
                g.setStroke(stroke);
                g.translate(x, y);
                g.drawPolyline(xPoints, yPoints, xPoints.length);
            } finally {
                g.dispose();
            }
        }
    }

    private static JButton browserButton(String text, String title, String url) {
        JButton link = new JButton(text);
        link.setToolTipText(title);
        link.getAccessibleContext().setAccessibleName(title);
        link.addActionListener(event -> {
            Thread browser = new Thread(() -> {
                try {
                    Desktop.getDesktop().browse(URI.create(url));
                } catch (IOException | UnsupportedOperationException | SecurityException failure) {
                    Relauncher.logger.warn("Could not open {} in the browser", url, failure);
                    SwingUtilities.invokeLater(() -> {
                        if (link.isShowing())
                            SwingForeground.showMessageDialog(link, url, title, JOptionPane.INFORMATION_MESSAGE);
                    });
                }
            }, "Open browser link");
            browser.setDaemon(true);
            browser.start();
        });
        return link;
    }

    private static void showError(String message, String topic, String url) {
        JButton help = wikiButton(topic, url);
        help.setHorizontalAlignment(JButton.LEADING);
        SwingForeground.showMessageDialog(
            null,
            new Object[] { message, help },
            "Thallium Relauncher",
            JOptionPane.ERROR_MESSAGE);
    }

    private void initSwingIfNeeded() {
        if (swingInitialized) return;
        swingInitialized = true;
        final ClassLoader original = Thread.currentThread()
            .getContextClassLoader();
        final ClassLoader mcLoader = RelauncherUserInterface.class.getClassLoader();
        Thread.currentThread()
            .setContextClassLoader(mcLoader);
        try {
            System.setProperty("awt.useSystemAAFontSettings", "on");
            LafManager.installTheme(new PreferredThemeStyle(ContrastRule.STANDARD, ColorToneRule.DARK));
        } catch (Exception e) {
            Relauncher.logger.warn("Could not initialize DarkLaf GUI theme", e);
        }
        Thread.currentThread()
            .setContextClassLoader(original);
    }

    private void invokeOnSwingThread(boolean wait, Runnable runnable) {
        try {
            if (wait) SwingUtilities.invokeAndWait(runnable);
            else SwingUtilities.invokeLater(runnable);
        } catch (InterruptedException e) {
            Thread.currentThread()
                .interrupt();
        } catch (InvocationTargetException e) {
            throw Throwables.propagate(e.getCause());
        }
    }

    public void downloadWithGui(Downloader dler, String javaPath) {
        final FutureTask<Void> download = new FutureTask<>(() -> {
            dler.runDownloads(javaPath);
            return null;
        });
        invokeOnSwingThread(true, () -> {
            initSwingIfNeeded();

            final int totalTasks = dler.remainingTasks();
            final JDialog progressDialog = new JDialog(
                null,
                "Thallium Relauncher",
                Dialog.ModalityType.APPLICATION_MODAL);
            progressDialog.setMinimumSize(new Dimension(400, 128));
            progressDialog.setSize(new Dimension(400, 128));
            progressDialog.setLocationRelativeTo(null);
            progressDialog.setResizable(false);
            progressDialog.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);

            final ProgressDialog dialogContent = new ProgressDialog();
            dialogContent.loadTranslations();
            progressDialog.add(dialogContent.panel);

            dialogContent.progressBar.setMinimum(0);
            dialogContent.progressBar.setMaximum(totalTasks);
            dialogContent.progressBar.setValue(0);
            dialogContent.cancelButton.addActionListener(al -> progressDialog.dispose());

            final Thread dlThread = new Thread(download, "Download thread");
            dlThread.setContextClassLoader(RelauncherUserInterface.class.getClassLoader());
            dlThread.setDaemon(true);

            final AtomicBoolean normallyTerminated = new AtomicBoolean(false);

            final Timer updater = new Timer(1000 / 120, al -> {
                final int remaining = dler.remainingTasks();
                dialogContent.progressBar.setValue(totalTasks - remaining);
                final String files = StringUtils.join(dler.busyDownloads, ", ");
                dialogContent.filesLabel.setText(files);
                if (download.isDone()) {
                    normallyTerminated.set(true);
                    progressDialog.dispose();
                }
            });
            updater.start();

            progressDialog.addWindowListener(new WindowAdapter() {

                @Override
                public void windowClosed(WindowEvent e) {
                    if (!normallyTerminated.get()) {
                        dler.cancelDownloads();
                        download.cancel(true);
                        relauncher.runtimeExit(1);
                    }
                }

                @Override
                public void windowOpened(WindowEvent e) {
                    dlThread.start();
                }
            });

            try {
                SwingForeground.requestOnOpen(progressDialog);
                progressDialog.setVisible(true);
            } finally {
                updater.stop();
            }
        });
        try {
            download.get();
        } catch (InterruptedException e) {
            dler.cancelDownloads();
            download.cancel(true);
            Thread.currentThread()
                .interrupt();
            throw new IllegalStateException("Interrupted while downloading required libraries", e);
        } catch (ExecutionException e) {
            final Throwable failure = e.getCause();
            invokeOnSwingThread(
                true,
                () -> showError(
                    "Could not download required libraries. The game will not start.\n\n" + failure.getMessage(),
                    "Library downloads",
                    Wiki.LIBRARY_DOWNLOADS));
            throw Throwables.propagate(failure);
        }
    }

    public void startSettingsIfNeeded() {
        runClicked = false;
        RelauncherConfig.ConfigObject config = RelauncherConfig.config;
        String selected = config.javaInstallation >= 0 && config.javaInstallation < config.javaInstallationsCache.length
            ? config.javaInstallationsCache[config.javaInstallation]
            : "";
        boolean reachedMenu = LaunchHistory.hasReachedMenu(RelauncherConfig.gameDirectory());
        boolean automatic = config.hideSettingsOnLaunch || (config.skipWelcomeAfterFirstSuccessfulLaunch && reachedMenu);
        boolean useSaved = automatic && JvmLocator.isSupportedInstallation(selected);
        if (!useSaved && !selectJava(config, selected)) return;

        String launchError = "";
        SystemMemory.LaunchReview savedReview = null;
        if (automatic) {
            try {
                savedReview = config.reviewLaunch();
                launchError = savedReview.warning;
                if (launchError.isEmpty()) {
                    runClicked = true;
                    return;
                }
            } catch (IllegalArgumentException | IOException failure) {
                launchError = failure.getMessage();
            }
            Relauncher.logger.warn("Cannot automatically launch with saved settings: {}", launchError);
            if (GraphicsEnvironment.isHeadless()) return;
            if (useSaved && !selectJava(config, selected)) return;
        }
        Boolean swtResult = SwtSettingsBridge.show(launchError, reachedMenu, savedReview);
        if (swtResult != null) {
            runClicked = swtResult;
            return;
        }
        showSettingsUnavailable();
    }

    private boolean selectJava(RelauncherConfig.ConfigObject config, String selected) {
        List<Path> installs = JvmLocator.detectJavaInstalls(Arrays.asList(config.javaInstallationsCache));
        if (JavaRequiredDialog.selectInstallation(installs, selected)) return true;
        if (GraphicsEnvironment.isHeadless()) {
            Relauncher.logger.error(
                "Java 25 or newer is required. Install Amazon Corretto 25 and configure its Java executable.");
            return false;
        }
        AtomicBoolean found = new AtomicBoolean(false);
        invokeOnSwingThread(true, () -> {
            initSwingIfNeeded();
            found.set(JavaRequiredDialog.show());
        });
        return found.get();
    }

    private void showSettingsUnavailable() {
        Path log = Paths.get("logs", "relauncher-settings.log")
            .toAbsolutePath();
        String message = "Thallium Relauncher could not open its welcome or settings window.\n\nLog: " + log
            + "\n\nIf your saved settings are correct, set hideSettingsOnLaunch to true in the relauncher config.";
        Relauncher.logger.error(message.replace('\n', ' '));
        if (GraphicsEnvironment.isHeadless()) return;
        invokeOnSwingThread(true, () -> {
            initSwingIfNeeded();
            showError(message, "Settings window", Wiki.MISSING_SETTINGS);
        });
    }
}
