package me.eigenraven.lwjgl3ify.relauncher;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;

final class CorrettoInstallation {

    private static final Pattern VERSION = Pattern.compile("\"(\\d+)(?:\\.\\d+)*");

    private CorrettoInstallation() {}

    static Path findInstalled(Path destination, int version, Runnable checkCancelled) throws IOException {
        checkCancelled.run();
        if (!Files.exists(destination, LinkOption.NOFOLLOW_LINKS)) return null;
        if (Files.isSymbolicLink(destination))
            throw new IOException("Managed Java installation must not be a symbolic link.");
        return validate(destination, version, checkCancelled);
    }

    static Path install(Path archive, Path destination, int version, Runnable checkCancelled) throws IOException {
        checkCancelled.run();
        Path staging = Files.createTempDirectory(destination.getParent(), ".extracting-");
        try {
            extract(archive, staging, checkCancelled);
            Path executable = validate(staging, version, checkCancelled);
            Path relative = staging.relativize(executable);
            checkCancelled.run();
            Files.move(staging, destination, StandardCopyOption.ATOMIC_MOVE);
            return destination.resolve(relative)
                .toRealPath();
        } finally {
            deleteTree(staging);
        }
    }

    static void extract(Path archive, Path root, Runnable checkCancelled) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        if (archive.getFileName()
            .toString()
            .endsWith(".zip")) {
            try (ZipInputStream input = new ZipInputStream(new BufferedInputStream(Files.newInputStream(archive)))) {
                ZipEntry entry;
                while ((entry = input.getNextEntry()) != null) {
                    checkCancelled.run();
                    Path target = entryPath(root, entry.getName());
                    if (entry.isDirectory()) Files.createDirectories(target);
                    else writeFile(input, target, buffer, checkCancelled);
                }
            }
        } else {
            List<TarArchiveEntry> links = new ArrayList<>();
            boolean posix = Files.getFileStore(root)
                .supportsFileAttributeView("posix");
            PosixFilePermission[] modes = PosixFilePermission.values();
            try (TarArchiveInputStream input = new TarArchiveInputStream(
                new GZIPInputStream(new BufferedInputStream(Files.newInputStream(archive))))) {
                TarArchiveEntry entry;
                while ((entry = input.getNextTarEntry()) != null) {
                    checkCancelled.run();
                    Path target = entryPath(root, entry.getName());
                    if (!input.canReadEntryData(entry))
                        throw new IOException("Unsupported Java archive entry: " + entry.getName());
                    if (entry.isDirectory()) Files.createDirectories(target);
                    else if (entry.isSymbolicLink() || entry.isLink()) {
                        Files.createDirectories(target.getParent());
                        links.add(entry);
                    } else if (entry.isFile()) {
                        writeFile(input, target, buffer, checkCancelled);
                        if (posix) {
                            Set<PosixFilePermission> permissions = EnumSet.noneOf(PosixFilePermission.class);
                            for (int i = 0; i < modes.length; i++)
                                if ((entry.getMode() & (1 << (8 - i))) != 0) permissions.add(modes[i]);
                            Files.setPosixFilePermissions(target, permissions);
                        }
                    } else throw new IOException("Unsupported Java archive entry: " + entry.getName());
                }
            }
            for (TarArchiveEntry entry : links) {
                if (!entry.isSymbolicLink()) continue;
                checkCancelled.run();
                Path target = entryPath(root, entry.getName());
                Path link = safeRelative(entry.getLinkName());
                if (!target.getParent()
                    .resolve(link)
                    .normalize()
                    .startsWith(root))
                    throw new IOException("Java archive link escapes its installation directory: " + entry.getName());
                Files.createSymbolicLink(target, link);
            }
            for (TarArchiveEntry entry : links) {
                checkCancelled.run();
                Path target = entryPath(root, entry.getName());
                if (entry.isLink()) {
                    Path source = entryPath(root, entry.getLinkName()).toRealPath();
                    if (!source.startsWith(root) || !Files.isRegularFile(source))
                        throw new IOException("Unsafe Java archive hard link: " + entry.getName());
                    Files.createLink(target, source);
                }
            }
            for (TarArchiveEntry entry : links) {
                checkCancelled.run();
                Path target = entryPath(root, entry.getName());
                if (!target.toRealPath()
                    .startsWith(root))
                    throw new IOException("Java archive link escapes its installation directory: " + entry.getName());
            }
        }
    }

    private static Path entryPath(Path root, String name) throws IOException {
        Path target = root.resolve(safeRelative(name))
            .normalize();
        if (!target.startsWith(root))
            throw new IOException("Java archive entry escapes its installation directory: " + name);
        return target;
    }

    private static Path safeRelative(String name) throws IOException {
        if (name.isEmpty() || name.indexOf('\\') >= 0 || name.indexOf(':') >= 0 || name.indexOf('\0') >= 0)
            throw new IOException("Invalid Java archive path: " + name);
        Path path = Paths.get(name);
        if (path.isAbsolute()) throw new IOException("Absolute path in Java archive: " + name);
        return path;
    }

    private static void writeFile(InputStream input, Path target, byte[] buffer, Runnable checkCancelled)
        throws IOException {
        Files.createDirectories(target.getParent());
        try (OutputStream output = Files
            .newOutputStream(target, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            int count;
            while ((count = input.read(buffer)) != -1) {
                checkCancelled.run();
                output.write(buffer, 0, count);
            }
        }
    }

    private static Path validate(Path root, int version, Runnable checkCancelled) throws IOException {
        String name = System.getProperty("os.name")
            .toLowerCase(Locale.ROOT)
            .startsWith("windows") ? "java.exe" : "java";
        Path executable = null;
        try (Stream<Path> paths = Files.walk(root, 6)) {
            Iterator<Path> entries = paths.iterator();
            while (entries.hasNext()) {
                checkCancelled.run();
                Path candidate = entries.next();
                if (!candidate.getFileName()
                    .toString()
                    .equals(name) || candidate.getParent() == null
                    || !candidate.getParent()
                        .getFileName()
                        .toString()
                        .equals("bin")
                    || !Files.isRegularFile(candidate)) continue;
                if (executable != null) throw new IOException("Java archive contains multiple Java installations.");
                executable = candidate.toRealPath();
                if (!executable.startsWith(root.toRealPath()))
                    throw new IOException("Java executable escapes its installation directory.");
            }
        }
        if (executable == null) throw new IOException("The Java archive did not contain a Java executable.");
        Process process = new ProcessBuilder(executable.toString(), "-Xms16M", "-Xmx64M", "-version")
            .redirectErrorStream(true)
            .start();
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (!process.waitFor(100, TimeUnit.MILLISECONDS)) {
                checkCancelled.run();
                if (System.nanoTime() >= deadline)
                    throw new IOException("The extracted Java installation did not respond.");
            }
            checkCancelled.run();
            ByteArrayOutputStream output = new ByteArrayOutputStream(1024);
            try (InputStream input = process.getInputStream()) {
                byte[] buffer = new byte[1024];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (output.size() + count > 8192)
                        throw new IOException("Unexpected output from the extracted Java installation.");
                    output.write(buffer, 0, count);
                }
            }
            Matcher match = VERSION.matcher(new String(output.toByteArray(), StandardCharsets.UTF_8));
            if (process.exitValue() != 0 || !match.find()
                || !match.group(1)
                    .equals(Integer.toString(version)))
                throw new IOException("The extracted Java installation cannot run as Java " + version + ".");
            return executable;
        } catch (InterruptedException failure) {
            Thread.currentThread()
                .interrupt();
            throw new CancellationException("Java installation cancelled.");
        } finally {
            if (process.isAlive()) process.destroyForcibly();
            process.getInputStream()
                .close();
            process.getErrorStream()
                .close();
            process.getOutputStream()
                .close();
        }
    }

    private static void deleteTree(Path root) throws IOException {
        if (!Files.exists(root, LinkOption.NOFOLLOW_LINKS)) return;
        Files.walkFileTree(root, new SimpleFileVisitor<Path>() {

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                Files.delete(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path directory, IOException failure) throws IOException {
                if (failure != null) throw failure;
                Files.delete(directory);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
