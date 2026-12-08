package me.eigenraven.lwjgl3ify.startupdialog;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import org.eclipse.swt.SWT;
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

    private static Composite row(Shell shell, int columns) {
        Composite row = new Composite(shell, SWT.NONE);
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

    public static void main(String[] args) {
        boolean[] proceed = { false };
        try {
            String details = Files.readString(Path.of(args[0]), StandardCharsets.UTF_8);
            Path mods = Path.of(args[1]);
            Display display = new Display();
            try {
                Shell shell = new Shell(display, SWT.DIALOG_TRIM | SWT.RESIZE);
                shell.setText("Thallium Relauncher");
                GridLayout layout = new GridLayout(1, false);
                layout.marginWidth = 20;
                layout.marginHeight = 18;
                layout.verticalSpacing = 12;
                shell.setLayout(layout);
                Composite header = row(shell, 2);
                Label icon = new Label(header, SWT.NONE);
                icon.setImage(display.getSystemImage(SWT.ICON_WARNING));
                Label heading = new Label(header, SWT.NONE);
                heading.setText("Review conflicting mods");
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
                Map<String, StringBuilder> issues = new LinkedHashMap<>();
                for (String line : details.split("\\R")) {
                    if (!line.startsWith(" - ")) continue;
                    String entry = line.substring(3);
                    int separator = entry.indexOf(" : ");
                    if (separator < 0) continue;
                    String path = entry.substring(0, separator).replace('\\', '/');
                    StringBuilder reasons = issues.computeIfAbsent(path, key -> new StringBuilder());
                    if (!reasons.isEmpty()) reasons.append('\n');
                    reasons.append(entry, separator + 3, entry.length());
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
                    for (Map.Entry<String, StringBuilder> issue : issues.entrySet()) {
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
                        String message = issue.getValue().toString();
                        reason.setText(message.replace("&", "&&"));
                        reason.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
                        if (message.contains("use e4mc Retro instead for multiplayer")) {
                            String url = "https://www.curseforge.com/minecraft/mc-mods/e4mc-retro";
                            Link download = new Link(list, SWT.NONE);
                            download.setText("<a>Get e4mc Retro on CurseForge</a>");
                            download.setToolTipText(url);
                            download.addListener(SWT.Selection, event -> {
                                if (!Program.launch(url)) {
                                    MessageBox error = new MessageBox(shell, SWT.ICON_INFORMATION | SWT.OK);
                                    error.setText("Get e4mc Retro");
                                    error.setMessage("Open this address in your browser:\n" + url);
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
                Composite tools = row(shell, 2);
                Link disclosure = issues.isEmpty() ? null : new Link(tools, SWT.NONE);
                Link copy = new Link(tools, SWT.NONE);
                copy.setText("<a>Copy report</a>");
                Text text = new Text(shell, SWT.MULTI | SWT.READ_ONLY | SWT.WRAP | SWT.V_SCROLL | SWT.BORDER);
                text.setText(details);
                GridData detailData = new GridData(SWT.FILL, SWT.FILL, true, issues.isEmpty());
                detailData.heightHint = Math.min(140, monitor.height / 4);
                detailData.exclude = !issues.isEmpty();
                text.setLayoutData(detailData);
                text.setVisible(!detailData.exclude);
                if (disclosure != null) {
                    disclosure.setText("<a>Show full report</a>");
                    disclosure.addListener(SWT.Selection, event -> {
                        detailData.exclude = !detailData.exclude;
                        text.setVisible(!detailData.exclude);
                        disclosure.setText(detailData.exclude ? "<a>Show full report</a>" : "<a>Hide full report</a>");
                        int height = shell.computeSize(shell.getSize().x, SWT.DEFAULT, true).y;
                        shell.setSize(shell.getSize().x, Math.min(monitor.height, height));
                        shell.layout(true, true);
                    });
                }
                separator(shell);
                Composite actions = row(shell, 3);
                Button open = new Button(actions, SWT.PUSH);
                open.setText("Open mods folder");
                open.addListener(SWT.Selection, event -> {
                    if (!Program.launch(
                        mods.toUri()
                            .toString())) {
                        MessageBox error = new MessageBox(shell, SWT.ICON_WARNING | SWT.OK);
                        error.setText("Open mods folder");
                        error.setMessage("Could not open the folder:\n" + mods);
                        openMessageBox(error);
                    }
                });
                copy.addListener(SWT.Selection, event -> {
                    Clipboard clipboard = new Clipboard(display);
                    try {
                        clipboard.setContents(new Object[] { details }, new Transfer[] { TextTransfer.getInstance() });
                    } finally {
                        clipboard.dispose();
                    }
                    copy.setText("<a>Report copied</a>");
                    tools.layout(true, true);
                });
                Button exit = new Button(actions, SWT.PUSH);
                exit.setText("Exit");
                GridData exitData = new GridData(SWT.RIGHT, SWT.CENTER, true, false);
                exitData.widthHint = 76;
                exit.setLayoutData(exitData);
                exit.addListener(SWT.Selection, event -> shell.close());
                Button continueButton = new Button(actions, SWT.PUSH);
                continueButton.setText("Launch anyway");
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
