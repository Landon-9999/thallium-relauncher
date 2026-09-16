package me.eigenraven.lwjgl3ify.startupdialog;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.dnd.Clipboard;
import org.eclipse.swt.dnd.TextTransfer;
import org.eclipse.swt.dnd.Transfer;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.*;

public final class LogConsole {

    public static void open(InputStream stdout, InputStream stderr, Process process) throws Exception {
        open(stdout, stderr, process, null);
    }

    public static void open(InputStream stdout, InputStream stderr, Process process, String gate) throws Exception {
        ArrayBlockingQueue<String> queue = new ArrayBlockingQueue<>(256);
        AtomicBoolean closed = new AtomicBoolean();
        AtomicBoolean dropped = new AtomicBoolean();
        AtomicInteger readers = new AtomicInteger(2);
        pump(stdout, queue, closed, dropped, readers);
        pump(stderr, queue, closed, dropped, readers);
        if (gate != null) {
            Path stateFile = Path.of(gate);
            while (process.isAlive()) {
                String state = Files.exists(stateFile) ? Files.readString(stateFile, StandardCharsets.UTF_8) : "";
                if (state.equals("ready")) break;
                if (state.equals("exited")) {
                    closed.set(true);
                    queue.clear();
                    process.waitFor();
                    return;
                }
                process.waitFor(100, java.util.concurrent.TimeUnit.MILLISECONDS);
            }
            if (Files.exists(stateFile) && Files.readString(stateFile, StandardCharsets.UTF_8).equals("exited")) {
                closed.set(true);
                queue.clear();
                return;
            }
        }
        Display display = new Display();
        try {
            Shell shell = new Shell(display, SWT.SHELL_TRIM);
            shell.setText("lwjgl3ify log");
            GridLayout layout = new GridLayout(1, false);
            layout.marginWidth = 20;
            layout.marginHeight = 20;
            layout.verticalSpacing = 12;
            shell.setLayout(layout);
            Label status = new Label(shell, SWT.NONE);
            status.setText("Minecraft is running. Closing this window does not stop the game.");
            status.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
            StyledText log = new StyledText(shell, SWT.READ_ONLY | SWT.MULTI | SWT.V_SCROLL | SWT.H_SCROLL | SWT.BORDER);
            log.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
            Composite typography = new Composite(shell, SWT.NONE);
            typography.setLayout(new GridLayout(2, false));
            Label fontLabel = new Label(typography, SWT.NONE);
            fontLabel.setText("Font size");
            Spinner fontSize = new Spinner(typography, SWT.BORDER);
            fontSize.setMinimum(8);
            fontSize.setMaximum(32);
            org.eclipse.swt.graphics.FontData[] fontData = log.getFont().getFontData();
            fontSize.setSelection(fontData[0].getHeight());
            org.eclipse.swt.graphics.Font[] ownedFont = new org.eclipse.swt.graphics.Font[1];
            fontSize.addListener(SWT.Modify, event -> {
                for (org.eclipse.swt.graphics.FontData data : fontData) data.setHeight(fontSize.getSelection());
                org.eclipse.swt.graphics.Font replacement = new org.eclipse.swt.graphics.Font(display, fontData);
                log.setFont(replacement);
                if (ownedFont[0] != null) ownedFont[0].dispose();
                ownedFont[0] = replacement;
            });
            shell.addListener(SWT.Dispose, event -> {
                if (ownedFont[0] != null) ownedFont[0].dispose();
            });
            Composite actions = new Composite(shell, SWT.NONE);
            actions.setLayout(new GridLayout(7, false));
            actions.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
            Button follow = new Button(actions, SWT.CHECK);
            follow.setText("Follow log");
            follow.setSelection(true);
            Button wrap = new Button(actions, SWT.CHECK);
            wrap.setText("Wrap lines");
            wrap.setSelection(true);
            log.setWordWrap(true);
            wrap.addListener(SWT.Selection, event -> log.setWordWrap(wrap.getSelection()));
            button(actions, "Copy", () -> {
                Clipboard clipboard = new Clipboard(display);
                try {
                    String selection = log.getSelectionText();
                    String contents = selection.isEmpty() ? log.getText() : selection;
                    if (!contents.isEmpty()) clipboard.setContents(new Object[] { contents }, new Transfer[] { TextTransfer.getInstance() });
                } finally { clipboard.dispose(); }
            });
            button(actions, "Save visible log", () -> {
                FileDialog picker = new FileDialog(shell, SWT.SAVE);
                picker.setFileName("lwjgl3ify-console.log");
                picker.setOverwrite(true);
                String file = picker.open();
                if (file != null) {
                    try { Files.writeString(Path.of(file), log.getText(), StandardCharsets.UTF_8); }
                    catch (Exception failure) { status.setText(failure.toString()); }
                }
            });
            button(actions, "Clear", () -> log.setText(""));
            Button stop = button(actions, "Stop game", () -> {
                MessageBox confirm = new MessageBox(shell, SWT.ICON_WARNING | SWT.YES | SWT.NO);
                confirm.setText("Stop Minecraft?");
                confirm.setMessage("This forcibly stops Minecraft. Unsaved world changes can be lost.\n\nStop the game?");
                if (confirm.open() == SWT.YES) process.destroyForcibly();
            });
            button(actions, "Close", shell::close);
            Runnable update = new Runnable() {
                private boolean reportedExit;
                public void run() {
                    if (shell.isDisposed()) return;
                    StringBuilder batch = new StringBuilder();
                    if (dropped.getAndSet(false)) batch.append("\n[Console display dropped output during a burst; check Minecraft's log files.]\n");
                    for (int i = 0; i < 32; i++) {
                        String chunk = queue.poll();
                        if (chunk == null) break;
                        batch.append(chunk);
                    }
                    if (batch.length() > 0) {
                        int top = log.getTopIndex();
                        log.append(batch.toString());
                        if (log.getCharCount() > 1024 * 1024) log.replaceTextRange(0, log.getCharCount() - 768 * 1024, "");
                        if (follow.getSelection()) log.setTopIndex(Math.max(0, log.getLineCount() - 1));
                        else log.setTopIndex(Math.min(top, log.getLineCount() - 1));
                    }
                    if (!process.isAlive() && readers.get() == 0 && queue.isEmpty() && !reportedExit) {
                        reportedExit = true;
                        status.setText("Minecraft exited with code " + process.exitValue() + ".");
                        log.append("\n[Process exited with code " + process.exitValue() + "]\n");
                        stop.setEnabled(false);
                    }
                    display.timerExec(100, this);
                }
            };
            shell.setSize(900, 560);
            shell.open();
            update.run();
            while (!shell.isDisposed()) {
                if (!display.readAndDispatch()) display.sleep();
            }
        } finally {
            closed.set(true);
            queue.clear();
            display.dispose();
        }
        process.waitFor();
    }

    private static Button button(Composite parent, String text, Runnable action) {
        Button button = new Button(parent, SWT.PUSH);
        button.setText(text);
        button.addListener(SWT.Selection, event -> action.run());
        return button;
    }

    private static void pump(InputStream input, ArrayBlockingQueue<String> queue, AtomicBoolean closed, AtomicBoolean dropped, AtomicInteger readers) {
        Thread thread = new Thread(() -> {
            try (InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
                char[] buffer = new char[4096];
                int count;
                while ((count = reader.read(buffer)) >= 0) {
                    if (!closed.get() && !queue.offer(new String(buffer, 0, count))) dropped.set(true);
                }
            } catch (Exception ignored) {
            } finally { readers.decrementAndGet(); }
        }, "lwjgl3ify console reader");
        thread.setDaemon(true);
        thread.start();
    }
}
