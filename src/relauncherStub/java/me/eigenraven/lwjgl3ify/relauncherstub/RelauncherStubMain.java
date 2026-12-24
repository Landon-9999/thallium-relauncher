package me.eigenraven.lwjgl3ify.relauncherstub;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

import me.eigenraven.lwjgl3ify.relauncher.SwingForeground;
import me.eigenraven.lwjgl3ify.startupdialog.StartupLoadingScreen;

public class RelauncherStubMain {

    public RelauncherStubMain() {}

    public int run(String[] args) throws Throwable {
        if (args.length < 4) throw new IllegalArgumentException("Missing relaunch arguments");
        final long parentPid = Long.parseLong(args[0]);
        final OutputMode mode = OutputMode.valueOf(args[1]);
        final String javaBinary = args[2];
        final String javaArgFile = args[3];
        new File(javaArgFile).deleteOnExit();
        final String gamescope = args.length > 4 ? args[4] : "";
        final String[] javaCmdline;
        if (gamescope.isEmpty()) {
            javaCmdline = new String[] { javaBinary, "@" + javaArgFile };
        } else {
            javaCmdline = new String[args.length - 1];
            javaCmdline[0] = gamescope;
            System.arraycopy(args, 5, javaCmdline, 1, args.length - 5);
            javaCmdline[javaCmdline.length - 3] = "--";
            javaCmdline[javaCmdline.length - 2] = javaBinary;
            javaCmdline[javaCmdline.length - 1] = "@" + javaArgFile;
        }
        if (mode != OutputMode.FORWARD) {
            final ProcessHandle myProcess = ProcessHandle.current();
            final ProcessHandle parentProcess = ProcessHandle.of(parentPid)
                .orElse(myProcess.parent().orElse(null));
            System.out.println("quit");
            if (parentProcess != null) {
                parentProcess.onExit().get();
            } else {
                Thread.sleep(1000);
            }
        }

        final ProcessBuilder childBuilder = new ProcessBuilder(javaCmdline);
        if (mode == OutputMode.FORWARD) childBuilder.redirectInput(ProcessBuilder.Redirect.INHERIT);
        final String renderDocLibrary = System.getenv("LWJGL3IFY_RENDERDOC_LIBRARY");
        if ("1".equals(System.getenv("LWJGL3IFY_RENDERDOC")) && renderDocLibrary != null && !renderDocLibrary.isBlank()) {
            final String existingPreload = childBuilder.environment().get("LD_PRELOAD");
            childBuilder.environment().put("LD_PRELOAD",
                existingPreload == null || existingPreload.isBlank() ? renderDocLibrary
                    : renderDocLibrary + File.pathSeparator + existingPreload);
        }

        final boolean wrapped = !gamescope.isEmpty();
        final Path session = mode == OutputMode.CONSOLE
            ? Files.createTempDirectory("lwjgl3ify-relaunch-session-") : null;
        final Path gate = session == null ? null : session.resolve("console.state");
        final Path shutdown = session == null ? null : session.resolve("shutdown.request");
        PrintStream capture = null;
        try {
            final PrintStream log;
            if (wrapped) {
                final Path logPath = Path.of("logs", "thallium-relauncher-process.log").toAbsolutePath();
                Files.createDirectories(logPath.getParent());
                Files.writeString(logPath, "Thallium Relauncher process log: " + Instant.now() + "\n", StandardCharsets.UTF_8);
                log = new PrintStream(Files.newOutputStream(logPath, StandardOpenOption.APPEND), true, StandardCharsets.UTF_8);
                capture = log;
                if (mode == OutputMode.FILE) {
                    childBuilder.redirectOutput(ProcessBuilder.Redirect.appendTo(logPath.toFile()));
                    childBuilder.redirectError(ProcessBuilder.Redirect.appendTo(logPath.toFile()));
                }
            } else {
                log = System.err;
                if (mode == OutputMode.FILE) {
                    childBuilder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
                    childBuilder.redirectError(ProcessBuilder.Redirect.DISCARD);
                } else if (mode == OutputMode.FORWARD) {
                    childBuilder.inheritIO();
                }
            }
            if (session != null) {
                childBuilder.environment().put("LWJGL3IFY_CONSOLE_GATE", gate.toString());
                childBuilder.environment().put("LWJGL3IFY_SHUTDOWN_REQUEST", shutdown.toString());
            }
            final Process child = childBuilder.start();
            Thread stdout = null;
            Thread stderr = null;
            if (mode == OutputMode.CONSOLE) {
                new GraphicalConsole(child.getInputStream(), child.getErrorStream(), child, gate,
                    () -> requestShutdown(shutdown, log), log);
            } else if (mode == OutputMode.FORWARD && wrapped) {
                stdout = forward(child.getInputStream(), System.out, log);
                stderr = forward(child.getErrorStream(), System.err, log);
            }
            final int result = child.waitFor();
            if (stdout != null) stdout.join();
            if (stderr != null) stderr.join();
            return result;
        } finally {
            if (capture != null) capture.close();
            if (session != null) {
                Files.deleteIfExists(gate);
                Files.deleteIfExists(shutdown);
                Files.deleteIfExists(session);
            }
        }
    }

    private static Thread forward(InputStream input, PrintStream output, PrintStream log) {
        Thread reader = new Thread(() -> {
            try (input) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) >= 0) {
                    log.write(buffer, 0, count);
                    output.write(buffer, 0, count);
                    output.flush();
                }
            } catch (IOException failure) {
                failure.printStackTrace(log);
            }
        }, "relauncher forwarded output");
        reader.setDaemon(true);
        reader.start();
        return reader;
    }

    private static void requestShutdown(Path request, PrintStream log) {
        try {
            Files.createFile(request);
        } catch (FileAlreadyExistsException pending) {
            return;
        } catch (IOException failure) {
            failure.printStackTrace(log);
        }
    }

    private enum OutputMode {
        FORWARD,
        CONSOLE,
        FILE
    }

    public static void main(String[] args) throws Throwable {
        try {
            int result;
            try {
                StartupLoadingScreen.takeOver(ProcessHandle.current().pid());
                result = new RelauncherStubMain().run(args);
            } finally {
                StartupLoadingScreen.finish();
            }
            System.exit(result);
        } catch (Throwable e) {
            final StringWriter traceWriter = new StringWriter();
            e.printStackTrace(new PrintWriter(traceWriter));
            e.printStackTrace();
            if (!java.awt.GraphicsEnvironment.isHeadless()) {
                SwingUtilities.invokeAndWait(() -> {
                    SwingForeground.showMessageDialog(
                        null,
                        e.toString() + "\n" + traceWriter,
                        "Thallium Relauncher",
                        JOptionPane.ERROR_MESSAGE);
                });
            }
            System.exit(1);
        }
    }
}
