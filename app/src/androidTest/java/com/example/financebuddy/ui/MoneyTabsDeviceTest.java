package com.example.financebuddy.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.*;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.junit.Assert.assertEquals;
import static org.junit.Assume.assumeFalse;

import android.view.View;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.Espresso;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.R;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.platform.AppSecurity;
import java.time.LocalDate;
import org.hamcrest.Matcher;
import org.junit.*;
import org.junit.runner.RunWith;

/** Money has two tabs: Money, and History with its filters behind a floating button and a sheet from the bottom. */
@RunWith(AndroidJUnit4.class)
public class MoneyTabsDeviceTest {
    @Before public void seed() {
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(InstrumentationRegistry.getInstrumentation().getTargetContext()));
        FinanceRepository repository = FinanceRepository.useInMemoryDatabaseForTesting(InstrumentationRegistry.getInstrumentation().getTargetContext());
        Income i = new Income(); i.source = "Salary"; i.amountMinor = 500_000; i.currency = "UGX"; i.date = LocalDate.now().toString();
        repository.saveIncome(i);
        LedgerTransaction t = new LedgerTransaction(); t.description = "Lunch"; t.amountMinor = 10_000; t.currency = "UGX"; t.date = LocalDate.now().toString();
        repository.saveTransaction(t);
    }

    private static void eventually(Runnable check) {
        long end = System.currentTimeMillis() + 5000;
        while (true) {
            try { check.run(); return; }
            catch (RuntimeException | AssertionError e) { if (System.currentTimeMillis() > end) throw e; android.os.SystemClock.sleep(200); }
        }
    }
    private static void shown(Matcher<View> view) { eventually(() -> onView(view).check(matches(isDisplayed()))); }

    @Test public void historyHasItsOwnTabAndFiltersApplyOnlyWhenAskedTo() throws InterruptedException {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            NavigationSmokeTest.windowFocused(scenario);
            onView(Nav.tab(R.id.nav_money)).perform(click());
            shown(withContentDescription("Record income"));
            onView(withText("Lunch")).check(doesNotExist());
            onView(withContentDescription("History")).perform(click());
            shown(withText("All entries · This month · UGX"));
            onView(withContentDescription("Record income")).check(doesNotExist());
            eventually(() -> onView(withText("Salary")).perform(scrollTo()).check(matches(isDisplayed())));
            shown(withContentDescription("Filter the history"));                       // it stays while scrolling

            onView(withId(R.id.addButton)).perform(click());
            shown(withText("Show results"));
            onView(withText("Expenses")).perform(scrollTo(), click());
            Espresso.pressBack();                                                      // closed without applying
            shown(withText("All entries · This month · UGX"));

            onView(withId(R.id.addButton)).perform(click());
            shown(withText("Show results"));
            onView(withText("Expenses")).perform(scrollTo(), click());
            onView(withText("Show results")).perform(scrollTo(), click());
            shown(withText("Expenses · This month · UGX"));
            onView(withText("Salary")).check(doesNotExist());
            onView(withText("Lunch")).perform(scrollTo()).check(matches(isDisplayed()));

            scenario.recreate();                                                       // rotation keeps the tab and the filters
            eventually(() -> onView(withText("Expenses · This month · UGX")).perform(scrollTo()).check(matches(isDisplayed())));
            shown(withContentDescription("Filter the history"));

            onView(withId(R.id.addButton)).perform(click());
            shown(withText("Reset"));
            onView(withText("Reset")).perform(scrollTo(), click());
            onView(withText("Show results")).perform(scrollTo(), click());
            shown(withText("All entries · This month · UGX"));

            Espresso.pressBack();                                                      // first to the Money tab, not off the page
            shown(withContentDescription("Record income"));
            shown(withContentDescription("Record an expense"));
            scenario.onActivity(a -> assertEquals(0, a.shell().moneyTab));
        }
    }

    @Test public void seeAllOnHomeOpensTheHistory() throws InterruptedException {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            NavigationSmokeTest.windowFocused(scenario);
            shown(withContentDescription("Record an expense"));
            eventually(() -> {   // + Expense floats over this part of Home; as for a person, scrolling down moves it out of the way first
                onView(withId(R.id.scroll)).perform(swipeUp());
                onView(withId(R.id.addButton)).check(matches(org.hamcrest.Matchers.not(isDisplayed())));
            });
            onView(withContentDescription("See all: Recent transactions")).perform(scrollTo(), click());
            shown(withText("All entries · This month · UGX"));
            shown(withContentDescription("Filter the history"));
        }
    }
}
