package me.eigenraven.lwjgl3ify.startupdialog;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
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

    public static void main(String[] args) {
        try {
            Path stateFile = Path.of(args[0]);
            ProcessHandle owner = ProcessHandle.of(Long.parseLong(args[1]))
                .orElse(null);
            String initialState = readState(stateFile);
            if (owner == null || !owner.isAlive() || initialState == null || "finished".equals(initialState)) return;

            Display display = new Display();
            try {
                Shell shell = new Shell(display, SWT.DIALOG_TRIM);
                StartupDialogMain.setWindowIcon(shell);
                shell.setText("Thallium Relauncher");
                GridLayout layout = new GridLayout(1, false);
                layout.marginWidth = 28;
                layout.marginHeight = 24;
                layout.verticalSpacing = 14;
                shell.setLayout(layout);

                Label heading = new Label(shell, SWT.WRAP);
                heading.setText("Starting Minecraft");
                FontData[] headingData = heading.getFont()
                    .getFontData();
                for (FontData data : headingData) {
                    data.setHeight(data.getHeight() + 8);
                    data.setStyle(SWT.BOLD);
                }
                Font headingFont = new Font(display, headingData);
                display.disposeExec(headingFont::dispose);
                heading.setFont(headingFont);
                heading.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

                Label introduction = new Label(shell, SWT.WRAP);
                introduction.setText("Initializing Forge. Please wait.");
                introduction.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

                ProgressBar progress = new ProgressBar(shell, SWT.HORIZONTAL | SWT.INDETERMINATE);
                progress.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
                shell.setSize(480, shell.computeSize(480, SWT.DEFAULT).y);
                Rectangle monitor = display.getPrimaryMonitor()
                    .getClientArea();
                shell.setLocation(
                    monitor.x + Math.max(0, (monitor.width - shell.getSize().x) / 2),
                    monitor.y + Math.max(0, (monitor.height - shell.getSize().y) / 2));

                Runnable poll = new Runnable() {
                    private boolean shown;

                    @Override
                    public void run() {
                        if (shell.isDisposed()) return;
                        try {
                            String state = readState(stateFile);
                            if (!owner.isAlive() || state == null || "finished".equals(state)) {
                                shell.dispose();
                                return;
                            }
                            if ("loading".equals(state) && !shell.getVisible()) {
                                shell.setVisible(true);
                                if (!shown) {
                                    shown = true;
                                    StartupDialogMain.requestForeground(shell);
                                }
                            } else if ("paused".equals(state) && shell.getVisible()) {
                                shell.setVisible(false);
                            }
                            display.timerExec(100, this);
                        } catch (IOException failure) {
                            throw new UncheckedIOException(failure);
                        }
                    }
                };
                poll.run();
                while (!shell.isDisposed()) {
                    if (!display.readAndDispatch()) display.sleep();
                }
            } finally {
                display.dispose();
            }
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.exit(1);
        }
    }

    private static String readState(Path stateFile) throws IOException {
        try {
            return Files.readString(stateFile, StandardCharsets.UTF_8)
                .trim();
        } catch (NoSuchFileException missing) {
            return null;
        }
    }
}
