package com.example.financebuddy.ui;

import android.content.Context;
import android.view.WindowManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.R;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.platform.AppSecurity;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.assertEquals;
import static org.junit.Assume.assumeFalse;

/** Device smoke checks. They run against an in-memory database, never the user's real records. */
@RunWith(AndroidJUnit4.class)
public class NavigationSmokeTest {
    // Bottom-navigation items share the navigation destinations' ids. Matching the item by id is
    // unambiguous; matching by label text hits both the small and large label views of the item.
    private static final int MONEY = R.id.nav_money, GOALS = R.id.nav_goals;
    private Context context;

    private static org.hamcrest.Matcher<android.view.View> tab(int itemId) {
        return allOf(withId(itemId), isDescendantOfA(withId(R.id.navigation)));
    }

    /** Waits (up to 5 s) until the activity's window has input focus. */
    static void windowFocused(ActivityScenario<MainActivity> scenario) throws InterruptedException {
        for (int n = 0; n < 50; n++) {
            boolean[] focused = {false};
            scenario.onActivity(activity -> focused[0] = activity.hasWindowFocus());
            if (focused[0]) return;
            Thread.sleep(100);
        }
    }

    @Before public void isolateDatabase() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        FinanceRepository.useInMemoryDatabaseForTesting(context);
    }

    @Test public void navigationAndInvalidEntryRemainUsable() throws InterruptedException {
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            windowFocused(scenario);   // a tap before the window has focus is dropped (seen on the test phone)
            onView(tab(MONEY)).perform(click());
            onView(withContentDescription("Add a wallet")).perform(androidx.test.espresso.action.ViewActions.scrollTo(), click());   // beside the Wallets heading
            onView(withText("Add wallet")).check(matches(isDisplayed()));
            onView(withText("Save")).perform(click());
            onView(withText("Check your entry")).check(matches(isDisplayed()));
            onView(withText("OK")).perform(click());
            onView(withText("Cancel")).perform(click());
            Nav.plans();
            onView(withText("+ New")).check(matches(isDisplayed()));
            onView(withId(R.id.addButton)).check(matches(not(isDisplayed())));   // Plans has its own "+ New"
            onView(tab(GOALS)).perform(click());
            onView(withText("Your goals")).check(matches(isDisplayed()));
            onView(tab(MONEY)).perform(click());
            onView(withId(R.id.addButton)).perform(click());
            onView(withText("Quick expense")).check(matches(isDisplayed()));   // + on Home and Money opens the quick sheet
        }
    }

    /** With the lock off, screens must stay capturable (no FLAG_SECURE), so the flag is tied to the setting. */
    @Test public void windowIsNotSecureWhenLockDisabled() {
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> assertEquals(0,
                    activity.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE));
        }
    }

    /** Lock on → Recents thumbnail and screenshots are blocked. The preference is set after launch
     *  so no credential prompt appears; it is always restored afterwards. */
    @Test public void windowIsSecureWhenLockEnabled() {
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                context.getSharedPreferences("preferences", 0).edit().putBoolean("app_lock", true).commit();
                try {
                    AppSecurity.applyWindowProtection(activity);
                    assertEquals(WindowManager.LayoutParams.FLAG_SECURE,
                            activity.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE);
                } finally {
                    context.getSharedPreferences("preferences", 0).edit().putBoolean("app_lock", false).commit();
                    AppSecurity.applyWindowProtection(activity);
                }
            });
        }
    }
}
