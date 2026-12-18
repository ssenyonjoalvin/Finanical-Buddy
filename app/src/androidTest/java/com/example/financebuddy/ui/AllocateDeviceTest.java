package com.example.financebuddy.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeFalse;

import android.content.Context;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.R;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.platform.AppSecurity;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/** P1.2 on a device: Money › Allocate suggests the top goal and the next debt; the user's amounts are saved on confirm. */
@RunWith(AndroidJUnit4.class)
public class AllocateDeviceTest {
    private Context context;
    private FinanceRepository repository;
    private long laptop, friend, bank;

    @Before public void seed() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        repository = FinanceRepository.useInMemoryDatabaseForTesting(context);
        Account a = new Account(); a.name = "Bank"; a.type = Account.BANK; a.currency = "UGX"; a.openingDate = "2027-01-01"; a.openingBalanceMinor = 1_000_000;
        bank = repository.saveAccount(a);
        SavingsGoal g = new SavingsGoal(); g.name = "Laptop"; g.currency = "UGX"; g.targetMinor = 300_000; g.targetDate = "2027-12-31";
        laptop = repository.createGoal(g);
        Debt d = new Debt(); d.creditor = "Friend"; d.currency = "UGX"; d.originalMinor = 150_000; d.outstandingMinor = 150_000; d.deadline = "2027-06-30";
        friend = repository.createDebt(d);
    }

    private static void eventually(Runnable check) {
        long end = System.currentTimeMillis() + 5000;
        while (true) {
            try { check.run(); return; }
            catch (RuntimeException | AssertionError e) { if (System.currentTimeMillis() > end) throw e; android.os.SystemClock.sleep(200); }
        }
    }

    @Test public void allocatingReservesForTheGoalAndClearsTheDebtAfterConfirming() throws InterruptedException {
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            NavigationSmokeTest.windowFocused(scenario);
            onView(Nav.tab(R.id.nav_money)).perform(click());
            onView(withContentDescription("Decide what your free money is for")).perform(click());
            onView(withText("Decide what it's for")).check(matches(isDisplayed()));
            onView(withText(startsWith("Top goal"))).check(matches(isDisplayed()));
            onView(withContentDescription(startsWith("Remaining,"))).perform(scrollTo(), click());   // Laptop: 300,000
            onView(withContentDescription(startsWith("All,"))).perform(scrollTo(), click());         // Friend: 150,000, Pay now
            onView(withText(startsWith("Still to decide"))).check(matches(isDisplayed()));
            onView(withText("Save decisions")).perform(scrollTo(), click());
            onView(withText("Save")).perform(click());
            eventually(() -> onView(withText("Mark Friend as fully paid?")).check(matches(isDisplayed())));
            assertEquals(0, repository.dao.getDebt(friend).outstandingMinor);
            assertEquals("ACTIVE", repository.dao.getDebt(friend).status);     // not completed until confirmed
            assertEquals(300_000, repository.dao.getGoal(laptop).currentMinor);
            assertEquals(300_000, repository.dao.reservedIn(bank));
            onView(withText("Mark as paid")).perform(click());
            eventually(() -> assertEquals("COMPLETED", repository.dao.getDebt(friend).status));
        }
    }
}
