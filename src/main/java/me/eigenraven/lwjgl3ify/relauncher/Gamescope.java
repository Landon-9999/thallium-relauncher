package me.eigenraven.lwjgl3ify.relauncher;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class Gamescope {

    private Gamescope() {}

    public static String executable(boolean enabled) throws IOException {
        if (!enabled || !System.getProperty("os.name", "")
            .toLowerCase(Locale.ROOT)
            .startsWith("linux")) return "";
        String path = System.getenv("PATH");
        if (path != null) {
            for (String directory : path.split(File.pathSeparator, -1)) {
                File executable = new File(directory.isEmpty() ? "." : directory, "gamescope");
                if (executable.isFile() && executable.canExecute()) return executable.getAbsolutePath();
            }
        }
        throw new IOException(
            "Gamescope is enabled, but gamescope was not found in PATH. Install gamescope or turn off Use gamescope in the launcher settings.");
    }

    public static List<String> arguments(String options) {
        final String[] arguments;
        try {
            arguments = JvmFlags.parseOptions(options);
        } catch (IllegalArgumentException failure) {
            throw new IllegalArgumentException("Gamescope options contain an unmatched quote.", failure);
        }
        for (String argument : arguments) {
            if ("--".equals(argument))
                throw new IllegalArgumentException("Do not include -- or a game command in Gamescope options; the launcher supplies them.");
        }
        return Arrays.asList(arguments);
    }

    public static String quote(List<String> arguments) {
        StringBuilder result = new StringBuilder();
        for (String argument : arguments) {
            if (result.length() > 0) result.append(' ');
            result.append('"')
                .append(argument.replace("\\", "\\\\").replace("\"", "\\\""))
                .append('"');
        }
        return result.toString();
    }
}
