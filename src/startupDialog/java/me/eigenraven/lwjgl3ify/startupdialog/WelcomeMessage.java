package me.eigenraven.lwjgl3ify.startupdialog;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.StyleRange;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.program.Program;
import org.eclipse.swt.widgets.Composite;

final class WelcomeMessage {
    private static final Pattern INLINE = Pattern.compile(
        "\\[([^\\[\\]\\r\\n]++)\\]\\(([^\\s()]*+(?:\\([^\\s()]*+\\)[^\\s()]*+)*+)\\)"
            + "|(?<!\\*)(\\*{1,3})(?![\\s*])(.+?)(?<!\\s)\\3(?!\\*)");

    private final StringBuilder text = new StringBuilder();
    private final List<StyleRange> styles = new ArrayList<>();

    static void show(Composite parent, String source) {
        WelcomeMessage message = new WelcomeMessage();
        message.parse(source, SWT.NORMAL, null);
        StyledText view = new StyledText(parent, SWT.READ_ONLY | SWT.WRAP | SWT.MULTI | SWT.V_SCROLL);
        view.setScrollbarsMode(SWT.NONE);
        view.setAlwaysShowScrollBars(false);
        view.setBackground(parent.getBackground());
        view.setFont(parent.getFont());
        view.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
        view.setText(message.text.toString());
        view.setStyleRanges(message.styles.toArray(StyleRange[]::new));
        view.addListener(SWT.MouseMove, event -> {
            String link = linkAt(view, view.getOffsetAtPoint(new Point(event.x, event.y)));
            view.setCursor(link == null ? null : view.getDisplay().getSystemCursor(SWT.CURSOR_HAND));
            if (!java.util.Objects.equals(link, view.getToolTipText())) view.setToolTipText(link);
        });
        view.addListener(SWT.MouseUp, event -> {
            if (event.button != 1 || view.getSelectionCount() != 0) return;
            String link = linkAt(view, view.getOffsetAtPoint(new Point(event.x, event.y)));
            if (link != null) Program.launch(link);
        });
        view.addTraverseListener(event -> {
            if (event.detail == SWT.TRAVERSE_RETURN) {
                String link = linkAt(view, view.getCaretOffset());
                if (link != null) {
                    event.doit = false;
                    Program.launch(link);
                }
            }
        });
    }

    private static String linkAt(StyledText view, int offset) {
        if (offset < 0 || offset >= view.getCharCount()) return null;
        StyleRange style = view.getStyleRangeAtOffset(offset);
        return style == null ? null : (String) style.data;
    }

    private void parse(String source, int font, String link) {
        Matcher match = INLINE.matcher(source);
        int start = 0;
        while (match.find()) {
            append(source, start, match.start(), font, link);
            if (match.group(1) != null) {
                String target = match.group(2);
                if (isWebLink(target)) parse(match.group(1), font, target);
                else append(source, match.start(), match.end(), font, link);
            } else {
                int emphasis = switch (match.group(3).length()) {
                    case 1 -> SWT.ITALIC;
                    case 2 -> SWT.BOLD;
                    default -> SWT.BOLD | SWT.ITALIC;
                };
                parse(match.group(4), font | emphasis, link);
            }
            start = match.end();
        }
        append(source, start, source.length(), font, link);
    }

    private void append(String source, int start, int end, int font, String link) {
        if (start == end) return;
        if (font != SWT.NORMAL || link != null) {
            StyleRange style = new StyleRange(text.length(), end - start, null, null, font);
            if (link != null) {
                style.underline = true;
                style.underlineStyle = SWT.UNDERLINE_LINK;
                style.data = link;
            }
            styles.add(style);
        }
        text.append(source, start, end);
    }

    private static boolean isWebLink(String target) {
        try {
            URI uri = new URI(target);
            return uri.getHost() != null && ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()));
        } catch (URISyntaxException ignored) {
            return false;
        }
    }
}
