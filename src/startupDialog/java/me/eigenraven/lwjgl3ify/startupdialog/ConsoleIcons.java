package me.eigenraven.lwjgl3ify.startupdialog;

import org.eclipse.swt.SWT;
import org.eclipse.swt.accessibility.AccessibleAdapter;
import org.eclipse.swt.accessibility.AccessibleEvent;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.ImageDataProvider;
import org.eclipse.swt.graphics.PaletteData;
import org.eclipse.swt.graphics.RGB;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Listener;

enum ConsoleIcons {
    BOOK(new int[] { 9, 5, 6, 3, 2, 3, 2, 14, 6, 14, 9, 16, 12, 14, 16, 14, 16, 3, 12, 3, 9, 5, 9, 16 }),
    PLAY(new int[] { 5, 2, 16, 9, 5, 16, 5, 2 }),
    CANCEL(new int[] { 4, 4, 14, 14 }, new int[] { 14, 4, 4, 14 }),
    SAVE(
        new int[] { 2, 2, 12, 2, 16, 6, 16, 16, 2, 16, 2, 2 },
        new int[] { 5, 2, 5, 7, 11, 7, 11, 2 },
        new int[] { 5, 16, 5, 11, 13, 11, 13, 16 }),
    SETTINGS(
        new int[] { 7, 2, 11, 2, 11, 4, 13, 5, 15, 4, 17, 7, 15, 8, 15, 10, 17, 11, 15, 14, 13, 13, 11, 14,
            11, 16, 7, 16, 7, 14, 5, 13, 3, 14, 1, 11, 3, 10, 3, 8, 1, 7, 3, 4, 5, 5, 7, 4, 7, 2 },
        new int[] { 8, 7, 10, 7, 11, 8, 11, 10, 10, 11, 8, 11, 7, 10, 7, 8, 8, 7 }),
    COPY(new int[] { 6, 12, 3, 12, 3, 2, 11, 2, 11, 4 }, new int[] { 7, 6, 15, 6, 15, 16, 7, 16, 7, 6 }),
    FOLDER(new int[] { 2, 14, 2, 4, 7, 4, 9, 6, 15, 6, 15, 8 }, new int[] { 2, 14, 5, 8, 17, 8, 14, 14, 2, 14 }),
    CLEAR(new int[] { 3, 5, 15, 5 }, new int[] { 7, 3, 11, 3 }, new int[] { 5, 7, 6, 15, 12, 15, 13, 7 }),
    PREVIOUS(new int[] { 4, 11, 9, 6, 14, 11 }),
    NEXT(new int[] { 4, 7, 9, 12, 14, 7 }),
    STOP;

    private static final int SIZE = 18;
    private final int[][] strokes;

    ConsoleIcons(int[]... strokes) {
        this.strokes = strokes;
    }

    static Button button(Composite parent, ConsoleIcons icon, String tooltip, Runnable action) {
        Button button = new Button(parent, SWT.PUSH);
        icon.applyTo(button);
        button.setToolTipText(tooltip);
        button.getAccessible().addAccessibleListener(new AccessibleAdapter() {
            @Override
            public void getName(AccessibleEvent event) {
                event.result = tooltip;
            }
        });
        button.addListener(SWT.Selection, event -> action.run());
        return button;
    }

    void applyTo(Button button) {
        Display display = button.getDisplay();
        button.setImage(image(button));
        Listener settings = event -> {
            Image previous = button.getImage();
            button.setImage(image(button));
            previous.dispose();
        };
        display.addListener(SWT.Settings, settings);
        button.addDisposeListener(event -> {
            display.removeListener(SWT.Settings, settings);
            button.getImage().dispose();
        });
    }

    private Image image(Button button) {
        RGB foreground;
        if (this == STOP) {
            foreground = new RGB(216, 52, 52);
        } else if ("gtk".equals(SWT.getPlatform()) && button == button.getShell().getDefaultButton()) {
            foreground = button.getDisplay().getSystemColor(SWT.COLOR_LIST_SELECTION_TEXT).getRGB();
        } else {
            foreground = button.getForeground().getRGB();
        }
        ImageDataProvider provider = zoom -> render(Math.max(1, Math.round(SIZE * zoom / 100f)), foreground);
        return new Image(button.getDisplay(), provider);
    }

    private ImageData render(int size, RGB foreground) {
        PaletteData palette = new PaletteData(0xff0000, 0xff00, 0xff);
        ImageData image = new ImageData(size, size, 24, palette);
        image.alphaData = new byte[size * size];
        int ink = palette.getPixel(foreground);
        double scale = (double) size / SIZE;
        if (this == STOP) {
            int inset = (int) Math.round(3 * scale);
            for (int y = inset; y < size - inset; y++) {
                for (int x = inset; x < size - inset; x++) {
                    image.setPixel(x, y, ink);
                    image.setAlpha(x, y, 255);
                }
            }
        }
        for (int[] stroke : strokes) {
            for (int i = 2; i < stroke.length; i += 2) {
                segment(image, ink, 0.85 * scale, stroke[i - 2] * scale, stroke[i - 1] * scale,
                    stroke[i] * scale, stroke[i + 1] * scale);
            }
        }
        return image;
    }

    private static void segment(ImageData image, int ink, double radius, double x1, double y1, double x2, double y2) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double lengthSquared = dx * dx + dy * dy;
        int left = Math.max(0, (int) Math.floor(Math.min(x1, x2) - radius));
        int top = Math.max(0, (int) Math.floor(Math.min(y1, y2) - radius));
        int right = Math.min(image.width, (int) Math.ceil(Math.max(x1, x2) + radius));
        int bottom = Math.min(image.height, (int) Math.ceil(Math.max(y1, y2) + radius));
        for (int y = top; y < bottom; y++) {
            for (int x = left; x < right; x++) {
                double px = x + 0.5 - x1;
                double py = y + 0.5 - y1;
                double t = Math.clamp((px * dx + py * dy) / lengthSquared, 0.0, 1.0);
                double distance = Math.hypot(px - t * dx, py - t * dy);
                int alpha = (int) Math.round(255 * Math.clamp(radius + 0.5 - distance, 0.0, 1.0));
                int offset = y * image.width + x;
                if (alpha > (image.alphaData[offset] & 0xff)) {
                    image.alphaData[offset] = (byte) alpha;
                    image.setPixel(x, y, ink);
                }
            }
        }
    }
}
