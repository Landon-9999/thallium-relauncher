package me.eigenraven.lwjgl3ify.relauncher;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Properties;

public final class ConsolePreferences {

    public static final boolean DEFAULT_FOLLOW = true;
    public static final boolean DEFAULT_WRAP = true;
    public static final int DEFAULT_FONT_SIZE = 10;
    public static final int MIN_FONT_SIZE = 8;
    public static final int MAX_FONT_SIZE = 32;

    private final Path path;
    private boolean follow = DEFAULT_FOLLOW;
    private boolean wrap = DEFAULT_WRAP;
    private int fontSize;

    public ConsolePreferences(Path configDir, int fallbackFontSize) {
        path = configDir.resolve("thallium-relauncher-console.properties");
        int size = fallbackFontSize;
        try {
            Properties values = read(path);
            follow = checked(values, "follow", DEFAULT_FOLLOW);
            wrap = checked(values, "wrap", DEFAULT_WRAP);
            String storedSize = values.getProperty("fontSize");
            if (storedSize != null) size = Integer.parseInt(storedSize);
        } catch (NumberFormatException ignored) {
        } catch (IOException failure) {
            System.err.println("Could not read console preferences: " + failure.getMessage());
        }
        fontSize = Math.max(MIN_FONT_SIZE, Math.min(MAX_FONT_SIZE, size));
    }

    private static Properties read(Path path) throws IOException {
        Properties values = new Properties();
        try (Reader input = Files.newBufferedReader(path)) {
            values.load(input);
        } catch (NoSuchFileException ignored) {
        } catch (IllegalArgumentException failure) {
            throw new IOException("Invalid properties in " + path, failure);
        }
        return values;
    }

    private static boolean checked(Properties values, String key, boolean fallback) {
        String value = values.getProperty(key);
        if ("true".equalsIgnoreCase(value)) return true;
        if ("false".equalsIgnoreCase(value)) return false;
        return fallback;
    }

    public boolean follow() {
        return follow;
    }

    public boolean wrap() {
        return wrap;
    }

    public int fontSize() {
        return fontSize;
    }

    public void save(boolean follow, boolean wrap, int size) throws IOException {
        if (follow == this.follow && wrap == this.wrap && size == fontSize) return;
        Properties changes = new Properties();
        if (follow != this.follow) changes.setProperty("follow", Boolean.toString(follow));
        if (wrap != this.wrap) changes.setProperty("wrap", Boolean.toString(wrap));
        if (size != fontSize) changes.setProperty("fontSize", Integer.toString(size));
        merge(path, changes);
        this.follow = follow;
        this.wrap = wrap;
        fontSize = size;
    }

    private static synchronized void merge(Path path, Properties changes) throws IOException {
        Files.createDirectories(path.getParent());
        Path lockPath = path.resolveSibling(path.getFileName() + ".lock");
        try (FileChannel channel = FileChannel.open(lockPath, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            FileLock ignored = channel.lock()) {
            Properties values = read(path);
            values.putAll(changes);
            store(path, values);
        }
    }

    private static void store(Path path, Properties values) throws IOException {
        Path temp = Files.createTempFile(path.getParent(), "console-", ".tmp");
        try {
            try (Writer output = Files.newBufferedWriter(temp)) {
                values.store(output, null);
            }
            try {
                Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
