package me.eigenraven.lwjgl3ify.relauncher;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JTextArea;
import javax.swing.SwingWorker;

public final class JavaRequiredDialog {

    private final JDialog dialog = new JDialog(null, "Thallium Relauncher", Dialog.ModalityType.APPLICATION_MODAL);
    private final JTextArea status = new JTextArea();
    private final JButton choose = new JButton("Choose existing Java");
    private final JButton rescan = new JButton("Rescan");
    private boolean accepted;
    private Runnable cancelDownload;
    private boolean closeAfterDownload;
    private long operation;

    public static boolean selectInstallation(List<Path> installs, String selected) {
        if (installs.isEmpty()) return false;
        try {
            selected = JvmLocator.resolveExecutable(Paths.get(selected))
                .toString();
        } catch (Exception ignored) {}
        String[] cache = installs.stream()
            .map(Path::toString)
            .toArray(String[]::new);
        return selectInstallation(
            cache,
            Math.max(
                0,
                Arrays.asList(cache)
                    .indexOf(selected)));
    }

    private static boolean selectInstallation(String[] installs, int selected) {
        RelauncherConfig.ConfigObject config = RelauncherConfig.config;
        String[] previousCache = config.javaInstallationsCache;
        int previousSelection = config.javaInstallation;
        config.javaInstallationsCache = installs;
        config.javaInstallation = selected;
        try {
            RelauncherConfig.save();
        } catch (RuntimeException failure) {
            config.javaInstallationsCache = previousCache;
            config.javaInstallation = previousSelection;
            throw failure;
        }
        return true;
    }

    public static boolean show() {
        JavaRequiredDialog screen = new JavaRequiredDialog();
        screen.dialog.setVisible(true);
        return screen.accepted;
    }

    private JavaRequiredDialog() {
        SwingForeground.requestOnOpen(dialog);
        dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        dialog.addWindowListener(new WindowAdapter() {

            @Override
            public void windowClosing(WindowEvent event) {
                close();
            }

            @Override
            public void windowClosed(WindowEvent event) {
                if (cancelDownload != null) cancelDownload.run();
            }
        });
        JPanel content = new JPanel(new BorderLayout(0, 18));
        content.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));
        JLabel heading = new JLabel("Java 21 or newer is required");
        heading.setFont(
            heading.getFont()
                .deriveFont(Font.BOLD, 20f));
        content.add(heading, BorderLayout.NORTH);
        JPanel body = new JPanel(new BorderLayout(0, 16));
        JTextArea explanation = text(
            "No supported Java installation was found.\n\n" + "Minimum: Java 21\nRecommended: Amazon Corretto 25\n\n"
                + "Install a version below automatically, or choose an existing Java installation.");
        body.add(explanation, BorderLayout.NORTH);
        JPanel downloads = new JPanel(new GridLayout(1, 3, 12, 12));
        JButton recommended = null;
        for (int version : new int[] { 21, 25, 27 }) {
            JButton download = new JButton("Install Corretto " + version);
            download.setToolTipText(
                "Download, verify, and install Amazon Corretto " + version
                    + " automatically"
                    + (version == 25 ? " (recommended)" : ""));
            download.addActionListener(event -> download(version));
            downloads.add(download);
            if (version == 25) recommended = download;
        }
        JPanel downloadOptions = new JPanel(new BorderLayout(0, 8));
        downloadOptions.add(downloads, BorderLayout.CENTER);
        JButton help = new JButton("<html><u>Downloads / help</u></html>");
        help.setBorderPainted(false);
        help.setContentAreaFilled(false);
        help.setToolTipText("Open the official Amazon Corretto downloads and help page in your browser");
        help.addActionListener(event -> openHelp());
        JPanel downloadHelp = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        downloadHelp.add(help);
        downloadHelp.add(new JLabel(" — Installs and selects Java automatically."));
        downloadOptions.add(downloadHelp, BorderLayout.SOUTH);
        body.add(downloadOptions, BorderLayout.CENTER);
        JPanel actions = new JPanel(new GridLayout(1, 3, 12, 12));
        choose.addActionListener(event -> choose());
        rescan.addActionListener(event -> scan(null));
        JButton exit = new JButton("Exit");
        exit.addActionListener(event -> close());
        actions.add(choose);
        actions.add(rescan);
        actions.add(exit);
        body.add(actions, BorderLayout.SOUTH);
        content.add(body, BorderLayout.CENTER);
        configureText(status);
        status.setRows(5);
        content.add(status, BorderLayout.SOUTH);
        dialog.setContentPane(content);
        dialog.setMinimumSize(new Dimension(600, 350));
        dialog.pack();
        dialog.setLocationRelativeTo(null);
        dialog.getRootPane()
            .setDefaultButton(recommended);
    }

    private void choose() {
        JFileChooser picker = new JFileChooser() {

            @Override
            protected JDialog createDialog(Component parent) {
                JDialog chooser = super.createDialog(parent);
                SwingForeground.requestOnOpen(chooser);
                return chooser;
            }
        };
        picker.setDialogTitle("Choose a Java installation folder or executable");
        picker.setFileSelectionMode(JFileChooser.FILES_AND_DIRECTORIES);
        if (picker.showOpenDialog(dialog) == JFileChooser.APPROVE_OPTION) scan(picker.getSelectedFile());
    }

    private void scan(File selected) {
        final long request = ++operation;
        choose.setEnabled(false);
        rescan.setEnabled(false);
        status.setText("Looking for Java 21 or newer...");
        new SwingWorker<List<Path>, Void>() {

            private String preferred = "";

            @Override
            protected List<Path> doInBackground() throws Exception {
                List<String> candidates = new ArrayList<>(
                    Arrays.asList(RelauncherConfig.config.javaInstallationsCache));
                if (selected != null) {
                    Path executable = JvmLocator.resolveExecutable(selected.toPath());
                    if (!JvmLocator.isSupportedJavaExecutable(executable)) {
                        throw new IllegalArgumentException(
                            "That installation cannot run Java 21 or newer. Choose another Java installation.");
                    }
                    preferred = executable.toString();
                    candidates.add(preferred);
                }
                return JvmLocator.detectJavaInstalls(candidates);
            }

            @Override
            protected void done() {
                if (!dialog.isDisplayable() || request != operation) return;
                choose.setEnabled(true);
                rescan.setEnabled(true);
                try {
                    if (selectInstallation(get(), preferred)) {
                        accepted = true;
                        close();
                    } else {
                        status.setText(
                            "No Java 21 or newer installation found. Install Corretto automatically above, or choose an existing Java installation.");
                    }
                } catch (InterruptedException failure) {
                    Thread.currentThread()
                        .interrupt();
                    close();
                } catch (ExecutionException failure) {
                    status.setText(
                        "Could not use that Java installation: " + failure.getCause()
                            .getMessage());
                } catch (CancellationException ignored) {} catch (RuntimeException failure) {
                    status.setText(failure.getMessage());
                }
            }
        }.execute();
    }

    private void close() {
        if (cancelDownload != null) {
            closeAfterDownload = true;
            cancelDownload.run();
        } else {
            dialog.dispose();
        }
    }

    private void download(int version) {
        final CorrettoDownload transfer;
        try {
            transfer = CorrettoDownload.forPlatform(version);
        } catch (IllegalArgumentException failure) {
            status.setText(
                "No automatic Corretto " + version
                    + " installation is available for this platform. "
                    + "Use the Downloads / help link below the install buttons.\n"
                    + failure.getMessage());
            return;
        }
        String existing = Arrays.stream(RelauncherConfig.config.javaInstallationsCache)
            .filter(path -> JvmLocator.javaMajor(path) == version)
            .findFirst()
            .orElse(null);
        String message = "Download, verify and install Amazon Corretto " + version
            + ", then select it for this instance?\n\nSource: "
            + transfer.uri;
        if (existing != null) {
            message = "Java " + version
                + " is already installed:\n"
                + existing
                + "\n\nYou can select the existing installation instead.\n\n"
                + message;
        }
        if (SwingForeground.showConfirmDialog(
            dialog,
            message,
            "Confirm Amazon Corretto installation",
            JOptionPane.YES_NO_OPTION,
            existing == null ? JOptionPane.QUESTION_MESSAGE : JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION)
            return;
        final Path target = transfer.targetPath();
        final long request = ++operation;
        final AtomicBoolean cancelled = new AtomicBoolean();
        choose.setEnabled(false);
        rescan.setEnabled(false);
        final JDialog progress = new JDialog(dialog, "Installing Amazon Corretto " + version, true);
        SwingForeground.requestOnOpen(progress);
        progress.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setBorder(BorderFactory.createEmptyBorder(18, 18, 18, 18));
        content.add(new JLabel(transfer.fileName), BorderLayout.NORTH);
        JPanel details = new JPanel(new BorderLayout(0, 8));
        final JLabel bytes = new JLabel("Connecting...");
        final JProgressBar bar = new JProgressBar(0, 1000);
        bar.setIndeterminate(true);
        details.add(bytes, BorderLayout.NORTH);
        details.add(bar, BorderLayout.CENTER);
        content.add(details, BorderLayout.CENTER);
        final JButton cancel = new JButton("Cancel");
        content.add(cancel, BorderLayout.SOUTH);
        progress.setContentPane(content);
        progress.setMinimumSize(new Dimension(440, 160));
        progress.pack();
        progress.setLocationRelativeTo(dialog);
        cancelDownload = () -> {
            cancelled.set(true);
            cancel.setEnabled(false);
            bytes.setText("Cancelling installation; waiting for cleanup...");
            transfer.cancel();
        };
        cancel.addActionListener(event -> { if (cancelDownload != null) cancelDownload.run(); });
        progress.addWindowListener(new WindowAdapter() {

            @Override
            public void windowClosing(WindowEvent event) {
                if (cancelDownload != null) cancelDownload.run();
            }
        });
        status.setText("Installing Amazon Corretto " + version + ". Download archive:\n" + target);
        new SwingWorker<List<Path>, long[]>() {

            private Path installed;

            @Override
            protected List<Path> doInBackground() throws Exception {
                installed = transfer.install((downloaded, total) -> publish(new long[] { downloaded, total }));
                if (cancelled.get()) throw new CancellationException();
                installed = JvmLocator.resolveExecutable(installed);
                List<String> candidates = new ArrayList<>(
                    Arrays.asList(RelauncherConfig.config.javaInstallationsCache));
                candidates.add(installed.toString());
                publish(new long[] { -2, -2 });
                List<Path> installs = JvmLocator.detectJavaInstalls(candidates);
                if (cancelled.get()) throw new CancellationException();
                if (!installs.contains(installed)) {
                    throw new IOException(
                        "The installed Java executable was not found in the refreshed Java list: " + installed);
                }
                return installs;
            }

            @Override
            protected void process(List<long[]> updates) {
                if (cancelled.get() || !progress.isDisplayable()) return;
                long[] latest = updates.get(updates.size() - 1);
                long downloaded = latest[0];
                long total = latest[1];
                bar.setIndeterminate(total <= 0);
                if (downloaded == -1 && total == -1) {
                    bytes.setText("Extracting and validating Java...");
                } else if (downloaded == -2 && total == -2) {
                    bytes.setText("Refreshing Java installations...");
                } else {
                    if (total > 0) bar.setValue((int) Math.min(1000, (double) downloaded / total * 1000));
                    bytes
                        .setText(total >= 0 ? downloaded + " / " + total + " bytes" : downloaded + " bytes downloaded");
                }
            }

            @Override
            protected void done() {
                cancelDownload = null;
                progress.dispose();
                if (!dialog.isDisplayable() || request != operation) return;
                choose.setEnabled(true);
                rescan.setEnabled(true);
                if (closeAfterDownload) {
                    dialog.dispose();
                    return;
                }
                try {
                    List<Path> installs = get();
                    if (cancelled.get()) throw new CancellationException();
                    int selection = installs.indexOf(installed);
                    if (selection < 0) {
                        throw new IllegalStateException(
                            "The installed Java executable is missing from the refreshed Java list.");
                    }
                    selectInstallation(
                        installs.stream()
                            .map(Path::toString)
                            .toArray(String[]::new),
                        selection);
                    accepted = true;
                    dialog.dispose();
                } catch (InterruptedException failure) {
                    Thread.currentThread()
                        .interrupt();
                    status.setText(
                        "Could not read the installation result. The previous Java selection was kept.\nArchive: "
                            + target);
                } catch (CancellationException failure) {
                    status.setText("Installation cancelled. The previous Java selection was kept.");
                } catch (ExecutionException failure) {
                    Throwable cause = failure.getCause();
                    if (cancelled.get() || cause instanceof CancellationException) {
                        status.setText("Installation cancelled. The previous Java selection was kept.");
                    } else {
                        status.setText(
                            "Could not install or select Amazon Corretto " + version
                                + ": "
                                + cause
                                + "\nThe previous Java selection was kept. Retry installation, or use the Downloads / help link."
                                + "\nArchive: "
                                + target);
                    }
                } catch (RuntimeException failure) {
                    status.setText(
                        "Could not select the installed Java: " + failure
                            + "\nThe previous Java selection was kept.\nArchive: "
                            + target);
                }
            }
        }.execute();
        progress.setVisible(true);
    }

    private void openHelp() {
        final String url = CorrettoDownload.HELP_URL;
        status.setText(
            "Opening the official Corretto downloads and help page. The install buttons download, verify, and install Java automatically.");
        new SwingWorker<Void, Void>() {

            @Override
            protected Void doInBackground() throws Exception {
                if (!Desktop.isDesktopSupported() || !Desktop.getDesktop()
                    .isSupported(Desktop.Action.BROWSE)) {
                    throw new IllegalStateException("Browser unavailable");
                }
                Desktop.getDesktop()
                    .browse(URI.create(url));
                return null;
            }

            @Override
            protected void done() {
                if (!dialog.isDisplayable()) return;
                try {
                    get();
                } catch (InterruptedException failure) {
                    Thread.currentThread()
                        .interrupt();
                } catch (ExecutionException failure) {
                    status.setText("Open this address in your browser:\n" + url);
                }
            }
        }.execute();
    }

    private static JTextArea text(String value) {
        JTextArea area = new JTextArea(value);
        configureText(area);
        return area;
    }

    private static void configureText(JTextArea area) {
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setOpaque(false);
        area.setFont(new JLabel().getFont());
    }
}
