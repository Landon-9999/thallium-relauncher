package me.eigenraven.lwjgl3ify.relauncher;

import java.util.ListResourceBundle;

/**
 * The default English translations, and translation key constants.
 * We're using Java bundles instead of Property bundles to allow UTF-8 encoding in the sources.
 */
public class TranslationsBundle extends ListResourceBundle {

    public static final String KEY_CANCEL = "cancel";
    public static final String KEY_SAVE = "save";

    public static final String KEY_PROGRESS_DOWNLOADING_HEADER = "progressDownloading";

    public static final String KEY_SETTINGS_HEADER = "settingsHeader";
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
    public static final String KEY_RUN_GAME = "runGame";
    public static final String KEY_JAVA_EXECUTABLE = "javaExecutable";
    public static final String KEY_MIN_MOD_JAVA = "minModJava";
    public static final String KEY_TAB_BASIC = "tabBasic";
    public static final String KEY_TAB_ADVANCED = "tabAdvanced";
    public static final String KEY_JAVA_OPTIONS = "javaOptions";
    public static final String KEY_MIN_MEMORY_MB = "minMemoryMB";
    public static final String KEY_MAX_MEMORY_MB = "maxMemoryMB";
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
            { KEY_JAVA_SETUP_HEADING, "Java 21 or newer is required" },
            { KEY_JAVA_SETUP_DESCRIPTION, "Install Amazon Corretto 25 for this instance without changing your system Java, or choose a Java installation you already have." },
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
            { KEY_RUN_GAME, "Launch" },
            { KEY_JAVA_EXECUTABLE, "Java installation (Java 21 or newer required, Java 25 recommended)" },
            { KEY_MIN_MOD_JAVA, "Minimum Java version required by your mods: %s" },
            { KEY_TAB_BASIC, "Basic" },
            { KEY_TAB_ADVANCED, "Advanced" },
            { KEY_JAVA_OPTIONS, "Java options: " },
            { KEY_MIN_MEMORY_MB, "Starting memory (MiB)" },
            { KEY_MAX_MEMORY_MB, "Maximum memory (MiB)" },
            { KEY_GARBAGE_COLLECTOR, "Manual garbage collector" },
            { KEY_CUSTOM_OPTIONS, "Custom options" },
            { KEY_SKIP_IN_FUTURE, "Skip the settings window in the future" },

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
