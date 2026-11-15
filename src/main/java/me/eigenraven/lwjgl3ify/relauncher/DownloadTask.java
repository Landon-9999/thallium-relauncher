package me.eigenraven.lwjgl3ify.relauncher;

import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Properties;

final class DownloadTask {

    private static final int CONNECT_TIMEOUT_MILLIS = 15_000;
    private static final int READ_TIMEOUT_MILLIS = 30_000;

    final URL sourceUrl;
    private final byte[] checksum;
    final Path targetLocation;
    List<URL> localSources = Collections.emptyList();
    long localSize = -1;

    DownloadTask(URL sourceUrl, byte[] checksum, Path targetLocation) {
        this.sourceUrl = sourceUrl;
        this.checksum = checksum;
        this.targetLocation = targetLocation;
    }

    void store(Properties properties, String prefix) {
        properties.setProperty(prefix + "url", sourceUrl.toString());
        properties.setProperty(prefix + "target", targetLocation.toString());
        if (checksum != null) properties.setProperty(prefix + "sha1", Base64.getEncoder().encodeToString(checksum));
        properties.setProperty(prefix + "localSize", Long.toString(localSize));
        properties.setProperty(prefix + "localCount", Integer.toString(localSources.size()));
        for (int i = 0; i < localSources.size(); i++)
            properties.setProperty(prefix + "local." + i, localSources.get(i).toString());
    }

    static DownloadTask load(Properties properties, String prefix) throws IOException {
        String encoded = properties.getProperty(prefix + "sha1");
        DownloadTask task = new DownloadTask(
            new URL(properties.getProperty(prefix + "url")),
            encoded == null ? null : Base64.getDecoder().decode(encoded),
            Paths.get(properties.getProperty(prefix + "target")));
        task.localSize = Long.parseLong(properties.getProperty(prefix + "localSize"));
        int count = Integer.parseInt(properties.getProperty(prefix + "localCount"));
        task.localSources = new java.util.ArrayList<>(count);
        for (int i = 0; i < count; i++) task.localSources.add(new URL(properties.getProperty(prefix + "local." + i)));
        return task;
    }

    boolean isCached() throws IOException {
        if (!Files.isRegularFile(targetLocation)) return false;
        if (checksum == null) return true;
        try (InputStream input = Files.newInputStream(targetLocation)) {
            MessageDigest digest = sha1();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
            return Arrays.equals(digest.digest(), checksum);
        }
    }

    private byte[] readLocalCopy() {
        for (URL source : localSources) {
            if (!"file".equalsIgnoreCase(source.getProtocol())) continue;
            try {
                Path path = Paths.get(source.toURI());
                if (!Files.isRegularFile(path) || Files.size(path) != localSize) continue;
                byte[] data = Files.readAllBytes(path);
                if (Arrays.equals(sha1().digest(data), checksum)) return data;
            } catch (IOException | URISyntaxException | IllegalArgumentException | SecurityException ignored) {}
        }
        return null;
    }

    void download() throws IOException {
        if (isCached()) return;
        Path targetDir = targetLocation.getParent();
        Files.createDirectories(targetDir);
        byte[] data = readLocalCopy();
        if (data == null) {
            for (int retries = 0; retries < 5; retries++) {
                try {
                    URLConnection connection = sourceUrl.openConnection();
                    connection.setConnectTimeout(CONNECT_TIMEOUT_MILLIS);
                    connection.setReadTimeout(READ_TIMEOUT_MILLIS);
                    try (InputStream input = connection.getInputStream()) {
                        data = readAllBytes(input);
                    }
                    if (checksum != null && !Arrays.equals(sha1().digest(data), checksum))
                        throw new IOException("Checksum mismatch for " + targetLocation);
                    break;
                } catch (Exception failure) {
                    if (retries == 4) throw new IOException(
                        "Failed to download " + targetLocation + "\nFrom: " + sourceUrl + "\n" + failure.getMessage(),
                        failure);
                }
            }
        }
        Path temporary = Files.createTempFile(targetDir, targetLocation.getFileName().toString() + ".", ".tmp");
        try {
            Files.write(temporary, data);
            Files.move(temporary, targetLocation, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static byte[] readAllBytes(InputStream input) throws IOException {
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        return output.toByteArray();
    }

    private static MessageDigest sha1() {
        try {
            return MessageDigest.getInstance("SHA-1");
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException(failure);
        }
    }
}
