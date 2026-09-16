package me.eigenraven.lwjgl3ify.startupdialog;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public final class SettingsAdvice {

    private SettingsAdvice() {}

    public static String describe(int minimum, int maximum, String collector, String custom) {
        List<String> messages = new ArrayList<>();
        if (minimum > maximum) messages.add("Initial heap exceeds maximum heap. Lower Xms or raise Xmx before running.");
        if (highHeapWarning(maximum, collector)) {
            messages.add("WARNING: Above 8 GiB without ZGC or Shenandoah selected. Lower Xmx or consider Generational ZGC (Java 21–24) or Generational Shenandoah (Java 25+). This is advice, not a JVM limit.");
        }
        if (Pattern.compile("(^|\\s|\")(-Xm[sx]|-XX:(MaxHeapSize|InitialHeapSize|[+-]Use\\w+GC|[+-]ZGenerational))").matcher(custom).find()) {
            messages.add("Custom options contain memory or GC flags. They can override or conflict with these controls; check Preview Java options.");
        }
        if (collector.equals("Custom")) messages.add("Custom adds no GC flags. Without your own flags, Java chooses its default collector.");
        if (messages.isEmpty()) messages.add("More heap is not automatically faster. Increase Xmx when the pack needs it; Xms does not need to match Xmx.");
        return String.join("\n", messages);
    }

    public static boolean highHeapWarning(int maximum, String collector) {
        return maximum > 8192 && !collector.equals("ZGC") && !collector.equals("GenerationalZGC")
            && !collector.equals("Shenandoah") && !collector.equals("GenerationalShenandoah");
    }
}
