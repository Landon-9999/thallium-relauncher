package me.eigenraven.lwjgl3ify.redirects;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.Channels;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.jar.JarInputStream;

import org.apache.commons.io.IOUtils;

import com.google.common.hash.Hashing;
import com.gtnewhorizons.retrofuturabootstrap.api.RetroFuturaBootstrap;

import me.eigenraven.lwjgl3ify.relauncher.UserStorage;

public final class ForgeBinPatches extends ByteArrayInputStream {

    private static final int MAX_JAR_SIZE = 32 * 1024 * 1024;
    private static final int DIGEST_SIZE = 32;
    private final Path file;

    private ForgeBinPatches(byte[] compressed) {
        super(compressed);
        Path root = UserStorage.externalCacheRoot(RetroFuturaBootstrap.API.gameDirectory());
        file = root == null ? null : root.resolve("forge-binpatches-v1.bin");
    }

    public static ForgeBinPatches open(InputStream source) throws IOException {
        try (InputStream input = source) {
            return new ForgeBinPatches(IOUtils.toByteArray(input));
        }
    }

    private byte[] digest(byte[] jar) {
        return Hashing.sha256().newHasher().putInt(buf.length).putBytes(buf).putBytes(jar).hash().asBytes();
    }

    public JarInputStream cachedJar() {
        if (file == null) return null;
        try (SeekableByteChannel channel = Files.newByteChannel(file, LinkOption.NOFOLLOW_LINKS)) {
            long length = channel.size() - DIGEST_SIZE;
            if (length <= 0 || length > MAX_JAR_SIZE) return null;
            InputStream input = Channels.newInputStream(channel);
            byte[] expected = IOUtils.toByteArray(input, DIGEST_SIZE);
            byte[] jar = IOUtils.toByteArray(input, length);
            if (!Arrays.equals(expected, digest(jar))) return null;
            return new JarInputStream(new ByteArrayInputStream(jar));
        } catch (IOException | SecurityException | UnsupportedOperationException ignored) {
            return null;
        }
    }

    public byte[] save(byte[] jar) {
        if (file == null || jar.length > MAX_JAR_SIZE) return jar;
        try {
            Path temp = Files.createTempFile(file.getParent(), "forge-binpatches-", ".tmp");
            try {
                try (OutputStream out = Files.newOutputStream(temp)) {
                    out.write(digest(jar));
                    out.write(jar);
                }
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException | SecurityException | UnsupportedOperationException failure) {
            System.err.println("[Thallium] Could not cache Forge binary patches: " + failure);
        }
        return jar;
    }
}
