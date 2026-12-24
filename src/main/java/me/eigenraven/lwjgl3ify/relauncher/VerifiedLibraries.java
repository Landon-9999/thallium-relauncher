package me.eigenraven.lwjgl3ify.relauncher;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import me.eigenraven.lwjgl3ify.bootstrap.ArchiveIdentity;

final class VerifiedLibraries {

    private static final int MAX_ENTRIES = 4096;
    private final ArchiveIdentity identities = new ArchiveIdentity();
    private final Set<String> previous = new HashSet<>();
    private final Set<String> verified = new HashSet<>();
    private final Path file;

    VerifiedLibraries(Path gameDirectory) {
        Path root = UserStorage.externalCacheRoot(gameDirectory);
        file = root != null && root.getFileSystem().supportedFileAttributeViews().contains("unix")
            ? root.resolve("verified-libraries-v1.gz") : null;
        if (file == null) return;
        try (InputStream input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS);
            DataInputStream in = new DataInputStream(new GZIPInputStream(input))) {
            int count = in.readInt();
            if (count < 0 || count > MAX_ENTRIES) return;
            for (int i = 0; i < count; i++) {
                String key = in.readUTF();
                if (key.length() > 256) throw new IOException("Invalid library identity");
                previous.add(key);
            }
            if (in.read() != -1) previous.clear();
        } catch (IOException | SecurityException | UnsupportedOperationException ignored) {
            previous.clear();
        }
    }

    boolean isCached(DownloadTask task) throws IOException {
        if (file == null || task.checksum == null) return task.isCached();
        String identity = identities.read(task.targetLocation);
        if (identity == null) return task.isCached();
        String key = identity + ':' + Base64.getEncoder().encodeToString(task.checksum);
        if (!previous.contains(key)) {
            if (!task.isCached() || !identity.equals(identities.read(task.targetLocation))) return false;
        }
        verified.add(key);
        return true;
    }

    void save() {
        if (file == null || verified.isEmpty() || verified.size() > MAX_ENTRIES || verified.equals(previous)) return;
        try {
            Path temp = Files.createTempFile(file.getParent(), "verified-libraries-", ".tmp");
            try {
                try (OutputStream output = Files.newOutputStream(temp);
                    DataOutputStream out = new DataOutputStream(new GZIPOutputStream(output))) {
                    out.writeInt(verified.size());
                    for (String key : verified) out.writeUTF(key);
                }
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException | SecurityException | UnsupportedOperationException ignored) {}
    }
}
