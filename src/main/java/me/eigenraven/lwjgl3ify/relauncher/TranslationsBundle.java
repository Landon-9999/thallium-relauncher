package me.eigenraven.lwjgl3ify.relauncher;

import java.util.ListResourceBundle;

/**
 * The default English translations, and translation key constants.
 * We're using Java bundles instead of Property bundles to allow UTF-8 encoding in the sources.
 */
public class TranslationsBundle extends ListResourceBundle {

    public static final String REPORT_ESSENTIAL =
        "Essential Mod is fully incompatible with Thallium Relauncher and may prevent startup. Please use e4mc Retro instead for multiplayer.";
    public static final String REPORT_CLEANROOM_SUFFIX =
        " requires Cleanroom. Its required loader or APIs may be missing, causing startup failures or bugs.";
    public static final String REPORT_UNKNOWN_MOD = "<unknown mod>";

    public static final String KEY_CANCEL = "cancel";
    public static final String KEY_SAVE = "save";

    public static final String KEY_PROGRESS_DOWNLOADING_HEADER = "progressDownloading";

    public static final String KEY_SETTINGS_HEADER = "settingsHeader";
    static final String KEY_WELCOME_TITLE = "welcomeTitle";
    static final String KEY_RELAUNCHER_INTRO = "relauncherIntro";
    static final String KEY_WELCOME_SETTINGS = "welcomeSettings";
    static final String KEY_WELCOME_CONTINUE = "welcomeContinue";
    static final String KEY_CLOSE_CANCELS_LAUNCH = "closeCancelsLaunch";
    static final String KEY_SKIP_DESCRIPTION = "skipDescription";
    static final String KEY_SKIP_RESTORE = "skipRestore";
    static final String KEY_SKIP_RESTORE_PACK = "skipRestorePack";
    static final String KEY_SKIP_CONFIRM = "skipConfirm";
    static final String KEY_WELCOME_LAUNCH = "welcomeLaunch";
    static final String KEY_WELCOME_ADVANCED = "welcomeAdvanced";
    static final String KEY_WELCOME_LAUNCHING = "welcomeLaunching";
    static final String KEY_WELCOME_REVIEW_TITLE = "welcomeReviewTitle";
    static final String KEY_WELCOME_REVIEW_PROMPT = "welcomeReviewPrompt";
    static final String KEY_JAVA_SETUP_HEADING = "javaSetupHeading";
    static final String KEY_JAVA_SETUP_DESCRIPTION = "javaSetupDescription";
    static final String KEY_JAVA_SETUP_INSTALL = "javaSetupInstall";
    static final String KEY_JAVA_SETUP_CHOOSE = "javaSetupChoose";
    static final String KEY_JAVA_SETUP_PICKER = "javaSetupPicker";
    static final String KEY_JAVA_SETUP_CHECKING = "javaSetupChecking";
    static final String KEY_JAVA_SETUP_INVALID = "javaSetupInvalid";
    static final String KEY_JAVA_SETUP_CONNECTING = "javaSetupConnecting";
    static final String KEY_JAVA_SETUP_EXTRACTING = "javaSetupExtracting";
    static final String KEY_JAVA_SETUP_BYTES = "javaSetupBytes";
    static final String KEY_JAVA_SETUP_BYTES_UNKNOWN = "javaSetupBytesUnknown";
    static final String KEY_JAVA_SETUP_CANCELLING = "javaSetupCancelling";
    static final String KEY_JAVA_SETUP_CANCELLED = "javaSetupCancelled";
    static final String KEY_JAVA_SETUP_FAILED = "javaSetupFailed";
    static final String KEY_JAVA_SETUP_SELECTION_FAILED = "javaSetupSelectionFailed";
    static final String KEY_JAVA_SETUP_MANUAL = "javaSetupManual";
    static final String KEY_JAVA_SETUP_URL = "javaSetupUrl";
    public static final String KEY_ADD_JAVA = "addJava";
    public static final String KEY_REFRESH = "refresh";
    static final String KEY_MANAGE_JAVA = "manageJava";
    static final String KEY_INSTALL_CORRETTO = "installCorretto";
    static final String KEY_JAVA_DOWNLOAD_HELP = "javaDownloadHelp";
    public static final String KEY_RUN_GAME = "runGame";
    public static final String KEY_JAVA_EXECUTABLE = "javaExecutable";
    public static final String KEY_MIN_MOD_JAVA = "minModJava";
    public static final String KEY_TAB_BASIC = "tabBasic";
    public static final String KEY_TAB_ADVANCED = "tabAdvanced";
    public static final String KEY_JAVA_OPTIONS = "javaOptions";
    public static final String KEY_MIN_MEMORY_MB = "minMemoryMB";
    public static final String KEY_MAX_MEMORY_MB = "maxMemoryMB";
    static final String KEY_RAM_HEADING = "ramHeading";
    static final String KEY_SHOW_MEMORY_BAR = "showMemoryBar";
    static final String KEY_MEMORY_BAR_LEGEND = "memoryBarLegend";
    static final String KEY_RAM_EQUATION = "ramEquation";
    static final String KEY_RAM_REMAINING = "ramRemaining";
    static final String KEY_RAM_UNKNOWN = "ramUnknown";
    static final String KEY_RAM_ESTIMATE_TIP = "ramEstimateTip";
    static final String KEY_RAM_PRE_TOUCH_TIP = "ramPreTouchTip";
    static final String KEY_RAM_NO_PRE_TOUCH_TIP = "ramNoPreTouchTip";
    static final String KEY_PACK_MEMORY_MINIMUM = "packMemoryMinimum";
    static final String KEY_PACK_MEMORY_RECOMMENDATION = "packMemoryRecommendation";
    static final String KEY_PACK_APPLY_MEMORY = "packApplyMemory";
    static final String KEY_PACK_BELOW_MINIMUM = "packBelowMinimum";
    static final String KEY_PACK_TARGET_UNAVAILABLE = "packTargetUnavailable";
    static final String KEY_PACK_TARGET_UNKNOWN_RAM = "packTargetUnknownRam";
    public static final String KEY_GARBAGE_COLLECTOR = "garbageCollector";
    public static final String KEY_CUSTOM_OPTIONS = "customOptions";
    public static final String KEY_SKIP_IN_FUTURE = "skipInFuture";
    public static final String KEY_FORWARD_LOGS = "forwardLogs";
    public static final String KEY_SHOW_LOG_WINDOW = "showLogWindow";
    public static final String KEY_DEDUPLICATE_JVM_OPTIONS = "deduplicateJvmOptions";
    public static final String KEY_RECORD_JFR = "recordJfr";
    public static final String KEY_ALLOW_DEBUGGER = "allowDebugger";
    public static final String KEY_WAIT_FOR_DEBUGGER = "waitForDebugger";
    public static final String KEY_MIXIN_DEBUG = "mixinDebug";
    public static final String KEY_MIXIN_EXPORT_CLASSES = "mixinExportClasses";
    public static final String KEY_MIXIN_COUNT_INJECTIONS = "mixinCountInjections";
    public static final String KEY_FML_DEBUG_AT = "fmlDebugAT";
    public static final String KEY_RFB_DUMP_CLASSES = "rfbDumpClasses";
    public static final String KEY_RFB_DUMP_CLASSES_PER_TRANSFORMER = "rfbDumpClassesPerTransformer";
    public static final String KEY_FORWARD_LOGS_TIP = "forwardLogsTip";
    static final String KEY_FORWARD_LOGS_WINDOWS = "forwardLogsWindows";
    static final String KEY_FORWARD_LOGS_CONFIRM = "forwardLogsConfirm";
    public static final String KEY_PREVIEW_JAVA_OPTS = "previewJavaOpts";

    @Override
    protected Object[][] getContents() {
        return new Object[][] {
            // spotless:off
            { KEY_CANCEL, "Cancel" },
            { KEY_SAVE, "Save" },
            { "saveTip", "Save settings without launching Minecraft." },
            { "settingsSaved", "Settings saved." },
            { KEY_PROGRESS_DOWNLOADING_HEADER, "Downloading Thallium Relauncher libraries..." },

            { KEY_SETTINGS_HEADER, "Thallium Relauncher" },
            { "compatHeading", "Review conflicting mods" },
            { "compatEssential", REPORT_ESSENTIAL },
            { "compatCleanroom", "%s" + REPORT_CLEANROOM_SUFFIX },
            { "compatUnknownMod", REPORT_UNKNOWN_MOD },
            { "compatE4mcLink", "Get e4mc Retro on CurseForge" },
            { "compatShow", "Show full report" },
            { "compatHide", "Hide full report" },
            { "compatCopy", "Copy report" },
            { "compatCopied", "Report copied" },
            { "compatCopyRetry", "Clipboard unavailable. Try again" },
            { "compatOpenFolder", "Open mods folder" },
            { "compatFolderError", "Could not open the folder:\n%s" },
            { "compatExit", "Exit" },
            { KEY_WELCOME_TITLE, "Thallium Relauncher" },
            { KEY_RELAUNCHER_INTRO, "Thallium Relauncher is installed in this modpack. It relaunches the game with Java 25 or newer and LWJGL 3." },
            { KEY_WELCOME_SETTINGS, "Settings" },
            { KEY_WELCOME_CONTINUE, "Continue to Settings" },
            { KEY_CLOSE_CANCELS_LAUNCH, "Closing this window cancels the launch." },
            { KEY_WELCOME_LAUNCH, "Launch Minecraft" },
            { KEY_WELCOME_ADVANCED, "Advanced" },
            { KEY_WELCOME_LAUNCHING, "Checking launch settings..." },
            { KEY_WELCOME_REVIEW_TITLE, "Review memory settings" },
            { KEY_WELCOME_REVIEW_PROMPT, "Launch with these settings anyway?" },
            { "windowsRamTitle", "Low available RAM in Windows" },
            { "packMinimumTitle", "Below the modpack RAM minimum" },
            { "windowsPreTouchWarning", "Windows has %s of RAM available. Minecraft needs about %s at startup (%s starting memory plus %s estimated overhead). Close other apps to free up RAM. Windows may freeze briefly if you launch now." },
            { "lowerMemory", "Lower memory" },
            { "launchAnyway", "Launch anyway" },
            { "dismissPackMinimum", "Don't show the modpack minimum RAM warning again" },
            { "javaExecutableTip", "Choose the Java version for this instance. Use Manage Java to add an existing installation or install Amazon Corretto." },
            { "maximizedTip", "Open the game window at the largest size your desktop allows without switching to fullscreen." },
            { "gamescopeTip", "Run Minecraft inside Gamescope to control scaling, resolution and frame rate. Install gamescope first and make sure it is on your PATH." },
            { "maximumMemory", "Maximum memory" },
            { "maximumSliderTip", "Adjust maximum memory in 0.5 GB steps. For an exact value, turn off recommended JVM flags and use the Advanced tab." },
            { "useRecommendedJvmFlags", "Use recommended JVM flags" },
            { "recommendedFlagsTip", "Thallium chooses a garbage collector based on available CPU threads, maximum memory and the modpack minimum. Starting memory matches maximum memory." },
            { "gcProcessors", "G1GC · CPU threads: %d. Thallium selects Shenandoah from %d threads." },
            { "gcHeap", "G1GC · Shenandoah starts at %s of maximum memory." },
            { "gcPack", "G1GC · Shenandoah starts at %s (modpack minimum + 2 GB)." },
            { "gcJvm", "G1GC · The selected Java installation does not support Generational Shenandoah." },
            { "gcShenandoah", "Generational Shenandoah · CPU threads: %d · Heap threshold: %s" },
            { "overrideFlagsTitle", "Override recommended JVM flags" },
            { "overrideFlagsPrompt", "Manual JVM flags can prevent startup or reduce performance.\n\nUse your saved garbage collector and custom options instead of the recommended defaults?" },
            { "startingHeapTip", "How much memory Java sets aside for Minecraft at startup. With recommended JVM flags on, this matches Maximum memory." },
            { "maximumHeapTip", "How much memory Java can use for the game. Minecraft also needs RAM for things like graphics, so its total use can be higher." },
            { "collectorTip", "Turn off recommended JVM flags to use this collector." },
            { "customOptionsTip", "Turn off recommended JVM flags to use custom options. Your saved options are kept in recommended mode.\nWith deduplication on, each option replaces earlier settings for the same JVM option." },
            { "resizeOptionsTip", "Drag to resize the custom options box." },
            { "deduplicateTip", "Replace earlier options for the same JVM setting. Turn this off to keep repeated CompileCommand options. Conflicting collectors or other incompatible options can prevent startup." },
            { "recordJfrTip", "Save JVM profiling data to launch.jfr in the instance folder on normal exit. Uses profile settings and maxsize=256M. A new recording replaces the old one. Forced termination can lose the recording. Native memory tracking and compiler diagnostics require custom JVM options." },
            { "invalidSettings", "Invalid settings" },
            { "highHeapGuidance", "Maximum memory is above 8 GB without ZGC or Shenandoah. Use Generational Shenandoah or ZGC, or lower maximum memory." },
            { "insufficientRam", "Not enough RAM to launch" },
            { "applySettingsError", "Could not apply settings" },
            { "launcherExited", "The launcher process stopped. Start this instance again from your Minecraft launcher." },
            { "warningTitle", "Warning" },
            { "warningsTitle", "Warnings" },
            { "customMemory", "Custom: %s" },
            { "ramPreTouchError", "Minecraft needs about %s of RAM at startup, including the starting memory and estimated overhead. Only %s is available. Lower the memory setting or close other apps." },
            { "ramHighHeapWarning", "Maximum memory is above 8 GB without ZGC or Shenandoah." },
            { "ramBelowMinimumWarning", "Maximum memory is %s. This modpack requires at least %s. In Settings, apply the recommended %s or increase Maximum memory yourself." },
            { "ramExceededWarning", "Maximum memory plus estimated overhead exceeds your usable system RAM." },
            { "ramLowWarning", "Less than 2 GB of RAM may remain if Minecraft uses all the memory you assigned." },
            { "ramWarningImpact", "This may cause stuttering or leave too little memory for other apps." },
            { KEY_JAVA_SETUP_HEADING, "Set up Java for Minecraft" },
            { KEY_JAVA_SETUP_DESCRIPTION, "Thallium couldn't find a compatible Java installation. Install Amazon Corretto 25 or choose an existing Java installation. Your system Java stays unchanged." },
            { KEY_JAVA_SETUP_INSTALL, "Install Java 25" },
            { KEY_JAVA_SETUP_CHOOSE, "Choose existing Java" },
            { KEY_JAVA_SETUP_PICKER, "Choose a Java installation folder or executable" },
            { KEY_JAVA_SETUP_CHECKING, "Checking the selected Java installation…" },
            { KEY_JAVA_SETUP_INVALID, "Choose a working Java 25 or newer installation." },
            { KEY_JAVA_SETUP_CONNECTING, "Connecting to Amazon Corretto…" },
            { KEY_JAVA_SETUP_EXTRACTING, "Extracting and checking Java…" },
            { KEY_JAVA_SETUP_BYTES, "%s / %s bytes" },
            { KEY_JAVA_SETUP_BYTES_UNKNOWN, "%s bytes downloaded" },
            { KEY_JAVA_SETUP_CANCELLING, "Cancelling installation…" },
            { KEY_JAVA_SETUP_CANCELLED, "Installation cancelled." },
            { KEY_JAVA_SETUP_FAILED, "Could not install Java 25: %s" },
            { KEY_JAVA_SETUP_SELECTION_FAILED, "Could not select Java: %s" },
            { KEY_JAVA_SETUP_MANUAL, "Download Java manually" },
            { KEY_JAVA_SETUP_URL, "Open this address in your browser: %s" },
            { KEY_REFRESH, "Refresh" },
            { KEY_ADD_JAVA, "Add Java..." },
            { KEY_MANAGE_JAVA, "Manage Java" },
            { KEY_INSTALL_CORRETTO, "Install Corretto %d" },
            { KEY_JAVA_DOWNLOAD_HELP, "Downloads / help" },
            { KEY_RUN_GAME, "Launch" },
            { KEY_JAVA_EXECUTABLE, "Java (25+ required)" },
            { KEY_MIN_MOD_JAVA, "Minimum Java version required by your mods: %s" },
            { KEY_TAB_BASIC, "Basic" },
            { KEY_TAB_ADVANCED, "Advanced" },
            { KEY_JAVA_OPTIONS, "Java options: " },
            { KEY_MIN_MEMORY_MB, "Starting memory (MiB)" },
            { KEY_MAX_MEMORY_MB, "Maximum memory (MiB)" },
            { KEY_RAM_HEADING, "Estimated Minecraft RAM" },
            { KEY_SHOW_MEMORY_BAR, "Show RAM bar" },
            { KEY_MEMORY_BAR_LEGEND, "Blue: RAM already in use. Orange: maximum game memory plus estimated overhead. Gray: RAM left. Red: the estimate exceeds available RAM." },
            { KEY_RAM_EQUATION, "%1$s Maximum + %2$s Overhead = %3$s Total" },
            { KEY_RAM_REMAINING, "Remaining RAM: %s" },
            { KEY_RAM_UNKNOWN, "unknown" },
            { KEY_RAM_ESTIMATE_TIP, "The estimate adds %s to Maximum memory for the extra RAM Minecraft needs. The actual amount depends on your mods and what you are doing in the game.\nIf Java uses the starting memory immediately and Maximum memory is 10 GB or less, the launcher checks for enough RAM at startup. If there isn't enough, Windows asks before launching; other systems block launch. Otherwise, low RAM is only a warning." },
            { KEY_RAM_PRE_TOUCH_TIP, "Java will use the full %s of starting memory at launch." },
            { KEY_RAM_NO_PRE_TOUCH_TIP, "Java does not need to use all the starting memory immediately." },
            { KEY_PACK_MEMORY_MINIMUM, "Modpack minimum: %s." },
            { KEY_PACK_MEMORY_RECOMMENDATION, "Modpack recommendation: %s." },
            { KEY_PACK_APPLY_MEMORY, "Apply recommended memory" },
            { KEY_PACK_BELOW_MINIMUM, "Maximum memory is below the modpack minimum." },
            { KEY_PACK_TARGET_UNAVAILABLE, "Not enough RAM is available for the recommended memory setting plus estimated overhead." },
            { KEY_PACK_TARGET_UNKNOWN_RAM, "Available RAM is unknown. Set Maximum memory yourself." },
            { KEY_GARBAGE_COLLECTOR, "Garbage collector" },
            { KEY_CUSTOM_OPTIONS, "Custom options" },
            { KEY_SKIP_IN_FUTURE, "Skip Welcome and Settings on future launches" },
            { KEY_SKIP_DESCRIPTION, "Minecraft will use your saved settings without showing either window." },
            { KEY_SKIP_RESTORE, "To show Settings again, set hideSettingsOnLaunch to false in config/thalliumrelauncher.json." },
            { KEY_SKIP_RESTORE_PACK, "To show Settings again, set both hideSettingsOnLaunch and skipWelcomeAfterFirstSuccessfulLaunch to false in config/thalliumrelauncher.json." },
            { KEY_SKIP_CONFIRM, "Skip both windows on future launches?" },

            { KEY_FORWARD_LOGS, "Forward logs to the launcher" },
            { KEY_FORWARD_LOGS_TIP, "Send game output to the launcher's console instead of opening the graphical log window. On Linux, Thallium tries to replace the original Java process. Otherwise, that process stays open and uses extra RAM." },
            { KEY_FORWARD_LOGS_WINDOWS, "On Windows, log forwarding keeps the original Java process running alongside Minecraft. Both use RAM.\n\nOriginal Java heap: %1$s MiB initially, %2$s MiB maximum.\n\nTo reduce RAM use, set both minimum and maximum memory to 256 MiB in your launcher's instance settings. Set Minecraft's memory separately in Thallium Relauncher." },
            { KEY_FORWARD_LOGS_CONFIRM, "Enable log forwarding?" },
            { KEY_SHOW_LOG_WINDOW, "Show graphical log window" },
            { KEY_DEDUPLICATE_JVM_OPTIONS, "Deduplicate JVM options" },
            { KEY_RECORD_JFR, "Record Java Flight Recorder (JFR)" },
            { KEY_ALLOW_DEBUGGER, "Allow attaching a debugger" },
            { KEY_WAIT_FOR_DEBUGGER, "Wait for debugger" },
            { KEY_MIXIN_DEBUG, "Mixin: Debug" },
            { KEY_MIXIN_EXPORT_CLASSES, "Mixin: Export classes" },
            { KEY_MIXIN_COUNT_INJECTIONS, "Mixin: Count injections" },
            { KEY_FML_DEBUG_AT, "FML: Debug Access Transformers" },
            { KEY_RFB_DUMP_CLASSES, "RFB: Dump loaded classes" },
            { KEY_RFB_DUMP_CLASSES_PER_TRANSFORMER, "RFB: Dump classes per transformer" },
            { KEY_PREVIEW_JAVA_OPTS, "Preview Java options" },
            // spotless:on
        };
    }
}
