package me.eigenraven.lwjgl3ify.relauncher;

import static me.eigenraven.lwjgl3ify.relauncher.TranslationsBundle.*;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dialog;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.net.URI;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.ResourceBundle;
import java.util.concurrent.ExecutionException;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JTextArea;
import javax.swing.SwingWorker;

public final class JavaRequiredDialog {

    private final ResourceBundle strings = ResourceBundle.getBundle(TranslationsBundle.class.getName());
    private final JDialog dialog = new JDialog(
        null,
        strings.getString(KEY_SETTINGS_HEADER),
        Dialog.ModalityType.APPLICATION_MODAL);
    private final JButton install = new JButton(strings.getString(KEY_JAVA_SETUP_INSTALL));
    private final JButton choose = new JButton(strings.getString(KEY_JAVA_SETUP_CHOOSE));
    private final JButton cancel = new JButton(strings.getString(KEY_CANCEL));
    private final JButton manual = new JButton("<html><u>" + strings.getString(KEY_JAVA_SETUP_MANUAL) + "</u></html>");
    private final JTextArea status = text("");
    private final JProgressBar progressBar = new JProgressBar(0, 1000);
    private final CardLayout actionLayout = new CardLayout();
    private final JPanel actions = new JPanel(actionLayout);
    private CorrettoDownload download;
    private boolean cancelled;
    private boolean closing;
    private boolean accepted;

    public static boolean selectInstallation(List<Path> installs, String selected) {
        if (installs.isEmpty()) return false;
        int selection = 0;
        if (selected != null && !selected.isEmpty()) {
            try {
                selection = Math.max(0, installs.indexOf(JvmLocator.resolveExecutable(Paths.get(selected))));
            } catch (IOException | InvalidPathException ignored) {}
        }
        saveSelection(
            installs.stream()
                .map(Path::toString)
                .toArray(String[]::new),
            selection);
        return true;
    }

    private static void saveSelection(String[] installs, int selected) {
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
                closing = true;
                if (download == null) dialog.dispose();
                else cancelDownload();
            }
        });
        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        JPanel header = new JPanel(new BorderLayout(0, 8));
        JLabel heading = new JLabel(strings.getString(KEY_JAVA_SETUP_HEADING));
        heading.setFont(
            heading.getFont()
                .deriveFont(Font.BOLD, 20f));
        header.add(heading, BorderLayout.NORTH);
        JTextArea description = text(strings.getString(KEY_JAVA_SETUP_DESCRIPTION));
        description.setFocusable(false);
        header.add(description, BorderLayout.CENTER);
        content.add(header, BorderLayout.NORTH);

        manual.setBorder(BorderFactory.createEmptyBorder(2, 0, 2, 0));
        manual.setContentAreaFilled(false);
        manual.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        manual.addActionListener(event -> openHelp());
        manual.setVisible(false);
        status.setVisible(false);
        JPanel feedback = new JPanel(new BorderLayout(0, 4));
        feedback.add(status, BorderLayout.NORTH);
        feedback.add(manual, BorderLayout.LINE_START);
        content.add(feedback, BorderLayout.CENTER);

        JPanel options = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 0));
        install.addActionListener(event -> install());
        choose.addActionListener(event -> choose());
        options.add(install);
        options.add(choose);
        actions.add(options, "options");
        JPanel downloading = new JPanel(new BorderLayout(10, 0));
        cancel.addActionListener(event -> cancelDownload());
        downloading.add(progressBar, BorderLayout.CENTER);
        downloading.add(cancel, BorderLayout.LINE_END);
        actions.add(downloading, "download");
        content.add(actions, BorderLayout.SOUTH);

        dialog.setContentPane(content);
        dialog.getRootPane()
            .setDefaultButton(install);
        dialog.pack();
        dialog.setLocationRelativeTo(null);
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
        picker.setDialogTitle(strings.getString(KEY_JAVA_SETUP_PICKER));
        picker.setFileSelectionMode(JFileChooser.FILES_AND_DIRECTORIES);
        if (picker.showOpenDialog(dialog) != JFileChooser.APPROVE_OPTION) return;
        final Path selected = picker.getSelectedFile()
            .toPath();
        new Selection() {

            @Override
            protected Path doInBackground() throws IOException {
                Path executable = JvmLocator.resolveExecutable(selected);
                if (!JvmLocator.isSupportedJavaExecutable(executable)) {
                    throw new IOException(strings.getString(KEY_JAVA_SETUP_INVALID));
                }
                return executable;
            }
        }.start(KEY_JAVA_SETUP_CHECKING);
    }

    private void install() {
        final CorrettoDownload transfer;
        try {
            transfer = CorrettoDownload.forPlatform(25);
        } catch (IllegalArgumentException failure) {
            showFailure(failure, true);
            return;
        }
        download = transfer;
        cancelled = false;
        cancel.setEnabled(true);
        progressBar.setValue(0);
        progressBar.setIndeterminate(true);
        actionLayout.show(actions, "download");
        new Selection() {

            @Override
            protected Path doInBackground() throws IOException {
                return transfer.install((bytes, total) -> publish(new long[] { bytes, total }));
            }

            @Override
            protected void process(List<long[]> updates) {
                if (cancelled || download != transfer) return;
                long[] latest = updates.get(updates.size() - 1);
                long bytes = latest[0];
                long total = latest[1];
                progressBar.setIndeterminate(total <= 0);
                if (bytes < 0) {
                    status.setText(strings.getString(KEY_JAVA_SETUP_EXTRACTING));
                } else if (total > 0) {
                    progressBar.setValue((int) Math.min(1000, (double) bytes / total * 1000));
                    status.setText(String.format(strings.getString(KEY_JAVA_SETUP_BYTES), bytes, total));
                } else {
                    status.setText(String.format(strings.getString(KEY_JAVA_SETUP_BYTES_UNKNOWN), bytes));
                }
            }
        }.start(KEY_JAVA_SETUP_CONNECTING);
    }

    private void cancelDownload() {
        if (cancelled) return;
        cancelled = true;
        cancel.setEnabled(false);
        status.setText(strings.getString(KEY_JAVA_SETUP_CANCELLING));
        download.cancel();
    }

    private abstract class Selection extends SwingWorker<Path, long[]> {

        void start(String statusKey) {
            install.setEnabled(false);
            choose.setEnabled(false);
            manual.setVisible(false);
            showStatus(strings.getString(statusKey));
            execute();
        }

        @Override
        protected void done() {
            boolean installing = download != null;
            download = null;
            if (closing || !dialog.isDisplayable()) {
                dialog.dispose();
                return;
            }
            progressBar.setIndeterminate(false);
            actionLayout.show(actions, "options");
            install.setEnabled(true);
            choose.setEnabled(true);
            if (installing && cancelled) {
                showStatus(strings.getString(KEY_JAVA_SETUP_CANCELLED));
                return;
            }
            try {
                Path executable = get();
                saveSelection(new String[] { executable.toString() }, 0);
                accepted = true;
                dialog.dispose();
            } catch (InterruptedException failure) {
                Thread.currentThread()
                    .interrupt();
                dialog.dispose();
            } catch (ExecutionException failure) {
                showFailure(failure.getCause(), installing);
            } catch (RuntimeException failure) {
                showFailure(failure, false);
            }
        }
    }

    private void showFailure(Throwable failure, boolean installing) {
        String detail = failure.getLocalizedMessage();
        manual.setVisible(installing);
        showStatus(
            String.format(
                strings.getString(installing ? KEY_JAVA_SETUP_FAILED : KEY_JAVA_SETUP_SELECTION_FAILED),
                detail == null ? failure.toString() : detail));
    }

    private void showStatus(String message) {
        status.setText(message);
        status.setVisible(true);
        dialog.pack();
    }

    private void openHelp() {
        final String url = CorrettoDownload.HELP_URL;
        showStatus(String.format(strings.getString(KEY_JAVA_SETUP_URL), url));
        Thread browser = new Thread(() -> {
            try {
                Desktop.getDesktop()
                    .browse(URI.create(url));
            } catch (IOException | UnsupportedOperationException | SecurityException failure) {
                Relauncher.logger.warn("Could not open {} in the browser", url, failure);
            }
        }, "Corretto download link");
        browser.setDaemon(true);
        browser.start();
    }

    private static JTextArea text(String value) {
        JTextArea area = new JTextArea(value, 0, 38);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setOpaque(false);
        area.setFont(new JLabel().getFont());
        area.setSize(area.getPreferredSize().width, Short.MAX_VALUE);
        return area;
    }
}
