package me.eigenraven.lwjgl3ify.startupdialog;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import me.eigenraven.lwjgl3ify.relauncher.Gamescope;

import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.ScrolledComposite;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.*;

public final class GamescopeSettings {

    private static final String OPTIONS = """
        [Display and scaling]
        --nested-unfocused-refresh|Background FPS||Game refresh rate when the Gamescope window loses focus. Requires the SDL backend. This is not a hard FPS cap.
        --backend|Rendering backend|auto,drm,sdl,openvr,headless,wayland|Select sdl for Background FPS. DRM is for standalone display sessions; OpenVR uses SteamVR.
        --output-width|Output width||Output width in pixels.
        --output-height|Output height||Output height in pixels.
        --nested-width|Game width||Game resolution width in pixels.
        --nested-height|Game height||Game resolution height in pixels.
        --nested-refresh|Game refresh rate||Frames per second.
        --framerate-limit|Framerate limit||Divides the refresh rate, rounding down to a supported divisor. 0 disables it.
        --max-scale|Maximum scale||Maximum scale factor.
        --scaler|Scaler|auto,integer,fit,fill,stretch|Scaling mode.
        --filter|Filter|linear,nearest,fsr,nis,pixel,sgsr|Available filters depend on your gamescope version.
        --sharpness|Upscaler sharpness||0 is sharpest; 20 is softest. Also known as --fsr-sharpness.
        --fullscreen|Fullscreen|flag|Start the gamescope window fullscreen.
        --borderless|Borderless|flag|Remove the gamescope window border.
        --force-windows-fullscreen|Force game fullscreen|flag|Force game windows to fill the nested display.
        --display-index|Display index||Select a display in nested mode.
        --adaptive-sync|Adaptive sync|flag|Enable variable refresh rate if available.
        --expose-wayland|Expose Wayland|flag|Allow native Wayland clients using xdg-shell.
        [Input and cursor]
        --grab|Grab keyboard|flag|Grab keyboard input.
        --force-grab-cursor|Always grab cursor|flag|Always use relative mouse mode.
        --mouse-sensitivity|Mouse sensitivity||Multiply mouse movement by this decimal value.
        --cursor|Cursor image||Path to the default cursor image.
        --hide-cursor-delay|Hide cursor delay||Delay before hiding the cursor, in milliseconds.
        --cursor-scale-height|Cursor scale height||Base output height used for proportional cursor scaling.
        [HDR and color]
        --hdr-enabled|HDR output|flag|Requires display support and the Gamescope WSI layer for HDR clients.
        --sdr-gamut-wideness|SDR gamut wideness||0 to 1.
        --hdr-sdr-content-nits|SDR content brightness||Brightness in nits. Gamescope default: 400.
        --hdr-itm-enabled|SDR to HDR tone mapping|flag|Enable inverse tone mapping for SDR input.
        --hdr-itm-sdr-nits|Tone mapping input brightness||Nits. Gamescope default: 100; maximum: 1000.
        --hdr-itm-target-nits|Tone mapping target brightness||Nits. Gamescope default: 1000; maximum: 10000.
        --disable-color-management|Disable color management|flag|Disable gamescope color management.
        [Integration and performance]
        --mangoapp|MangoApp overlay|flag|Requires mangoapp installed. Use instead of wrapping gamescope or the game with mangohud.
        --steam|Steam integration|flag|Enable Steam integration.
        --rt|Realtime scheduling|flag|Requires the appropriate system permissions.
        --prefer-vk-device|Preferred Vulkan device||Vendor and device ID, for example 1002:7300.
        --xwayland-count|Xwayland server count||Number of Xwayland servers to create.
        --stats-path|Statistics path||Write gamescope statistics to this file.
        --ready-fd|Ready file descriptor||For external integrations only. The launcher does not create or manage this descriptor.
        --allow-deferred-backend|Allow deferred backend|flag|Allow backend initialization to be deferred; may compromise correctness on some platforms.
        --keep-alive|Keep gamescope alive|flag|Keep gamescope running after the game exits. This can keep the launcher waiting for exit.
        [Embedded display]
        --prefer-output|Preferred outputs||Connector names in priority order, for example DP-1,HDMI-A-1.
        --force-composition-rotation|Force composition rotation|flag|Rotate in the compositor instead of at scanout.
        --force-orientation|Display orientation|normal,left,right,upsidedown|Rotate the internal display.
        --virtual-connector-strategy|Virtual connector strategy||Strategy for creating virtual connectors; values depend on gamescope version.
        --default-touch-mode|Touch mode|0,1,2,3,4|0 hover; 1 left; 2 right; 3 middle; 4 passthrough.
        --generate-drm-mode|DRM mode generation|cvt,fixed|DRM mode generation algorithm.
        --immediate-flips|Immediate flips|flag|May cause tearing.
        --mura-map|Mura compensation map||Steam Deck display compensation map path.
        [VR]
        --vr-overlay-key|Overlay key||SteamVR overlay key.
        --vr-app-overlay-key|Child app overlay key||SteamVR overlay key for child apps.
        --vr-overlay-explicit-name|Explicit overlay name||Override the SteamVR overlay name.
        --vr-overlay-default-name|Fallback overlay name||Used when the game has no window title.
        --vr-overlay-icon|Overlay icon||Path to the overlay icon.
        --vr-overlay-show-immediately|Show overlay immediately|flag|Take focus immediately.
        --vr-overlay-enable-control-bar|Control bar|flag|Enable the SteamVR control bar.
        --vr-overlay-enable-control-bar-keyboard|Control bar keyboard button|flag|Enable the keyboard button.
        --vr-overlay-enable-control-bar-close|Control bar close button|flag|Enable the close button.
        --vr-overlay-enable-click-stabilization|Click stabilization|flag|Enable SteamVR click stabilization.
        --vr-overlay-modal|Modal overlay|flag|Make the overlay modal.
        --vr-overlay-physical-width|Physical width||Overlay width in metres.
        --vr-overlay-physical-curvature|Physical curvature||Overlay curvature.
        --vr-overlay-physical-pre-curve-pitch|Pre-curve pitch||Overlay pitch before curvature is applied.
        --vr-scroll-speed|Scroll speed||Trackpad scrolling speed. Gamescope default: 8.0.
        [Reshade]
        --reshade-effect|Shader effect||Shader name under /usr/share/gamescope/reshade/Shaders or ~/.local/share/gamescope/reshade/Shaders.
        --reshade-technique-idx|Technique index||Technique index within the shader effect.
        [Debug]
        --disable-layers|Disable hardware planes|flag|Disable libliftoff hardware planes.
        --debug-layers|Debug hardware planes|flag|Enable libliftoff debugging.
        --debug-focus|Debug focus|flag|Debug X window manager focus.
        --synchronous-x11|Synchronous X11|flag|Force X11 connection synchronization.
        --debug-hud|Debug HUD|flag|Draw a debug information HUD.
        --debug-events|Debug X11 events|flag|Log X11 events.
        --force-composition|Force composition|flag|Disable direct scanout.
        --composite-debug|Composition markers|flag|Draw frame markers in alternating screen corners.
        --disable-xres|Disable XRes|flag|Disable XRes process ID lookup.
        --hdr-debug-force-support|Force HDR support|flag|Advertise HDR support even without display support; output can remain SDR.
        --hdr-debug-force-output|Force HDR10 output|flag|Force HDR10 PQ even on unsupported displays. Colors will be wrong on SDR displays.
        --hdr-debug-heatmap|HDR luminance heatmap|flag|Display scene luminance in nits as a heatmap.
        """;

    private final Button enabled;
    private final Map<String, Control> fields = new LinkedHashMap<>();
    private final Text additional;

    public GamescopeSettings(TabFolder tabs, Properties values, String tip) {
        TabItem item = new TabItem(tabs, SWT.NONE);
        item.setText("Gamescope");
        ScrolledComposite scroll = new ScrolledComposite(tabs, SWT.V_SCROLL);
        scroll.setExpandHorizontal(true);
        scroll.setExpandVertical(true);
        Composite content = new Composite(scroll, SWT.NONE);
        GridLayout layout = new GridLayout(1, false);
        layout.marginWidth = 16;
        layout.marginHeight = 16;
        content.setLayout(layout);
        scroll.setContent(content);
        item.setControl(scroll);
        Composite options = StartupDialogMain.row(content, 2);
        enabled = new Button(options, SWT.CHECK);
        enabled.setText("Use gamescope");
        StartupDialogMain.helpTip(options, tip);
        enabled.setSelection(Boolean.parseBoolean(values.getProperty("useGamescope", "false")));
        Label explanation = new Label(content, SWT.WRAP);
        explanation.setText("Requires gamescope installed in PATH. Only the game runs inside gamescope.\n"
            + "Blank fields and unchecked options leave gamescope defaults unchanged.\n"
            + "Background FPS requires the sdl rendering backend. It sets the unfocused refresh rate, not a hard FPS cap.");
        explanation.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        Button help = new Button(content, SWT.PUSH);
        help.setText("Show installed gamescope --help");
        help.addListener(SWT.Selection, event -> showHelp(content.getShell()));
        Composite group = content;
        for (String line : OPTIONS.lines().toList()) {
            if (line.startsWith("[")) {
                Group section = new Group(content, SWT.NONE);
                section.setText(line.substring(1, line.length() - 1));
                section.setLayout(new GridLayout(2, false));
                section.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));
                group = section;
                continue;
            }
            String[] parts = line.split("\\|", -1);
            Control control;
            if (parts[2].equals("flag")) {
                Button flag = new Button(group, SWT.CHECK);
                flag.setText(parts[1]);
                flag.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1));
                control = flag;
            } else {
                Label label = new Label(group, SWT.NONE);
                label.setText(parts[1]);
                label.setToolTipText(parts[0] + "\n" + parts[3]);
                if (parts[2].isEmpty()) {
                    control = new Text(group, SWT.BORDER);
                } else {
                    Combo combo = new Combo(group, SWT.DROP_DOWN);
                    combo.add("");
                    for (String choice : parts[2].split(",")) combo.add(choice);
                    control = combo;
                }
                GridData data = new GridData(SWT.FILL, SWT.CENTER, true, false);
                data.widthHint = 240;
                control.setLayoutData(data);
            }
            control.setToolTipText(parts[0] + "\n" + parts[3]);
            fields.put(parts[0], control);
        }
        Label extraLabel = new Label(content, SWT.NONE);
        extraLabel.setText("Additional arguments");
        additional = new Text(content, SWT.MULTI | SWT.BORDER | SWT.WRAP | SWT.V_SCROLL);
        GridData extraData = new GridData(SWT.FILL, SWT.CENTER, true, false);
        extraData.heightHint = 84;
        additional.setLayoutData(extraData);
        additional.setToolTipText("Version-specific options, short aliases, or overrides. Applied after the controls above.\n"
            + "Use double quotes around paths or values containing spaces. Do not include -- or the Java command. Shell commands and variables are not expanded.");
        Label error = new Label(content, SWT.WRAP);
        error.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        try {
            load(values.getProperty("gamescopeOptions", ""));
        } catch (IllegalArgumentException failure) {
            additional.setText(values.getProperty("gamescopeOptions", ""));
            error.setText(failure.getMessage());
        }
        enabled.addListener(SWT.Selection, event -> updateEnabled());
        updateEnabled();
        scroll.addListener(SWT.Resize, event -> resize(scroll, content));
        resize(scroll, content);
    }

    void addChangeListener(Listener listener) {
        enabled.addListener(SWT.Selection, listener);
        additional.addListener(SWT.Modify, listener);
        for (Control field : fields.values()) {
            field.addListener(field instanceof Button ? SWT.Selection : SWT.Modify, listener);
        }
    }

    private void load(String options) {
        List<String> arguments = Gamescope.arguments(options);
        List<String> extra = new ArrayList<>();
        Set<String> assigned = new HashSet<>();
        for (int i = 0; i < arguments.size(); i++) {
            String argument = arguments.get(i);
            int equals = argument.indexOf('=');
            String key = equals < 0 ? argument : argument.substring(0, equals);
            if (key.equals("--fsr-sharpness")) key = "--sharpness";
            if (key.equals("-o")) key = "--nested-unfocused-refresh";
            Control control = fields.get(key);
            if (control == null || assigned.contains(key) || control instanceof Button && equals >= 0) {
                extra.add(argument);
                continue;
            }
            if (control instanceof Button button) {
                button.setSelection(true);
            } else {
                if (equals < 0 && (i + 1 == arguments.size() || arguments.get(i + 1).startsWith("--"))) {
                    extra.add(argument);
                    continue;
                }
                String value = equals < 0 ? arguments.get(++i) : argument.substring(equals + 1);
                if (control instanceof Text text) text.setText(value);
                else ((Combo) control).setText(value);
            }
            assigned.add(key);
        }
        additional.setText(Gamescope.quote(extra));
    }

    public void store(Properties values) {
        List<String> arguments = new ArrayList<>();
        fields.forEach((key, control) -> {
            if (control instanceof Button button) {
                if (button.getSelection()) arguments.add(key);
            } else {
                String value = control instanceof Text text ? text.getText() : ((Combo) control).getText();
                if (!value.isEmpty()) {
                    arguments.add(key);
                    arguments.add(value);
                }
            }
        });
        String options = Gamescope.quote(arguments);
        if (!additional.getText().isEmpty()) options += " " + additional.getText();
        values.setProperty("useGamescope", Boolean.toString(enabled.getSelection()));
        values.setProperty("gamescopeOptions", options);
    }

    private void updateEnabled() {
        for (Control control : fields.values()) control.setEnabled(enabled.getSelection());
        additional.setEnabled(enabled.getSelection());
    }

    private static void resize(ScrolledComposite scroll, Composite content) {
        int width = scroll.getClientArea().width;
        scroll.setMinSize(content.computeSize(width > 0 ? width : 680, SWT.DEFAULT));
    }

    private static void showHelp(Shell parent) {
        Display display = parent.getDisplay();
        Thread worker = new Thread(() -> {
            String output;
            try {
                Process process = new ProcessBuilder(Gamescope.executable(true), "--help").redirectErrorStream(true).start();
                try {
                    if (!process.waitFor(5, TimeUnit.SECONDS)) throw new IllegalStateException("gamescope --help timed out.");
                    output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                } finally {
                    process.destroy();
                }
            } catch (Exception failure) {
                output = failure.getMessage() == null ? failure.toString() : failure.getMessage();
            }
            String result = output;
            if (display.isDisposed()) return;
            display.asyncExec(() -> {
                if (parent.isDisposed()) return;
                Shell dialog = new Shell(parent, SWT.DIALOG_TRIM | SWT.RESIZE);
                dialog.setText("Installed gamescope options");
                dialog.setLayout(new GridLayout(1, false));
                Text text = new Text(dialog, SWT.READ_ONLY | SWT.MULTI | SWT.BORDER | SWT.V_SCROLL | SWT.H_SCROLL);
                text.setText(result);
                text.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
                Button close = new Button(dialog, SWT.PUSH);
                close.setText("Close");
                close.addListener(SWT.Selection, event -> dialog.dispose());
                org.eclipse.swt.graphics.Rectangle area = parent.getMonitor().getClientArea();
                dialog.setSize(Math.min(850, area.width), Math.min(650, area.height - 48));
                StartupDialogMain.openShell(dialog);
            });
        }, "gamescope-help");
        worker.setDaemon(true);
        worker.start();
    }
}
