package com.example.financebuddy.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.closeSoftKeyboard;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.junit.Assert.*;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.R;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.entity.*;
import java.time.LocalDate;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Goals › Wish list on a device: add, tick with the price paid, untick, and start saving. */
@RunWith(AndroidJUnit4.class)
public class WishlistDeviceTest {
    private FinanceRepository repository;

    @Before public void seed() {
        repository = FinanceRepository.useInMemoryDatabaseForTesting(InstrumentationRegistry.getInstrumentation().getTargetContext());
        Account a = new Account(); a.name = "Pocket"; a.type = Account.CASH; a.currency = "UGX"; a.openingDate = LocalDate.now().withDayOfMonth(1).toString(); a.openingBalanceMinor = 500_000;
        repository.saveAccount(a);
        Income i = new Income(); i.amountMinor = 500_000; i.currency = "UGX"; i.source = "Salary"; i.date = LocalDate.now().withDayOfMonth(1).toString(); repository.saveIncome(i);
    }
    private static void eventually(Runnable check) {
        long end = System.currentTimeMillis() + 5000;
        while (true) {
            try { check.run(); return; }
            catch (RuntimeException | AssertionError e) { if (System.currentTimeMillis() > end) throw e; android.os.SystemClock.sleep(200); }
        }
    }
    private static void open(ActivityScenario<MainActivity> scenario) throws InterruptedException {
        NavigationSmokeTest.windowFocused(scenario);
        onView(Nav.tab(R.id.nav_goals)).perform(click());
        onView(withText("Wish list")).perform(click());
    }
    private void wish(String name, long cost) { WishlistItem w = new WishlistItem(); w.name = name; w.estimatedMinor = cost; repository.saveWish(w); }

    @Test public void anItemIsAddedAndBackReturnsToTheGoals() throws InterruptedException {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            open(scenario);
            onView(withText("Something you'd like?")).check(matches(isDisplayed()));
            onView(withContentDescription("Add to wish list")).perform(click());
            onView(withHint("What would you like?")).perform(replaceText("Watch"));
            closeSoftKeyboard();
            onView(withText("Save")).perform(click());                    // a name is enough
            eventually(() -> onView(withText("Tick what you buy")).check(matches(isDisplayed())));
            scenario.recreate();
            onView(withText("Watch")).check(matches(isDisplayed()));      // rotation keeps the tab
            pressBack();
            onView(withText("Your goals")).check(matches(isDisplayed()));
        }
    }

    @Test public void tickingAsksThePriceAndUntickingUndoesIt() throws InterruptedException {
        wish("Watch", 0);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            open(scenario);
            onView(withContentDescription("Watch, bought")).perform(scrollTo(), click());
            onView(withText("Bought Watch?")).check(matches(isDisplayed()));
            onView(withText("Cancel")).perform(click());
            onView(withContentDescription("Watch, bought")).check(matches(isNotChecked()));
            assertTrue(repository.dao.getTransactions().isEmpty());
            onView(withContentDescription("Watch, bought")).perform(click());
            onView(withHint("Price paid (UGX)")).perform(replaceText("140000"));
            closeSoftKeyboard();
            onView(withText("Save")).perform(click());
            eventually(() -> onView(withContentDescription("Watch, bought")).check(matches(isChecked())));
            LedgerTransaction t = repository.dao.getTransactions().get(0);
            assertEquals(140_000, t.amountMinor); assertEquals("Watch", t.description);
            onView(withText("UGX 140,000")).check(matches(isDisplayed()));
            onView(withContentDescription("Watch, bought")).perform(click());
            onView(withText("Undo it")).perform(click());
            eventually(() -> onView(withContentDescription("Watch, bought")).check(matches(isNotChecked())));
            assertEquals("VOID", repository.dao.getTransaction(t.id).status);
        }
    }

    @Test public void startSavingFillsInTheGoalForm() throws InterruptedException {
        wish("Watch", 150_000);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            open(scenario);
            onView(withText("Watch")).perform(scrollTo(), click());
            onView(withText("Start saving")).perform(click());
            onView(withText("New goal")).check(matches(isDisplayed()));
            onView(withText("Save")).perform(click());
            eventually(() -> onView(withText("Saving · 0%")).check(matches(isDisplayed())));
            SavingsGoal g = repository.dao.getGoals().get(0);
            assertEquals("Watch", g.name); assertEquals(150_000, g.targetMinor);
        }
    }
}
