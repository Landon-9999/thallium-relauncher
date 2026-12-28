package me.eigenraven.lwjgl3ify.startupdialog;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CancellationException;

import me.eigenraven.lwjgl3ify.relauncher.CorrettoDownload;
import me.eigenraven.lwjgl3ify.relauncher.JvmFlags;
import me.eigenraven.lwjgl3ify.relauncher.SystemMemory;
import me.eigenraven.lwjgl3ify.relauncher.Wiki;

import org.eclipse.swt.SWT;
import org.eclipse.swt.SWTException;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.program.Program;
import org.eclipse.swt.widgets.*;

public final class SettingsDialogMain {

    private static final int HEAP_STEP_MIB = 512;

    private final Path directory;
    private final Properties values;
    private final long estimatedMemoryOverheadBytes;
    private final int availableProcessors;
    private final int packMinimumMiB;
    private final int packTargetMiB;
    private final String packMemorySummary;
    private final Map<String, Button> flags = new LinkedHashMap<>();
    private Shell shell;
    private LoadingScreenMain loading;
    private org.eclipse.swt.custom.ScrolledComposite basicScroll;
    private Composite basicContent;
    private Combo java;
    private final java.util.List<String> javaPaths = new java.util.ArrayList<>();
    private Combo gc;
    private Button recommended;
    private Label recommendedHelp;
    private JvmFlags.Recommendation displayedRecommendation;
    private record JavaRuntime(int major, boolean supportsShenandoah) {}
    private final Map<String, JavaRuntime> runtimes = new LinkedHashMap<>();
    private Spinner minimum;
    private Spinner maximum;
    private Scale maximumSlider;
    private Label maximumValue;
    private long displayedMaximumBytes;
    private boolean updatingHeap;
    private Label allocationEstimate;
    private Label allocationRemaining;
    private Label remainingBullet;
    private Canvas memoryBar;
    private long barRemainingBytes;
    private Label modpackRecommendation;
    private Button applyRecommendedMemory;
    private int allocationWarningLevel;
    private String allocationWarningMessage = "";
    private SystemMemory memorySnapshot;
    private Label guidance;
    private Composite guidancePanel;
    private Label guidanceIcon;
    private Label guidanceHeading;
    private org.eclipse.swt.graphics.Color warningBackground;
    private org.eclipse.swt.graphics.Color warningForeground;
    private org.eclipse.swt.graphics.Color criticalBackground;
    private org.eclipse.swt.graphics.Color criticalForeground;
    private Button manageJava;
    private Button preview;
    private Button save;
    private Button run;
    private Text custom;
    private Label status;
    private String requestError = "";
    private boolean settingsValid;
    private boolean launchBlocked;
    private boolean pending;
    private boolean editedSinceRequest;
    private final Runnable clearSaveStatus = () -> {
        if (!status.isDisposed() && !pending) status.setText("");
    };
    private JavaDownload activeJavaDownload;
    private final boolean skipWelcomeAfterFirstSuccessfulLaunch;
    private GamescopeSettings gamescopeSettings;

    private SettingsDialogMain(Path directory) throws Exception {
        this.directory = directory;
        values = read(directory.resolve("initial"));
        skipWelcomeAfterFirstSuccessfulLaunch = Boolean.parseBoolean(values.getProperty("skipWelcomeAfterFirstSuccessfulLaunch"));
        estimatedMemoryOverheadBytes = Math.max(0, Integer.parseInt(values.getProperty("estimatedMemoryOverheadMB", "1024"))) * 1024L * 1024;
        availableProcessors = Integer.parseInt(values.getProperty("availableProcessors"));
        packMinimumMiB = Integer.parseInt(values.getProperty("recommendedMinMemoryMB", "0"));
        int recommendedMiB = Integer.parseInt(values.getProperty("recommendedMemoryMB", "0"));
        packTargetMiB = SystemMemory.recommendedTargetMiB(packMinimumMiB, recommendedMiB);
        packMemorySummary = SystemMemory.modpackRecommendation(packMinimumMiB, recommendedMiB, this::label);
    }

    public static void main(String[] args) {
        try {
            new SettingsDialogMain(Path.of(args[0])).open(args.length > 1 && args[1].equals("--smoke-test"));
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.exit(1);
        }
    }

    private void watchLauncher(Shell window) {
        String pid = values.getProperty("launcherPid");
        if (pid == null) return;
        ProcessHandle launcher = ProcessHandle.of(Long.parseLong(pid)).orElse(null);
        window.getDisplay().timerExec(250, new Runnable() {
            @Override
            public void run() {
                if (window.isDisposed()) return;
                if (launcher != null && launcher.isAlive()) {
                    window.getDisplay().timerExec(250, this);
                    return;
                }
                restoreWindow(window);
                String message = label("launcherExited");
                System.err.println("Launcher PID " + pid + " exited: " + message);
                MessageBox error = new MessageBox(window, SWT.ICON_ERROR | SWT.OK | SWT.APPLICATION_MODAL);
                error.setText(window.getText());
                error.setMessage(message);
                StartupDialogMain.openMessageBox(error);
                window.dispose();
            }
        });
    }

    private void open(boolean smoke) throws Exception {
        Display display = new Display();
        try {
            boolean reviewSavedMemory = values.containsKey("reviewSavedMemory");
            boolean directSettings = reviewSavedMemory || Boolean.parseBoolean(values.getProperty("reachedMenu"));
            if (directSettings) {
                if (!reviewSavedMemory) requestError = values.getProperty("launchError", "");
            } else if (!new Welcome(display).open(smoke)) {
                return;
            }
            shell = new Shell(display, SWT.DIALOG_TRIM | SWT.RESIZE);
            shell.setText(label("settingsHeader"));
            shell.setLayout(layout(1, 24));
            TabFolder tabs = new TabFolder(shell, SWT.NONE);
            GridData tabArea = new GridData(SWT.FILL, SWT.FILL, true, true);
            tabs.setLayoutData(tabArea);
            Composite basic = tab(tabs, "tabBasic", 3, SWT.V_SCROLL);
            basicContent = basic;
            basicScroll = (org.eclipse.swt.custom.ScrolledComposite) basic.getParent();
            helpLabel(basic, "javaExecutable", 3, "javaExecutableTip");
            Composite javaControls = new Composite(basic, SWT.NONE);
            javaControls.setLayout(layout(2, 0));
            javaControls.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));
            java = new Combo(javaControls, SWT.READ_ONLY);
            java.setLayoutData(fill());
            updateInstalls(values);
            manageJava = new Button(javaControls, SWT.PUSH);
            manageJava.setText(label("manageJava"));
            Menu javaMenu = new Menu(manageJava);
            manageJava.setMenu(javaMenu);
            manageJava.addListener(SWT.Selection, event -> {
                javaMenu.setLocation(manageJava.toDisplay(0, manageJava.getSize().y));
                javaMenu.setVisible(true);
            });
            menuItem(javaMenu, label("refresh"), () -> request("refresh"));
            menuItem(javaMenu, label("addJava"), () -> {
                FileDialog picker = new FileDialog(shell, SWT.OPEN);
                picker.setText(label("javaExecutable"));
                StartupDialogMain.requestForeground(picker.getParent());
                String path = picker.open();
                if (path != null) selectJava(path);
            });
            new MenuItem(javaMenu, SWT.SEPARATOR);
            for (int version : new int[] { 25, 27 }) {
                menuItem(javaMenu, String.format(label("installCorretto"), version), () -> downloadJava(version));
            }
            new MenuItem(javaMenu, SWT.SEPARATOR);
            menuItem(javaMenu, label("javaDownloadHelp"), () -> {
                if (!Program.launch(CorrettoDownload.HELP_URL)) {
                    downloadMessage(
                        SWT.ICON_INFORMATION,
                        "Amazon Corretto downloads and help",
                        "Open this address in your browser:\n\n" + CorrettoDownload.HELP_URL);
                }
            });
            Composite memoryControls = new Composite(basic, SWT.NONE);
            memoryControls.setLayout(layout(4, 0));
            memoryControls.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));
            helpLabel(memoryControls, "maximumMemory", 1, "maximumHeapTip");
            maximumSlider = new Scale(memoryControls, SWT.HORIZONTAL);
            maximumSlider.setMaximum(32 * 1024);
            maximumSlider.setMinimum(1024);
            maximumSlider.setIncrement(HEAP_STEP_MIB);
            maximumSlider.setPageIncrement(1024);
            GridData sliderData = new GridData(SWT.FILL, SWT.CENTER, true, false);
            sliderData.widthHint = 280;
            maximumSlider.setLayoutData(sliderData);
            maximumSlider.setToolTipText(label("maximumSliderTip"));
            maximumValue = new Label(memoryControls, SWT.RIGHT);
            maximumValue.setText(formatGigabytes((maximumSlider.getMaximum() - HEAP_STEP_MIB) * JvmFlags.MIB));
            GridData valueData = new GridData(SWT.FILL, SWT.CENTER, false, false);
            valueData.widthHint = maximumValue.computeSize(SWT.DEFAULT, SWT.DEFAULT).x;
            maximumValue.setLayoutData(valueData);
            maximumSlider.addListener(SWT.Selection, event -> {
                int selected = sliderHeapMiB();
                if (selected * JvmFlags.MIB != displayedMaximumBytes) setMaximumHeap(selected);
            });
            flag(memoryControls, "showMemoryBar", "showMemoryBar");
            Button showBar = flags.get("showMemoryBar");
            Group estimatePanel = new Group(basic, SWT.NONE);
            estimatePanel.setText(label("ramHeading"));
            GridLayout estimateLayout = layout(2, 10);
            estimateLayout.horizontalSpacing = 6;
            estimateLayout.verticalSpacing = 6;
            estimatePanel.setLayout(estimateLayout);
            estimatePanel.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));
            org.eclipse.swt.graphics.Color allocationColor = new org.eclipse.swt.graphics.Color(display, 245, 158, 11);
            org.eclipse.swt.graphics.Color remainingColor = display.getSystemColor(SWT.COLOR_DARK_GREEN);
            memoryBullet(estimatePanel, allocationColor);
            allocationEstimate = textLabel(estimatePanel, "", 1);
            remainingBullet = memoryBullet(estimatePanel, remainingColor);
            allocationRemaining = textLabel(estimatePanel, "", 1);
            memoryBar = new Canvas(estimatePanel, SWT.DOUBLE_BUFFERED);
            GridData barData = new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1);
            barData.heightHint = 16;
            barData.exclude = !showBar.getSelection();
            memoryBar.setLayoutData(barData);
            memoryBar.setVisible(showBar.getSelection());
            String barLegend = label("memoryBarLegend");
            memoryBar.setToolTipText(barLegend);
            showBar.setToolTipText(barLegend);
            org.eclipse.swt.graphics.Color usedColor = new org.eclipse.swt.graphics.Color(display, 59, 130, 246);
            memoryBar.addPaintListener(event -> {
                if (memorySnapshot == null || memorySnapshot.available < 0) {
                    event.gc.drawText(label("ramUnknown"), 0, 0, true);
                    return;
                }
                org.eclipse.swt.graphics.Rectangle area = memoryBar.getClientArea();
                double scale = (double) area.width / memorySnapshot.total;
                int used = area.width - (int) Math.round(scale * memorySnapshot.available);
                int end = area.width - (int) Math.round(scale * Math.max(0L, barRemainingBytes));
                event.gc.setBackground(usedColor);
                event.gc.fillRectangle(0, 0, used, area.height);
                event.gc.setBackground(barRemainingBytes < 0 ? display.getSystemColor(SWT.COLOR_RED) : allocationColor);
                event.gc.fillRectangle(used, 0, end - used, area.height);
                event.gc.setBackground(display.getSystemColor(SWT.COLOR_DARK_GRAY));
                event.gc.fillRectangle(end, 0, area.width - end, area.height);
            });
            showBar.addListener(SWT.Selection, event -> {
                barData.exclude = !showBar.getSelection();
                memoryBar.setVisible(showBar.getSelection());
                basic.layout(true, true);
                updateBasicScroll();
            });
            estimatePanel.addDisposeListener(event -> {
                usedColor.dispose();
                allocationColor.dispose();
            });
            modpackRecommendation = textLabel(basic, "", 3);
            modpackRecommendation.setVisible(!packMemorySummary.isEmpty());
            ((GridData) modpackRecommendation.getLayoutData()).exclude = packMemorySummary.isEmpty();
            applyRecommendedMemory = button(basic, "packApplyMemory", this::applyPackTarget);
            applyRecommendedMemory.setLayoutData(new GridData(SWT.BEGINNING, SWT.CENTER, false, false, 3, 1));
            Composite recommendedRow = StartupDialogMain.row(shell, 2);
            recommended = new Button(recommendedRow, SWT.CHECK);
            recommended.setText(label("useRecommendedJvmFlags"));
            recommended.setSelection(Boolean.parseBoolean(values.getProperty("useRecommendedJvmFlags", "true")));
            recommendedHelp = StartupDialogMain.helpTip(recommendedRow, label("recommendedFlagsTip"));
            flags.put("useRecommendedJvmFlags", recommended);
            recommended.addListener(SWT.Selection, event -> {
                if (!recommended.getSelection()) {
                    MessageBox warning = new MessageBox(shell, SWT.ICON_WARNING | SWT.YES | SWT.NO);
                    warning.setText(label("overrideFlagsTitle"));
                    warning.setMessage(label("overrideFlagsPrompt"));
                    if (StartupDialogMain.openMessageBox(warning) != SWT.YES) recommended.setSelection(true);
                }
                settingsChanged();
            });
            Composite window = tab(tabs, "Window presentation", 1, SWT.V_SCROLL | SWT.H_SCROLL);
            Composite windowOptions = StartupDialogMain.row(window, 2);
            flag(windowOptions, "window.maximized", "Start maximized");
            StartupDialogMain.helpTip(windowOptions, label("maximizedTip"));
            flag(window, "window.focused", "Focus the game window on startup");
            flag(window, "window.iconified", "Start minimized");
            flag(window, "window.centered", "Center the game window");
            flag(window, "window.decorated", "Show title bar and window borders");
            flag(window, "window.borderless", "Use borderless fullscreen instead of exclusive fullscreen");
            if ("win32".equals(SWT.getPlatform()))
                flag(window, "window.borderlessWindowsCompatibility", "Add one pixel to borderless fullscreen height to prevent flicker");
            if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("linux")) {
                gamescopeSettings = new GamescopeSettings(tabs, values, label("gamescopeTip"));
                gamescopeSettings.addChangeListener(event -> markEdited());
            }
            Composite advanced = tab(tabs, "tabAdvanced", 1, SWT.V_SCROLL | SWT.H_SCROLL);
            Composite heapControls = new Composite(advanced, SWT.NONE);
            GridLayout heapLayout = layout(3, 0);
            heapLayout.verticalSpacing = 3;
            heapControls.setLayout(heapLayout);
            heapControls.setLayoutData(new GridData(SWT.BEGINNING, SWT.CENTER, false, false));
            String startingTip = label("startingHeapTip");
            textLabel(heapControls, "minMemoryMB", 1).setToolTipText(startingTip);
            String maximumTip = label("maximumHeapTip");
            textLabel(heapControls, "maxMemoryMB", 1).setToolTipText(maximumTip);
            helpLabel(heapControls, "garbageCollector", 1, "collectorTip");
            minimum = memory(heapControls, "minMemoryMB");
            minimum.setToolTipText(startingTip);
            maximum = memory(heapControls, "maxMemoryMB");
            maximum.setToolTipText(maximumTip);
            updateSystemMemory();
            gc = new Combo(heapControls, SWT.READ_ONLY);
            gc.setItems("G1GC", "ZGC", "Shenandoah", "GenerationalShenandoah", "Custom");
            gc.select(Math.max(0, gc.indexOf(values.getProperty("garbageCollector", "G1GC"))));
            gc.setLayoutData(new GridData(SWT.BEGINNING, SWT.CENTER, false, false));
            gc.setToolTipText(label("collectorTip"));
            Composite optionsHeader = StartupDialogMain.row(advanced, 2);
            optionsHeader.setLayoutData(new GridData(SWT.BEGINNING, SWT.CENTER, false, false));
            textLabel(optionsHeader, "customOptions", 1);
            preview = button(optionsHeader, "previewJavaOpts", () -> request("preview"));
            custom = new Text(advanced, SWT.MULTI | SWT.BORDER | SWT.WRAP | SWT.V_SCROLL);
            GridData editorData = fill();
            editorData.heightHint = 6 * custom.getLineHeight();
            editorData.widthHint = 300;
            custom.setLayoutData(editorData);
            custom.setText(values.getProperty("customOptions", ""));
            custom.setToolTipText(label("customOptionsTip"));
            Sash divider = new Sash(advanced, SWT.HORIZONTAL | SWT.SMOOTH);
            divider.setLayoutData(fill());
            divider.setToolTipText(label("resizeOptionsTip"));
            divider.addListener(SWT.Selection, event -> {
                event.doit = false;
                editorData.heightHint = Math.max(2 * custom.getLineHeight(), editorData.heightHint + event.y - divider.getBounds().y);
                updateTabScroll((org.eclipse.swt.custom.ScrolledComposite) advanced.getParent(), advanced);
                advanced.layout(true, true);
            });
            Composite advancedFlags = new Composite(advanced, SWT.NONE);
            advancedFlags.setLayout(layout(2, 0));
            advancedFlags.setLayoutData(fill());
            warningBackground = new org.eclipse.swt.graphics.Color(display, 255, 243, 214);
            warningForeground = new org.eclipse.swt.graphics.Color(display, 91, 57, 0);
            criticalBackground = new org.eclipse.swt.graphics.Color(display, 255, 229, 229);
            criticalForeground = new org.eclipse.swt.graphics.Color(display, 139, 0, 0);
            guidancePanel = new Composite(shell, SWT.NONE);
            guidancePanel.setLayout(layout(2, 14));
            guidancePanel.setLayoutData(fill());
            guidanceIcon = new Label(guidancePanel, SWT.NONE);
            guidanceIcon.setLayoutData(new GridData(SWT.CENTER, SWT.TOP, false, false, 1, 2));
            guidanceHeading = new Label(guidancePanel, SWT.NONE);
            guidanceHeading.setLayoutData(fill());
            org.eclipse.swt.graphics.FontData[] headingData = guidanceHeading.getFont().getFontData();
            for (org.eclipse.swt.graphics.FontData data : headingData) data.setStyle(SWT.BOLD);
            org.eclipse.swt.graphics.Font headingFont = new org.eclipse.swt.graphics.Font(display, headingData);
            guidanceHeading.setFont(headingFont);
            guidance = new Label(guidancePanel, SWT.WRAP);
            guidance.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
            shell.addListener(SWT.Dispose, event -> {
                headingFont.dispose();
                warningBackground.dispose();
                warningForeground.dispose();
                criticalBackground.dispose();
                criticalForeground.dispose();
            });
            minimum.addListener(SWT.Modify, event -> settingsChanged());
            maximum.addListener(SWT.Modify, event -> settingsChanged());
            gc.addListener(SWT.Selection, event -> settingsChanged());
            java.addListener(SWT.Selection, event -> settingsChanged());
            custom.addListener(SWT.Modify, event -> settingsChanged());
            flag(advancedFlags, "deduplicateJvmOptions", "deduplicateJvmOptions");
            Button deduplicate = flags.get("deduplicateJvmOptions");
            deduplicate.setSelection(Boolean.parseBoolean(values.getProperty("deduplicateJvmOptions", "true")));
            deduplicate.setToolTipText(label("deduplicateTip"));
            deduplicate.addListener(SWT.Selection, event -> settingsChanged());
            Composite profiling = StartupDialogMain.row(advancedFlags, 2);
            flag(profiling, "recordJfr", "recordJfr");
            Button recordJfr = flags.get("recordJfr");
            recordJfr.setToolTipText(label("recordJfrTip"));
            StartupDialogMain.helpTip(profiling, recordJfr.getToolTipText());
            recordJfr.addListener(SWT.Selection, event -> settingsChanged());
            flag(advancedFlags, "forwardLogs", "forwardLogs");
            flag(advancedFlags, "showLogWindow", "showLogWindow");
            Button forward = flags.get("forwardLogs");
            Button logWindow = flags.get("showLogWindow");
            String forwardingWarning = values.getProperty("forwardLogsWarning");
            forward.setToolTipText(forwardingWarning != null ? forwardingWarning : label("forwardLogsTip"));
            logWindow.setEnabled(!forward.getSelection());
            forward.addListener(SWT.Selection, event -> {
                if (forward.getSelection() && forwardingWarning != null) {
                    MessageBox warning = new MessageBox(shell, SWT.ICON_WARNING | SWT.YES | SWT.NO);
                    warning.setText(forward.getText());
                    warning.setMessage(forwardingWarning + "\n\n" + label("forwardLogsConfirm"));
                    if (StartupDialogMain.openMessageBox(warning) != SWT.YES) forward.setSelection(false);
                }
                logWindow.setEnabled(!forward.getSelection());
            });
            flag(advancedFlags, "allowDebugger", "allowDebugger");
            flag(advancedFlags, "waitForDebugger", "waitForDebugger");
            flag(advancedFlags, "mixinDebug", "mixinDebug");
            flag(advancedFlags, "mixinDebugExport", "mixinExportClasses");
            flag(advancedFlags, "mixinDebugCount", "mixinCountInjections");
            flag(advancedFlags, "fmlDebugAts", "fmlDebugAT");
            flag(advancedFlags, "rfbDumpClasses", "rfbDumpClasses");
            flag(advancedFlags, "rfbDumpPerTransformer", "rfbDumpClassesPerTransformer");
            Composite footerOptions = new Composite(shell, SWT.NONE);
            footerOptions.setLayout(layout(2, 0));
            footerOptions.setLayoutData(fill());
            flag(footerOptions, "hideSettingsOnLaunch", "skipInFuture");
            Button hideSettings = flags.get("hideSettingsOnLaunch");
            hideSettings.setLayoutData(new GridData(SWT.LEFT, SWT.CENTER, false, false));
            String skipDetails = label("skipDescription") + " " + label(
                skipWelcomeAfterFirstSuccessfulLaunch ? "skipRestorePack" : "skipRestore");
            StartupDialogMain.helpTip(footerOptions, skipDetails);
            hideSettings.setToolTipText(skipDetails);
            hideSettings.addListener(SWT.Selection, event -> {
                if (hideSettings.getSelection()) {
                    MessageBox warning = new MessageBox(shell, SWT.ICON_WARNING | SWT.YES | SWT.NO);
                    warning.setText(label("skipInFuture"));
                    warning.setMessage(skipDetails + "\n\n" + label("skipConfirm"));
                    if (StartupDialogMain.openMessageBox(warning) != SWT.YES) hideSettings.setSelection(false);
                }
                settingsChanged();
            });
            Composite actions = new Composite(shell, SWT.NONE);
            actions.setLayout(layout(5, 0));
            actions.setLayoutData(fill());
            StartupDialogMain.wikiButton(actions, label("welcomeSettings"), Wiki.SETTINGS);
            save = button(actions, "save", () -> request("save"));
            ConsoleIcons.SAVE.applyTo(save);
            save.setToolTipText(label("saveTip"));
            status = new Label(actions, SWT.WRAP);
            status.setLayoutData(fill());
            Button cancel = button(actions, "cancel", shell::dispose);
            cancel.setBackground(new org.eclipse.swt.graphics.Color(192, 38, 45));
            cancel.setForeground(display.getSystemColor(SWT.COLOR_WHITE));
            ConsoleIcons.CANCEL.applyTo(cancel);
            run = launchButton(actions, "runGame", () -> request("run"));
            shell.setDefaultButton(run);
            GridData runData = new GridData(SWT.RIGHT, SWT.CENTER, false, false);
            runData.widthHint = Math.max(96, run.computeSize(SWT.DEFAULT, SWT.DEFAULT).x);
            run.setLayoutData(runData);
            updateGuidance();
            org.eclipse.swt.graphics.Rectangle workArea = shell.getMonitor().getClientArea();
            tabArea.widthHint = basic.computeSize(SWT.DEFAULT, SWT.DEFAULT).x;
            int width = Math.min(workArea.width, Math.min(760, shell.computeSize(SWT.DEFAULT, SWT.DEFAULT).x));
            int maxHeight = workArea.height - 48;
            shell.setSize(width, maxHeight);
            shell.layout(true, true);
            int height = Math.min(maxHeight, shell.getSize().y - basicScroll.getClientArea().height
                + basic.computeSize(basicScroll.getClientArea().width, SWT.DEFAULT).y);
            shell.setSize(width, height);
            shell.setMinimumSize(Math.min(640, width), Math.min(520, height));
            StartupDialogMain.openShell(shell);
            watchLauncher(shell);
            java.setFocus();
            if (directSettings) Files.writeString(directory.resolve("ready"), "");
            System.out.println(
                "Settings dialog opened: SWT=" + SWT.getPlatform() + ", GDK_BACKEND=" + System.getenv("GDK_BACKEND"));
            poll();
            if (reviewSavedMemory) request("reviewSaved");
            if (smoke) display.timerExec(1200, shell::dispose);
            dispatch(shell);
        } finally {
            if (activeJavaDownload != null) activeJavaDownload.download.cancel();
            if (!display.isDisposed()) display.dispose();
        }
    }

    private void dispatch(Shell window) throws IOException {
        Display display = window.getDisplay();
        while (!display.isDisposed()
            && (!window.isDisposed() || activeJavaDownload != null && !activeJavaDownload.finished)) {
            if (!display.readAndDispatch()) display.sleep();
        }
        if (loading != null && !loading.shell.isDisposed()) loading.follow(directory.resolve("state"));
    }

    private void showLoading(Shell window) {
        if (!Boolean.parseBoolean(values.getProperty("loadingPopup"))) return;
        if (Boolean.parseBoolean(values.getProperty("showLogWindow"))
            && !Boolean.parseBoolean(values.getProperty("forwardLogs"))) return;
        if (!Boolean.parseBoolean(values.getProperty("useRecommendedJvmFlags"))) {
            for (String option : JvmFlags.parseOptions(values.getProperty("customOptions", ""))) {
                if ("-Djava.awt.headless=true".equalsIgnoreCase(option)
                    || "-Dlwjgl3ify.startupDialog=false".equalsIgnoreCase(option)) return;
            }
        }
        loading = new LoadingScreenMain(window.getDisplay());
        loading.shell.addListener(SWT.Close, event -> {
            if (!window.isDisposed()) window.dispose();
        });
        window.setVisible(false);
        loading.show();
    }

    private void restoreWindow(Shell window) {
        if (loading == null) return;
        loading.shell.dispose();
        loading = null;
        window.setVisible(true);
        StartupDialogMain.requestForeground(window);
    }

    private final class Welcome {
        private final Shell window;
        private final Label message;
        private final Composite actions;
        private final Button primary;
        private boolean openSettings;

        private Welcome(Display display) {
            window = new Shell(display, SWT.DIALOG_TRIM);
            window.setText(label("welcomeTitle"));
            window.setLayout(layout(1, 20));
            String description = values.getProperty("welcomeMessage", "");
            if (description.isBlank()) textLabel(window, "relauncherIntro", 1);
            else WelcomeMessage.show(window, description);
            textLabel(window, "closeCancelsLaunch", 1);
            message = textLabel(window, "", 1);
            actions = new Composite(window, SWT.NONE);
            actions.setLayout(layout(skipWelcomeAfterFirstSuccessfulLaunch ? 3 : 2, 0));
            actions.setLayoutData(fill());
            StartupDialogMain.wikiButton(actions, label("welcomeTitle"), Wiki.GETTING_STARTED);
            Button settings = button(actions, skipWelcomeAfterFirstSuccessfulLaunch ? "welcomeAdvanced" : "welcomeContinue", () -> {
                openSettings = true;
                window.dispose();
            });
            settings.setLayoutData(new GridData(skipWelcomeAfterFirstSuccessfulLaunch ? SWT.LEFT : SWT.RIGHT, SWT.CENTER, true, false));
            primary = skipWelcomeAfterFirstSuccessfulLaunch ? launchButton(actions, "welcomeLaunch", () -> send("launchSaved")) : settings;
            window.setDefaultButton(primary);
            ConsoleIcons.SETTINGS.applyTo(settings);
            setStatus(values.getProperty("launchError", ""), false);
        }

        private boolean open(boolean smoke) throws IOException {
            StartupDialogMain.openShell(window);
            watchLauncher(window);
            primary.setFocus();
            Files.writeString(directory.resolve("ready"), "");
            System.out.println(
                "Welcome dialog opened: SWT=" + SWT.getPlatform() + ", GDK_BACKEND=" + System.getenv("GDK_BACKEND"));
            Display display = window.getDisplay();
            if (smoke) display.timerExec(1200, window::dispose);
            dispatch(window);
            return openSettings;
        }

        private void setStatus(String text, boolean busy) {
            actions.setEnabled(!busy);
            message.setText(text);
            message.setVisible(!text.isEmpty());
            ((GridData) message.getLayoutData()).exclude = text.isEmpty();
            org.eclipse.swt.graphics.Rectangle area = window.getMonitor().getClientArea();
            int maxWidth = area.width - window.computeTrim(0, 0, 0, 0).width;
            int maxHeight = area.height * 9 / 10;
            int margins = 2 * ((GridLayout) window.getLayout()).marginWidth;
            int actionWidth = actions.computeSize(SWT.DEFAULT, SWT.DEFAULT).x + margins;
            int width = Math.min(maxWidth, Math.max(480, actionWidth));
            var size = window.computeSize(width, SWT.DEFAULT, true);
            if (size.y > maxHeight && width < Math.min(720, maxWidth)) {
                size = window.computeSize(Math.min(720, maxWidth), SWT.DEFAULT, true);
            }
            window.setSize(size.x, Math.min(size.y, maxHeight));
            window.layout(true, true);
        }

        private void send(String action) {
            send(action, null);
        }

        private void send(String action, String confirmedWarning) {
            Properties request = new Properties();
            request.setProperty("action", action);
            if (confirmedWarning != null) request.setProperty("confirmedWarning", confirmedWarning);
            try {
                showLoading(window);
                writeRequest(request);
                setStatus(label("welcomeLaunching"), true);
                window.getDisplay().timerExec(100, this::receive);
            } catch (IOException failure) {
                restoreWindow(window);
                setStatus(failure.toString(), false);
            }
        }

        private void receive() {
            if (window.isDisposed()) return;
            try {
                Properties result = readResponse();
                if (result == null) {
                    window.getDisplay().timerExec(100, this::receive);
                } else if (closeOnResponse(window, result)) {
                    return;
                } else if (result.containsKey("error")) {
                    setStatus(result.getProperty("error"), false);
                } else if (result.containsKey("reviewSettings")) {
                    openSettings = true;
                    window.dispose();
                } else if (result.containsKey("confirm")) {
                    if (confirmLaunch(window, result)) send("launchSaved", result.getProperty("confirm"));
                    else if (result.containsKey("lowerMemory")) {
                        openSettings = true;
                        window.dispose();
                    } else setStatus("", false);
                } else {
                    setStatus("The launcher did not return a launch decision.", false);
                }
            } catch (IOException failure) {
                restoreWindow(window);
                setStatus(failure.toString(), false);
            }
        }
    }

    private void downloadJava(int version) {
        if (activeJavaDownload != null) return;
        if (pending) {
            downloadMessage(
                SWT.ICON_INFORMATION,
                "Download Amazon Corretto",
                "Wait for the current settings request to finish, then choose Download again.");
            return;
        }
        CorrettoDownload download;
        try {
            download = CorrettoDownload.forPlatform(version);
        } catch (IllegalArgumentException failure) {
            downloadMessage(
                SWT.ICON_WARNING,
                "Amazon Corretto package unavailable",
                failure.getMessage() + "\n\nUse Downloads / help to find a package for your platform.");
            return;
        }
        String existing = javaPaths.stream()
            .filter(path -> runtimes.get(path).major() == version)
            .findFirst()
            .orElse(null);
        String message = "Download, verify, and install Amazon Corretto " + version
            + " for your Thallium instances, then select it for this instance?\n\nSource: " + download.uri;
        if (existing != null) {
            message = "Java " + version + " is already installed:\n" + existing
                + "\n\nYou can select the existing installation in the dropdown instead.\n\n" + message;
        }
        MessageBox confirmation = new MessageBox(
            shell,
            (existing == null ? SWT.ICON_QUESTION : SWT.ICON_WARNING) | SWT.YES | SWT.NO);
        confirmation.setText("Confirm Amazon Corretto installation");
        confirmation.setMessage(message);
        if (StartupDialogMain.openMessageBox(confirmation) != SWT.YES) return;
        activeJavaDownload = new JavaDownload(download);
        activeJavaDownload.start();
    }

    private void downloadMessage(int style, String title, String text) {
        if (shell.isDisposed()) return;
        MessageBox message = new MessageBox(shell, style | SWT.OK);
        message.setText(title);
        message.setMessage(text);
        StartupDialogMain.openMessageBox(message);
    }

    private final class JavaDownload {
        private final CorrettoDownload download;
        private Path installed;
        private final Display display;
        private final Shell dialog;
        private final Text message;
        private final Label bytes;
        private final ProgressBar progress;
        private final ProgressBar unknownProgress;
        private final Button cancel;
        private final Listener parentClose;
        private final Listener parentDispose;
        private volatile boolean finished;
        private boolean completed;
        private boolean cancelling;
        private boolean closeParent;
        private boolean awaitingRefresh;

        private JavaDownload(CorrettoDownload download) {
            this.download = download;
            display = shell.getDisplay();
            dialog = new Shell(shell, SWT.DIALOG_TRIM | SWT.RESIZE | SWT.APPLICATION_MODAL);
            dialog.setText("Install Amazon Corretto");
            dialog.setLayout(layout(1, 16));
            message = new Text(dialog, SWT.READ_ONLY | SWT.MULTI | SWT.WRAP | SWT.V_SCROLL);
            message.setText("Preparing " + download.fileName + " for your Thallium instances.");
            message.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
            bytes = new Label(dialog, SWT.NONE);
            bytes.setText("Connecting...");
            bytes.setLayoutData(fill());
            progress = new ProgressBar(dialog, SWT.HORIZONTAL);
            progress.setMaximum(1000);
            progress.setLayoutData(fill());
            progress.setVisible(false);
            ((GridData) progress.getLayoutData()).exclude = true;
            unknownProgress = new ProgressBar(dialog, SWT.HORIZONTAL | SWT.INDETERMINATE);
            unknownProgress.setLayoutData(fill());
            cancel = button(dialog, "Cancel", () -> {
                if (completed) dialog.close();
                else requestCancellation();
            });
            cancel.setLayoutData(new GridData(SWT.RIGHT, SWT.CENTER, false, false));
            dialog.setDefaultButton(cancel);
            dialog.addListener(SWT.Close, event -> {
                if (!completed) {
                    event.doit = false;
                    requestCancellation();
                }
            });
            dialog.addListener(SWT.Dispose, event -> {
                if (!finished) download.cancel();
            });
            parentClose = event -> {
                if (!completed) {
                    event.doit = false;
                    closeParent = true;
                    requestCancellation();
                }
            };
            parentDispose = event -> {
                closeParent = true;
                requestCancellation();
            };
            shell.addListener(SWT.Close, parentClose);
            shell.addListener(SWT.Dispose, parentDispose);
            dialog.setSize(600, 300);
            dialog.setMinimumSize(400, 240);
        }

        private void start() {
            StartupDialogMain.openShell(dialog);
            Thread worker = new Thread(() -> {
                Throwable failure = null;
                Path executable = null;
                try {
                    executable = download.install((downloaded, total) -> post(() -> updateProgress(downloaded, total)))
                        .toRealPath();
                } catch (Throwable caught) {
                    failure = caught;
                } finally {
                    finished = true;
                    Throwable result = failure;
                    Path installedExecutable = executable;
                    post(() -> installationComplete(installedExecutable, result));
                }
            }, "Corretto installation");
            worker.setDaemon(true);
            worker.start();
        }

        private void post(Runnable callback) {
            if (display.isDisposed()) return;
            try {
                display.asyncExec(callback);
            } catch (SWTException failure) {
                if (failure.code != SWT.ERROR_DEVICE_DISPOSED) throw failure;
            }
        }

        private void requestCancellation() {
            if (completed || cancelling) return;
            cancelling = true;
            download.cancel();
            if (dialog.isDisposed() || shell.isDisposed()) return;
            message.setText("Cancelling installation. Please wait while the current operation finishes.");
            cancel.setEnabled(false);
        }

        private void updateProgress(long downloaded, long total) {
            if (dialog.isDisposed() || shell.isDisposed() || completed || cancelling) return;
            if (downloaded == -1 && total == -1) {
                message.setText("Extracting and validating Amazon Corretto...");
                bytes.setText("Preparing the Java installation...");
            } else {
                bytes.setText(
                    total >= 0 ? String.format(Locale.ROOT, "%,d / %,d bytes", downloaded, total)
                        : String.format(Locale.ROOT, "%,d bytes downloaded (total size unknown)", downloaded));
            }
            boolean known = total >= 0;
            progress.setVisible(known);
            ((GridData) progress.getLayoutData()).exclude = !known;
            unknownProgress.setVisible(!known);
            ((GridData) unknownProgress.getLayoutData()).exclude = known;
            if (known) progress.setSelection(total == 0 ? 1000 : (int) Math.min(1000, downloaded * 1000.0 / total));
            dialog.layout(true, true);
        }

        private void installationComplete(Path executable, Throwable failure) {
            if (failure != null || cancelling || closeParent || dialog.isDisposed() || shell.isDisposed()) {
                complete(failure);
                return;
            }
            installed = executable;
            message.setText("Java installed. Refreshing and validating the Java selection...");
            bytes.setText("Refreshing Java installations...");
            progress.setVisible(false);
            ((GridData) progress.getLayoutData()).exclude = true;
            unknownProgress.setVisible(true);
            ((GridData) unknownProgress.getLayoutData()).exclude = false;
            dialog.layout(true, true);
            awaitingRefresh = true;
            selectJava(installed.toString());
            if (!pending) {
                awaitingRefresh = false;
                complete(new IllegalStateException(requestError.isEmpty() ? "Unable to refresh Java installations." : requestError));
            }
        }

        private void refreshed(Properties result) {
            awaitingRefresh = false;
            Throwable failure = null;
            if (!cancelling && !closeParent && !dialog.isDisposed() && !shell.isDisposed()) {
                try {
                    if (result.containsKey("error")) throw new IllegalStateException(result.getProperty("error"));
                    if (!installed.toString().equals(result.getProperty("java.selected")))
                        throw new IllegalStateException("The installed Java executable was not selected during refresh.");
                    updateInstalls(result);
                } catch (Exception caught) {
                    failure = caught;
                }
            }
            complete(failure);
        }

        private void complete(Throwable failure) {
            completed = true;
            activeJavaDownload = null;
            if (!shell.isDisposed()) {
                shell.removeListener(SWT.Close, parentClose);
                shell.removeListener(SWT.Dispose, parentDispose);
            }
            if (dialog.isDisposed() || shell.isDisposed()) return;
            if (closeParent) {
                dialog.dispose();
                shell.dispose();
                return;
            }
            if (cancelling || failure instanceof CancellationException) {
                message.setText("Installation cancelled.\nThe previous Java selection has been kept.");
            } else if (failure == null) {
                message.setText(
                    "Amazon Corretto is installed and selected:\n" + installed
                        + "\n\nChoose Save or Run in settings to keep this selection.");
            } else {
                message.setText(
                    "Installation failed:\n" + (failure.getMessage() == null ? failure.toString() : failure.getMessage())
                        + "\n\nThe previous Java selection has been kept."
                        + "\nTry again or use Downloads / help.");
            }
            progress.setVisible(false);
            ((GridData) progress.getLayoutData()).exclude = true;
            unknownProgress.setVisible(false);
            ((GridData) unknownProgress.getLayoutData()).exclude = true;
            cancel.setText("Close");
            cancel.setEnabled(true);
            cancel.setFocus();
            dialog.layout(true, true);
        }
    }

    private boolean confirmLaunch(Shell parent, Properties result) {
        String warning = result.getProperty("warning");
        System.out.println("Launch memory warning: " + warning);
        if (result.containsKey("lowerMemory") || result.containsKey("belowMinimum")) return confirmMemory(parent, result);
        MessageBox review = new MessageBox(parent, SWT.ICON_WARNING | SWT.YES | SWT.NO);
        review.setText(label("welcomeReviewTitle"));
        review.setMessage(warning + "\n\n" + label("welcomeReviewPrompt"));
        return StartupDialogMain.openMessageBox(review) == SWT.YES;
    }

    private boolean confirmMemory(Shell parent, Properties review) {
        Shell dialog = new Shell(parent, SWT.DIALOG_TRIM | SWT.APPLICATION_MODAL);
        boolean windows = review.containsKey("lowerMemory");
        boolean pack = review.containsKey("belowMinimum");
        dialog.setText(label(windows && pack ? "welcomeReviewTitle" : windows ? "windowsRamTitle" : "packMinimumTitle"));
        dialog.setLayout(layout(2, 16));
        Label message = new Label(dialog, SWT.WRAP);
        message.setText(review.getProperty("warning"));
        GridData data = new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1);
        data.widthHint = Math.min(420, parent.getMonitor().getClientArea().width - 64);
        message.setLayoutData(data);
        Button dismiss = pack ? new Button(dialog, SWT.CHECK | SWT.WRAP) : null;
        if (dismiss != null) {
            dismiss.setText(label("dismissPackMinimum"));
            GridData check = new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1);
            check.widthHint = data.widthHint;
            dismiss.setLayoutData(check);
        }
        Button back = button(dialog, windows && !pack ? "lowerMemory" : "cancel", dialog::dispose);
        boolean[] accepted = { false };
        Button launch = button(dialog, "launchAnyway", () -> {
            accepted[0] = true;
            if (dismiss != null && dismiss.getSelection()) values.setProperty("dismissPackMinimum", "true");
            dialog.dispose();
        });
        ConsoleIcons.PLAY.applyTo(launch);
        launch.setLayoutData(new GridData(SWT.END, SWT.CENTER, true, false));
        dialog.setDefaultButton(back);
        dialog.pack();
        StartupDialogMain.openShell(dialog);
        back.setFocus();
        Display display = parent.getDisplay();
        while (!dialog.isDisposed()) {
            if (!display.readAndDispatch()) display.sleep();
        }
        return accepted[0];
    }

    private void selectJava(String path) {
        values.setProperty("java.candidate", path);
        request("selectJava");
        values.remove("java.candidate");
    }

    private void request(String action) {
        request(action, null);
    }

    private void request(String action, String confirmedWarning) {
        if (pending) return;
        requestError = "";
        try {
            if ("run".equals(action) && launchBlocked) return;
            if (confirmedWarning == null) values.remove("confirmedWarning");
            else values.setProperty("confirmedWarning", confirmedWarning);
            values.setProperty("action", action);
            values.setProperty("java.count", Integer.toString(java.getItemCount()));
            for (int i = 0; i < javaPaths.size(); i++) values.setProperty("java." + i, javaPaths.get(i));
            values.setProperty("java.selected", selectedJavaPath());
            values.setProperty("minMemoryMB", Integer.toString(minimum.getSelection()));
            values.setProperty("maxMemoryMB", Integer.toString(maximum.getSelection()));
            values.setProperty("garbageCollector", gc.getText());
            values.setProperty("customOptions", custom.getText());
            flags.forEach((key, button) -> values.setProperty(key, Boolean.toString(button.getSelection())));
            if (gamescopeSettings != null) gamescopeSettings.store(values);
            if ("run".equals(action)) showLoading(shell);
            try {
                writeRequest(values);
            } finally {
                values.remove("dismissPackMinimum");
            }
            pending = true;
            editedSinceRequest = false;
            status.setText(pendingMessage(action));
            updateActionButtons();
        } catch (Exception failure) {
            restoreWindow(shell);
            requestError = failure.getMessage() == null ? failure.toString() : failure.getMessage();
            status.setText("");
            updateGuidance();
        }
    }

    private void updateGuidance() {
        if (java != null) java.setToolTipText(selectedJavaPath().isEmpty() ? null : selectedJavaPath());
        if (guidance == null) return;
        boolean automatic = recommended.getSelection();
        minimum.setEnabled(!automatic);
        maximum.setEnabled(!automatic);
        gc.setEnabled(!automatic);
        custom.setEnabled(!automatic);
        JvmFlags.EffectiveArguments effective;
        try {
            effective = effectiveArguments();
        } catch (IllegalArgumentException failure) {
            updateCollectorReason(null);
            updateMaximumSlider(maximum.getSelection() * JvmFlags.MIB);
            updatePackAction(false);
            updateAllocationWarning(null);
            settingsValid = false;
            showGuidance(2, label("invalidSettings"), failure.getMessage());
            updateActionButtons();
            updateBasicScroll();
            return;
        }
        updateCollectorReason(effective.recommendation);
        updateMaximumSlider(effective.maximumBytes);
        updateAllocationWarning(effective);
        settingsValid = true;
        String launchError = memorySnapshot.launchMemoryError(effective, estimatedMemoryOverheadBytes, this::label);
        launchBlocked = !launchError.isEmpty();
        boolean belowMinimum = SystemMemory.belowPackMinimum(effective.maximumBytes, packMinimumMiB);
        updatePackAction(belowMinimum);
        List<String> warnings = new ArrayList<>();
        int warningLevel = allocationWarningLevel;
        if (!allocationWarningMessage.isEmpty()) warnings.add(allocationWarningMessage);
        if (effective.highHeapWarning()) {
            warnings.add(label("highHeapGuidance"));
            warningLevel = Math.max(warningLevel, 1);
        }
        if (belowMinimum && !Boolean.parseBoolean(values.getProperty("hidePackMinimumWarning"))) {
            warnings.add(label("packBelowMinimum"));
            warningLevel = Math.max(warningLevel, 1);
        }
        if (!requestError.isEmpty()) {
            showGuidance(2, label("applySettingsError"), requestError);
        } else if (launchBlocked) {
            showGuidance(2, label("insufficientRam"), launchError);
        } else if (!warnings.isEmpty()) {
            String message = warnings.size() == 1 ? warnings.get(0) : "• " + String.join("\n• ", warnings);
            showGuidance(warningLevel, label(warnings.size() == 1 ? "warningTitle" : "warningsTitle"), message);
        } else {
            hideGuidance();
        }
        updateActionButtons();
        updateBasicScroll();
    }

    private void updateCollectorReason(JvmFlags.Recommendation recommendation) {
        if (displayedRecommendation == recommendation) return;
        displayedRecommendation = recommendation;
        if (recommendation == null) {
            recommendedHelp.setToolTipText(label("recommendedFlagsTip"));
            return;
        }
        String threshold = formatGigabytes(JvmFlags.Recommendation.thresholdMiB(packMinimumMiB) * JvmFlags.MIB);
        recommendedHelp.setToolTipText(switch (recommendation) {
            case G1_PROCESSORS -> String.format(label("gcProcessors"), availableProcessors, JvmFlags.SHENANDOAH_MIN_PROCESSORS);
            case G1_HEAP -> String.format(label("gcHeap"), threshold);
            case G1_PACK -> String.format(label("gcPack"), threshold);
            case G1_JVM -> label("gcJvm");
            case SHENANDOAH -> String.format(label("gcShenandoah"), availableProcessors, threshold);
        });
    }

    private void showGuidance(int level, String heading, String message) {
        guidance.setText(message);
        guidanceHeading.setText(heading);
        guidanceIcon.setImage(
            shell.getDisplay()
                .getSystemImage(level == 2 ? SWT.ICON_ERROR : SWT.ICON_WARNING));
        org.eclipse.swt.graphics.Color background = level == 2 ? criticalBackground : warningBackground;
        org.eclipse.swt.graphics.Color foreground = level == 2 ? criticalForeground : warningForeground;
        guidancePanel.setBackground(background);
        for (Control control : guidancePanel.getChildren()) {
            control.setBackground(background);
            control.setForeground(foreground);
        }
        guidancePanel.setVisible(true);
        ((GridData) guidancePanel.getLayoutData()).exclude = false;
        if (shell.isVisible()) shell.layout(true, true);
    }

    private void hideGuidance() {
        guidancePanel.setVisible(false);
        ((GridData) guidancePanel.getLayoutData()).exclude = true;
        if (shell.isVisible()) shell.layout(true, true);
    }

    private static Label memoryBullet(Composite parent, org.eclipse.swt.graphics.Color color) {
        Label bullet = new Label(parent, SWT.NONE);
        bullet.setText("●");
        bullet.setForeground(color);
        bullet.setLayoutData(new GridData(SWT.BEGINNING, SWT.BEGINNING, false, false));
        return bullet;
    }

    private void updateSystemMemory() {
        if (shell.isDisposed()) return;
        memorySnapshot = SystemMemory.read();
        updateGuidance();
        shell.getDisplay().timerExec(2000, this::updateSystemMemory);
    }

    private void updateAllocationWarning(JvmFlags.EffectiveArguments effective) {
        if (memorySnapshot == null) return;
        long maximumBytes = effective == null ? maximum.getSelection() * 1024L * 1024 : effective.maximumBytes;
        String tooltip = memorySnapshot.allocationTooltip(estimatedMemoryOverheadBytes, effective, this::label);
        allocationEstimate.setToolTipText(tooltip);
        allocationRemaining.setToolTipText(tooltip);
        allocationEstimate.setText(memorySnapshot.allocationDescription(maximumBytes, estimatedMemoryOverheadBytes, label("ramEquation")));
        allocationRemaining.setText(memorySnapshot.remainingDescription(maximumBytes, estimatedMemoryOverheadBytes, this::label));
        barRemainingBytes = memorySnapshot.remainingAfterAllocation(maximumBytes, estimatedMemoryOverheadBytes);
        if (memoryBar.getVisible()) memoryBar.redraw();
        allocationWarningLevel = memorySnapshot.allocationWarningLevel(maximumBytes, estimatedMemoryOverheadBytes);
        boolean unknown = memorySnapshot.available < 0;
        remainingBullet.setText(unknown ? "?" : allocationWarningLevel == 2 ? "✕" : allocationWarningLevel == 1 ? "⚠" : "✓");
        int color = unknown ? SWT.COLOR_DARK_GRAY : allocationWarningLevel == 2 ? SWT.COLOR_RED
            : allocationWarningLevel == 1 ? SWT.COLOR_DARK_YELLOW : SWT.COLOR_DARK_GREEN;
        remainingBullet.setForeground(shell.getDisplay().getSystemColor(color));
        allocationWarningMessage = memorySnapshot.allocationWarning(maximumBytes, estimatedMemoryOverheadBytes, this::label);
    }

    private void poll() {
        if (shell.isDisposed()) return;
        try {
            Properties result = pending ? readResponse() : null;
            if (result != null) {
                pending = false;
                if (closeOnResponse(shell, result)) return;
                JavaDownload installation = activeJavaDownload;
                if (installation != null && installation.awaitingRefresh) {
                    installation.refreshed(result);
                    if (shell.isDisposed()) return;
                } else if (result.containsKey("error") && "selectJava".equals(values.getProperty("action"))) {
                    downloadMessage(SWT.ICON_WARNING, label("addJava"), result.getProperty("error"));
                } else if (!result.containsKey("error") && result.containsKey("java.count")) {
                    updateInstalls(result);
                }
                requestError = result.getProperty("error", "");
                if (result.containsKey("saved") && !editedSinceRequest) {
                    status.setText(label("settingsSaved"));
                    status.getDisplay().timerExec(2500, clearSaveStatus);
                } else {
                    status.setText("");
                }
                if (result.containsKey("confirm") && !editedSinceRequest) {
                    if (confirmLaunch(shell, result)) request("run", result.getProperty("confirm"));
                    else if (result.containsKey("lowerMemory") || result.containsKey("belowMinimum")) {
                        ((TabFolder) basicScroll.getParent()).setSelection(0);
                        maximumSlider.setFocus();
                    }
                }
                if (result.containsKey("preview")) {
                    Shell preview = new Shell(shell, SWT.DIALOG_TRIM | SWT.APPLICATION_MODAL);
                    preview.setText(label("previewJavaOpts"));
                    preview.setLayout(layout(1, 16));
                    Text text = new Text(preview, SWT.READ_ONLY | SWT.MULTI | SWT.V_SCROLL | SWT.H_SCROLL | SWT.BORDER);
                    text.setText(result.getProperty("preview"));
                    text.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
                    button(preview, "Close", preview::dispose);
                    preview.setSize(640, 360);
                    StartupDialogMain.openShell(preview);
                }
                updateGuidance();
            }
        } catch (Exception failure) {
            pending = false;
            restoreWindow(shell);
            requestError = failure.getMessage() == null ? failure.toString() : failure.getMessage();
            if (activeJavaDownload != null && activeJavaDownload.awaitingRefresh) {
                activeJavaDownload.awaitingRefresh = false;
                activeJavaDownload.complete(failure);
                if (shell.isDisposed()) return;
            }
            status.setText("");
            updateGuidance();
        }
        shell.getDisplay()
            .timerExec(100, this::poll);
    }

    private void updateInstalls(Properties source) {
        int count = Integer.parseInt(source.getProperty("java.count", "0"));
        List<String> paths = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        Map<String, JavaRuntime> detected = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            String path = source.getProperty("java." + i);
            if (path == null) throw new IllegalArgumentException("Missing Java executable in refresh response.");
            paths.add(path);
            detected.put(path, new JavaRuntime(Integer.parseInt(source.getProperty("java.major." + i)),
                Boolean.parseBoolean(source.getProperty("java.shenandoah." + i))));
            labels.add(source.getProperty("java.label." + i, "Java installation " + (i + 1)));
        }
        String selected = source.getProperty("java.selected", "");
        if (!selected.isEmpty() && !paths.contains(selected))
            throw new IllegalArgumentException("Selected Java executable is missing from the refresh response.");
        java.setItems(labels.toArray(new String[0]));
        javaPaths.clear();
        javaPaths.addAll(paths);
        runtimes.clear();
        runtimes.putAll(detected);
        java.select(javaPaths.indexOf(selected));
        updateGuidance();
    }

    private void markEdited() {
        if (editedSinceRequest) return;
        editedSinceRequest = true;
        if (!pending) status.setText("");
    }

    private void settingsChanged() {
        if (updatingHeap) return;
        requestError = "";
        markEdited();
        updateGuidance();
    }

    private void updateActionButtons() {
        boolean available = !pending;
        boolean ready = available && settingsValid && java != null && java.getSelectionIndex() >= 0;
        if (java != null) java.setEnabled(available);
        if (manageJava != null) manageJava.setEnabled(available);
        if (preview != null) preview.setEnabled(ready);
        if (save != null) save.setEnabled(ready);
        if (run != null) run.setEnabled(ready && !launchBlocked);
    }

    private void updatePackAction(boolean belowMinimum) {
        String reason = belowMinimum ? packTargetUnavailableReason() : "";
        modpackRecommendation.setText(reason.isEmpty() ? packMemorySummary : packMemorySummary + "\n" + reason);
        applyRecommendedMemory.setVisible(belowMinimum);
        ((GridData) applyRecommendedMemory.getLayoutData()).exclude = !belowMinimum;
        applyRecommendedMemory.setEnabled(belowMinimum && reason.isEmpty());
    }

    private String packTargetUnavailableReason() {
        if (memorySnapshot.available < 0) return label("packTargetUnknownRam");
        return memorySnapshot.remainingAfterAllocation(packTargetMiB * JvmFlags.MIB, estimatedMemoryOverheadBytes) < 0
            ? label("packTargetUnavailable") : "";
    }

    private void applyPackTarget() {
        memorySnapshot = SystemMemory.read();
        if (packTargetUnavailableReason().isEmpty()) setMaximumHeap(packTargetMiB);
        else updateGuidance();
    }

    private void setMaximumHeap(int maximumMiB) {
        updatingHeap = true;
        try {
            if (!recommended.getSelection() && settingsValid) {
                String options = custom.getText();
                String updated = JvmFlags.withoutMaximumHeapOptions(options);
                if (!updated.equals(options)) custom.setText(updated);
            }
            maximum.setSelection(maximumMiB);
        } finally {
            updatingHeap = false;
        }
        settingsChanged();
    }

    private int sliderHeapMiB() {
        return Math.round((float) maximumSlider.getSelection() / HEAP_STEP_MIB) * HEAP_STEP_MIB;
    }

    private void updateMaximumSlider(long maximumBytes) {
        long roundedMiB = Math.round((double) maximumBytes / (HEAP_STEP_MIB * JvmFlags.MIB)) * HEAP_STEP_MIB;
        int targetMiB = Math.clamp(roundedMiB, maximumSlider.getMinimum(), maximumSlider.getMaximum());
        if (sliderHeapMiB() != targetMiB) maximumSlider.setSelection(targetMiB);
        if (maximumBytes == displayedMaximumBytes) return;
        displayedMaximumBytes = maximumBytes;
        boolean exactStep = maximumBytes == targetMiB * JvmFlags.MIB;
        String amount = formatGigabytes(maximumBytes);
        maximumValue.setText(exactStep ? amount : String.format(label("customMemory"), amount));
        if (!exactStep) {
            GridData data = (GridData) maximumValue.getLayoutData();
            data.widthHint = Math.max(data.widthHint, maximumValue.computeSize(SWT.DEFAULT, SWT.DEFAULT).x);
        }
    }

    private static String formatGigabytes(long bytes) {
        long gib = 1024 * JvmFlags.MIB;
        if (bytes % gib == 0) return (bytes / gib) + " GB";
        return String.format(bytes % (gib / 2) == 0 ? "%.1f GB" : "%.2f GB", bytes / (double) gib);
    }

    private String pendingMessage(String action) {
        if ("refresh".equals(action) || "selectJava".equals(action)) return "Refreshing Java installations...";
        if ("preview".equals(action)) return "Preparing Java options...";
        if ("save".equals(action)) return "Saving settings...";
        if ("reviewSaved".equals(action)) return label("welcomeLaunching");
        if ("run".equals(action)) return "Starting Minecraft...";
        return "Working...";
    }

    private void updateBasicScroll() {
        if (basicScroll != null) updateTabScroll(basicScroll, basicContent);
    }

    private static void updateTabScroll(org.eclipse.swt.custom.ScrolledComposite scroll, Composite content) {
        int width = scroll.getClientArea().width;
        if (width > 0) {
            int widthHint = scroll.getHorizontalBar() == null ? width : SWT.DEFAULT;
            scroll.setMinSize(content.computeSize(widthHint, SWT.DEFAULT));
        }
    }

    private String selectedJavaPath() {
        int index = java.getSelectionIndex();
        return index >= 0 && index < javaPaths.size() ? javaPaths.get(index) : "";
    }

    private JvmFlags.EffectiveArguments effectiveArguments() {
        JavaRuntime runtime = runtimes.get(selectedJavaPath());
        if (runtime == null) throw new IllegalArgumentException(label("javaSetupInvalid"));
        return JvmFlags.resolve(
            runtime.major(),
            minimum.getSelection(),
            maximum.getSelection(),
            gc.getText(),
            recommended.getSelection(),
            availableProcessors,
            packMinimumMiB,
            runtime::supportsShenandoah,
            flags.get("deduplicateJvmOptions").getSelection(),
            flags.get("recordJfr").getSelection(),
            recommended.getSelection() ? null : JvmFlags.parseOptions(custom.getText()),
            Collections.emptyList());
    }

    private Composite tab(TabFolder tabs, String key, int columns, int scrollStyle) {
        TabItem item = new TabItem(tabs, SWT.NONE);
        item.setText(label(key));
        org.eclipse.swt.custom.ScrolledComposite scroll = new org.eclipse.swt.custom.ScrolledComposite(tabs, scrollStyle);
        scroll.setExpandHorizontal(true);
        scroll.setExpandVertical(true);
        scroll.setShowFocusedControl(true);
        Composite content = new Composite(scroll, SWT.NONE);
        content.setLayout(layout(columns, 16));
        scroll.setContent(content);
        scroll.addListener(SWT.Resize, event -> updateTabScroll(scroll, content));
        item.setControl(scroll);
        return content;
    }

    private void helpLabel(Composite parent, String key, int span, String tipKey) {
        Composite row = StartupDialogMain.row(parent, 2);
        row.setLayoutData(new GridData(SWT.BEGINNING, SWT.CENTER, false, false, span, 1));
        new Label(row, SWT.NONE).setText(label(key));
        StartupDialogMain.helpTip(row, label(tipKey));
    }

    private Label textLabel(Composite parent, String key, int span) {
        Label text = new Label(parent, SWT.WRAP);
        text.setText(label(key));
        text.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, span, 1));
        return text;
    }

    private Spinner memory(Composite parent, String key) {
        Spinner spinner = new Spinner(parent, SWT.BORDER);
        spinner.setMinimum(1);
        spinner.setMaximum(Integer.MAX_VALUE);
        spinner.setIncrement(128);
        spinner.setPageIncrement(128);
        spinner.setSelection(Integer.parseInt(values.getProperty(key)));
        GridData data = new GridData(SWT.FILL, SWT.CENTER, false, false);
        data.widthHint = 64;
        spinner.setLayoutData(data);
        return spinner;
    }

    private void flag(Composite parent, String field, String key) {
        Button button = new Button(parent, SWT.CHECK);
        button.setText(label(key));
        button.setSelection(Boolean.parseBoolean(values.getProperty(field)));
        button.addListener(SWT.Selection, event -> markEdited());
        flags.put(field, button);
    }

    private static void menuItem(Menu parent, String text, Runnable action) {
        MenuItem item = new MenuItem(parent, SWT.PUSH);
        item.setText(text);
        item.addListener(SWT.Selection, event -> action.run());
    }

    private Button launchButton(Composite parent, String key, Runnable action) {
        Button launch = button(parent, key, action);
        launch.setBackground(new org.eclipse.swt.graphics.Color(37, 99, 235));
        launch.setForeground(parent.getDisplay().getSystemColor(SWT.COLOR_WHITE));
        ConsoleIcons.PLAY.applyTo(launch);
        return launch;
    }

    private Button button(Composite parent, String key, Runnable action) {
        Button button = new Button(parent, SWT.PUSH);
        button.setText(label(key));
        button.addListener(SWT.Selection, event -> action.run());
        return button;
    }

    private String label(String key) {
        return values.getProperty("label." + key, switch (key) {
            case "welcomeTitle" -> "Thallium Relauncher";
            case "relauncherIntro" -> "Thallium Relauncher is installed in this modpack. It relaunches the game with Java 25 or newer and LWJGL 3.";
            case "welcomeContinue" -> "Continue to Settings";
            case "closeCancelsLaunch" -> "Closing this window cancels the launch.";
            case "welcomeSettings" -> "Settings";
            case "skipInFuture" -> "Skip Welcome and Settings on future launches";
            case "skipDescription" -> "Minecraft will use your saved settings without showing either window.";
            case "skipRestore" -> "To show Settings again, set hideSettingsOnLaunch to false in config/thalliumrelauncher.json.";
            case "skipRestorePack" -> "To show Settings again, set both hideSettingsOnLaunch and skipWelcomeAfterFirstSuccessfulLaunch to false in config/thalliumrelauncher.json.";
            case "skipConfirm" -> "Skip both windows on future launches?";
            case "welcomeLaunch" -> "Launch Minecraft";
            case "welcomeAdvanced" -> "Advanced";
            case "welcomeLaunching" -> "Checking saved launch settings...";
            case "welcomeReviewTitle" -> "Review launch settings";
            case "welcomeReviewPrompt" -> "Launch with these settings anyway?";
            case "lowerMemory" -> "Lower memory";
            case "launchAnyway" -> "Launch anyway";
            case "dismissPackMinimum" -> "Don't show the modpack minimum RAM warning again";
            default -> key;
        });
    }

    private static GridData fill() {
        return new GridData(SWT.FILL, SWT.CENTER, true, false);
    }

    private static GridLayout layout(int columns, int margin) {
        GridLayout layout = new GridLayout(columns, false);
        layout.marginWidth = margin;
        layout.marginHeight = margin;
        layout.horizontalSpacing = 12;
        layout.verticalSpacing = 12;
        return layout;
    }

    private void writeRequest(Properties request) throws IOException {
        Path temporary = directory.resolve("request.tmp");
        try (OutputStream output = Files.newOutputStream(temporary)) {
            request.store(output, null);
        }
        Files.move(temporary, directory.resolve("request"), StandardCopyOption.ATOMIC_MOVE);
    }

    private Properties readResponse() throws IOException {
        Path path = directory.resolve("response");
        if (!Files.exists(path)) return null;
        Properties result = read(path);
        Files.delete(path);
        return result;
    }

    private boolean closeOnResponse(Shell target, Properties result) throws IOException {
        if (!Boolean.parseBoolean(result.getProperty("close"))) {
            restoreWindow(target);
            return false;
        }
        if (Boolean.parseBoolean(result.getProperty("launch"))) {
            if (loading != null) {
                Files.writeString(directory.resolve("state"), "starting " + values.getProperty("launcherPid"));
                Path marker = directory.resolve("request.tmp");
                Files.writeString(marker, "loading");
                Files.move(marker, directory.resolve("launchAccepted"), StandardCopyOption.ATOMIC_MOVE);
            } else {
                Files.createFile(directory.resolve("launchAccepted"));
            }
        }
        target.dispose();
        return true;
    }

    private static Properties read(Path path) throws IOException {
        Properties values = new Properties();
        try (InputStream input = Files.newInputStream(path)) {
            values.load(input);
        }
        return values;
    }
}
