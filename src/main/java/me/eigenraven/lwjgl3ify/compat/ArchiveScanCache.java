package me.eigenraven.lwjgl3ify.compat;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.apache.logging.log4j.LogManager;

import com.google.gson.Gson;

public final class ArchiveScanCache {

    private static final Gson GSON = new Gson();

    private ArchiveScanCache() {}

    public static String key(File file, BasicFileAttributes attributes) {
        return attributes.size() + ":" + attributes.lastModifiedTime().to(TimeUnit.NANOSECONDS)
            + ":" + file.getAbsolutePath();
    }

    public static <T> Map<String, T> read(Path file, Type type) {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            Map<String, T> cache = GSON.fromJson(reader, type);
            if (cache != null) {
                cache.values().removeIf(value -> value == null);
                return cache;
            }
        } catch (NoSuchFileException ignored) {
        } catch (IOException | RuntimeException e) {
            LogManager.getLogger("Thallium Relauncher/ArchiveCache").warn("Could not read {}; rescanning jars", file, e);
        }
        return Collections.emptyMap();
    }

    public static <T> void write(Path file, Map<String, T> cache, Type type) {
        try {
            Files.createDirectories(file.getParent());
            Path temp = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
            try {
                try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                    GSON.toJson(cache, type, writer);
                }
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException | RuntimeException e) {
            LogManager.getLogger("Thallium Relauncher/ArchiveCache").warn("Could not save {}", file, e);
        }
    }
}
