package me.eigenraven.lwjgl3ify.relauncher;

import java.io.BufferedReader;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.function.Function;

import javax.management.MBeanServer;
import javax.management.ObjectName;

public final class SystemMemory {

    public final long total;
    public final long available;
    private static final boolean WINDOWS = System.getProperty("os.name", "").startsWith("Windows");

    private SystemMemory(long total, long available) {
        this.total = total;
        this.available = available >= 0 && total >= 0 ? Math.min(total, available) : -1;
    }

    public static SystemMemory read() {
        if (System.getProperty("os.name", "")
            .toLowerCase(Locale.ROOT)
            .contains("linux")) {
            try {
                SystemMemory linux = readLinux(Paths.get("/proc"), Paths.get("/sys/fs/cgroup"));
                if (linux != null) return linux;
            } catch (Exception ignored) {}
        }
        try {
            MBeanServer server = ManagementFactory.getPlatformMBeanServer();
            ObjectName name = new ObjectName("java.lang:type=OperatingSystem");
            long total = ((Number) server.getAttribute(name, "TotalPhysicalMemorySize")).longValue();
            long free = ((Number) server.getAttribute(name, "FreePhysicalMemorySize")).longValue();
            return new SystemMemory(total, free);
        } catch (Exception ignored) {
            return new SystemMemory(-1, -1);
        }
    }

    static SystemMemory readLinux(Path procRoot, Path cgroupRoot) throws Exception {
        long total = -1;
        long available = -1;
        for (String line : Files.readAllLines(procRoot.resolve("meminfo"), StandardCharsets.UTF_8)) {
            if (line.startsWith("MemTotal:")) total = kibibytes(line);
            if (line.startsWith("MemAvailable:")) available = kibibytes(line);
        }
        if (total <= 0 || available < 0) return null;

        CgroupMemory bounds = new CgroupMemory(total, available);
        try (BufferedReader reader = Files.newBufferedReader(procRoot.resolve("self/cgroup"), StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] fields = line.split(":", 3);
                if (fields.length != 3) continue;
                boolean unified = fields[0].equals("0") && fields[1].isEmpty();
                if (!unified && !ArraysSupport.contains(fields[1], "memory")) continue;
                Path conventionalMount = unified || !Files.isDirectory(cgroupRoot.resolve("memory"))
                    ? cgroupRoot : cgroupRoot.resolve("memory");
                bounds.readMounts(procRoot, conventionalMount, Paths.get(fields[2]), unified);
            }
        } catch (IOException ignored) {}
        return new SystemMemory(bounds.total, bounds.available);
    }

    private static long kibibytes(String line) {
        return Long.parseLong(
            line.trim()
                .split("\\s+")[1])
            * 1024;
    }

    public long remainingAfterAllocation(long maximumBytes, long overheadBytes) {
        return available - estimatedGameBytes(maximumBytes, overheadBytes);
    }

    public String launchMemoryError(JvmFlags.EffectiveArguments effective, long overheadBytes,
        Function<String, String> label) {
        if (WINDOWS || !preTouchExceedsAvailable(effective, overheadBytes)) return "";
        long needed = estimatedGameBytes(effective.initialBytes, overheadBytes);
        return String.format(label.apply("ramPreTouchError"), ramAmount(needed), ramAmount(available));
    }

    private boolean preTouchExceedsAvailable(JvmFlags.EffectiveArguments effective, long overheadBytes) {
        return available >= 0 && effective.maximumBytes <= JvmFlags.PRETOUCH_HEAP_LIMIT
            && effective.preTouchesHeap() && remainingAfterAllocation(effective.initialBytes, overheadBytes) < 0;
    }

    private static long estimatedGameBytes(long maximumBytes, long overheadBytes) {
        return Math.min(Math.max(0, maximumBytes), Long.MAX_VALUE - overheadBytes) + overheadBytes;
    }

    public String allocationDescription(long maximumBytes, long overheadBytes, String format) {
        long combined = maximumBytes | overheadBytes;
        long unit = (combined % (JvmFlags.GIB / 8) == 0) ? JvmFlags.GIB : (combined % JvmFlags.MIB == 0 ? JvmFlags.MIB : 1);
        String suffix = unit == JvmFlags.GIB ? " GB" : unit == JvmFlags.MIB ? " MiB" : " B";
        NumberFormat number = NumberFormat.getNumberInstance();
        return String.format(format, number.format(maximumBytes / (double) unit) + suffix,
            number.format(overheadBytes / (double) unit) + suffix,
            number.format(estimatedGameBytes(maximumBytes, overheadBytes) / (double) unit) + suffix);
    }

    public String remainingDescription(long maximumBytes, long overheadBytes, Function<String, String> label) {
        long remaining = remainingAfterAllocation(maximumBytes, overheadBytes);
        return String.format(label.apply("ramRemaining"), available < 0 ? label.apply("ramUnknown") : ramAmount(remaining));
    }

    private static String ramAmount(long bytes) {
        long magnitude = Math.abs(bytes);
        String sign = bytes < 0 ? "−" : "";
        if (magnitude != 0 && magnitude < JvmFlags.GIB / 20) {
            if (magnitude < JvmFlags.MIB) return sign + NumberFormat.getIntegerInstance().format(magnitude) + " B";
            return sign + String.format("%.1f MiB", magnitude / (double) JvmFlags.MIB);
        }
        return sign + String.format("%.1f GB", magnitude / (double) JvmFlags.GIB);
    }

    public String allocationTooltip(long overheadBytes, JvmFlags.EffectiveArguments effective, Function<String, String> label) {
        String estimate = String.format(label.apply("ramEstimateTip"), ramAmount(overheadBytes));
        if (effective == null) return estimate;
        return estimate + "\n\n" + (effective.preTouchesHeap()
            ? String.format(label.apply("ramPreTouchTip"), ramAmount(effective.initialBytes))
            : label.apply("ramNoPreTouchTip"));
    }

    public int allocationWarningLevel(long maximumBytes, long overheadBytes) {
        long estimatedBytes = estimatedGameBytes(maximumBytes, overheadBytes);
        if (available < 0) return 0;
        if (estimatedBytes > available) return 2;
        if (estimatedBytes > Math.max(0, available - 2 * JvmFlags.GIB)) return 1;
        return 0;
    }

    static final class LaunchReview {
        final String warning;
        final String confirmation;
        final boolean lowerMemory;
        final boolean belowMinimum;

        LaunchReview(String warning, String settings, boolean lowerMemory, boolean belowMinimum) {
            this.warning = warning;
            this.confirmation = lowerMemory ? settings + ":windows" : settings;
            this.lowerMemory = lowerMemory;
            this.belowMinimum = belowMinimum;
        }

        boolean confirmedBy(String previous) {
            return previous != null && (confirmation.equals(previous)
                || !lowerMemory && (confirmation + ":windows").equals(previous));
        }
    }

    LaunchReview launchConfirmation(JvmFlags.EffectiveArguments effective, long overheadBytes, int minimumMiB,
        int recommendedMiB, Function<String, String> label) {
        boolean lowerMemory = WINDOWS && preTouchExceedsAvailable(effective, overheadBytes);
        boolean highHeap = effective.highHeapWarning();
        boolean belowMinimum = belowPackMinimum(effective.maximumBytes, minimumMiB);
        if (!lowerMemory && !highHeap && !belowMinimum) return new LaunchReview("", "", false, false);

        String warning = "";
        if (lowerMemory) {
            long needed = estimatedGameBytes(effective.initialBytes, overheadBytes);
            warning = String.format(label.apply("windowsPreTouchWarning"), heapAmount(available / JvmFlags.MIB),
                heapAmountBytes(needed), heapAmountBytes(effective.initialBytes), heapAmountBytes(overheadBytes));
        }
        if (highHeap) {
            if (!warning.isEmpty()) warning += "\n\n";
            warning += label.apply("ramHighHeapWarning");
        }
        String settings = effective.initialBytes + ":" + effective.maximumBytes + ":" + overheadBytes + ":" + highHeap;
        if (belowMinimum) {
            int target = recommendedTargetMiB(minimumMiB, recommendedMiB);
            settings += ":pack:" + minimumMiB + ":" + target;
            if (!warning.isEmpty()) warning += "\n\n";
            warning += String.format(label.apply("ramBelowMinimumWarning"), heapAmountBytes(effective.maximumBytes),
                heapAmount(minimumMiB), heapAmount(target));
        }
        return new LaunchReview(warning, settings, lowerMemory, belowMinimum);
    }

    public String allocationWarning(long maximumBytes, long overheadBytes, Function<String, String> label) {
        int level = allocationWarningLevel(maximumBytes, overheadBytes);
        if (level == 0) return "";
        return label.apply(level == 2 ? "ramExceededWarning" : "ramLowWarning") + "\n" + label.apply("ramWarningImpact");
    }

    public static boolean belowPackMinimum(long maximumBytes, int minimumMiB) {
        return minimumMiB > 0 && maximumBytes < minimumMiB * JvmFlags.MIB;
    }

    public static int recommendedTargetMiB(int minimumMiB, int recommendedMiB) {
        return Math.max(0, Math.max(minimumMiB, recommendedMiB));
    }

    public static String modpackRecommendation(int minimumMiB, int recommendedMiB, Function<String, String> label) {
        int target = recommendedTargetMiB(minimumMiB, recommendedMiB);
        if (target == 0) return "";
        String recommendation = String.format(label.apply("packMemoryRecommendation"), heapAmount(target));
        return minimumMiB > 0 ? String.format(label.apply("packMemoryMinimum"), heapAmount(minimumMiB)) + "\n" + recommendation
            : recommendation;
    }

    private static String heapAmountBytes(long bytes) {
        if (bytes % JvmFlags.MIB != 0) return NumberFormat.getIntegerInstance().format(bytes) + " B";
        return heapAmount(bytes / JvmFlags.MIB);
    }

    private static String heapAmount(long mib) {
        return mib % 1024 == 0 ? mib / 1024 + " GB" : NumberFormat.getIntegerInstance().format(mib) + " MiB";
    }

    private static final class CgroupMemory {

        private static final long V1_UNLIMITED_MIN = Long.MAX_VALUE & ~0xffffL;
        long total;
        long available;

        CgroupMemory(long total, long available) {
            this.total = total;
            this.available = available;
        }

        void readMounts(Path procRoot, Path conventionalMount, Path group, boolean unified) {
            boolean safeGroup = group.isAbsolute() && group.equals(group.normalize());
            boolean found = false;
            String marker = unified ? " - cgroup2 " : " - cgroup ";
            try (BufferedReader reader = Files.newBufferedReader(procRoot.resolve("self/mountinfo"), StandardCharsets.UTF_8)) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.contains(marker)) continue;
                    if (!unified && !ArraysSupport.contains(line.substring(line.lastIndexOf(' ') + 1), "memory")) continue;
                    String[] mount = line.split(" ", 6);
                    if (mount.length < 6) continue;
                    Path root = mountPath(mount[3]);
                    Path directory = mountPath(mount[4]);
                    if (safeGroup && group.startsWith(root)) {
                        readHierarchy(directory, root.relativize(group), unified);
                        found = true;
                    } else if (directory.equals(conventionalMount)) {
                        readHierarchy(directory, safeGroup ? group.getRoot().relativize(group) : null, unified);
                        found = true;
                    }
                }
            } catch (IOException ignored) {}
            if (!found) {
                readHierarchy(conventionalMount, safeGroup ? group.getRoot().relativize(group) : null, unified);
            }
        }

        private static Path mountPath(String field) {
            return Paths.get(field.replace("\\040", " ").replace("\\011", "\t").replace("\\012", "\n").replace("\\134", "\\"));
        }

        private void readHierarchy(Path directory, Path relative, boolean unified) {
            String limitName = unified ? "memory.max" : "memory.limit_in_bytes";
            String usageName = unified ? "memory.current" : "memory.usage_in_bytes";
            if (relative != null && !relative.toString().isEmpty()) {
                for (Path component : relative) {
                    if (unified || readCounter(directory.resolve("memory.use_hierarchy")) != 0) {
                        applyLimit(directory, limitName, usageName, unified);
                    }
                    directory = directory.resolve(component);
                    if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) return;
                }
            }
            applyLimit(directory, limitName, usageName, unified);
        }

        private void applyLimit(Path directory, String limitName, String usageName, boolean unified) {
            long limit = readCounter(directory.resolve(limitName));
            if (limit < 0 || (!unified && limit >= V1_UNLIMITED_MIN)) return;
            total = Math.min(total, limit);
            long usage = readCounter(directory.resolve(usageName));
            if (usage >= 0) available = Math.min(available, Math.max(0, limit - usage));
        }

        private static long readCounter(Path file) {
            try {
                if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return -1;
                String value = new String(Files.readAllBytes(file), StandardCharsets.UTF_8).trim();
                return value.equals("max") ? -1 : Long.parseLong(value);
            } catch (IOException | NumberFormatException ignored) {
                return -1;
            }
        }
    }

    private static final class ArraysSupport {

        static boolean contains(String commaSeparated, String value) {
            for (String item : commaSeparated.split(",")) {
                if (item.equals(value)) return true;
            }
            return false;
        }
    }
}
