package com.example.financebuddy.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.allOf;

import android.view.View;
import com.example.financebuddy.R;
import org.hamcrest.Matcher;

/** Refocus navigation for UI tests: tabs Home · Money · Goals · Debts · Routine; Settings from Home's gear; Plan tools from Settings. */
final class Nav {
    private Nav() {}

    /** A bottom-bar item by id (its label text appears twice inside the item). */
    static Matcher<View> tab(int itemId) { return allOf(withId(itemId), isDescendantOfA(withId(R.id.navigation))); }

    /** Opens a drop-down and picks one of its lines. */
    static void pick(Matcher<View> spinner, String label) {
        onView(spinner).perform(scrollTo(), click());
        androidx.test.espresso.Espresso.onData(org.hamcrest.Matchers.is((Object) label)).inRoot(androidx.test.espresso.matcher.RootMatchers.isPlatformPopup()).perform(click());
    }

    static void settings() {
        onView(tab(R.id.nav_overview)).perform(click());
        onView(withContentDescription("Settings")).perform(click());
    }

    /** Settings › Plans. */
    static void plans() {
        settings();
        onView(withText("Plans")).perform(scrollTo(), click());
    }
}
