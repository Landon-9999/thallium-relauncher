package me.eigenraven.lwjgl3ify.relauncher;

import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

import javax.management.MBeanServer;
import javax.management.ObjectName;

public final class SystemMemory {

    public final long total;
    public final long available;
    private static final boolean WINDOWS = System.getProperty("os.name", "").startsWith("Windows");
    private final boolean includesCache;
    private final boolean constrained;

    private SystemMemory(long total, long available, boolean includesCache, boolean constrained) {
        this.total = total;
        this.available = available >= 0 && total > 0 ? Math.min(total, available) : -1;
        this.includesCache = includesCache;
        this.constrained = constrained;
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
            return new SystemMemory(total, free, false, false);
        } catch (Exception ignored) {
            return new SystemMemory(-1, -1, false, false);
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

        CgroupMemory cgroup = readCgroup(procRoot, cgroupRoot);
        if (cgroup != null && cgroup.limit > 0 && cgroup.limit < Long.MAX_VALUE / 2) {
            long cgroupAvailable = Math.max(0, cgroup.limit - Math.max(0, cgroup.usage));
            return new SystemMemory(
                Math.min(total, cgroup.limit),
                Math.min(available, cgroupAvailable),
                false,
                cgroup.limit < total);
        }
        return new SystemMemory(total, available, true, false);
    }

    private static CgroupMemory readCgroup(Path procRoot, Path cgroupRoot) {
        try {
            List<String> membership = Files.readAllLines(procRoot.resolve("self/cgroup"), StandardCharsets.UTF_8);
            for (String line : membership) {
                String[] fields = line.split(":", 3);
                if (fields.length != 3) continue;
                Path relative = relative(fields[2]);
                if (fields[0].equals("0") && fields[1].isEmpty()) {
                    CgroupMemory value = readCgroupFiles(cgroupRoot.resolve(relative), "memory.max", "memory.current");
                    if (value != null) return value;
                }
                if (ArraysSupport.contains(fields[1], "memory")) {
                    CgroupMemory value = readCgroupFiles(
                        cgroupRoot.resolve("memory")
                            .resolve(relative),
                        "memory.limit_in_bytes",
                        "memory.usage_in_bytes");
                    if (value == null) value = readCgroupFiles(
                        cgroupRoot.resolve(relative),
                        "memory.limit_in_bytes",
                        "memory.usage_in_bytes");
                    if (value != null) return value;
                }
            }
            CgroupMemory direct = readCgroupFiles(cgroupRoot, "memory.max", "memory.current");
            return direct != null ? direct
                : readCgroupFiles(cgroupRoot.resolve("memory"), "memory.limit_in_bytes", "memory.usage_in_bytes");
        } catch (Exception ignored) {
            return null;
        }
    }

    private static CgroupMemory readCgroupFiles(Path directory, String limitName, String usageName) {
        try {
            Path limitPath = directory.resolve(limitName);
            Path usagePath = directory.resolve(usageName);
            if (!Files.isRegularFile(limitPath) || !Files.isRegularFile(usagePath)) return null;
            String limitText = new String(Files.readAllBytes(limitPath), StandardCharsets.UTF_8).trim();
            long limit = limitText.equals("max") ? Long.MAX_VALUE : Long.parseLong(limitText);
            long usage = Long.parseLong(new String(Files.readAllBytes(usagePath), StandardCharsets.UTF_8).trim());
            return new CgroupMemory(limit, usage);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static Path relative(String path) {
        while (path.startsWith("/")) path = path.substring(1);
        return path.isEmpty() ? Paths.get("") : Paths.get(path);
    }

    private static long kibibytes(String line) {
        return Long.parseLong(
            line.trim()
                .split("\\s+")[1])
            * 1024;
    }

    public int usedPercent() {
        return total > 0 && available >= 0 ? (int) Math.round(100.0 * (total - available) / total) : 0;
    }

    public long remainingAfterAllocation(long maximumBytes, long overheadBytes) {
        return available - estimatedGameBytes(maximumBytes, overheadBytes);
    }

    public String launchMemoryError(JvmFlags.EffectiveArguments effective, long overheadBytes) {
        if (WINDOWS || !preTouchExceedsAvailable(effective, overheadBytes)) return "";
        long needed = estimatedGameBytes(effective.initialBytes, overheadBytes);
        return "The pre-touched starting heap plus estimated overhead needs " + ramAmount(needed)
            + ", but only " + ramAmount(available) + " of RAM is available. Lower the starting heap or close other apps.";
    }

    private boolean preTouchExceedsAvailable(JvmFlags.EffectiveArguments effective, long overheadBytes) {
        return available >= 0 && effective.maximumBytes <= JvmFlags.PRETOUCH_HEAP_LIMIT
            && effective.preTouchesHeap() && remainingAfterAllocation(effective.initialBytes, overheadBytes) < 0;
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

    private static long estimatedGameBytes(long maximumBytes, long overheadBytes) {
        return Math.min(Math.max(0, maximumBytes), Long.MAX_VALUE - overheadBytes) + overheadBytes;
    }

    public String allocationDescription(long maximumBytes, long overheadBytes) {
        if (total <= 0 || available < 0) return "Allocation estimate unavailable";
        long remaining = remainingAfterAllocation(maximumBytes, overheadBytes);
        return String.format(
            Locale.getDefault(),
            "Estimate: %.1f GB in use · %.1f GB game max + %.1f GB overhead · %.1f GB %s",
            (total - available) / 1073741824.0,
            maximumBytes / 1073741824.0,
            overheadBytes / 1073741824.0,
            Math.abs(remaining) / 1073741824.0,
            remaining < 0 ? "short" : "left");
    }

    public int allocationEndPercent(long maximumBytes, long overheadBytes) {
        if (total <= 0 || available < 0) return 0;
        return (int) Math
            .round(100.0 * (total - available + Math.min(available, estimatedGameBytes(maximumBytes, overheadBytes))) / total);
    }

    public String allocationTooltip(long overheadBytes) {
        return String.format(
            Locale.getDefault(),
            "Blue: memory already in use.\nAmber: selected maximum game memory plus %.1f GB estimated overhead."
                + "\nRed: game memory plus overhead exceeds currently available RAM.\nGray: estimated memory left."
                + "\n\nThe bar is capped at total RAM; any shortfall is shown below."
                + "\nThis is an estimate, not a reservation.\nActual overhead can exceed this estimate; the maximum heap setting is unchanged.",
            overheadBytes / 1073741824.0);
    }

    public int allocationWarningLevel(long maximumBytes, long overheadBytes) {
        long estimatedBytes = estimatedGameBytes(maximumBytes, overheadBytes);
        if ((total > 0 && estimatedBytes > total) || (available >= 0 && estimatedBytes > available)) return 2;
        if (available >= 0 && estimatedBytes > Math.max(0, available - 2L * 1024 * 1024 * 1024)) return 1;
        return 0;
    }

    static final class LaunchReview {
        final String warning;
        final boolean lowerMemory;

        LaunchReview(String warning, boolean lowerMemory) {
            this.warning = warning;
            this.lowerMemory = lowerMemory;
        }
    }

    LaunchReview launchConfirmation(JvmFlags.EffectiveArguments effective, long overheadBytes, Function<String, String> label) {
        boolean lowerMemory = WINDOWS && preTouchExceedsAvailable(effective, overheadBytes);
        String warning = lowerMemory ? label.apply("windowsPreTouchWarning") : "";
        if (effective.highHeapWarning()) {
            if (!warning.isEmpty()) warning += "\n";
            warning += "Maximum memory is above 8 GB without ZGC or Shenandoah.";
        }
        return new LaunchReview(warning, lowerMemory);
    }

    public String allocationWarning(long maximumBytes, long overheadBytes) {
        int level = allocationWarningLevel(maximumBytes, overheadBytes);
        if (level == 0) return "";
        return (level == 2 ? "Warning: Maximum memory plus estimated overhead exceeds your usable system RAM."
            : "Warning: Maximum memory plus estimated overhead leaves less than 2 GB of "
                + (includesCache ? "available" : "usable")
                + " RAM to spare.")
            + "\nThis may cause stuttering or leave too little memory for other apps.";
    }

    public static String modpackRecommendation(int minimumMiB) {
        if (minimumMiB <= 0) return "";
        String amount = minimumMiB % 1024 == 0 ? Integer.toString(minimumMiB / 1024)
            : String.format(Locale.getDefault(), "%.1f", minimumMiB / 1024.0);
        return "Modpack recommendation: at least " + amount + " GB maximum memory.";
    }

    public String description() {
        if (total <= 0 || available < 0) return "System RAM reading unavailable";
        return String.format(
            Locale.getDefault(),
            "System RAM: %.1f GB %s of %.1f GB %s",
            available / 1073741824.0,
            includesCache ? "available" : "usable",
            total / 1073741824.0,
            constrained ? "process limit" : "total");
    }

    public String tooltip() {
        return "Current system memory use. Updates every two seconds."
            + (constrained ? " Values respect the active Linux control-group memory limit."
                : includesCache ? " Available memory includes reclaimable cache." : "")
            + " Your selected game memory is not reserved yet.";
    }

    private static final class CgroupMemory {

        final long limit;
        final long usage;

        CgroupMemory(long limit, long usage) {
            this.limit = limit;
            this.usage = usage;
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
