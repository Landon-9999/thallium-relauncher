package me.eigenraven.lwjgl3ify.startupdialog;

public final class SettingsAdvice {

    private SettingsAdvice() {}

    public static boolean highHeapWarning(int maximum, String collector) {
        return maximum > 8192 && !collector.equals("ZGC") && !collector.equals("GenerationalZGC")
            && !collector.equals("Shenandoah") && !collector.equals("GenerationalShenandoah");
    }
}
