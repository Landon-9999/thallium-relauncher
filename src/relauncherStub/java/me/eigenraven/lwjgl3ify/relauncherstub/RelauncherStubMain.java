package me.eigenraven.lwjgl3ify.relauncherstub;

import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/**
 * Run with arguments of [parentPid, show console [true/false], java binary, argument file, optional gamescope binary, gamescope options...].
 * Needs modern Java to access the ProcessHandle API.
 */
public class RelauncherStubMain {

    public RelauncherStubMain() {}

    public void run(String[] args) throws Throwable {
        if (args.length < 4) {
            System.err.println("Missing arguments");
            return;
        }
        final long parentPid = Long.parseLong(args[0]);
        final boolean showConsole = Boolean.parseBoolean(args[1]);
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
        final ProcessHandle myProcess = ProcessHandle.current();
        final ProcessHandle parentProcess = ProcessHandle.of(parentPid)
            .orElse(
                myProcess.parent()
                    .orElse(null));

        System.out.println("quit"); // notify the parent that we're ok to wait on them
        if (parentProcess != null) {
            // Wait for parent to fully exit
            parentProcess.onExit()
                .get();
        } else {
            // Wait a little bit, hopefully the parent exits in this time (not finding the parent shouldn't happen)
            Thread.sleep(1000);
        }

        final ProcessBuilder childBuilder = new ProcessBuilder(javaCmdline);
        final String renderDocLibrary = System.getenv("LWJGL3IFY_RENDERDOC_LIBRARY");
        if ("1".equals(System.getenv("LWJGL3IFY_RENDERDOC")) && renderDocLibrary != null && !renderDocLibrary.isBlank()) {
            final String existingPreload = childBuilder.environment()
                .get("LD_PRELOAD");
            childBuilder.environment()
                .put(
                    "LD_PRELOAD",
                    existingPreload == null || existingPreload.isBlank()
                        ? renderDocLibrary
                        : renderDocLibrary + File.pathSeparator + existingPreload);
        }

        if (showConsole) {
            childBuilder.redirectOutput(ProcessBuilder.Redirect.PIPE);
            childBuilder.redirectError(ProcessBuilder.Redirect.PIPE);
            java.nio.file.Path gateDirectory = java.nio.file.Files.createTempDirectory("lwjgl3ify-console-gate-");
            java.nio.file.Path gate = gateDirectory.resolve("state");
            childBuilder.environment().put("LWJGL3IFY_CONSOLE_GATE", gate.toString());
            try {
                final Process child = childBuilder.start();
                new GraphicalConsole(child.getInputStream(), child.getErrorStream(), child, gate);
            } finally {
                java.nio.file.Files.deleteIfExists(gate);
                java.nio.file.Files.deleteIfExists(gateDirectory);
            }
        } else {
            childBuilder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            childBuilder.redirectError(ProcessBuilder.Redirect.DISCARD);
            childBuilder.start()
                .waitFor();
        }

    }

    public static void main(String[] args) throws Throwable {
        try {
            new RelauncherStubMain().run(args);
        } catch (Throwable e) {
            final StringWriter traceWriter = new StringWriter();
            e.printStackTrace(new PrintWriter(traceWriter));
            SwingUtilities.invokeAndWait(() -> {
                JOptionPane.showMessageDialog(
                    null,
                    e.toString() + "\n" + traceWriter.toString(),
                    "Thallium Relauncher",
                    JOptionPane.ERROR_MESSAGE);
            });
        }
    }
}
