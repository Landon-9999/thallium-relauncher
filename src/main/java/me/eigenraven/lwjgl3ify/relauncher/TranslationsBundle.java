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
    static final String KEY_WELCOME_DESCRIPTION = "welcomeDescription";
    static final String KEY_WELCOME_SETTINGS_DESCRIPTION = "welcomeSettingsDescription";
    static final String KEY_WELCOME_SETTINGS = "welcomeSettings";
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
    public static final String KEY_PREVIEW_JAVA_OPTS = "previewJavaOpts";

    @Override
    protected Object[][] getContents() {
        return new Object[][] {
            // spotless:off
            { KEY_CANCEL, "Cancel" },
            { KEY_SAVE, "Save and close" },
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
            { KEY_WELCOME_DESCRIPTION, "Thallium Relauncher runs this Minecraft instance with modern Java and LWJGL 3. Choose Launch to play, or Advanced to change Java, memory, and other settings." },
            { KEY_WELCOME_SETTINGS_DESCRIPTION, "Thallium Relauncher runs this Minecraft instance with modern Java and LWJGL 3. Open Settings to review Java and memory before launching the game." },
            { KEY_WELCOME_SETTINGS, "Settings" },
            { KEY_WELCOME_LAUNCH, "Launch" },
            { KEY_WELCOME_ADVANCED, "Advanced" },
            { KEY_WELCOME_LAUNCHING, "Checking launch settings..." },
            { KEY_WELCOME_REVIEW_TITLE, "Review memory settings" },
            { KEY_WELCOME_REVIEW_PROMPT, "Launch with these settings anyway?" },
            { "windowsPreTouchWarning", "The starting heap plus estimated overhead exceeds available physical RAM. Java will touch the starting heap immediately. Starting Minecraft may make Windows temporarily unresponsive." },
            { "lowerMemory", "Lower memory" },
            { "launchAnyway", "Launch anyway" },
            { KEY_JAVA_SETUP_HEADING, "Java 21 or newer is required" },
            { KEY_JAVA_SETUP_DESCRIPTION, "Install Amazon Corretto 25 once for your Thallium instances, or choose an existing Java installation. Your system Java stays unchanged." },
            { KEY_JAVA_SETUP_INSTALL, "Install Java 25" },
            { KEY_JAVA_SETUP_CHOOSE, "Choose existing Java" },
            { KEY_JAVA_SETUP_PICKER, "Choose a Java installation folder or executable" },
            { KEY_JAVA_SETUP_CHECKING, "Checking the selected Java installation…" },
            { KEY_JAVA_SETUP_INVALID, "Choose a working Java 21 or newer installation." },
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
            { KEY_JAVA_EXECUTABLE, "Java (21+ required, 25 recommended)" },
            { KEY_MIN_MOD_JAVA, "Minimum Java version required by your mods: %s" },
            { KEY_TAB_BASIC, "Basic" },
            { KEY_TAB_ADVANCED, "Advanced" },
            { KEY_JAVA_OPTIONS, "Java options: " },
            { KEY_MIN_MEMORY_MB, "Starting heap (MiB)" },
            { KEY_MAX_MEMORY_MB, "Max heap (MiB)" },
            { KEY_RAM_HEADING, "Estimated Minecraft RAM" },
            { KEY_SHOW_MEMORY_BAR, "Show RAM bar" },
            { KEY_MEMORY_BAR_LEGEND, "Blue: RAM already in use. Orange: Minecraft heap plus estimated overhead. Gray: RAM left. Red: the estimate exceeds available RAM." },
            { KEY_RAM_EQUATION, "%1$s Maximum + %2$s Overhead = %3$s Total" },
            { KEY_RAM_REMAINING, "Remaining RAM: %s" },
            { KEY_RAM_UNKNOWN, "unknown" },
            { KEY_RAM_ESTIMATE_TIP, "This estimate adds %s to the maximum heap for RAM used outside the heap. Actual overhead varies with your mods and what the game is doing.\nWith pre-touch off or a maximum heap above 10 GB, low RAM is only a warning. Otherwise, if the starting heap plus overhead exceeds available RAM, Windows asks before launching; other systems block launch." },
            { KEY_RAM_PRE_TOUCH_TIP, "Java touches the %s starting heap at launch." },
            { KEY_RAM_NO_PRE_TOUCH_TIP, "Without pre-touch, Java need not use the whole heap at startup." },
            { KEY_PACK_MEMORY_MINIMUM, "Modpack minimum: %s." },
            { KEY_PACK_MEMORY_RECOMMENDATION, "Modpack recommendation: %s." },
            { KEY_PACK_APPLY_MEMORY, "Apply recommended memory" },
            { KEY_PACK_BELOW_MINIMUM, "Maximum memory is below the modpack minimum." },
            { KEY_PACK_TARGET_UNAVAILABLE, "Available RAM is too low for the recommended heap plus estimated overhead." },
            { KEY_PACK_TARGET_UNKNOWN_RAM, "Available RAM is unknown. Choose the heap size manually." },
            { KEY_GARBAGE_COLLECTOR, "Garbage collector" },
            { KEY_CUSTOM_OPTIONS, "Custom options" },
            { KEY_SKIP_IN_FUTURE, "Skip Welcome and Settings on future launches" },
            { KEY_SKIP_DESCRIPTION, "Minecraft will use your saved settings without showing either window." },
            { KEY_SKIP_RESTORE, "To show Settings again, set hideSettingsOnLaunch to false in config/thalliumrelauncher.json." },
            { KEY_SKIP_RESTORE_PACK, "To show Settings again, set both hideSettingsOnLaunch and skipWelcomeAfterFirstSuccessfulLaunch to false in config/thalliumrelauncher.json." },
            { KEY_SKIP_CONFIRM, "Skip both windows on future launches?" },

            { KEY_FORWARD_LOGS, "Forward logs to the parent launcher (uses more memory)" },
            { KEY_FORWARD_LOGS_TIP, "Requires you to keep running this old java instance in parallel with the new java instance, so if you didn't configure your launcher to use less memory, the game might use double the memory or more." },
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
