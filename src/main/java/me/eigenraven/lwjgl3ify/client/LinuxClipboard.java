package me.eigenraven.lwjgl3ify.client;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.system.MemoryUtil;

public final class LinuxClipboard {

    private static final String WAYLAND = System.getProperty("thallium.host.waylandDisplay");
    private static final String X11 = System.getProperty("thallium.host.x11Display");
    private static final String AUTHORITY = System.getProperty("thallium.host.xAuthority", "");
    private static final File DEV_NULL = new File("/dev/null");
    private static final int MAX_BYTES = 4 * 1024 * 1024;

    private LinuxClipboard() {}

    public static String get() {
        String text = hostClipboard(null);
        if (text == null) text = GLFW.glfwGetClipboardString(0L);
        return text == null ? "" : text;
    }

    public static void set(String text) {
        if (hostClipboard(text) != null) return;
        ByteBuffer utf8 = MemoryUtil.memUTF8(text);
        try {
            GLFW.glfwSetClipboardString(0L, utf8);
        } finally {
            MemoryUtil.memFree(utf8);
        }
    }

    private static String hostClipboard(String input) {
        if (WAYLAND == null && X11 == null) return null;
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(250);
        boolean paste = input == null;
        if (WAYLAND != null) {
            ProcessBuilder wl = paste ? new ProcessBuilder("wl-paste", "--no-newline", "--type", "text")
                : new ProcessBuilder("wl-copy", "--type", "text/plain;charset=utf-8");
            wl.environment().remove("WAYLAND_SOCKET");
            wl.environment().put("WAYLAND_DISPLAY", WAYLAND);
            String result = transfer(wl, input, deadline);
            if (result != null) return result;
        }
        if (X11 == null) return null;
        ProcessBuilder x = new ProcessBuilder("xclip", "-selection", "clipboard", paste ? "-out" : "-in");
        Map<String, String> env = x.environment();
        env.put("DISPLAY", X11);
        if (AUTHORITY.isEmpty()) env.remove("XAUTHORITY");
        else env.put("XAUTHORITY", AUTHORITY);
        String result = transfer(x, input, deadline);
        if (result != null) return result;
        return transfer(x.command("xsel", "--clipboard", paste ? "--output" : "--input"), input, deadline);
    }

    private static String transfer(ProcessBuilder builder, String input, long deadline) {
        String failure = input == null ? "" : null;
        if (deadline - System.nanoTime() <= 0 || Thread.currentThread().isInterrupted()) return failure;
        builder.redirectError(DEV_NULL);
        if (input == null) builder.redirectInput(DEV_NULL);
        else builder.redirectOutput(DEV_NULL);
        final Process process;
        try {
            process = builder.start();
        } catch (IOException unavailable) {
            return null;
        }
        FutureTask<String> task = new FutureTask<>(() -> {
            String result = input;
            if (input == null) {
                try (InputStream stdout = process.getInputStream()) {
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                    byte[] buffer = new byte[8192];
                    int count;
                    while ((count = stdout.read(buffer)) != -1) {
                        if (bytes.size() + count > MAX_BYTES) return "";
                        bytes.write(buffer, 0, count);
                    }
                    result = bytes.toString(StandardCharsets.UTF_8.name());
                }
            } else {
                try (OutputStream stdin = process.getOutputStream()) {
                    stdin.write(input.getBytes(StandardCharsets.UTF_8));
                }
            }
            return process.waitFor() == 0 ? result : failure;
        });
        Thread worker = new Thread(task, "Thallium clipboard transfer");
        worker.setDaemon(true);
        worker.start();
        try {
            return task.get(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return failure;
        } catch (ExecutionException | TimeoutException unavailable) {
            return failure;
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }
}
