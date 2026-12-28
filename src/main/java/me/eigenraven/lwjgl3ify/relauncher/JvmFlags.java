package me.eigenraven.lwjgl3ify.relauncher;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class JvmFlags {

    public static final int MIN_JAVA_MAJOR = 25;
    public static final int SHENANDOAH_MIN_PROCESSORS = 6;
    static final List<String> GENERATIONAL_SHENANDOAH_FLAGS = Collections.unmodifiableList(
        Arrays.asList("-XX:+UseShenandoahGC", "-XX:ShenandoahGCMode=generational"));
    private static final int SHENANDOAH_MIN_HEAP_MIB = 4096;
    public static final long MIB = 1024L * 1024;
    static final long GIB = 1024L * MIB;
    static final long PRETOUCH_HEAP_LIMIT = 10 * GIB;
    private static final Pattern MEMORY_VALUE = Pattern.compile("(?i)([0-9]+)([kmgt]?)");
    private static final Set<String> MANAGED_KEYS = Collections.unmodifiableSet(
        new LinkedHashSet<>(
            Arrays.asList(
                "MaxGCPauseMillis",
                "UseStringDeduplication",
                "ShenandoahGCMode",
                "UseCompactObjectHeaders",
                "AlwaysPreTouch",
                "PerfDisableSharedMem",
                "ParallelRefProcEnabled")));

    private JvmFlags() {}

    public enum Recommendation {
        G1_PROCESSORS("G1GC"),
        G1_HEAP("G1GC"),
        G1_PACK("G1GC"),
        G1_JVM("G1GC"),
        SHENANDOAH("GenerationalShenandoah");

        private final String collector;

        Recommendation(String collector) {
            this.collector = collector;
        }

        public static long thresholdMiB(int packMinimumMiB) {
            return Math.max(SHENANDOAH_MIN_HEAP_MIB, (long) packMinimumMiB + 2048);
        }

        private static Recommendation select(int processors, int maximumMiB, int packMinimumMiB,
            BooleanSupplier supportsShenandoah) {
            if (processors < SHENANDOAH_MIN_PROCESSORS) return G1_PROCESSORS;
            long threshold = thresholdMiB(packMinimumMiB);
            if (maximumMiB < threshold) return threshold > SHENANDOAH_MIN_HEAP_MIB ? G1_PACK : G1_HEAP;
            return supportsShenandoah.getAsBoolean() ? SHENANDOAH : G1_JVM;
        }
    }

    public static final class EffectiveArguments {

        public final List<String> arguments;
        public final long initialBytes;
        public final long maximumBytes;
        public final String collector;
        public final Recommendation recommendation;

        private EffectiveArguments(List<String> arguments, long initialBytes, long maximumBytes, Recommendation recommendation) {
            this.arguments = Collections.unmodifiableList(arguments);
            this.initialBytes = initialBytes;
            this.maximumBytes = maximumBytes;
            this.recommendation = recommendation;
            this.collector = recommendation == null ? collectorName(arguments) : recommendation.collector;
        }

        public int initialMiB() {
            return (int) Math.min(Integer.MAX_VALUE, initialBytes / MIB);
        }

        public int maximumMiB() {
            return (int) Math.min(Integer.MAX_VALUE, maximumBytes / MIB);
        }

        public boolean preTouchesHeap() {
            return arguments.lastIndexOf("-XX:+AlwaysPreTouch") > arguments.lastIndexOf("-XX:-AlwaysPreTouch");
        }

        public boolean highHeapWarning() {
            return recommendation == null && maximumMiB() > 8192 && !collector.equals("ZGC")
                && !collector.equals("Shenandoah") && !collector.equals("GenerationalShenandoah");
        }
    }

    private static List<String> collectorArguments(String collector) {
        switch (collector) {
            case "G1GC":
                return new ArrayList<>(Arrays.asList("-XX:+UseG1GC"));
            case "ZGC":
                return new ArrayList<>(Arrays.asList("-XX:+UseZGC"));
            case "Shenandoah":
                return new ArrayList<>(Arrays.asList("-XX:+UseShenandoahGC"));
            case "GenerationalShenandoah":
                return new ArrayList<>(GENERATIONAL_SHENANDOAH_FLAGS);
            case "Custom":
                return new ArrayList<>();
            default:
                throw new IllegalArgumentException("Unknown garbage collector: " + collector);
        }
    }

    private static List<String> recommendedArguments(Recommendation recommendation, long maximumBytes) {
        List<String> flags = collectorArguments(recommendation.collector);
        if (recommendation != Recommendation.SHENANDOAH) {
            flags.add("-XX:MaxGCPauseMillis=50");
            flags.add("-XX:+UseStringDeduplication");
        }
        if (maximumBytes <= PRETOUCH_HEAP_LIMIT) flags.add("-XX:+AlwaysPreTouch");
        flags.add("-XX:+PerfDisableSharedMem");
        flags.add("-XX:+UseCompactObjectHeaders");
        return flags;
    }

    public static EffectiveArguments resolve(int major, int minimumMiB, int maximumMiB, String manualCollector,
        boolean recommended, int processors, int packMinimumMiB, BooleanSupplier supportsShenandoah,
        boolean deduplicate, boolean recordJfr, String[] custom, List<String> additionalArguments) {
        if (major < MIN_JAVA_MAJOR) throw new IllegalArgumentException("Select a working Java 25 or newer installation.");
        if (minimumMiB < 1 || maximumMiB < 1) {
            throw new IllegalArgumentException("Starting and maximum memory must both be positive.");
        }
        Recommendation recommendation = recommended
            ? Recommendation.select(processors, maximumMiB, packMinimumMiB, supportsShenandoah) : null;
        List<String> defaults = new ArrayList<>();
        defaults.add("-Xms" + (recommended ? maximumMiB : minimumMiB) + "M");
        defaults.add("-Xmx" + maximumMiB + "M");
        defaults.addAll(recommended ? recommendedArguments(recommendation, maximumMiB * MIB) : collectorArguments(manualCollector));
        if (recordJfr) {
            defaults.add(
                "-XX:StartFlightRecording=name=launch,settings=profile,filename=launch.jfr,dumponexit=true,maxsize=256M");
        }
        defaults.addAll(additionalArguments);

        List<String> merged = recommended ? defaults : merge(defaults, custom, deduplicate);
        long initial = heapBytes(merged, true, -1);
        long maximum = heapBytes(merged, false, -1);
        if (initial <= 0 || maximum <= 0) {
            throw new IllegalArgumentException("Starting and maximum memory must both be positive.");
        }
        if (initial > maximum) {
            throw new IllegalArgumentException(
                "Starting memory must not exceed maximum memory after custom options are applied.");
        }
        return new EffectiveArguments(merged, initial, maximum, recommendation);
    }

    public static long maximumBytes(int maximumMiB, String[] custom) {
        return heapBytes(Arrays.asList(custom), false, maximumMiB * MIB);
    }

    public static long initialBytes(int minimumMiB, String[] custom) {
        return heapBytes(Arrays.asList(custom), true, minimumMiB * MIB);
    }

    static int launcherHeapMiB(List<String> arguments, boolean initial, int fallbackMiB) {
        try {
            long mib = heapBytes(arguments, initial, -1) / MIB;
            return mib > 0 && mib <= Integer.MAX_VALUE ? (int) mib : fallbackMiB;
        } catch (IllegalArgumentException unsupportedHeapOption) {
            return fallbackMiB;
        }
    }

    public static boolean hasOverrides(String custom) {
        try {
            for (String option : parseOptions(custom)) {
                if (isManaged(option)) return true;
            }
            return false;
        } catch (IllegalArgumentException failure) {
            return true;
        }
    }

    public static String[] parseOptions(String input) {
        List<String> tokens = new ArrayList<>();
        StringBuilder token = new StringBuilder();
        for (int start = skipWhitespace(input, 0); start < input.length();) {
            int end = readOption(input, start, token);
            tokens.add(token.toString());
            start = skipWhitespace(input, end);
        }
        return tokens.toArray(new String[0]);
    }

    public static String withoutMaximumHeapOptions(String input) {
        StringBuilder token = new StringBuilder();
        StringBuilder kept = null;
        int lastEnd = 0;
        boolean keepTrailingWhitespace = false;
        for (int start = skipWhitespace(input, 0); start < input.length();) {
            int end = readOption(input, start, token);
            keepTrailingWhitespace = !isMaximumHeap(token.toString().trim());
            if (!keepTrailingWhitespace) {
                if (kept == null) kept = new StringBuilder(input.length()).append(input, 0, lastEnd);
            } else if (kept != null) {
                kept.append(input, kept.length() == 0 ? start : lastEnd, end);
            }
            lastEnd = end;
            start = skipWhitespace(input, end);
        }
        if (kept == null) return input;
        if (keepTrailingWhitespace) kept.append(input, lastEnd, input.length());
        return kept.toString();
    }

    private static int skipWhitespace(String input, int i) {
        while (i < input.length() && Character.isWhitespace(input.charAt(i))) i++;
        return i;
    }

    private static int readOption(String input, int start, StringBuilder token) {
        token.setLength(0);
        boolean quoted = false;
        int i = start;
        for (; i < input.length(); i++) {
            char c = input.charAt(i);
            if (!quoted && Character.isWhitespace(c)) break;
            if (c == '"') {
                quoted = !quoted;
            } else if (c == '\\' && i + 1 < input.length()) {
                char next = input.charAt(i + 1);
                if (next == '"' || next == '\\' || Character.isWhitespace(next)) {
                    token.append(next);
                    i++;
                } else {
                    token.append(c);
                }
            } else {
                token.append(c);
            }
        }
        if (quoted) throw new IllegalArgumentException("Custom JVM options contain an unmatched quote.");
        return i;
    }

    private static String collectorName(List<String> flags) {
        if (flags.contains("-XX:+UseG1GC")) return "G1GC";
        if (flags.contains("-XX:+UseShenandoahGC"))
            return flags.contains("-XX:ShenandoahGCMode=generational") ? "GenerationalShenandoah" : "Shenandoah";
        if (flags.contains("-XX:+UseZGC")) return "ZGC";
        return "Custom";
    }

    public static List<String> merge(List<String> defaults, String[] custom, boolean deduplicate) {
        List<String> flags = new ArrayList<>(defaults);
        if (!deduplicate) {
            for (String option : custom) {
                if (option != null && !option.trim()
                    .isEmpty()) flags.add(option.trim());
            }
            return flags;
        }
        String selectedCollector = null;
        for (String option : custom) {
            if (option != null && isCollector(option.trim())
                && option.trim()
                    .startsWith("-XX:+")) {
                selectedCollector = option.trim();
            }
        }
        if (selectedCollector != null && !flags.contains(selectedCollector)) {
            flags.removeIf(
                flag -> isCollector(flag) || "MaxGCPauseMillis".equals(key(flag))
                    || "ShenandoahGCMode".equals(key(flag)));
            if (selectedCollector.equals("-XX:+UseZGC"))
                flags.removeIf(flag -> "UseCompactObjectHeaders".equals(key(flag)));
        }
        for (String option : custom) {
            if (option == null || option.trim()
                .isEmpty()) continue;
            String argument = option.trim();
            if (isCollector(argument) && argument.startsWith("-XX:+")) flags.removeIf(JvmFlags::isCollector);
            String key = key(argument);
            if (key != null) flags.removeIf(flag -> key.equals(key(flag)));
            flags.add(argument);
        }
        return flags;
    }

    public static List<String> managedArguments(List<String> arguments) {
        List<String> flags = new ArrayList<>();
        for (String argument : arguments) {
            if (isManaged(argument) && !isHeap(argument)) flags.add(argument);
        }
        return flags;
    }

    public static boolean isManaged(String argument) {
        String trimmed = argument == null ? "" : argument.trim();
        String key = key(trimmed);
        return isHeap(trimmed) || isCollector(trimmed) || key != null && MANAGED_KEYS.contains(key);
    }

    private static long heapBytes(List<String> arguments, boolean initial, long value) {
        for (String argument : arguments) {
            if (argument == null) continue;
            String option = argument.trim();
            String raw = null;
            if (initial && option.startsWith("-Xms")) raw = option.substring(4);
            else if (!initial && option.startsWith("-Xmx")) raw = option.substring(4);
            else if (initial && option.startsWith("-XX:InitialHeapSize=")) raw = option.substring(20);
            else if (!initial && option.startsWith("-XX:MaxHeapSize=")) raw = option.substring(16);
            if (raw != null) value = parseMemory(option, raw);
        }
        return value;
    }

    private static long parseMemory(String option, String raw) {
        Matcher match = MEMORY_VALUE.matcher(raw);
        if (!match.matches()) throw new IllegalArgumentException("Invalid memory size: " + option);
        String suffix = match.group(2)
            .toLowerCase(Locale.ROOT);
        long unit = suffix.equals("t") ? 1024L * GIB
            : suffix.equals("g") ? GIB : suffix.equals("m") ? MIB : suffix.equals("k") ? 1024L : 1L;
        try {
            return Math.multiplyExact(Long.parseLong(match.group(1)), unit);
        } catch (ArithmeticException | NumberFormatException failure) {
            throw new IllegalArgumentException("Invalid memory size: " + option, failure);
        }
    }

    private static boolean isCollector(String flag) {
        return flag.matches("-XX:[+-]Use\\w+GC");
    }

    private static boolean isMaximumHeap(String flag) {
        return flag.startsWith("-Xmx") || flag.startsWith("-XX:MaxHeapSize=");
    }

    private static boolean isHeap(String flag) {
        return isMaximumHeap(flag) || flag.startsWith("-Xms") || flag.startsWith("-XX:InitialHeapSize=");
    }

    private static String key(String flag) {
        if (isMaximumHeap(flag)) return "heap.maximum";
        if (flag.startsWith("-Xms") || flag.startsWith("-XX:InitialHeapSize=")) return "heap.initial";
        if (!flag.startsWith("-XX:")) return null;
        String key = flag.substring(4);
        if (key.startsWith("+") || key.startsWith("-")) key = key.substring(1);
        int equals = key.indexOf('=');
        return equals < 0 ? key : key.substring(0, equals);
    }
}
