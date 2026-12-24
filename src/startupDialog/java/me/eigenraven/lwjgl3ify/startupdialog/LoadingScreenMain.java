package me.eigenraven.lwjgl3ify.startupdialog;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Font;
import org.eclipse.swt.graphics.FontData;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.ProgressBar;
import org.eclipse.swt.widgets.Shell;

public final class LoadingScreenMain {

    final Shell shell;
    private final Label introduction;
    private boolean shown;

    public static void main(String[] args) {
        try {
            Path stateFile = Path.of(args[0]);
            if (!Files.isRegularFile(stateFile)) return;
            Display display = new Display();
            try {
                LoadingScreenMain loading = new LoadingScreenMain(display);
                Files.deleteIfExists(stateFile.resolveSibling("pending"));
                loading.follow(stateFile);
            } finally {
                display.dispose();
            }
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.exit(1);
        }
    }

    LoadingScreenMain(Display display) {
        shell = new Shell(display, SWT.DIALOG_TRIM);
        StartupDialogMain.setWindowIcon(shell);
        shell.setText("Thallium Relauncher");
        GridLayout layout = new GridLayout(1, false);
        layout.marginWidth = 28;
        layout.marginHeight = 24;
        layout.verticalSpacing = 14;
        shell.setLayout(layout);

        Label heading = new Label(shell, SWT.WRAP);
        heading.setText("Starting Minecraft");
        FontData[] headingData = heading.getFont().getFontData();
        for (FontData data : headingData) {
            data.setHeight(data.getHeight() + 8);
            data.setStyle(SWT.BOLD);
        }
        Font headingFont = new Font(display, headingData);
        shell.addDisposeListener(event -> headingFont.dispose());
        heading.setFont(headingFont);
        heading.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        introduction = new Label(shell, SWT.WRAP);
        introduction.setText("Checking launch settings...");
        introduction.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        ProgressBar progress = new ProgressBar(shell, SWT.HORIZONTAL | SWT.INDETERMINATE);
        progress.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        shell.setSize(480, shell.computeSize(480, SWT.DEFAULT).y);
        Rectangle monitor = display.getPrimaryMonitor().getClientArea();
        shell.setLocation(
            monitor.x + Math.max(0, (monitor.width - shell.getSize().x) / 2),
            monitor.y + Math.max(0, (monitor.height - shell.getSize().y) / 2));
    }

    void show() {
        shell.setVisible(true);
        if (!shown) {
            shown = true;
            StartupDialogMain.requestForeground(shell);
        }
    }

    void follow(Path stateFile) throws IOException {
        Display display = shell.getDisplay();
        Runnable poll = new Runnable() {
            private String previous;
            private ProcessHandle owner;

            @Override
            public void run() {
                if (shell.isDisposed()) return;
                try {
                    String state = Files.readString(stateFile);
                    if (!state.equals(previous)) {
                        int separator = state.indexOf(' ');
                        long pid = Long.parseLong(state.substring(separator + 1));
                        if (owner == null || owner.pid() != pid) owner = ProcessHandle.of(pid).orElse(null);
                        previous = state;
                        if (state.startsWith("paused ")) {
                            shell.setVisible(false);
                        } else if (owner != null) {
                            introduction.setText(
                                state.startsWith("starting ") ? "Preparing to launch..." : "Initializing Forge. Please wait.");
                            if (!shell.getVisible()) show();
                        }
                    }
                    if ((owner == null || !owner.isAlive()) && state.equals(Files.readString(stateFile))) {
                        shell.dispose();
                        return;
                    }
                    display.timerExec(100, this);
                } catch (NoSuchFileException finished) {
                    shell.dispose();
                } catch (IOException failure) {
                    throw new UncheckedIOException(failure);
                }
            }
        };
        try {
            poll.run();
            while (!shell.isDisposed()) {
                if (!display.readAndDispatch()) display.sleep();
            }
        } finally {
            Files.deleteIfExists(stateFile.resolveSibling("state.tmp"));
            Files.deleteIfExists(stateFile);
            try {
                Files.deleteIfExists(stateFile.getParent());
            } catch (DirectoryNotEmptyException settingsStillOpen) {}
        }
    }
}
