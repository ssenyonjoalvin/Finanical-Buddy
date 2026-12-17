package com.example.financebuddy.ui.common;

import android.view.View;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;

/** Phase 4.6: small TalkBack helpers used by the code-built screens. */
public final class A11y {
    private A11y() {}

    /** TalkBack says "Double-tap to {label}" instead of a bare "Double-tap to activate". */
    public static void onTap(View view, String label) {
        ViewCompat.replaceAccessibilityAction(view, AccessibilityActionCompat.ACTION_CLICK, label, null);
    }

    /**
     * Names a text field for TalkBack without a content description (which would replace what the user typed):
     * the name becomes the field's accessibility hint text.
     */
    public static void label(android.widget.TextView field, String name) {
        field.setContentDescription(null);
        ViewCompat.setAccessibilityDelegate(field, new androidx.core.view.AccessibilityDelegateCompat() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, androidx.core.view.accessibility.AccessibilityNodeInfoCompat info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setHintText(name);
            }
        });
    }

    /** A progress bar read as "Food spent of limit, 75%" rather than a bare percentage. */
    public static void progress(View bar, String label, int percent, boolean over) {
        String state = percent + "%" + (over ? ", over the limit" : "");
        bar.setContentDescription(label == null || label.isEmpty() ? state : label + ", " + state);
        ViewCompat.setStateDescription(bar, state);
    }

    /** Spoken text for one table row: "Category Food, Amount 4,000, % income 12.5". */
    public static String row(String[] header, String[] cells) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < cells.length; i++) {
            if (cells[i] == null || cells[i].isEmpty()) continue;
            if (s.length() > 0) s.append(", ");
            String h = header != null && i < header.length ? header[i] : "";
            s.append(h.isEmpty() || h.equals(cells[i]) ? "" : h + " ").append(cells[i]);
        }
        return s.toString();
    }
}
