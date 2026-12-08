package me.eigenraven.lwjgl3ify.startupdialog;

import java.util.BitSet;

import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Listener;
import org.eclipse.swt.widgets.Text;

final class ConsoleFind {

    private final StyledText log;
    private final Text field;
    private final Button previous;
    private final Button next;
    private final Label feedback;
    private BitSet matches = new BitSet();
    private String query = "";
    private int count;
    private int scanned;

    ConsoleFind(Composite row, StyledText log) {
        this.log = log;
        GridLayout layout = new GridLayout(5, false);
        layout.marginWidth = 0;
        layout.marginHeight = 0;
        row.setLayout(layout);
        row.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        Label label = new Label(row, SWT.NONE);
        label.setText("&Find");
        field = new Text(row, SWT.SINGLE | SWT.BORDER);
        field.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        field.setMessage("Search displayed log");
        field.setToolTipText(SWT.MOD1 == SWT.COMMAND ? "Find in log (Command+F)" : "Find in log (Ctrl+F)");
        previous = ConsoleIcons.button(row, ConsoleIcons.PREVIOUS, "Previous match (Shift+F3)", () -> move(true));
        next = ConsoleIcons.button(row, ConsoleIcons.NEXT, "Next match (F3)", () -> move(false));
        feedback = new Label(row, SWT.NONE);
        updateFeedback();

        field.addListener(SWT.Modify, event -> changeQuery());
        Display display = row.getDisplay();
        Listener shortcut = this::shortcut;
        display.addFilter(SWT.KeyDown, shortcut);
        display.addFilter(SWT.Traverse, shortcut);
        row.addDisposeListener(event -> {
            display.removeFilter(SWT.KeyDown, shortcut);
            display.removeFilter(SWT.Traverse, shortcut);
        });
    }

    boolean active() {
        return !query.isEmpty();
    }

    void changed(int removed) {
        if (!active()) return;
        int oldCount = count;
        int retained = Math.max(0, scanned - removed);
        if (removed > 0) {
            matches = removed >= scanned ? new BitSet() : matches.get(removed, scanned);
            count = matches.cardinality();
        }
        scan(retained);
        if (count != oldCount) updateFeedback();
    }

    private void scan(int retained) {
        scanned = log.getCharCount();
        if (scanned == retained || scanned < query.length()) return;
        int start = Math.max(0, retained - query.length() + 1);
        String text = log.getTextRange(start, scanned - start);
        int last = text.length() - query.length();
        for (int i = 0; i <= last; i++) {
            if (text.regionMatches(true, i, query, 0, query.length())) {
                matches.set(start + i);
                count++;
            }
        }
    }

    private void changeQuery() {
        Point selection = log.getSelectionRange();
        boolean wasMatch = selection.y == query.length() && matches.get(selection.x);
        query = field.getText();
        matches.clear();
        count = 0;
        if (active()) scan(0);
        if (count > 0) select(from(selection.x, false));
        else if (wasMatch) log.setSelectionRange(selection.x, 0);
        updateFeedback();
    }

    private void updateFeedback() {
        boolean found = count > 0;
        previous.setEnabled(found);
        next.setEnabled(found);
        feedback.setText(!active() ? "" : !found ? "No matches" : count == 1 ? "1 match" : count + " matches");
        feedback.requestLayout();
    }

    private void move(boolean backwards) {
        if (count == 0) return;
        Point selection = log.getSelectionRange();
        int start = selection.x;
        if (backwards) start--;
        else if (selection.y == query.length() && matches.get(start)) start++;
        select(from(start, backwards));
    }

    private int from(int start, boolean backwards) {
        int match = backwards ? matches.previousSetBit(start) : matches.nextSetBit(start);
        if (match >= 0) return match;
        return backwards ? matches.length() - 1 : matches.nextSetBit(0);
    }

    private void select(int match) {
        log.setSelectionRange(match, query.length());
        log.showSelection();
    }

    private void shortcut(Event event) {
        if (!(event.widget instanceof Control control) || control.getShell() != field.getShell()) return;
        int modifiers = event.stateMask & SWT.MODIFIER_MASK;
        if (event.type == SWT.Traverse) {
            if (event.detail == SWT.TRAVERSE_ESCAPE && (field == control || active())) {
                field.setText("");
                log.setFocus();
            } else if (event.detail == SWT.TRAVERSE_RETURN && control == field
                && (modifiers == 0 || modifiers == SWT.SHIFT)) {
                move(modifiers == SWT.SHIFT);
            } else return;
            event.detail = SWT.TRAVERSE_NONE;
            event.doit = true;
        } else {
            if (event.keyCode == 'f' && modifiers == SWT.MOD1) {
                field.setFocus();
                field.selectAll();
            } else if (event.keyCode == SWT.F3 && (modifiers == 0 || modifiers == SWT.SHIFT)) {
                if (active()) move(modifiers == SWT.SHIFT);
                else field.setFocus();
            } else return;
            event.doit = false;
            event.type = SWT.None;
        }
    }
}
