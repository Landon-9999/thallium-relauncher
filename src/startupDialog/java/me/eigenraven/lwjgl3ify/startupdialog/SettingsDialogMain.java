package me.eigenraven.lwjgl3ify.startupdialog;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;

import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.*;

public final class SettingsDialogMain {

    private final Path directory;
    private final Properties values;
    private final Map<String, Button> flags = new LinkedHashMap<>();
    private Shell shell;
    private Combo java;
    private final java.util.List<String> javaPaths = new java.util.ArrayList<>();
    private Combo gc;
    private Spinner minimum;
    private Spinner maximum;
    private Combo memoryPreset;
    private Label guidance;
    private Composite guidancePanel;
    private Label guidanceIcon;
    private Label guidanceHeading;
    private org.eclipse.swt.graphics.Color warningBackground;
    private org.eclipse.swt.graphics.Color warningForeground;
    private Button run;
    private Text custom;
    private Label status;
    private boolean pending;

    private SettingsDialogMain(Path directory) throws Exception {
        this.directory = directory;
        values = read(directory.resolve("initial"));
    }

    public static void main(String[] args) {
        try {
            new SettingsDialogMain(Path.of(args[0])).open(args.length > 1 && args[1].equals("--smoke-test"));
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.exit(1);
        }
    }

    private void open(boolean smoke) throws Exception {
        Display display = new Display();
        try {
            shell = new Shell(display, SWT.DIALOG_TRIM);
            shell.setText(label("settingsHeader"));
            shell.setLayout(layout(1, 24));
            Label heading = new Label(shell, SWT.WRAP);
            heading.setText(String.format(label("minModJava"), 21));
            heading.setLayoutData(fill());
            TabFolder tabs = new TabFolder(shell, SWT.NONE);
            tabs.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
            Composite basic = tab(tabs, "tabBasic", 3);
            textLabel(basic, "javaExecutable", 3);
            java = new Combo(basic, SWT.READ_ONLY);
            java.setLayoutData(fill());
            updateInstalls(values);
            button(basic, "refresh", () -> request("refresh"));
            button(basic, "addJava", () -> {
                FileDialog picker = new FileDialog(shell, SWT.OPEN);
                picker.setText(label("javaExecutable"));
                String path = picker.open();
                if (path != null) {
                    if (!javaPaths.contains(path)) {
                        javaPaths.add(path);
                        java.add(Path.of(path).getFileName().toString());
                    }
                    java.select(javaPaths.indexOf(path));
                    request("refresh");
                }
            });
            textLabel(basic, "Initial heap (-Xms, MiB)", 1);
            minimum = memory(basic, "minMemoryMB");
            textLabel(basic, "Maximum heap (-Xmx, MiB)", 1);
            maximum = memory(basic, "maxMemoryMB");
            textLabel(basic, "Maximum-memory preset", 1);
            memoryPreset = new Combo(basic, SWT.READ_ONLY);
            memoryPreset.setItems("Custom", "2 GiB", "4 GiB", "6 GiB", "8 GiB", "12 GiB", "16 GiB", "24 GiB", "32 GiB");
            memoryPreset.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1));
            memoryPreset.addListener(SWT.Selection, event -> {
                int index = memoryPreset.getSelectionIndex();
                if (index > 0) maximum.setSelection(new int[] { 2, 4, 6, 8, 12, 16, 24, 32 }[index - 1] * 1024);
                updateGuidance();
            });
            textLabel(
                basic,
                "1 GiB = 1024 MiB. Xms is the starting heap; Xmx is its limit, not total game RAM.\nLeave memory for the OS, other apps, and Minecraft's native allocations.",
                3);
            textLabel(basic, "garbageCollector", 1);
            gc = new Combo(basic, SWT.READ_ONLY);
            gc.setItems("G1GC", "ZGC", "Shenandoah", "GenerationalZGC", "GenerationalShenandoah", "Custom");
            gc.select(Math.max(0, gc.indexOf(values.getProperty("garbageCollector", "G1GC"))));
            GridData gcData = fill();
            gcData.horizontalSpan = 2;
            gc.setLayoutData(gcData);
            textLabel(
                basic,
                "Preferred for this setup: Generational ZGC on Java 21–24; Generational Shenandoah on Java 25+.\nShenandoah must be included in your Java build. Existing GC selections are not changed automatically.",
                3);
            Composite advanced = tab(tabs, "tabAdvanced", 1);
            textLabel(advanced, "customOptions", 1);
            custom = new Text(advanced, SWT.MULTI | SWT.BORDER | SWT.WRAP | SWT.V_SCROLL);
            custom.setText(values.getProperty("customOptions", ""));
            GridData customData = new GridData(SWT.FILL, SWT.FILL, true, false);
            customData.heightHint = 60;
            custom.setLayoutData(customData);
            warningBackground = new org.eclipse.swt.graphics.Color(display, 255, 243, 214);
            warningForeground = new org.eclipse.swt.graphics.Color(display, 91, 57, 0);
            guidancePanel = new Composite(basic, SWT.NONE);
            guidancePanel.setLayout(layout(2, 14));
            guidancePanel.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 3, 1));
            guidanceIcon = new Label(guidancePanel, SWT.NONE);
            guidanceIcon.setLayoutData(new GridData(SWT.CENTER, SWT.TOP, false, false, 1, 2));
            guidanceHeading = new Label(guidancePanel, SWT.NONE);
            guidanceHeading.setLayoutData(fill());
            org.eclipse.swt.graphics.FontData[] headingData = guidanceHeading.getFont().getFontData();
            for (org.eclipse.swt.graphics.FontData data : headingData) data.setStyle(SWT.BOLD);
            org.eclipse.swt.graphics.Font headingFont = new org.eclipse.swt.graphics.Font(display, headingData);
            guidanceHeading.setFont(headingFont);
            guidance = new Label(guidancePanel, SWT.WRAP);
            guidance.setLayoutData(fill());
            shell.addListener(SWT.Dispose, event -> {
                headingFont.dispose();
                warningBackground.dispose();
                warningForeground.dispose();
            });
            minimum.addListener(SWT.Modify, event -> updateGuidance());
            maximum.addListener(SWT.Modify, event -> updateGuidance());
            gc.addListener(SWT.Selection, event -> updateGuidance());
            java.addListener(SWT.Selection, event -> updateGuidance());
            custom.addListener(SWT.Modify, event -> updateGuidance());
            flag(advanced, "forwardLogs", "forwardLogs");
            flag(advanced, "showLogWindow", "showLogWindow");
            flag(advanced, "allowDebugger", "allowDebugger");
            flag(advanced, "waitForDebugger", "waitForDebugger");
            flag(advanced, "mixinDebug", "mixinDebug");
            flag(advanced, "mixinDebugExport", "mixinExportClasses");
            flag(advanced, "mixinDebugCount", "mixinCountInjections");
            flag(advanced, "fmlDebugAts", "fmlDebugAT");
            flag(advanced, "rfbDumpClasses", "rfbDumpClasses");
            flag(advanced, "rfbDumpPerTransformer", "rfbDumpClassesPerTransformer");
            status = new Label(shell, SWT.WRAP);
            GridData statusData = fill();
            statusData.heightHint = 36;
            status.setLayoutData(statusData);
            Composite actions = new Composite(shell, SWT.NONE);
            actions.setLayout(layout(3, 0));
            actions.setLayoutData(fill());
            button(actions, "previewJavaOpts", () -> request("preview"));
            Button cancel = button(actions, "cancel", shell::dispose);
            cancel.setLayoutData(new GridData(SWT.RIGHT, SWT.CENTER, true, false));
            run = button(actions, "runGame", () -> request("run"));
            GridData runData = new GridData(SWT.RIGHT, SWT.CENTER, false, false);
            runData.widthHint = 96;
            run.setLayoutData(runData);
            shell.setDefaultButton(run);
            updateGuidance();
            shell.addListener(SWT.Close, event -> {
                event.doit = false;
                request("save");
            });
            shell.setSize(760, shell.computeSize(760, SWT.DEFAULT).y);
            shell.open();
            Files.write(directory.resolve("ready"), new byte[0]);
            System.out.println(
                "Settings dialog opened: SWT=" + SWT.getPlatform() + ", GDK_BACKEND=" + System.getenv("GDK_BACKEND"));
            poll();
            if (smoke) display.timerExec(1200, shell::dispose);
            while (!shell.isDisposed()) {
                if (!display.readAndDispatch()) display.sleep();
            }
        } finally {
            display.dispose();
        }
    }

    private void request(String action) {
        if (pending) return;
        if ("run".equals(action) && SettingsAdvice.highHeapWarning(maximum.getSelection(), gc.getText())) {
            MessageBox warning = new MessageBox(shell, SWT.ICON_WARNING | SWT.YES | SWT.NO);
            warning.setText("High heap allocation");
            warning.setMessage("Xmx is above 8 GiB without ZGC or Shenandoah selected.\n\nPreferred: Generational ZGC on Java 21–24, or Generational Shenandoah on Java 25+.\n\nRun with these settings anyway?");
            if (warning.open() != SWT.YES) return;
        }
        try {
            values.setProperty("action", action);
            values.setProperty("java.count", Integer.toString(java.getItemCount()));
            for (int i = 0; i < javaPaths.size(); i++) values.setProperty("java." + i, javaPaths.get(i));
            values.setProperty("java.selected", selectedJavaPath());
            values.setProperty("minMemoryMB", Integer.toString(minimum.getSelection()));
            values.setProperty("maxMemoryMB", Integer.toString(maximum.getSelection()));
            values.setProperty("garbageCollector", gc.getText());
            values.setProperty("customOptions", custom.getText());
            flags.forEach((key, button) -> values.setProperty(key, Boolean.toString(button.getSelection())));
            Path temporary = directory.resolve("request.tmp");
            try (OutputStream output = Files.newOutputStream(temporary)) {
                values.store(output, null);
            }
            Files.move(temporary, directory.resolve("request"), StandardCopyOption.REPLACE_EXISTING);
            pending = true;
            status.setText("");
        } catch (Exception failure) {
            status.setText(failure.toString());
        }
    }

    private void updateGuidance() {
        if (java != null) java.setToolTipText(selectedJavaPath().isEmpty() ? null : selectedJavaPath());
        if (guidance == null) return;
        int max = maximum.getSelection();
        String preset = max % 1024 == 0 ? (max / 1024) + " GiB" : "Custom";
        memoryPreset.select(Math.max(0, memoryPreset.indexOf(preset)));
        guidance.setText(SettingsAdvice.describe(minimum.getSelection(), max, gc.getText(), custom.getText()).replace("WARNING: ", ""));
        boolean warning = SettingsAdvice.highHeapWarning(max, gc.getText()) || minimum.getSelection() > max;
        guidanceHeading.setText(warning ? "Warning" : "Memory");
        guidanceIcon.setImage(shell.getDisplay().getSystemImage(warning ? SWT.ICON_WARNING : SWT.ICON_INFORMATION));
        org.eclipse.swt.graphics.Color background = warning ? warningBackground : shell.getDisplay().getSystemColor(SWT.COLOR_WIDGET_BACKGROUND);
        org.eclipse.swt.graphics.Color foreground = warning ? warningForeground : shell.getDisplay().getSystemColor(SWT.COLOR_WIDGET_FOREGROUND);
        guidancePanel.setBackground(background);
        for (Control control : guidancePanel.getChildren()) {
            control.setBackground(background);
            control.setForeground(foreground);
        }
        if (shell.isVisible()) {
            shell.setSize(shell.getSize().x, shell.computeSize(shell.getSize().x, SWT.DEFAULT).y);
            shell.layout(true, true);
        }
        if (run != null) run.setEnabled(minimum.getSelection() <= max && java.getSelectionIndex() >= 0);
    }

    private void poll() {
        if (shell.isDisposed()) return;
        try {
            Path response = directory.resolve("response");
            if (pending && Files.exists(response)) {
                Properties result = read(response);
                Files.delete(response);
                pending = false;
                if (result.containsKey("java.count")) updateInstalls(result);
                if (result.containsKey("error")) status.setText(result.getProperty("error"));
                if (result.containsKey("preview")) {
                    Shell preview = new Shell(shell, SWT.DIALOG_TRIM | SWT.APPLICATION_MODAL);
                    preview.setText(label("previewJavaOpts"));
                    preview.setLayout(layout(1, 16));
                    Text text = new Text(preview, SWT.READ_ONLY | SWT.MULTI | SWT.V_SCROLL | SWT.H_SCROLL | SWT.BORDER);
                    text.setText(result.getProperty("preview"));
                    text.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
                    button(preview, "cancel", preview::dispose);
                    preview.setSize(640, 360);
                    preview.open();
                }
                if (Boolean.parseBoolean(result.getProperty("close"))) {
                    shell.dispose();
                    return;
                }
            }
        } catch (Exception failure) {
            pending = false;
            status.setText(failure.toString());
        }
        shell.getDisplay()
            .timerExec(100, this::poll);
    }

    private void updateInstalls(Properties source) {
        java.removeAll();
        javaPaths.clear();
        int count = Integer.parseInt(source.getProperty("java.count", "0"));
        for (int i = 0; i < count; i++) {
            String path = source.getProperty("java." + i);
            javaPaths.add(path);
            java.add(source.getProperty("java.label." + i, "Java installation " + (i + 1)));
        }
        java.select(javaPaths.indexOf(source.getProperty("java.selected", "")));
        updateGuidance();
    }

    private String selectedJavaPath() {
        int index = java.getSelectionIndex();
        return index >= 0 && index < javaPaths.size() ? javaPaths.get(index) : "";
    }

    private Composite tab(TabFolder tabs, String key, int columns) {
        TabItem item = new TabItem(tabs, SWT.NONE);
        item.setText(label(key));
        Composite content = new Composite(tabs, SWT.NONE);
        content.setLayout(layout(columns, 16));
        item.setControl(content);
        return content;
    }

    private void textLabel(Composite parent, String key, int span) {
        Label text = new Label(parent, SWT.WRAP);
        text.setText(label(key));
        text.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, span, 1));
    }

    private Spinner memory(Composite parent, String key) {
        Spinner spinner = new Spinner(parent, SWT.BORDER);
        spinner.setMinimum(1);
        spinner.setMaximum(Integer.MAX_VALUE);
        spinner.setIncrement(256);
        spinner.setSelection(Integer.parseInt(values.getProperty(key)));
        spinner.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1));
        return spinner;
    }

    private void flag(Composite parent, String field, String key) {
        Button button = new Button(parent, SWT.CHECK);
        button.setText(label(key));
        button.setSelection(Boolean.parseBoolean(values.getProperty(field)));
        flags.put(field, button);
    }

    private Button button(Composite parent, String key, Runnable action) {
        Button button = new Button(parent, SWT.PUSH);
        button.setText(label(key));
        button.addListener(SWT.Selection, event -> action.run());
        return button;
    }

    private String label(String key) {
        return values.getProperty("label." + key, key);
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

    private static Properties read(Path path) throws Exception {
        Properties values = new Properties();
        try (InputStream input = Files.newInputStream(path)) {
            values.load(input);
        }
        return values;
    }
}
