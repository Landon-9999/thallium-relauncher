package me.eigenraven.lwjgl3ify.relauncher;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;

public final class CorrettoDownload {

    private static final Set<Path> ACTIVE_INSTALLS = ConcurrentHashMap.newKeySet();

    public static final String HELP_URL = "https://downloads.corretto.aws/";
    public final String fileName;
    public final URI uri;
    private final URI checksumUri;
    private final int version;
    private volatile boolean cancelled;
    private volatile HttpURLConnection connection;

    CorrettoDownload(URI uri, URI checksumUri, String fileName, int version) {
        this.uri = uri;
        this.checksumUri = checksumUri;
        this.fileName = fileName;
        this.version = version;
    }

    public static CorrettoDownload forPlatform(int version) {
        return forPlatform(version, System.getProperty("os.name"), System.getProperty("os.arch"));
    }

    static CorrettoDownload forPlatform(int version, String osName, String architecture) {
        if (version != 21 && version != 25 && version != 27)
            throw new IllegalArgumentException("Choose Corretto 21, 25, or 27.");
        String arch = architecture.toLowerCase(Locale.ROOT);
        if (arch.equals("amd64") || arch.equals("x86_64")) arch = "x64";
        else if (arch.equals("arm64")) arch = "aarch64";
        if (!arch.equals("x64") && !arch.equals("aarch64")) throw new IllegalArgumentException(
            "No Corretto download is available for " + osName
                + " / "
                + architecture
                + ". Use the Downloads / help link.");
        String os = osName.toLowerCase(Locale.ROOT);
        String suffix;
        if (os.startsWith("windows") && arch.equals("x64")) suffix = "windows-jdk.zip";
        else if (os.startsWith("mac") || os.equals("darwin")) suffix = "macos-jdk.tar.gz";
        else if (os.equals("linux")) suffix = "linux-jdk.tar.gz";
        else throw new IllegalArgumentException(
            "No Corretto download is available for " + osName
                + " / "
                + architecture
                + ". Use the Downloads / help link.");
        String fileName = "amazon-corretto-" + version + "-" + arch + "-" + suffix;
        return new CorrettoDownload(
            URI.create("https://corretto.aws/downloads/latest/" + fileName),
            URI.create("https://corretto.aws/downloads/latest_sha256/" + fileName),
            fileName,
            version);
    }

    public Path install(Progress progress) throws IOException {
        checkCancelled();
        try {
            byte[] checksum = readChecksum();
            String build = hex(checksum);
            Path parent = createDirectories(UserStorage.javaRoot().resolve("corretto-" + version));
            Path destination = parent.resolve(build);
            Path lockPath = parent.resolve("." + build + ".lock");
            while (!ACTIVE_INSTALLS.add(lockPath)) waitForInstaller();
            try (FileChannel channel = FileChannel.open(lockPath, StandardOpenOption.CREATE,
                StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS); FileLock lock = lockBuild(channel)) {
                Path installed = CorrettoInstallation.findInstalled(destination, version, this::checkCancelled);
                if (installed != null) return installed;
                Path downloads = createDirectories(UserStorage.cacheRoot().resolve("downloads/corretto"));
                Path archive = Files.createTempFile(downloads, ".corretto-", "-" + fileName);
                try {
                    downloadArchive(archive, checksum, progress);
                    checkCancelled();
                    progress.update(-1, -1);
                    return CorrettoInstallation.install(archive, destination, version, this::checkCancelled);
                } finally {
                    Files.deleteIfExists(archive);
                }
            } finally {
                ACTIVE_INSTALLS.remove(lockPath);
            }
        } catch (IOException failure) {
            checkCancelled();
            throw failure;
        }
    }

    private static Path createDirectories(Path path) throws IOException {
        Path directory = path.toAbsolutePath().normalize();
        Path current = directory.getRoot();
        for (Path component : directory) {
            current = current.resolve(component);
            if (Files.isDirectory(current, LinkOption.NOFOLLOW_LINKS)) continue;
            try {
                Files.createDirectory(current);
            } catch (FileAlreadyExistsException failure) {
                if (!Files.isDirectory(current, LinkOption.NOFOLLOW_LINKS)) throw failure;
            }
        }
        return directory;
    }

    private FileLock lockBuild(FileChannel channel) throws IOException {
        while (true) {
            checkCancelled();
            FileLock lock = channel.tryLock();
            if (lock != null) return lock;
            waitForInstaller();
        }
    }

    private void waitForInstaller() {
        checkCancelled();
        try {
            Thread.sleep(100);
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
        }
        checkCancelled();
    }

    private static String hex(byte[] bytes) {
        char[] result = new char[bytes.length * 2];
        String digits = "0123456789abcdef";
        for (int i = 0; i < bytes.length; i++) {
            result[i * 2] = digits.charAt((bytes[i] & 255) >>> 4);
            result[i * 2 + 1] = digits.charAt(bytes[i] & 15);
        }
        return new String(result);
    }

    public void cancel() {
        HttpURLConnection active;
        synchronized (this) {
            if (cancelled) return;
            cancelled = true;
            active = connection;
        }
        if (active != null) {
            Thread abort = new Thread(active::disconnect, "Corretto download cancellation");
            abort.setDaemon(true);
            abort.start();
        }
    }

    private void downloadArchive(Path archive, byte[] expected, Progress progress) throws IOException {
        checkCancelled();
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException failure) {
            throw new IOException("SHA-256 verification is unavailable.", failure);
        }
        byte[] buffer = new byte[64 * 1024];
        HttpURLConnection transfer = null;
        try {
            transfer = openConnection(uri);
            checkResponse(transfer);
            long total = transfer.getContentLengthLong();
            long downloaded = 0;
            long lastUpdate = System.nanoTime();
            progress.update(0, total);
            try (InputStream input = transfer.getInputStream();
                OutputStream output = Files.newOutputStream(archive)) {
                int count;
                while ((count = input.read(buffer)) != -1) {
                    checkCancelled();
                    output.write(buffer, 0, count);
                    digest.update(buffer, 0, count);
                    downloaded += count;
                    long now = System.nanoTime();
                    if (now - lastUpdate >= 100_000_000L) {
                        progress.update(downloaded, total);
                        lastUpdate = now;
                    }
                }
            }
            checkCancelled();
            if (downloaded == 0) throw new IOException("The Corretto download was empty. No package was saved.");
            if (total >= 0 && downloaded != total) throw new IOException(
                "Incomplete Corretto download: received " + downloaded + " of " + total + " bytes.");
            if (!MessageDigest.isEqual(expected, digest.digest())) throw new IOException(
                "Corretto SHA-256 verification failed. Retry the download; no package was saved.");
            progress.update(downloaded, total);
        } finally {
            connection = null;
            if (transfer != null) transfer.disconnect();
        }
    }

    private byte[] readChecksum() throws IOException {
        HttpURLConnection checksum = openConnection(checksumUri);
        try {
            checkResponse(checksum);
            byte[] encoded = new byte[128];
            int length = 0;
            try (InputStream input = checksum.getInputStream()) {
                int count;
                while (length < encoded.length
                    && (count = input.read(encoded, length, encoded.length - length)) != -1) {
                    checkCancelled();
                    length += count;
                }
                if (input.read() != -1) throw new IOException("Invalid Corretto SHA-256 checksum response.");
            }
            checkCancelled();
            String text = new String(encoded, 0, length, StandardCharsets.US_ASCII).trim();
            if (text.length() != 64) throw new IOException("Invalid Corretto SHA-256 checksum response.");
            byte[] expected = new byte[32];
            for (int i = 0; i < expected.length; i++) {
                int high = Character.digit(text.charAt(i * 2), 16);
                int low = Character.digit(text.charAt(i * 2 + 1), 16);
                if (high < 0 || low < 0) throw new IOException("Invalid Corretto SHA-256 checksum response.");
                expected[i] = (byte) ((high << 4) | low);
            }
            return expected;
        } finally {
            connection = null;
            checksum.disconnect();
        }
    }

    private HttpURLConnection openConnection(URI source) throws IOException {
        HttpURLConnection transfer = (HttpURLConnection) source.toURL()
            .openConnection();
        transfer.setConnectTimeout(15_000);
        transfer.setReadTimeout(30_000);
        transfer.setInstanceFollowRedirects(true);
        connection = transfer;
        return transfer;
    }

    private void checkResponse(HttpURLConnection transfer) throws IOException {
        checkCancelled();
        int response = transfer.getResponseCode();
        checkCancelled();
        if (response != HttpURLConnection.HTTP_OK)
            throw new IOException("Corretto download returned HTTP " + response + ". Use the Downloads / help link.");
    }

    private void checkCancelled() {
        if (cancelled || Thread.currentThread()
            .isInterrupted()) throw new CancellationException("Download cancelled.");
    }

    @FunctionalInterface
    public interface Progress {

        void update(long downloaded, long total);
    }
}
