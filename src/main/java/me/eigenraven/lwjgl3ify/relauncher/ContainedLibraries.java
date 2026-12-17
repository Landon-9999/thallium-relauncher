package me.eigenraven.lwjgl3ify.relauncher;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

public final class ContainedLibraries {

    private static final Map<String, ContainedLibraries> LIBRARIES = load();

    private final String artifact;
    private final String version;
    private final String hash;
    private final String filename;

    private ContainedLibraries(String id, String metadata) {
        artifact = "thallium-" + id;
        int separator = metadata.indexOf(',');
        version = metadata.substring(0, separator);
        hash = metadata.substring(separator + 1);
        filename = artifact + "-" + version + ".jar";
    }

    private static Map<String, ContainedLibraries> load() {
        Properties index = new Properties();
        try (InputStream input = resource("thallium-libraries.properties")) {
            index.load(input);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Map<String, ContainedLibraries> libraries = new HashMap<>();
        for (String id : index.stringPropertyNames()) libraries.put(id, new ContainedLibraries(id, index.getProperty(id)));
        return libraries;
    }

    private static InputStream resource(String name) throws IOException {
        InputStream input = ContainedLibraries.class.getResourceAsStream("/META-INF/" + name);
        if (input == null) throw new IOException("Missing Thallium resource: " + name);
        return input;
    }

    private Path forgePath(Path home) {
        return home.resolve("mods/memory_repo/thallium").resolve(artifact).resolve(version).resolve(filename);
    }

    public static void excludeFromDiscovery(Path home, List<String> ignored) {
        boolean disabled = Boolean.getBoolean("forge.disable_external_manifest");
        for (ContainedLibraries library : LIBRARIES.values()) {
            if (disabled || !Files.isRegularFile(library.forgePath(home).resolveSibling(library.filename + ".meta"))) {
                if (!ignored.contains(library.filename)) ignored.add(library.filename);
            }
        }
    }

    public static String dialogClasspath(Path home, String platform) throws IOException {
        return resolve(home, "startup-dialog") + File.pathSeparator + resolve(home, "swt-" + platform);
    }

    public static Path resolve(Path home, String id) throws IOException {
        ContainedLibraries library = LIBRARIES.get(id);
        if (library == null) throw new IOException("Unknown Thallium library: " + id);
        Path extracted = library.forgePath(home).toAbsolutePath();
        if (library.matches(extracted)) return extracted;
        return library.materialize();
    }

    private boolean matches(Path file) throws IOException {
        if (!Files.isRegularFile(file)) return false;
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
        try (InputStream input = Files.newInputStream(file)) {
            byte[] buffer = new byte[32768];
            int count;
            while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
        }
        return hash.equals(String.format("%064x", new BigInteger(1, digest.digest())));
    }

    private Path materialize() throws IOException {
        Path directory = UserStorage.cacheRoot().resolve("jars");
        Path target = directory.resolve(filename);
        if (matches(target)) return target;
        Files.createDirectories(directory);
        try (InputStream input = resource("libraries/" + artifact + ".jar")) {
            Path temporary = Files.createTempFile(directory, artifact, ".tmp");
            try {
                Files.copy(input, temporary, StandardCopyOption.REPLACE_EXISTING);
                if (!matches(temporary)) throw new IOException("Checksum mismatch for " + artifact);
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
        }
        return target;
    }
}
