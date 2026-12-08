package me.eigenraven.lwjgl3ify.relauncher;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;

final class UserStorage {

    private UserStorage() {}

    static Path cacheRoot() {
        return root(true);
    }

    static Path javaRoot() {
        return root(false).resolve("java");
    }

    private static Path root(boolean cache) {
        String system = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        Path home = Paths.get(System.getProperty("user.home"));
        Path base;
        if (system.startsWith("windows")) {
            base = environmentPath("LOCALAPPDATA", home.resolve("AppData/Local"));
            if (cache) base = environmentPath("TEMP", base.resolve("Temp"));
        } else if (system.startsWith("mac") || system.equals("darwin")) {
            base = home.resolve(cache ? "Library/Caches" : "Library/Application Support");
        } else {
            base = cache ? environmentPath("XDG_CACHE_HOME", home.resolve(".cache"))
                : environmentPath("XDG_DATA_HOME", home.resolve(".local/share"));
        }
        return base.resolve("lwjgl3ify");
    }

    private static Path environmentPath(String name, Path fallback) {
        String value = System.getenv(name);
        if (value != null && !value.isEmpty()) {
            try {
                Path path = Paths.get(value);
                if (path.isAbsolute()) return path;
            } catch (InvalidPathException ignored) {}
        }
        return fallback;
    }
}
