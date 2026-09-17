package me.eigenraven.lwjgl3ify.relauncher;

import java.awt.BorderLayout;
import java.awt.Desktop;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.io.File;
import java.net.URI;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.SwingWorker;

public final class JavaRequiredDialog {

    private static final String DOWNLOAD_URL = "https://docs.aws.amazon.com/corretto/latest/corretto-25-ug/downloads-list.html";
    private final JDialog dialog = new JDialog(null, "Thallium Relauncher", Dialog.ModalityType.APPLICATION_MODAL);
    private final JTextArea status = new JTextArea("After installing Java, choose Rescan to continue.");
    private final JButton choose = new JButton("Choose existing Java");
    private final JButton rescan = new JButton("Rescan");
    private boolean accepted;

    public static boolean selectInstallation(List<Path> installs, String selected) {
        if (installs.isEmpty()) return false;
        try {
            selected = JvmLocator.resolveExecutable(Paths.get(selected))
                .toString();
        } catch (Exception ignored) {}
        RelauncherConfig.ConfigObject config = RelauncherConfig.config;
        config.javaInstallationsCache = installs.stream()
            .map(Path::toString)
            .toArray(String[]::new);
        config.javaInstallation = Math.max(
            0,
            Arrays.asList(config.javaInstallationsCache)
                .indexOf(selected));
        RelauncherConfig.save();
        return true;
    }

    public static boolean show() {
        JavaRequiredDialog screen = new JavaRequiredDialog();
        screen.dialog.setVisible(true);
        return screen.accepted;
    }

    private JavaRequiredDialog() {
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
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
                + "Download the recommended version, or choose an existing Java installation.");
        body.add(explanation, BorderLayout.NORTH);
        JPanel actions = new JPanel(new GridLayout(2, 2, 12, 12));
        JButton download = new JButton("Download recommended Java");
        download.setToolTipText("Open the Amazon Corretto 25 download page in your browser");
        download.addActionListener(event -> download());
        choose.addActionListener(event -> choose());
        rescan.addActionListener(event -> scan(null));
        JButton exit = new JButton("Exit");
        exit.addActionListener(event -> dialog.dispose());
        actions.add(download);
        actions.add(choose);
        actions.add(rescan);
        actions.add(exit);
        body.add(actions, BorderLayout.CENTER);
        content.add(body, BorderLayout.CENTER);
        configureText(status);
        status.setRows(3);
        content.add(status, BorderLayout.SOUTH);
        dialog.setContentPane(content);
        dialog.setMinimumSize(new Dimension(600, 350));
        dialog.pack();
        dialog.setLocationRelativeTo(null);
        dialog.getRootPane()
            .setDefaultButton(download);
    }

    private void choose() {
        JFileChooser picker = new JFileChooser();
        picker.setDialogTitle("Choose a Java installation folder or executable");
        picker.setFileSelectionMode(JFileChooser.FILES_AND_DIRECTORIES);
        if (picker.showOpenDialog(dialog) == JFileChooser.APPROVE_OPTION) scan(picker.getSelectedFile());
    }

    private void scan(File selected) {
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
                if (!dialog.isDisplayable()) return;
                choose.setEnabled(true);
                rescan.setEnabled(true);
                try {
                    if (selectInstallation(get(), preferred)) {
                        accepted = true;
                        dialog.dispose();
                    } else {
                        status.setText(
                            "No Java 21 or newer installation found. Install Corretto 25, then rescan or choose its installation folder.");
                    }
                } catch (InterruptedException failure) {
                    Thread.currentThread()
                        .interrupt();
                    dialog.dispose();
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

    private void download() {
        status.setText("Install Amazon Corretto 25 from the download page, then choose Rescan.");
        new SwingWorker<Void, Void>() {

            @Override
            protected Void doInBackground() throws Exception {
                if (!Desktop.isDesktopSupported() || !Desktop.getDesktop()
                    .isSupported(Desktop.Action.BROWSE)) {
                    throw new IllegalStateException("Browser unavailable");
                }
                Desktop.getDesktop()
                    .browse(URI.create(DOWNLOAD_URL));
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
                    status.setText("Open this address in your browser:\n" + DOWNLOAD_URL);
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
