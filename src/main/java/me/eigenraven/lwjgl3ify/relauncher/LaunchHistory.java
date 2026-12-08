package me.eigenraven.lwjgl3ify.relauncher;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class LaunchHistory {

    public static final String TRACK_FIRST_MENU = "thallium.trackFirstMenu";

    private LaunchHistory() {}

    private static Path marker(Path gameDirectory) {
        return gameDirectory.resolve("local/thalliumrelauncher/first-menu-reached");
    }

    static boolean hasReachedMenu(Path gameDirectory) {
        return Files.isRegularFile(marker(gameDirectory));
    }

    public static void recordMenu(Path gameDirectory) throws IOException {
        Path marker = marker(gameDirectory);
        Files.createDirectories(marker.getParent());
        try {
            Files.createFile(marker);
        } catch (FileAlreadyExistsException exists) {
            if (!Files.isRegularFile(marker)) throw exists;
        }
    }
}
