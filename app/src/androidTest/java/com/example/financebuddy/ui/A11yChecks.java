package com.example.financebuddy.ui;

import androidx.test.espresso.accessibility.AccessibilityChecks;

/**
 * Phase 4.6: Espresso runs Google's accessibility checks (touch targets, labels, contrast, …) on the whole screen
 * every time a test performs an action. Enabled once per test process; it stays on for later tests.
 */
public final class A11yChecks {
    private static boolean on;
    private A11yChecks() {}
    public static synchronized void enable() {
        if (on) return;
        AccessibilityChecks.enable().setRunChecksFromRootView(true);
        on = true;
    }

    /** Matches a text field by the name TalkBack hears (A11y.label puts it in the accessibility hint text). */
    public static org.hamcrest.Matcher<android.view.View> withA11yHint(org.hamcrest.Matcher<String> name) {
        return new org.hamcrest.TypeSafeMatcher<android.view.View>() {
            @Override public void describeTo(org.hamcrest.Description d) { d.appendText("accessibility hint ").appendDescriptionOf(name); }
            @Override protected boolean matchesSafely(android.view.View v) {
                android.view.accessibility.AccessibilityNodeInfo info = v.createAccessibilityNodeInfo();
                CharSequence hint = android.os.Build.VERSION.SDK_INT >= 26 ? info.getHintText() : null;
                return hint != null && name.matches(hint.toString());
            }
        };
    }
}
