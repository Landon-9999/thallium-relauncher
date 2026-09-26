package me.eigenraven.lwjgl3ify.startupdialog;

import java.io.BufferedWriter;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.LineStyleEvent;
import org.eclipse.swt.custom.StyleRange;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.dnd.Clipboard;
import org.eclipse.swt.dnd.TextTransfer;
import org.eclipse.swt.dnd.Transfer;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.Font;
import org.eclipse.swt.graphics.FontData;
import org.eclipse.swt.graphics.RGB;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.program.Program;
import org.eclipse.swt.widgets.*;

public final class LogConsole {

    private static final long STARTUP_GATE_TIMEOUT_SECONDS = 15;
    private static final int MAX_UPLOAD_BYTES = 10 * 1024 * 1024 - 1024;
    private static final int MAX_UPLOAD_LINES = 25_000;
    private static final Pattern UPLOAD_URL = Pattern.compile("\\\"url\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"");
    private static final Pattern UPLOAD_ERROR = Pattern.compile("\\\"error\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"");

    public static void open(InputStream stdout, InputStream stderr, Process process) throws Exception {
        open(stdout, stderr, process, null);
    }

    public static void open(InputStream stdout, InputStream stderr, Process process, String gate) throws Exception {
        ArrayBlockingQueue<LogChunk> queue = new ArrayBlockingQueue<>(256);
        AtomicBoolean closed = new AtomicBoolean();
        AtomicBoolean dropped = new AtomicBoolean();
        AtomicInteger readers = new AtomicInteger(2);
        CountDownLatch readersFinished = new CountDownLatch(2);
        Path transcriptPath = Path.of("logs", "thallium-relauncher-console.log")
            .toAbsolutePath();
        Transcript transcript = Transcript.open(transcriptPath);
        pump(stdout, false, queue, closed, dropped, readers, readersFinished, transcript);
        pump(stderr, true, queue, closed, dropped, readers, readersFinished, transcript);
        try {
            boolean waitingForReady = gate != null;
            Path stateFile = gate == null ? null : Path.of(gate);
            if (stateFile != null) {
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(STARTUP_GATE_TIMEOUT_SECONDS);
                while (process.isAlive() && System.nanoTime() < deadline) {
                    String state = state(stateFile);
                    if (state.equals("ready")) {
                        waitingForReady = false;
                        break;
                    }
                    if (state.equals("warning")) {
                        deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(STARTUP_GATE_TIMEOUT_SECONDS);
                    }
                    if (state.equals("exited")) {
                        closed.set(true);
                        queue.clear();
                        process.waitFor();
                        return;
                    }
                    process.waitFor(100, TimeUnit.MILLISECONDS);
                }
                if (state(stateFile).equals("exited")) {
                    closed.set(true);
                    queue.clear();
                    process.waitFor();
                    return;
                }
            }
            WindowClaim windowClaim = WindowClaim.create(transcriptPath.resolveSibling(".lwjgl3ify-console-owner"));
            if (windowClaim.replaced) Thread.sleep(600);
            openWindow(
                queue,
                closed,
                dropped,
                readers,
                process,
                stateFile,
                waitingForReady,
                transcriptPath,
                transcript.error,
                windowClaim);
            process.waitFor();
        } finally {
            closed.set(true);
            queue.clear();
            if (!process.isAlive()) readersFinished.await(5, TimeUnit.SECONDS);
            transcript.close();
        }
    }

    private static void openWindow(
        ArrayBlockingQueue<LogChunk> queue,
        AtomicBoolean closed,
        AtomicBoolean dropped,
        AtomicInteger readers,
        Process process,
        Path stateFile,
        boolean waitingForReady,
        Path transcriptPath,
        String transcriptError,
        WindowClaim windowClaim) throws Exception {
        Display display = new Display();
        try {
            Shell shell = new Shell(display, SWT.SHELL_TRIM);
            shell.setText("Thallium Relauncher log");
            GridLayout layout = new GridLayout(1, false);
            layout.marginWidth = 20;
            layout.marginHeight = 20;
            layout.verticalSpacing = 12;
            shell.setLayout(layout);
            Composite statusRow = new Composite(shell, SWT.NONE);
            GridLayout statusLayout = new GridLayout(2, false);
            statusLayout.marginWidth = 0;
            statusLayout.marginHeight = 0;
            statusLayout.horizontalSpacing = 10;
            statusRow.setLayout(statusLayout);
            statusRow.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
            Label stateLabel = new Label(statusRow, SWT.NONE);
            Label status = new Label(statusRow, SWT.WRAP);
            status.setText("Closing this window does not stop Minecraft."
                + (transcriptError == null ? "" : " " + transcriptError));
            status.setToolTipText("Full captured output: " + transcriptPath);
            status.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
            StyledText log = new StyledText(shell, SWT.READ_ONLY | SWT.MULTI | SWT.V_SCROLL | SWT.H_SCROLL | SWT.BORDER);
            log.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
            Palette palette = new Palette(display, log.getBackground().getRGB());
            List<TextRange> stderrRanges = new ArrayList<>();
            stateLabel.setText(waitingForReady ? "\u25cf Starting" : "\u25cf Running");
            stateLabel.setForeground(waitingForReady ? palette.warning : palette.running);
            log.addLineStyleListener(event -> styleLine(event, palette, stderrRanges));

            Composite toolbar = new Composite(shell, SWT.NONE);
            GridLayout toolbarLayout = new GridLayout(2, false);
            toolbarLayout.marginWidth = 0;
            toolbarLayout.marginHeight = 0;
            toolbar.setLayout(toolbarLayout);
            toolbar.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
            Composite options = new Composite(toolbar, SWT.NONE);
            GridLayout optionsLayout = new GridLayout(4, false);
            optionsLayout.marginWidth = 0;
            optionsLayout.marginHeight = 0;
            options.setLayout(optionsLayout);
            Label fontLabel = new Label(options, SWT.NONE);
            fontLabel.setText("Font");
            Spinner fontSize = new Spinner(options, SWT.BORDER);
            fontSize.setMinimum(8);
            fontSize.setMaximum(32);
            FontData[] fontData = log.getFont().getFontData();
            int initialFontSize = fontData.length == 0 ? 10 : fontData[0].getHeight();
            fontSize.setSelection(initialFontSize);
            Font[] ownedFont = { monospaceFont(display, initialFontSize) };
            log.setFont(ownedFont[0]);
            fontSize.addListener(SWT.Modify, event -> {
                Font replacement = monospaceFont(display, fontSize.getSelection());
                log.setFont(replacement);
                if (ownedFont[0] != null) ownedFont[0].dispose();
                ownedFont[0] = replacement;
            });
            Button follow = new Button(options, SWT.CHECK);
            follow.setText("Follow log");
            follow.setSelection(true);
            Button wrap = new Button(options, SWT.CHECK);
            wrap.setText("Wrap lines");
            wrap.setSelection(true);
            log.setWordWrap(true);
            wrap.addListener(SWT.Selection, event -> log.setWordWrap(wrap.getSelection()));
            Composite actions = new Composite(toolbar, SWT.NONE);
            GridLayout actionsLayout = new GridLayout(6, false);
            actionsLayout.marginWidth = 0;
            actionsLayout.marginHeight = 0;
            actions.setLayout(actionsLayout);
            actions.setLayoutData(new GridData(SWT.END, SWT.CENTER, true, false));
            button(actions, "Copy", () -> {
                String selection = log.getSelectionText();
                String contents = selection.isEmpty() ? log.getText() : selection;
                if (!contents.isEmpty()) copyToClipboard(display, contents);
            });
            Path latestLogPath = transcriptPath.resolveSibling("latest.log");
            Button upload = new Button(actions, SWT.PUSH);
            upload.setText("Upload log");
            upload.addListener(SWT.Selection, event -> {
                if (!Files.isRegularFile(latestLogPath)) {
                    status.setText("latest.log is not available yet.");
                    return;
                }
                MessageBox confirm = new MessageBox(shell, SWT.ICON_WARNING | SWT.YES | SWT.NO);
                confirm.setText("Upload latest.log?");
                confirm.setMessage(
                    "This sends logs/latest.log to mclo.gs and creates a public link.\n\nUpload the log?");
                if (confirm.open() != SWT.YES) return;
                upload.setEnabled(false);
                upload.setText("Uploading...");
                status.setText("Uploading latest.log to mclo.gs...");
                Thread uploader = new Thread(() -> {
                    try {
                        String url = uploadLog(latestLogPath);
                        display.asyncExec(() -> {
                            if (shell.isDisposed()) return;
                            copyToClipboard(display, url);
                            status.setText("Uploaded and copied: " + url);
                            Program.launch(url);
                            upload.setText("Upload log");
                            upload.setEnabled(true);
                        });
                    } catch (Exception failure) {
                        display.asyncExec(() -> {
                            if (shell.isDisposed()) return;
                            status.setText("Upload failed: " + failure.getMessage());
                            upload.setText("Upload log");
                            upload.setEnabled(true);
                        });
                    }
                }, "thallium relauncher log uploader");
                uploader.setDaemon(true);
                uploader.start();
            });
            upload.setToolTipText("Uploads logs/latest.log to mclo.gs and copies the public link");
            Button openFolder = button(actions, "Open folder", () -> {
                if (!Program.launch(transcriptPath.getParent().toString()))
                    status.setText("Could not open " + transcriptPath.getParent() + ".");
            });
            openFolder.setToolTipText(transcriptPath.getParent().toString());
            button(actions, "Clear", () -> {
                stderrRanges.clear();
                log.setText("");
            });
            Button stop = button(actions, "Stop game", () -> {
                MessageBox confirm = new MessageBox(shell, SWT.ICON_WARNING | SWT.YES | SWT.NO);
                confirm.setText("Stop Minecraft?");
                confirm.setMessage("This forcibly stops Minecraft. Unsaved world changes can be lost.\n\nStop the game?");
                if (confirm.open() == SWT.YES) process.destroyForcibly();
            });
            button(actions, "Close", shell::close);
            shell.addListener(SWT.Dispose, event -> {
                if (ownedFont[0] != null) ownedFont[0].dispose();
                palette.dispose();
            });
            final boolean[] starting = { waitingForReady };
            AnsiStripper[] ansiStrippers = { new AnsiStripper(), new AnsiStripper() };
            Runnable update = new Runnable() {
                private boolean reportedExit;
                private long nextOwnershipCheck;

                @Override
                public void run() {
                    if (shell.isDisposed()) return;
                    if (System.nanoTime() >= nextOwnershipCheck) {
                        nextOwnershipCheck = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(250);
                        if (!windowClaim.owned()) {
                            shell.dispose();
                            return;
                        }
                    }
                    if (starting[0] && stateFile != null) {
                        String state = state(stateFile);
                        if (state.equals("ready")) {
                            starting[0] = false;
                            stateLabel.setText("\u25cf Running");
                            stateLabel.setForeground(palette.running);
                        } else if (state.equals("warning")) {
                            stateLabel.setText("\u25cf Awaiting your choice");
                            stateLabel.setForeground(palette.warning);
                        } else if (state.equals("exited")) {
                            shell.dispose();
                            return;
                        }
                    }
                    StringBuilder batch = new StringBuilder();
                    List<TextRange> batchStderr = new ArrayList<>();
                    if (dropped.getAndSet(false)) batch
                        .append("\n[Console display dropped output during a burst; the complete capture is in ")
                        .append(transcriptPath)
                        .append(".]\n");
                    for (int i = 0; i < 32; i++) {
                        LogChunk chunk = queue.poll();
                        if (chunk == null) break;
                        String visible = ansiStrippers[chunk.stderr ? 1 : 0].strip(chunk.text);
                        int start = batch.length();
                        batch.append(visible);
                        if (chunk.stderr && !visible.isEmpty()) batchStderr.add(new TextRange(start, batch.length()));
                    }
                    if (batch.length() > 0) {
                        int top = log.getTopIndex();
                        int insertionStart = log.getCharCount();
                        log.append(batch.toString());
                        for (TextRange range : batchStderr)
                            addRange(stderrRanges, insertionStart + range.start, insertionStart + range.end);
                        if (log.getCharCount() > 1024 * 1024) {
                            int removed = log.getCharCount() - 768 * 1024;
                            log.replaceTextRange(0, removed, "");
                            shiftRanges(stderrRanges, removed);
                        }
                        log.redraw();
                        if (follow.getSelection()) log.setTopIndex(Math.max(0, log.getLineCount() - 1));
                        else log.setTopIndex(Math.min(top, log.getLineCount() - 1));
                    }
                    if (!process.isAlive() && readers.get() == 0 && queue.isEmpty() && !reportedExit) {
                        reportedExit = true;
                        int exitCode = process.exitValue();
                        stateLabel.setText("\u25cf Exited (code " + exitCode + ")");
                        stateLabel.setForeground(exitCode == 0 ? palette.muted : palette.error);
                        status.setText("The full log is saved at " + transcriptPath + ".");
                        log.append("\n[Process exited with code " + process.exitValue() + "]\n");
                        stop.setEnabled(false);
                    }
                    display.timerExec(100, this);
                }
            };
            shell.setSize(980, 620);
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
    }

    private static String state(Path stateFile) {
        try {
            return Files.isRegularFile(stateFile) ? new String(Files.readAllBytes(stateFile), StandardCharsets.UTF_8) : "";
        } catch (Exception ignored) {
            return "";
        }
    }

    private static final class WindowClaim {

        final Path path;
        final String token;
        final boolean replaced;

        private WindowClaim(Path path, String token, boolean replaced) {
            this.path = path;
            this.token = token;
            this.replaced = replaced;
        }

        static WindowClaim create(Path path) {
            String token = ProcessHandle.current().pid() + ":" + UUID.randomUUID();
            try {
                String previous = Files.isRegularFile(path)
                    ? new String(Files.readAllBytes(path), StandardCharsets.UTF_8)
                    : "";
                boolean replaced = ownerAlive(previous);
                Files.write(
                    path,
                    token.getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE);
                return new WindowClaim(path, token, replaced);
            } catch (Exception ignored) {
                return new WindowClaim(path, null, false);
            }
        }

        private static boolean ownerAlive(String owner) {
            int separator = owner.indexOf(':');
            if (separator <= 0) return false;
            try {
                return ProcessHandle.of(Long.parseLong(owner.substring(0, separator)))
                    .map(ProcessHandle::isAlive)
                    .orElse(false);
            } catch (Exception ignored) {
                return false;
            }
        }

        boolean owned() {
            if (token == null) return true;
            try {
                return token.equals(new String(Files.readAllBytes(path), StandardCharsets.UTF_8));
            } catch (Exception ignored) {
                return false;
            }
        }

    }

    private static Button button(Composite parent, String text, Runnable action) {
        Button button = new Button(parent, SWT.PUSH);
        button.setText(text);
        button.addListener(SWT.Selection, event -> action.run());
        return button;
    }

    private static void copyToClipboard(Display display, String contents) {
        Clipboard clipboard = new Clipboard(display);
        try {
            clipboard.setContents(new Object[] { contents }, new Transfer[] { TextTransfer.getInstance() });
        } finally {
            clipboard.dispose();
        }
    }

    private static String uploadLog(Path path) throws Exception {
        String content = uploadContent(path);
        String body = "{\"content\":\"" + escapeJson(content) + "\",\"source\":\"Thallium Relauncher\"}";
        HttpRequest request = HttpRequest.newBuilder(URI.create("https://api.mclo.gs/1/log"))
            .timeout(Duration.ofSeconds(30))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
            .build();
        HttpResponse<String> response = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build()
            .send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        Matcher url = UPLOAD_URL.matcher(response.body());
        if (response.statusCode() >= 200 && response.statusCode() < 300 && url.find()) return url.group(1);
        Matcher error = UPLOAD_ERROR.matcher(response.body());
        throw new IllegalStateException(error.find() ? error.group(1) : "mclo.gs returned HTTP " + response.statusCode());
    }

    private static String uploadContent(Path path) throws Exception {
        long size = Files.size(path);
        long start = Math.max(0, size - MAX_UPLOAD_BYTES);
        ByteBuffer bytes = ByteBuffer.allocate((int) (size - start));
        try (FileChannel channel = FileChannel.open(path, StandardOpenOption.READ)) {
            channel.position(start);
            while (bytes.hasRemaining() && channel.read(bytes) >= 0) {}
        }
        bytes.flip();
        String content = StandardCharsets.UTF_8.decode(bytes).toString();
        boolean shortened = start > 0;
        if (shortened) {
            int firstLine = content.indexOf('\n');
            if (firstLine >= 0) content = content.substring(firstLine + 1);
        }
        int lineBreaks = 0;
        int cut = 0;
        for (int i = content.length() - 1; i >= 0; i--) {
            if (content.charAt(i) == '\n' && ++lineBreaks == MAX_UPLOAD_LINES) {
                cut = i + 1;
                break;
            }
        }
        if (cut > 0) {
            content = content.substring(cut);
            shortened = true;
        }
        return shortened ? "[Earlier output omitted by Thallium Relauncher]\n" + content : content;
    }

    private static String escapeJson(String value) {
        StringBuilder escaped = new StringBuilder(value.length() + 256);
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            if (character == '"' || character == '\\') escaped.append('\\').append(character);
            else if (character == '\b') escaped.append("\\b");
            else if (character == '\f') escaped.append("\\f");
            else if (character == '\n') escaped.append("\\n");
            else if (character == '\r') escaped.append("\\r");
            else if (character == '\t') escaped.append("\\t");
            else if (character < 0x20) {
                escaped.append("\\u");
                escaped.append(Character.forDigit((character >> 12) & 0xf, 16));
                escaped.append(Character.forDigit((character >> 8) & 0xf, 16));
                escaped.append(Character.forDigit((character >> 4) & 0xf, 16));
                escaped.append(Character.forDigit(character & 0xf, 16));
            } else escaped.append(character);
        }
        return escaped.toString();
    }

    private static Font monospaceFont(Display display, int size) {
        return new Font(display, new FontData("Monospace", size, SWT.NORMAL));
    }

    private static void styleLine(LineStyleEvent event, Palette palette, List<TextRange> stderrRanges) {
        String line = event.lineText.toLowerCase(Locale.ROOT);
        int lineEnd = event.lineOffset + event.lineText.length();
        Color color = overlaps(stderrRanges, event.lineOffset, lineEnd) ? palette.error : null;
        if (color == null && (line.contains("/error]") || line.contains("[error]") || line.contains(" exception")
            || line.startsWith("exception") || line.contains(" fatal"))) color = palette.error;
        else if (color == null && (line.contains("/warn]") || line.contains("[warn]") || line.contains("[warning]")
            || line.contains(" warning"))) color = palette.warning;
        else if (color == null && (line.contains("/debug]") || line.contains("[debug]") || line.contains("/trace]")
            || line.contains("[trace]"))) color = palette.muted;
        if (color != null && !event.lineText.isEmpty())
            event.styles = new StyleRange[] { new StyleRange(event.lineOffset, event.lineText.length(), color, null) };
    }

    private static boolean overlaps(List<TextRange> ranges, int start, int end) {
        for (TextRange range : ranges) {
            if (range.start >= end) return false;
            if (range.end > start) return true;
        }
        return false;
    }

    private static void addRange(List<TextRange> ranges, int start, int end) {
        if (!ranges.isEmpty()) {
            TextRange last = ranges.get(ranges.size() - 1);
            if (start <= last.end) {
                last.end = Math.max(last.end, end);
                return;
            }
        }
        ranges.add(new TextRange(start, end));
    }

    private static void shiftRanges(List<TextRange> ranges, int removed) {
        ranges.removeIf(range -> range.end <= removed);
        for (TextRange range : ranges) {
            range.start = Math.max(0, range.start - removed);
            range.end -= removed;
        }
    }

    private static final class TextRange {

        int start;
        int end;

        TextRange(int start, int end) {
            this.start = start;
            this.end = end;
        }
    }

    private static final class Palette {

        final Color error;
        final Color warning;
        final Color running;
        final Color muted;

        Palette(Display display, RGB background) {
            boolean dark = background.red + background.green + background.blue < 384;
            error = new Color(display, dark ? new RGB(255, 130, 140) : new RGB(175, 25, 45));
            warning = new Color(display, dark ? new RGB(245, 195, 90) : new RGB(145, 90, 0));
            running = new Color(display, dark ? new RGB(115, 210, 140) : new RGB(20, 125, 55));
            muted = new Color(display, dark ? new RGB(155, 155, 155) : new RGB(105, 105, 105));
        }

        void dispose() {
            error.dispose();
            warning.dispose();
            running.dispose();
            muted.dispose();
        }
    }

    private static final class AnsiStripper {

        private static final int TEXT = 0;
        private static final int ESCAPE = 1;
        private static final int CSI = 2;
        private static final int OSC = 3;
        private static final int OSC_ESCAPE = 4;

        private int state;

        String strip(String input) {
            StringBuilder clean = new StringBuilder(input.length());
            for (int i = 0; i < input.length(); i++) {
                char character = input.charAt(i);
                if (state == TEXT) {
                    if (character == 0x1b) state = ESCAPE;
                    else clean.append(character);
                } else if (state == ESCAPE) {
                    if (character == '[') state = CSI;
                    else if (character == ']') state = OSC;
                    else state = TEXT;
                } else if (state == CSI) {
                    if (character >= 0x40 && character <= 0x7e) state = TEXT;
                } else if (state == OSC) {
                    if (character == 0x07) state = TEXT;
                    else if (character == 0x1b) state = OSC_ESCAPE;
                } else if (state == OSC_ESCAPE) {
                    state = character == '\\' ? TEXT : OSC;
                }
            }
            return clean.toString();
        }
    }

    private static void pump(
        InputStream input,
        boolean stderr,
        ArrayBlockingQueue<LogChunk> queue,
        AtomicBoolean closed,
        AtomicBoolean dropped,
        AtomicInteger readers,
        CountDownLatch readersFinished,
        Transcript transcript) {
        Thread thread = new Thread(() -> {
            try (InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
                char[] buffer = new char[4096];
                int count;
                while ((count = reader.read(buffer)) >= 0) {
                    String chunk = new String(buffer, 0, count);
                    transcript.write(chunk);
                    if (!closed.get() && !queue.offer(new LogChunk(chunk, stderr))) dropped.set(true);
                }
            } catch (Exception ignored) {
            } finally {
                readers.decrementAndGet();
                readersFinished.countDown();
            }
        }, "thallium relauncher console reader");
        thread.setDaemon(true);
        thread.start();
    }

    private static final class LogChunk {

        final String text;
        final boolean stderr;

        LogChunk(String text, boolean stderr) {
            this.text = text;
            this.stderr = stderr;
        }
    }

    private static final class Transcript {

        final BufferedWriter writer;
        final String error;

        private Transcript(BufferedWriter writer, String error) {
            this.writer = writer;
            this.error = error;
        }

        static Transcript open(Path path) {
            try {
                Files.createDirectories(path.getParent());
                return new Transcript(
                    Files.newBufferedWriter(
                        path,
                        StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE,
                        StandardOpenOption.TRUNCATE_EXISTING,
                        StandardOpenOption.WRITE),
                    null);
            } catch (Exception failure) {
                return new Transcript(null, "Could not capture the full console log: " + failure.getMessage());
            }
        }

        synchronized void write(String chunk) {
            if (writer == null) return;
            try {
                writer.write(chunk);
                writer.flush();
            } catch (Exception ignored) {}
        }

        synchronized void close() {
            if (writer == null) return;
            try {
                writer.close();
            } catch (Exception ignored) {}
        }
    }
}
