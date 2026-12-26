package me.eigenraven.lwjgl3ify.relauncher;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.apache.commons.io.IOUtils;
import org.apache.commons.lang3.SystemUtils;

/**
 * Locates JVM installations in standard OS paths.
 * Standard paths collected from <a href=
 * "https://github.com/gradle/gradle/blob/6437c60bbbfdc98f65f7d55dcf971e01db3fb543/platforms/jvm/jvm-services/src/main/java/org/gradle/jvm/toolchain/internal/LinuxInstallationSupplier.java">Gradle's
 * installation suppliers</a>
 */
public final class JvmLocator {

    private static final Map<String, Integer> JAVA_VERSIONS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String, Boolean> FLAG_SUPPORT = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Pattern JAVA_VERSION_PATTERN = Pattern.compile("\\\"(\\d+)(?:\\.(\\d+))?");
    private static final Pattern MANAGED_BUILD = Pattern.compile("[0-9a-f]{64}");

    private JvmLocator() {}

    /** @return List of paths to executable java(w.exe) binaries */
    public static List<Path> detectJavaInstalls(List<String> cache) {
        JAVA_VERSIONS.clear();
        FLAG_SUPPORT.clear();
        final ArrayList<Path> out = new ArrayList<>();
        searchAdditionalHomes(out);

        for (final String cacheEntry : cache) {
            if (cacheEntry == null) {
                continue;
            }
            try {
                final Path p = Paths.get(cacheEntry);
                if (Files.isRegularFile(p)) {
                    out.add(p);
                }
            } catch (InvalidPathException e) {
                Relauncher.logger.warn("Ignoring invalid cached Java path {}", cacheEntry);
            }
        }

        if (SystemUtils.IS_OS_LINUX || SystemUtils.IS_OS_FREE_BSD) {
            try {
                searchLinuxDirs(out);
            } catch (Throwable t) {
                Relauncher.logger.warn("Could not scan JVM homes", t);
            }
        }

        if (SystemUtils.IS_OS_MAC) {
            try {
                searchMacJavaHomes(out);
            } catch (Throwable t) {
                Relauncher.logger.warn("Could not scan JVM homes", t);
            }
        }

        if (SystemUtils.IS_OS_WINDOWS) {
            try {
                searchWindowsPaths(out);
                searchWindowsRegistry(out);
            } catch (Throwable t) {
                Relauncher.logger.warn("Could not scan JVM homes", t);
            }
        }

        final java.util.LinkedHashSet<Path> canonical = new java.util.LinkedHashSet<>();
        for (Path candidate : out) {
            try {
                canonical.add(resolveExecutable(candidate));
            } catch (IOException ignored) {}
        }
        out.clear();
        final Map<Path, Integer> ranks = new HashMap<>();
        for (Path path : canonical) {
            int major = javaMajor(path.toString());
            if (major < JvmFlags.MIN_JAVA_MAJOR) continue;
            ranks.put(path, major == JvmFlags.MIN_JAVA_MAJOR ? 0 : 1);
            out.add(path);
        }
        out.sort(Comparator.<Path>comparingInt(ranks::get).thenComparing(Path::toString));
        return out;
    }

    public static Path resolveExecutable(Path path) throws IOException {
        if (Files.isDirectory(path)) {
            if (Files.isDirectory(path.resolve("Contents/Home"))) path = path.resolve("Contents/Home");
            path = path.resolve("bin")
                .resolve(SystemUtils.IS_OS_WINDOWS ? "java.exe" : "java");
        }
        if (path.getFileName()
            .toString()
            .equalsIgnoreCase("javaw.exe") && Files.isRegularFile(path.resolveSibling("java.exe"))) {
            path = path.resolveSibling("java.exe");
        }
        return path.toRealPath();
    }

    public static void checkJvmFlags(String executable, List<String> flags) {
        if (!supportsJvmFlags(executable, flags)) throw new IllegalArgumentException(
            "This Java installation does not support the selected managed JVM flags. Choose Corretto 25 or adjust your JVM options.");
    }

    static boolean supportsGenerationalShenandoah(String executable) {
        return supportsJvmFlags(executable, JvmFlags.GENERATIONAL_SHENANDOAH_FLAGS);
    }

    private static boolean supportsJvmFlags(String executable, List<String> flags) {
        if (executable == null || executable.isEmpty()) {
            throw new IllegalArgumentException("Select a working Java 25 or newer installation.");
        }
        try {
            Path path = resolveExecutable(Paths.get(executable));
            String key = executableKey(path) + ":" + flags;
            Boolean supported = FLAG_SUPPORT.get(key);
            if (supported != null) return supported;
            List<String> command = new ArrayList<>();
            command.add(path.toString());
            command.add("-Xms16M");
            command.add("-Xmx64M");
            command.addAll(flags);
            command.add("-version");
            Process process = new ProcessBuilder(command).redirectErrorStream(true)
                .start();
            try {
                if (!process.waitFor(10, TimeUnit.SECONDS))
                    throw new IllegalArgumentException("Java timed out while checking JVM flags.");
                boolean accepted = process.exitValue() == 0;
                FLAG_SUPPORT.put(key, accepted);
                return accepted;
            } finally {
                process.destroyForcibly();
                process.getInputStream()
                    .close();
                process.getOutputStream()
                    .close();
                process.getErrorStream()
                    .close();
            }
        } catch (InterruptedException failure) {
            Thread.currentThread()
                .interrupt();
            throw new IllegalArgumentException("Java detection was interrupted.", failure);
        } catch (IOException | InvalidPathException failure) {
            throw new IllegalArgumentException("Select a working Java 25 or newer installation.", failure);
        }
    }

    private static final boolean IS_UNIXY = !SystemUtils.IS_OS_WINDOWS;
    private static final Function<Path, Path> BIN_JAVA_RESOLVER = IS_UNIXY ? (p -> p.resolve("bin")
        .resolve("java"))
        : (p -> p.resolve("bin")
            .resolve("java.exe"));

    private static void searchAdditionalHomes(List<Path> out) {
        searchHomeTree(out, System.getProperty("java.home"), 1);
        searchHomeTree(out, System.getenv("JAVA_HOME"), 1);
        searchHomeTree(out, System.getenv("JDK_HOME"), 1);
        searchManagedHomes(out, UserStorage.javaRoot());
        searchManagedHomes(out, Paths.get("java"));
        String user = System.getProperty("user.home");
        for (String relative : new String[] { ".jdks", ".sdkman/candidates/java", ".gradle/jdks", ".jabba/jdk" }) {
            if (user != null) searchHomeTree(
                out,
                Paths.get(user, relative)
                    .toString(),
                3);
        }
        if (SystemUtils.IS_OS_WINDOWS) {
            for (String root : new String[] { System.getenv("ProgramFiles"), System.getenv("ProgramW6432"),
                System.getenv("LOCALAPPDATA") }) {
                if (root == null) continue;
                for (String vendor : new String[] { "Java", "Eclipse Adoptium", "Eclipse Foundation", "AdoptOpenJDK",
                    "Microsoft", "Amazon Corretto", "Zulu", "BellSoft", "Semeru", "Programs/Eclipse Adoptium",
                    "Programs/Java" }) {
                    searchHomeTree(
                        out,
                        Paths.get(root, vendor)
                            .toString(),
                        3);
                }
            }
        } else {
            String path = System.getenv("PATH");
            if (path != null) for (String entry : path.split(Pattern.quote(File.pathSeparator))) {
                try {
                    Path executable = Paths.get(entry, "java");
                    if (Files.isRegularFile(executable)) out.add(executable);
                } catch (InvalidPathException ignored) {}
            }
        }
    }

    private static void searchManagedHomes(List<Path> out, Path root) {
        if (!Files.isDirectory(root)) return;
        try (Stream<Path> versions = Files.list(root)) {
            versions.filter(p -> p.getFileName().toString().startsWith("corretto-"))
                .forEach(version -> {
                    try (Stream<Path> releases = Files.list(version)) {
                        releases.filter(p -> MANAGED_BUILD.matcher(p.getFileName().toString()).matches())
                            .forEach(release -> searchHomeTree(out, release.toString(), 6));
                    } catch (IOException | java.io.UncheckedIOException ignored) {}
                });
        } catch (IOException | java.io.UncheckedIOException ignored) {}
    }

    public static void searchHomeTree(List<Path> out, String root, int depth) {
        if (root == null || root.isEmpty()) return;
        try {
            Path directory = Paths.get(root);
            if (!Files.isDirectory(directory)) return;
            try (Stream<Path> paths = Files.walk(directory, depth)) {
                paths.filter(
                    p -> p.getFileName()
                        .toString()
                        .equals("bin"))
                    .forEach(bin -> {
                        Path java = bin.resolve(SystemUtils.IS_OS_WINDOWS ? "java.exe" : "java");
                        if (Files.isRegularFile(java)) out.add(java);
                    });
            }
        } catch (IOException | java.io.UncheckedIOException | InvalidPathException ignored) {}
    }

    private static Properties readRelease(Path home) throws IOException {
        Properties release = new Properties();
        try (InputStream input = Files.newInputStream(home.resolve("release"))) {
            release.load(input);
        }
        return release;
    }

    public static String architecture(String executable) {
        try {
            Path home = resolveExecutable(Paths.get(executable)).getParent().getParent();
            String arch = readRelease(home).getProperty("OS_ARCH", "").replace("\"", "").trim();
            if (!arch.isEmpty()) return arch;
        } catch (IOException | IllegalArgumentException ignored) {}
        String settings = getProcessOutput(executable, "-XshowSettings:properties", "-version");
        Matcher arch = Pattern.compile("(?m)^\\s*os\\.arch\\s*=\\s*(\\S+)").matcher(settings);
        return arch.find() ? arch.group(1) : System.getProperty("os.arch");
    }

    public static String installationLabel(Path executable) {
        try {
            Path home = executable.toRealPath()
                .getParent()
                .getParent();
            Properties release = readRelease(home);
            String version = release.getProperty("JAVA_VERSION", "?")
                .replace("\"", "");
            String vendor = release.getProperty(
                "IMPLEMENTOR",
                home.getFileName()
                    .toString())
                .replace("\"", "")
                .replace("Eclipse Adoptium", "Temurin")
                .replace("Amazon.com Inc.", "Corretto")
                .replace("Azul Systems, Inc.", "Zulu");
            String arch = release.getProperty("OS_ARCH", "")
                .replace("\"", "");
            if (release.containsKey("GRAALVM_VERSION") || release.getProperty("IMPLEMENTOR_VERSION", "")
                .contains("GraalVM")) vendor = "GraalVM";
            return vendor + " " + version + (arch.isEmpty() ? "" : " (" + arch + ")");
        } catch (Exception ignored) {
            return "Java " + javaMajor(executable.toString())
                + " ("
                + executable.toAbsolutePath()
                    .getParent()
                + ")";
        }
    }

    // Finds subdirectories with bin/java executables
    private static void searchDirs(List<Path> out, String... dirs) {
        for (final String dir : dirs) {
            final Path path = Paths.get(dir);
            if (!Files.isDirectory(path)) {
                continue;
            }
            final Path simpleChild = BIN_JAVA_RESOLVER.apply(path);
            if (Files.isRegularFile(simpleChild)) {
                out.add(simpleChild);
            }
            try (final Stream<Path> children = Files.list(path)) {
                children.forEach(child -> {
                    final Path binJava = BIN_JAVA_RESOLVER.apply(child);
                    if (Files.isRegularFile(binJava)) {
                        out.add(binJava);
                    }
                });
            } catch (IOException e) {
                // ignored
            }
        }
    }

    private static void searchLinuxDirs(List<Path> out) {
        searchDirs(out, "/usr/lib/jvm", "/usr/lib/java", "/usr/java", "/usr/local/java", "/opt/java");
        if (!Files.isSymbolicLink(Paths.get("/usr/lib64"))) {
            searchDirs(out, "/usr/lib64/jvm", "/usr/lib64/java");
        }
    }

    private static final Pattern OSX_INSTALLATION_PATTERN = Pattern.compile(".+\\s+(/.+)");

    private static void searchMacJavaHomes(List<Path> out) {
        final String[] cmdOut = getProcessOutput("/usr/libexec/java_home", "-V").split("\n");
        for (final String outLine : cmdOut) {
            final Matcher matcher = OSX_INSTALLATION_PATTERN.matcher(outLine);
            if (matcher.matches()) {
                final String javaHome = matcher.group(1);
                final Path binJava = BIN_JAVA_RESOLVER.apply(Paths.get(javaHome));
                if (Files.isRegularFile(binJava)) {
                    out.add(binJava);
                }
            }
        }
    }

    private static void searchWindowsRegistry(List<Path> out) {
        // OpenJDK candidates
        final List<String> javaHomes = new ArrayList<>();
        Stream.of("SOFTWARE\\AdoptOpenJDK\\JDK", "SOFTWARE\\Eclipse Adoptium\\JDK", "SOFTWARE\\Eclipse Foundation\\JDK")
            .forEach(p -> javaHomes.addAll(scanRegistryJvms(p, "\\hotspot\\MSI", "Path")));
        // Other JDKs
        Stream
            .of(
                "SOFTWARE\\JavaSoft\\JDK",
                "SOFTWARE\\JavaSoft\\Java Development Kit",
                "SOFTWARE\\JavaSoft\\Java Runtime Environment",
                "SOFTWARE\\Wow6432Node\\JavaSoft\\Java Development Kit",
                "SOFTWARE\\Wow6432Node\\JavaSoft\\Java Runtime Environment")
            .forEach(p -> javaHomes.addAll(scanRegistryJvms(p, "", "JavaHome")));
        for (final String javaHome : javaHomes) {
            final Path binJava = BIN_JAVA_RESOLVER.apply(Paths.get(javaHome));
            if (Files.isRegularFile(binJava)) {
                out.add(binJava);
            }
        }
    }

    private static void searchWindowsPaths(List<Path> out) {
        addWindowsJavaHome(out, System.getenv("JAVA_HOME"));
        addWindowsJavaHome(out, System.getProperty("java.home"));

        final String path = System.getenv("PATH");
        if (path == null) {
            return;
        }
        for (String pathEntry : path.split(Pattern.quote(File.pathSeparator))) {
            pathEntry = pathEntry.trim();
            if (pathEntry.length() >= 2 && pathEntry.startsWith("\"") && pathEntry.endsWith("\"")) {
                pathEntry = pathEntry.substring(1, pathEntry.length() - 1);
            }
            try {
                addWindowsJavaExecutables(out, Paths.get(pathEntry));
            } catch (InvalidPathException e) {
                Relauncher.logger.warn("Ignoring invalid Windows PATH entry {}", pathEntry);
            }
        }
    }

    private static void addWindowsJavaHome(List<Path> out, String javaHome) {
        if (javaHome == null || javaHome.isEmpty()) {
            return;
        }
        try {
            final Path home = Paths.get(javaHome);
            final Path bin = home.resolve("bin");
            addWindowsJavaExecutables(out, Files.isDirectory(bin) ? bin : home);
        } catch (InvalidPathException e) {
            Relauncher.logger.warn("Ignoring invalid Java home {}", javaHome);
        }
    }

    private static void addWindowsJavaExecutables(List<Path> out, Path directory) {
        final Path javaw = directory.resolve("javaw.exe");
        if (Files.isRegularFile(directory.resolve("java.exe"))) {
            final Path java = directory.resolve("java.exe");
            out.add(java);
        } else if (Files.isRegularFile(javaw)) {
            out.add(javaw);
        }
    }

    static boolean isSupportedInstallation(String selected) {
        if (selected == null || selected.isEmpty()) return false;
        try {
            Path path = Paths.get(selected);
            return path.isAbsolute() && path.equals(resolveExecutable(path)) && isSupportedJavaExecutable(path);
        } catch (IOException | InvalidPathException e) {
            return false;
        }
    }

    static boolean isSupportedJavaExecutable(Path candidate) {
        if (candidate == null || !Files.isRegularFile(candidate)) {
            return false;
        }
        return isSupportedJavaExecutable(candidate.toString());
    }

    static boolean isSupportedJavaExecutable(String candidate) {
        return javaMajor(candidate) >= JvmFlags.MIN_JAVA_MAJOR;
    }

    private static String executableKey(Path path) throws IOException {
        BasicFileAttributes attributes = Files.readAttributes(path, BasicFileAttributes.class);
        return path + ":" + attributes.fileKey() + ":" + attributes.lastModifiedTime() + ":" + attributes.size();
    }

    public static int javaMajor(String candidate) {
        if (candidate == null || candidate.isEmpty()) {
            return 0;
        }
        try {
            Path executable = Paths.get(candidate);
            if (executable.getFileName()
                .toString()
                .equalsIgnoreCase("javaw.exe") && Files.isRegularFile(executable.resolveSibling("java.exe"))) {
                executable = executable.resolveSibling("java.exe");
                candidate = executable.toString();
            }
            String key = null;
            if (executable.isAbsolute()) {
                if (!Files.isRegularFile(executable) || !Files.isExecutable(executable)) return 0;
                key = executableKey(executable);
                Integer known = JAVA_VERSIONS.get(key);
                if (known != null) return known;
            }
            final Process process = new ProcessBuilder(candidate, "-version").redirectErrorStream(true)
                .start();
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return 0;
            }
            final String versionOutput;
            try (InputStream stream = process.getInputStream()) {
                versionOutput = IOUtils.toString(stream);
            }
            final Matcher matcher = JAVA_VERSION_PATTERN.matcher(versionOutput);
            if (!matcher.find()) {
                return 0;
            }
            final int first = Integer.parseInt(matcher.group(1));
            final int major = first == 1 && matcher.group(2) != null ? Integer.parseInt(matcher.group(2)) : first;
            if (process.exitValue() != 0) return 0;
            if (key != null) JAVA_VERSIONS.put(key, major);
            return major;
        } catch (InterruptedException e) {
            Thread.currentThread()
                .interrupt();
            return 0;
        } catch (IOException | IllegalArgumentException e) {
            return 0;
        }
    }

    private static List<String> scanRegistryJvms(String sdkSubkey, String path, String value) {
        return getRegistrySubkeys("HKLM\\" + sdkSubkey).stream()
            .map(withVersion -> getRegistryKey(withVersion + path, value))
            .filter(Objects::nonNull)
            .collect(Collectors.toList());
    }

    private static String getRegistryKey(String location, String key) {
        final String out = getProcessOutput("REG.EXE", "QUERY", location, "/v", key);
        if (out.isEmpty()) {
            return null;
        }
        if (!out.contains(key)) {
            return null;
        }
        for (String line : out.split("\n")) {
            // key[spaces]REG_type[spaces]value
            line = line.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (!line.startsWith(key)) {
                continue;
            }
            line = line.substring(key.length())
                .trim();
            final String firstWord = line.split("\\s+")[0];
            line = line.substring(firstWord.length())
                .trim();
            return line;
        }
        return null;
    }

    // HKCU\a -> HKCU\a\b, HKCU\a\c, ...
    private static List<String> getRegistrySubkeys(String location) {
        final String out = getProcessOutput("REG.EXE", "QUERY", location);
        if (out.isEmpty()) {
            return Collections.emptyList();
        }
        final String sublocationPrefix = location + '\\';
        if (!out.contains(sublocationPrefix)) {
            return Collections.emptyList();
        }
        final List<String> ret = new ArrayList<>();
        for (String line : out.split("\n")) {
            // key[spaces]REG_type[spaces]value
            line = line.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (!line.startsWith(sublocationPrefix)) {
                continue;
            }
            ret.add(line);
        }
        return ret;
    }

    private static String getProcessOutput(String... cmd) {
        try {
            final ProcessBuilder pb = new ProcessBuilder(cmd).redirectErrorStream(true);
            pb.environment()
                .remove("JAVA_VERSION");
            final Process p = pb.start();
            String stdout;
            try (InputStream output = p.getInputStream()) {
                stdout = IOUtils.toString(output);
            }
            final int ec = p.waitFor();
            if (ec != 0) {
                return "";
            }
            return stdout.trim();
        } catch (IOException | InterruptedException e) {
            return "";
        }
    }

}
