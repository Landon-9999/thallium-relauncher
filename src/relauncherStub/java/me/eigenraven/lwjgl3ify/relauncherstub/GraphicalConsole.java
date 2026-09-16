package me.eigenraven.lwjgl3ify.relauncherstub;

import java.io.InputStream;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

public class GraphicalConsole {

    public GraphicalConsole(InputStream stdout, InputStream stderr, Process process, Path gate) throws Exception {
        Path directory = Files.createTempDirectory("lwjgl3ify-console-");
        try {
            String os = System.getProperty("os.name")
                .toLowerCase(Locale.ROOT);
            String arch = System.getProperty("os.arch")
                .toLowerCase(Locale.ROOT);
            String suffix = arch.equals("amd64") || arch.equals("x86_64") ? "x86_64"
                : arch.equals("aarch64") || arch.equals("arm64") ? "aarch64" : "unsupported";
            String platform = os.contains("win") ? "windows" : os.contains("mac") ? "macos" : "linux";
            Path helper = directory.resolve("dialog.jar");
            Path swt = directory.resolve("swt.jar");
            extract("startup-dialog.zip", helper);
            extract("swt-" + platform + "-" + suffix + ".zip", swt);
            try (URLClassLoader loader = new URLClassLoader(
                new java.net.URL[] { helper.toUri()
                    .toURL(),
                    swt.toUri()
                        .toURL() },
                ClassLoader.getPlatformClassLoader())) {
                loader.loadClass("me.eigenraven.lwjgl3ify.startupdialog.LogConsole")
                    .getMethod("open", InputStream.class, InputStream.class, Process.class, String.class)
                    .invoke(null, stdout, stderr, process, gate.toString());
            }
        } catch (Exception | LinkageError failure) {
            failure.printStackTrace();
            drain(stdout);
            drain(stderr);
            process.waitFor();
        } finally {
            for (String file : new String[] { "dialog.jar", "swt.jar" }) {
                try {
                    Files.deleteIfExists(directory.resolve(file));
                } catch (Exception ignored) {}
            }
            try {
                Files.deleteIfExists(directory);
            } catch (Exception ignored) {}
        }
    }

    private static void extract(String name, Path path) throws Exception {
        try (InputStream input = GraphicalConsole.class
            .getResourceAsStream("/me/eigenraven/lwjgl3ify/startupdialog/" + name)) {
            if (input == null) throw new IllegalStateException("Missing console resource " + name);
            Files.copy(input, path);
        }
    }

    private static void drain(InputStream input) {
        Thread reader = new Thread(() -> {
            try {
                input.transferTo(java.io.OutputStream.nullOutputStream());
            } catch (Exception ignored) {}
        }, "console fallback drain");
        reader.setDaemon(true);
        reader.start();
    }
}
