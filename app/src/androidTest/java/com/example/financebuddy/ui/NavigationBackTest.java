package com.example.financebuddy.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.allOf;
import static org.junit.Assume.assumeFalse;

import android.content.Context;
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

/** Stage 4.1.5: Back follows the screens the user opened, and rotation keeps the screen and a half-filled expense form. In-memory database only. */
@RunWith(AndroidJUnit4.class)
public class NavigationBackTest {
    private Context context;

    private static org.hamcrest.Matcher<android.view.View> tab(int itemId) {
        return allOf(withId(itemId), isDescendantOfA(withId(R.id.navigation)));
    }

    @Before public void isolateDatabase() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        FinanceRepository.useInMemoryDatabaseForTesting(context);
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
    }

    @Test public void backReturnsFromSubScreenToSettingsThenToOverview() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Nav.settings();
            onView(withText("Bills & reminders")).perform(scrollTo(), click());
            onView(withText("Scheduled")).check(matches(isDisplayed()));
            pressBack();
            onView(withText("Plans")).check(matches(isDisplayed()));
            pressBack();
            onView(withContentDescription("Settings")).check(matches(isDisplayed()));
        }
    }

    @Test public void tappingMoneyAgainLeavesTheSubScreen() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(tab(R.id.nav_money)).perform(click());
            onView(withContentDescription("Decide what your free money is for")).perform(scrollTo(), click());
            onView(withText("Decide what it's for")).check(matches(isDisplayed()));
            onView(tab(R.id.nav_money)).perform(click());
            onView(withContentDescription("Decide what your free money is for")).check(matches(isDisplayed()));
        }
    }

    /** Money was left on Allocate: coming back shows Allocate again, with Money (not Goals) lit. */
    @Test public void returningToATabOnASubPageLightsThatTab() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(tab(R.id.nav_money)).perform(click());
            onView(withContentDescription("Decide what your free money is for")).perform(scrollTo(), click());
            onView(tab(R.id.nav_goals)).perform(click());
            onView(tab(R.id.nav_money)).perform(click());
            onView(withText("Decide what it's for")).check(matches(isDisplayed()));
            scenario.onActivity(a -> org.junit.Assert.assertEquals(R.id.nav_money, ((com.google.android.material.bottomnavigation.BottomNavigationView) a.findViewById(R.id.navigation)).getSelectedItemId()));
        }
    }

    @Test public void rotationKeepsTheScreen() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Nav.plans();
            onView(withText("+ New")).check(matches(isDisplayed()));
            scenario.recreate();
            onView(withText("+ New")).check(matches(isDisplayed()));
        }
    }

    /** Refocus: Debts is its own tab; it survives rotation and Back goes Home. */
    @Test public void rotationKeepsTheDebtsTab() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(tab(R.id.nav_debts)).perform(click());
            onView(withText("Your debts")).check(matches(isDisplayed()));
            scenario.recreate();
            onView(withText("Your debts")).check(matches(isDisplayed()));
            pressBack();   // a top-level tab: Back goes Home
            onView(tab(R.id.nav_overview)).check(matches(isSelected()));
        }
    }

    @Test public void rotationKeepsAHalfFilledExpenseForm() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Nav.settings();                                         // + on Settings opens the menu with the full forms
            onView(withId(R.id.addButton)).perform(click());
            onView(withText("Expense")).perform(click());
            onView(withText("Record expense")).check(matches(isDisplayed()));
            onView(withHint("Amount")).perform(replaceText("12345"));
            onView(withHint("Description (optional)")).perform(replaceText("Boda to town"));
            scenario.recreate();
            onView(withText("Record expense")).check(matches(isDisplayed()));
            onView(withHint("Amount")).check(matches(withText("12345")));
            onView(withHint("Description (optional)")).check(matches(withText("Boda to town")));
        }
    }
}
