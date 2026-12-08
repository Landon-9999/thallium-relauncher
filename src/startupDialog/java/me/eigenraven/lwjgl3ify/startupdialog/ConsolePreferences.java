package me.eigenraven.lwjgl3ify.startupdialog;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

final class ConsolePreferences {

    private final Path path = Path.of("config", "thallium-relauncher-console.properties");
    private final Properties values = new Properties();

    ConsolePreferences() {
        try (Reader input = Files.newBufferedReader(path)) {
            values.load(input);
        } catch (NoSuchFileException ignored) {
        } catch (IOException | IllegalArgumentException failure) {
            System.err.println("Could not read console preferences: " + failure.getMessage());
        }
    }

    boolean checked(String key) {
        return !"false".equalsIgnoreCase(values.getProperty(key));
    }

    int fontSize(int fallback) {
        int size;
        try {
            size = Integer.parseInt(values.getProperty("fontSize"));
        } catch (NumberFormatException ignored) {
            size = fallback;
        }
        return Math.clamp(size, 8, 32);
    }

    void save(boolean follow, boolean wrap, int size) throws IOException {
        values.setProperty("follow", Boolean.toString(follow));
        values.setProperty("wrap", Boolean.toString(wrap));
        values.setProperty("fontSize", Integer.toString(size));
        Files.createDirectories(path.getParent());
        Path temp = Files.createTempFile(path.getParent(), "console-", ".tmp");
        try {
            try (Writer output = Files.newBufferedWriter(temp)) {
                values.store(output, null);
            }
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
