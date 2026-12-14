package org.lwjglx.opengl;

import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.FileImageInputStream;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.Platform;

import me.eigenraven.lwjgl3ify.core.Lwjgl3ifyCoremod;

final class WindowIcon {

    private static final int[] SMALL_SIZES = { 16, 32, 48, 64, 128 };

    private WindowIcon() {}

    static boolean apply(long window, File file) {
        if (file == null || !file.isFile()) return false;
        try {
            BufferedImage image = readPng(file);
            if (Platform.get() == Platform.MACOSX) {
                Class<?> taskbar = Class.forName("java.awt.Taskbar");
                taskbar.getMethod("setIconImage", Image.class).invoke(taskbar.getMethod("getTaskbar").invoke(null), image);
            } else {
                setWindowIcon(window, image);
            }
            return true;
        } catch (IOException | ReflectiveOperationException | IllegalArgumentException failure) {
            Lwjgl3ifyCoremod.LOGGER.warn("Could not use game window icon " + file + "; keeping Minecraft's icon", failure);
            return false;
        }
    }

    private static BufferedImage readPng(File file) throws IOException {
        try (FileImageInputStream input = new FileImageInputStream(file)) {
            ImageReader reader = ImageIO.getImageReadersByFormatName("PNG").next();
            try {
                reader.setInput(input, true, true);
                if (reader.getWidth(0) > 4096 || reader.getHeight(0) > 4096) {
                    throw new IOException("Window icon exceeds 4096 pixels on one side");
                }
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        }
    }

    private static void setWindowIcon(long window, BufferedImage source) throws IOException {
        int largest = Math.min(256, Math.max(source.getWidth(), source.getHeight()));
        int count = 1;
        int pixels = largest * largest;
        for (int size : SMALL_SIZES) {
            if (size >= largest) break;
            pixels += size * size;
            count++;
        }
        ByteBuffer rgba = MemoryUtil.memAlloc(pixels * 4).order(ByteOrder.BIG_ENDIAN);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            GLFWImage.Buffer icons = GLFWImage.malloc(count, stack);
            for (int i = count - 1; i >= 0; i--) {
                int size = i == count - 1 ? largest : SMALL_SIZES[i];
                source = square(source, size);
                icons.get(i).set(size, size, rgba);
                int[] argb = ((DataBufferInt) source.getRaster().getDataBuffer()).getData();
                for (int pixel : argb) rgba.putInt(Integer.rotateLeft(pixel, 8));
            }
            GLFW.glfwGetError(null);
            GLFW.glfwSetWindowIcon(window, icons);
            int error = GLFW.glfwGetError(null);
            if (error != GLFW.GLFW_NO_ERROR) {
                throw new IOException("GLFW rejected the window icon (0x" + Integer.toHexString(error) + ")");
            }
        } finally {
            MemoryUtil.memFree(rgba);
        }
    }

    private static BufferedImage square(BufferedImage source, int size) {
        int width = source.getWidth();
        int height = source.getHeight();
        double scale = (double) size / Math.max(width, height);
        int w = Math.max(1, (int) Math.round(width * scale));
        int h = Math.max(1, (int) Math.round(height * scale));
        BufferedImage icon = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = icon.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(source, (size - w) / 2, (size - h) / 2, w, h, null);
        } finally {
            graphics.dispose();
        }
        return icon;
    }
}
