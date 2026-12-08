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
import org.eclipse.swt.widgets.MessageBox;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.TableItem;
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

    public static void main(String[] args) {
        boolean[] proceed = { false };
        try {
            String details = Files.readString(Path.of(args[0]), StandardCharsets.UTF_8);
            Path mods = Path.of(args[1]);
            Display display = new Display();
            try {
                Shell shell = new Shell(display, SWT.DIALOG_TRIM);
                shell.setText("Thallium Relauncher");
                GridLayout layout = new GridLayout(1, false);
                layout.marginWidth = 28;
                layout.marginHeight = 24;
                layout.verticalSpacing = 14;
                shell.setLayout(layout);
                Label heading = new Label(shell, SWT.WRAP);
                heading.setText("Mod compatibility warning");
                FontData[] headingData = heading.getFont()
                    .getFontData();
                for (FontData data : headingData) {
                    data.setHeight(data.getHeight() + 8);
                    data.setStyle(SWT.BOLD);
                }
                Font headingFont = new Font(display, headingData);
                heading.setFont(headingFont);
                shell.addListener(SWT.Dispose, event -> headingFont.dispose());
                heading.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
                Label introduction = new Label(shell, SWT.WRAP);
                introduction.setText(
                    "The mods below may cause crashes or bugs with this setup.\nChoose Continue to launch anyway, or Exit to review your mods.");
                introduction.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
                Table components = new Table(shell, SWT.SINGLE | SWT.V_SCROLL | SWT.BORDER);
                Map<String, TableItem> rows = new LinkedHashMap<>();
                for (String line : details.split("\\R")) {
                    if (!line.startsWith(" - ")) continue;
                    String entry = line.substring(3);
                    int separator = entry.indexOf(" : ");
                    String path = separator < 0 ? entry : entry.substring(0, separator);
                    String normalized = path.replace('\\', '/');
                    TableItem existing = rows.get(normalized);
                    if (existing != null) {
                        existing.setData(existing.getData() + "\n" + entry);
                        continue;
                    }
                    TableItem item = new TableItem(components, SWT.NONE);
                    item.setText(normalized.substring(normalized.lastIndexOf('/') + 1));
                    item.setData(entry);
                    rows.put(normalized, item);
                }
                int count = rows.size();
                if (count == 0) {
                    TableItem item = new TableItem(components, SWT.NONE);
                    item.setText("See compatibility details below.");
                }
                GridData componentData = new GridData(SWT.FILL, SWT.FILL, true, true);
                componentData.heightHint = components.getItemHeight() * Math.max(2, Math.min(count, 6)) + 12;
                components.setLayoutData(componentData);
                Button disclosure = new Button(shell, SWT.CHECK);
                disclosure.setText("Show technical details");
                Text text = new Text(shell, SWT.MULTI | SWT.READ_ONLY | SWT.WRAP | SWT.V_SCROLL | SWT.BORDER);
                text.setText(details);
                GridData detailData = new GridData(SWT.FILL, SWT.FILL, true, false);
                detailData.heightHint = 160;
                detailData.exclude = count > 0;
                text.setLayoutData(detailData);
                text.setVisible(!detailData.exclude);
                disclosure.setSelection(!detailData.exclude);
                disclosure.addListener(SWT.Selection, event -> {
                    detailData.exclude = !disclosure.getSelection();
                    text.setVisible(!detailData.exclude);
                    shell.setSize(shell.getSize().x, shell.computeSize(shell.getSize().x, SWT.DEFAULT).y);
                    shell.layout(true, true);
                });
                Label status = new Label(shell, SWT.WRAP);
                status.setText("No files were changed. Details are also in the launcher log.");
                status.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
                Label separator = new Label(shell, SWT.SEPARATOR | SWT.HORIZONTAL);
                separator.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
                Composite actions = new Composite(shell, SWT.NONE);
                GridLayout actionLayout = new GridLayout(4, false);
                actionLayout.marginWidth = 0;
                actionLayout.marginHeight = 0;
                actionLayout.horizontalSpacing = 10;
                actions.setLayout(actionLayout);
                actions.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
                Button open = new Button(actions, SWT.PUSH);
                open.setText("Open mods folder");
                open.addListener(SWT.Selection, event -> {
                    if (!Program.launch(
                        mods.toUri()
                            .toString())) {
                        status.setText("Could not open the folder: " + mods);
                        shell.layout();
                    }
                });
                Button copy = new Button(actions, SWT.PUSH);
                copy.setText("Copy details");
                copy.addListener(SWT.Selection, event -> {
                    Clipboard clipboard = new Clipboard(display);
                    try {
                        clipboard.setContents(new Object[] { details }, new Transfer[] { TextTransfer.getInstance() });
                    } finally {
                        clipboard.dispose();
                    }
                    status.setText("Details copied to the clipboard.");
                    shell.layout();
                });
                Button exit = new Button(actions, SWT.PUSH);
                exit.setText("Exit");
                GridData exitData = new GridData(SWT.RIGHT, SWT.CENTER, true, false);
                exitData.widthHint = 96;
                exit.setLayoutData(exitData);
                exit.addListener(SWT.Selection, event -> shell.close());
                Button continueButton = new Button(actions, SWT.PUSH);
                continueButton.setText("Continue");
                GridData continueData = new GridData(SWT.RIGHT, SWT.CENTER, false, false);
                continueData.widthHint = 96;
                continueButton.setLayoutData(continueData);
                continueButton.addListener(SWT.Selection, event -> {
                    proceed[0] = true;
                    shell.close();
                });
                shell.setDefaultButton(exit);
                shell.setMinimumSize(560, 360);
                shell.setSize(680, shell.computeSize(680, SWT.DEFAULT).y);
                Rectangle monitor = display.getPrimaryMonitor()
                    .getClientArea();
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
