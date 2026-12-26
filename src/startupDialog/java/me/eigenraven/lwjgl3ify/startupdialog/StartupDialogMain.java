package me.eigenraven.lwjgl3ify.startupdialog;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;

import org.eclipse.swt.SWT;
import org.eclipse.swt.SWTError;
import org.eclipse.swt.accessibility.AccessibleAdapter;
import org.eclipse.swt.accessibility.AccessibleEvent;
import org.eclipse.swt.custom.ScrolledComposite;
import org.eclipse.swt.dnd.Clipboard;
import org.eclipse.swt.dnd.TextTransfer;
import org.eclipse.swt.dnd.Transfer;
import org.eclipse.swt.graphics.Font;
import org.eclipse.swt.graphics.FontData;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.program.Program;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Link;
import org.eclipse.swt.widgets.MessageBox;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;

import me.eigenraven.lwjgl3ify.relauncher.TranslationsBundle;
import me.eigenraven.lwjgl3ify.relauncher.Wiki;

public final class StartupDialogMain {

    private static final String ICON = "/assets/lwjgl3ify/logo.png";

    static void setWindowIcon(Shell shell) {
        Display display = shell.getDisplay();
        Image icon = (Image) display.getData(ICON);
        if (icon == null) {
            try (InputStream input = StartupDialogMain.class.getResourceAsStream(ICON)) {
                icon = new Image(display, new ImageData(input).scaledTo(128, 128));
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
            display.setData(ICON, icon);
            display.disposeExec(icon::dispose);
        }
        shell.setImage(icon);
    }

    static void requestForeground(Shell shell) {
        if ("win32".equals(SWT.getPlatform())) shell.forceActive();
    }

    static void openShell(Shell shell) {
        setWindowIcon(shell);
        shell.open();
        requestForeground(shell);
    }

    static int openMessageBox(MessageBox dialog) {
        requestForeground(dialog.getParent());
        return dialog.open();
    }

    static Label helpTip(Composite parent, String tip) {
        Label help = new Label(parent, SWT.CENTER);
        help.setText(" ? ");
        help.setForeground(parent.getDisplay().getSystemColor(SWT.COLOR_LINK_FOREGROUND));
        help.setToolTipText(tip);
        help.getAccessible().addAccessibleListener(new AccessibleAdapter() {

            @Override
            public void getName(AccessibleEvent event) {
                event.result = help.getToolTipText();
            }
        });
        return help;
    }

    static void wikiButton(Composite parent, String topic, String url) {
        String title = "Wiki: " + topic;
        Button wiki = ConsoleIcons.button(parent, ConsoleIcons.BOOK, title, () -> {
            if (!Program.launch(url)) {
                MessageBox message = new MessageBox(parent.getShell(), SWT.ICON_INFORMATION | SWT.OK);
                message.setText(title);
                message.setMessage(url);
                openMessageBox(message);
            }
        });
        wiki.setText("Wiki");
    }

    static Composite row(Composite parent, int columns) {
        Composite row = new Composite(parent, SWT.NONE);
        GridLayout layout = new GridLayout(columns, false);
        layout.marginWidth = layout.marginHeight = 0;
        layout.horizontalSpacing = 12;
        row.setLayout(layout);
        row.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        return row;
    }

    private static void separator(Shell shell) {
        new Label(shell, SWT.SEPARATOR | SWT.HORIZONTAL).setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    }

    private static final class Issue {
        private final StringBuilder reasons = new StringBuilder();
        private boolean suggestE4mc;

        private void addReason(String reason, ResourceBundle labels) {
            if (!reasons.isEmpty()) reasons.append('\n');
            if (reason.equals(TranslationsBundle.REPORT_ESSENTIAL)) {
                suggestE4mc = true;
                reasons.append(labels.getString("compatEssential"));
            } else if (reason.endsWith(TranslationsBundle.REPORT_CLEANROOM_SUFFIX)) {
                String id = reason.substring(0, reason.length() - TranslationsBundle.REPORT_CLEANROOM_SUFFIX.length());
                if (id.equals(TranslationsBundle.REPORT_UNKNOWN_MOD)) id = labels.getString("compatUnknownMod");
                reasons.append(labels.getString("compatCleanroom").formatted(id));
            } else {
                reasons.append(reason);
            }
        }
    }

    private static String link(ResourceBundle labels, String key) {
        return "<a>" + labels.getString(key) + "</a>";
    }

    private static void copyReport(Display display, String details) {
        Clipboard clipboard = new Clipboard(display);
        try {
            clipboard.setContents(new Object[] { details }, new Transfer[] { TextTransfer.getInstance() });
        } finally {
            clipboard.dispose();
        }
    }

    public static void main(String[] args) {
        boolean[] proceed = { false };
        try {
            String details = Files.readString(Path.of(args[0]), StandardCharsets.UTF_8);
            Path mods = Path.of(args[1]);
            Locale locale = args.length > 3 ? Locale.forLanguageTag(args[3]) : Locale.getDefault();
            ResourceBundle labels = ResourceBundle.getBundle(TranslationsBundle.class.getName(), locale,
                ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_CLASS));
            Display display = new Display();
            try {
                Shell shell = new Shell(display, SWT.DIALOG_TRIM | SWT.RESIZE);
                shell.setText(labels.getString("settingsHeader"));
                GridLayout layout = new GridLayout(1, false);
                layout.marginWidth = 20;
                layout.marginHeight = 18;
                layout.verticalSpacing = 12;
                shell.setLayout(layout);
                Composite header = row(shell, 2);
                Label icon = new Label(header, SWT.NONE);
                icon.setImage(display.getSystemImage(SWT.ICON_WARNING));
                Label heading = new Label(header, SWT.NONE);
                heading.setText(labels.getString("compatHeading"));
                FontData[] headingData = heading.getFont()
                    .getFontData();
                for (FontData data : headingData) {
                    data.setHeight(data.getHeight() + 4);
                    data.setStyle(SWT.BOLD);
                }
                Font headingFont = new Font(display, headingData);
                heading.setFont(headingFont);
                shell.addListener(SWT.Dispose, event -> headingFont.dispose());
                separator(shell);
                Map<String, Issue> issues = new LinkedHashMap<>();
                for (String line : details.split("\\R")) {
                    if (!line.startsWith(" - ")) continue;
                    String entry = line.substring(3);
                    int separator = entry.indexOf(" : ");
                    if (separator < 0) continue;
                    String path = entry.substring(0, separator).replace('\\', '/');
                    issues.computeIfAbsent(path, key -> new Issue()).addReason(entry.substring(separator + 3), labels);
                }
                Rectangle monitor = shell.getMonitor().getClientArea();
                int width = Math.min(570, monitor.width);
                if (!issues.isEmpty()) {
                    ScrolledComposite scroll = new ScrolledComposite(shell, SWT.V_SCROLL);
                    scroll.setExpandHorizontal(true);
                    scroll.setExpandVertical(true);
                    Composite list = new Composite(scroll, SWT.NONE);
                    GridLayout listLayout = new GridLayout();
                    listLayout.marginWidth = listLayout.marginHeight = 0;
                    listLayout.verticalSpacing = 5;
                    list.setLayout(listLayout);
                    FontData[] fileData = list.getFont().getFontData();
                    for (FontData data : fileData) data.setStyle(SWT.BOLD);
                    Font fileFont = new Font(display, fileData);
                    list.addDisposeListener(event -> fileFont.dispose());
                    int indent = 0;
                    for (Map.Entry<String, Issue> issue : issues.entrySet()) {
                        Label file = new Label(list, SWT.WRAP);
                        String path = issue.getKey();
                        file.setText(path.substring(path.lastIndexOf('/') + 1).replace("&", "&&"));
                        file.setFont(fileFont);
                        file.setToolTipText(path);
                        GridData fileLayout = new GridData(SWT.FILL, SWT.CENTER, true, false);
                        fileLayout.verticalIndent = indent;
                        indent = 8;
                        file.setLayoutData(fileLayout);
                        Label reason = new Label(list, SWT.WRAP);
                        reason.setText(issue.getValue().reasons.toString().replace("&", "&&"));
                        reason.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
                        if (issue.getValue().suggestE4mc) {
                            String url = "https://www.curseforge.com/minecraft/mc-mods/e4mc-retro";
                            Link download = new Link(list, SWT.NONE);
                            download.setText(link(labels, "compatE4mcLink"));
                            download.setToolTipText(url);
                            download.addListener(SWT.Selection, event -> {
                                if (!Program.launch(url)) {
                                    MessageBox error = new MessageBox(shell, SWT.ICON_INFORMATION | SWT.OK);
                                    error.setText(labels.getString("compatE4mcLink"));
                                    error.setMessage(labels.getString("javaSetupUrl").formatted(url));
                                    openMessageBox(error);
                                }
                            });
                        }
                    }
                    scroll.setContent(list);
                    GridData listData = new GridData(SWT.FILL, SWT.FILL, true, true);
                    int contentWidth = width - layout.marginWidth * 2 - scroll.getVerticalBar().getSize().x
                        - shell.computeTrim(0, 0, 0, 0).width;
                    listData.heightHint = Math.min(list.computeSize(Math.max(1, contentWidth), SWT.DEFAULT).y, monitor.height / 3);
                    scroll.setLayoutData(listData);
                    scroll.addListener(SWT.Resize, event -> {
                        int w = scroll.getClientArea().width;
                        if (w > 0) scroll.setMinHeight(list.computeSize(w, SWT.DEFAULT).y);
                    });
                }
                Composite tools = row(shell, 3);
                Link disclosure = issues.isEmpty() ? null : new Link(tools, SWT.NONE);
                Link copy = new Link(tools, SWT.NONE);
                copy.setText(link(labels, "compatCopy"));
                wikiButton(tools, labels.getString("compatHeading"), Wiki.CONFLICTS);
                Text text = new Text(shell, SWT.MULTI | SWT.READ_ONLY | SWT.WRAP | SWT.V_SCROLL | SWT.BORDER);
                text.setText(details);
                GridData detailData = new GridData(SWT.FILL, SWT.FILL, true, issues.isEmpty());
                detailData.heightHint = Math.min(140, monitor.height / 4);
                detailData.exclude = !issues.isEmpty();
                text.setLayoutData(detailData);
                text.setVisible(!detailData.exclude);
                if (disclosure != null) {
                    disclosure.setText(link(labels, "compatShow"));
                    disclosure.addListener(SWT.Selection, event -> {
                        detailData.exclude = !detailData.exclude;
                        text.setVisible(!detailData.exclude);
                        disclosure.setText(link(labels, detailData.exclude ? "compatShow" : "compatHide"));
                        int height = shell.computeSize(shell.getSize().x, SWT.DEFAULT, true).y;
                        shell.setSize(shell.getSize().x, Math.min(monitor.height, height));
                        shell.layout(true, true);
                    });
                }
                separator(shell);
                Composite actions = row(shell, 3);
                Button open = new Button(actions, SWT.PUSH);
                open.setText(labels.getString("compatOpenFolder"));
                open.addListener(SWT.Selection, event -> {
                    if (!Program.launch(
                        mods.toUri()
                            .toString())) {
                        MessageBox error = new MessageBox(shell, SWT.ICON_WARNING | SWT.OK);
                        error.setText(labels.getString("compatOpenFolder"));
                        error.setMessage(labels.getString("compatFolderError").formatted(mods));
                        openMessageBox(error);
                    }
                });
                copy.addListener(SWT.Selection, event -> {
                    try {
                        copyReport(display, details);
                        copy.setText(link(labels, "compatCopied"));
                    } catch (SWTError | RuntimeException failure) {
                        failure.printStackTrace();
                        copy.setText(link(labels, "compatCopyRetry"));
                        if (detailData.exclude) disclosure.notifyListeners(SWT.Selection, null);
                        text.setFocus();
                        text.selectAll();
                    }
                    tools.layout(true, true);
                });
                Button exit = new Button(actions, SWT.PUSH);
                exit.setText(labels.getString("compatExit"));
                GridData exitData = new GridData(SWT.RIGHT, SWT.CENTER, true, false);
                exitData.widthHint = 76;
                exit.setLayoutData(exitData);
                exit.addListener(SWT.Selection, event -> shell.close());
                Button continueButton = new Button(actions, SWT.PUSH);
                continueButton.setText(labels.getString("launchAnyway"));
                ConsoleIcons.PLAY.applyTo(continueButton);
                GridData continueData = new GridData(SWT.RIGHT, SWT.CENTER, false, false);
                continueButton.setLayoutData(continueData);
                continueButton.addListener(SWT.Selection, event -> {
                    proceed[0] = true;
                    shell.close();
                });
                shell.setDefaultButton(exit);
                shell.setSize(width, Math.min(monitor.height, shell.computeSize(width, SWT.DEFAULT, true).y));
                shell.setLocation(
                    monitor.x + Math.max(0, (monitor.width - shell.getSize().x) / 2),
                    monitor.y + Math.max(0, (monitor.height - shell.getSize().y) / 2));
                openShell(shell);
                Files.write(Path.of(args[2]), new byte[0]);
                System.out.println(
                    "Startup dialog opened: SWT=" + SWT.getPlatform()
                        + ", GDK_BACKEND="
                        + System.getenv("GDK_BACKEND"));
                while (!shell.isDisposed()) {
                    if (!display.readAndDispatch()) display.sleep();
                }
            } finally {
                display.dispose();
            }
            System.exit(proceed[0] ? 0 : 2);
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.exit(1);
        }
    }
}
