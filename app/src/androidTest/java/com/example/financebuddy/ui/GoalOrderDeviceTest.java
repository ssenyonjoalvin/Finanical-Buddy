package com.example.financebuddy.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.allOf;
import static org.junit.Assert.assertEquals;

import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.R;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.entity.SavingsGoal;
import org.hamcrest.Matcher;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/** P1.3 on a device: the first goal is the top priority; Move to top (the screen-reader action, same as dragging) changes it. */
@RunWith(AndroidJUnit4.class)
public class GoalOrderDeviceTest {
    private FinanceRepository repository;
    private long bike;

    @Before public void seed() {
        repository = FinanceRepository.useInMemoryDatabaseForTesting(InstrumentationRegistry.getInstrumentation().getTargetContext());
        for (String name : new String[]{"Laptop", "Land", "Bike"}) {
            SavingsGoal g = new SavingsGoal(); g.name = name; g.currency = "UGX"; g.targetMinor = 500_000; g.targetDate = "2027-12-31";
            long id = repository.createGoal(g);
            if (name.equals("Bike")) bike = id;
        }
    }

    /** Runs the row's custom accessibility action with this label, as TalkBack would. */
    static ViewAction accessibilityAction(String label) {
        return new ViewAction() {
            @Override public Matcher<View> getConstraints() { return isDisplayed(); }
            @Override public String getDescription() { return "accessibility action " + label; }
            @Override public void perform(UiController ui, View view) {
                AccessibilityNodeInfo info = view.createAccessibilityNodeInfo();
                for (AccessibilityNodeInfo.AccessibilityAction a : info.getActionList())
                    if (label.contentEquals(String.valueOf(a.getLabel()))) { view.performAccessibilityAction(a.getId(), null); ui.loopMainThreadUntilIdle(); return; }
                throw new AssertionError("No action " + label);
            }
        };
    }

    private static void eventually(Runnable check) {
        long end = System.currentTimeMillis() + 5000;
        while (true) {
            try { check.run(); return; }
            catch (RuntimeException | AssertionError e) { if (System.currentTimeMillis() > end) throw e; android.os.SystemClock.sleep(200); }
        }
    }

    @Test public void movingAGoalToTheTopMakesItTheTopPriority() throws InterruptedException {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            NavigationSmokeTest.windowFocused(scenario);
            onView(Nav.tab(R.id.nav_goals)).perform(click());
            onView(allOf(withText("Laptop"), hasSibling(withText("TOP PRIORITY")))).check(matches(isDisplayed()));
            onView(withContentDescription("Change order: Next goals")).perform(androidx.test.espresso.action.ViewActions.scrollTo(), click());
            onView(allOf(isClickable(), hasDescendant(withText("Bike")))).perform(androidx.test.espresso.action.ViewActions.scrollTo(), accessibilityAction("Move to top"));
            eventually(() -> assertEquals("Bike", repository.dao.getGoals().get(0).name));
            assertEquals(1, repository.dao.getGoal(bike).priority);
            eventually(() -> onView(allOf(withText("Bike"), hasSibling(withText("TOP PRIORITY")))).perform(androidx.test.espresso.action.ViewActions.scrollTo()).check(matches(isDisplayed())));
        }
    }

    /** The form says where the extra goes before saving, and it goes there; extra saved earlier has a button. */
    @Test public void extraGoesToTheNextGoal() throws InterruptedException {
        java.util.List<SavingsGoal> goals = repository.dao.getGoals(); long laptop = goals.get(0).id, land = goals.get(1).id;
        long bank = wallet("Bank", com.example.financebuddy.data.entity.Account.BANK, 5_000_000);
        repository.recordSavingsContribution(laptop, 600_000, java.time.LocalDate.now().toString(), "", "r1", bank);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            NavigationSmokeTest.windowFocused(scenario);
            onView(Nav.tab(R.id.nav_goals)).perform(click());
            eventually(() -> onView(withText("Move extra 100,000 to Land")).perform(androidx.test.espresso.action.ViewActions.scrollTo(), click()));
            eventually(() -> onView(withText("Move")).perform(click()));
            eventually(() -> { assertEquals(500_000, repository.dao.getGoal(laptop).currentMinor); assertEquals(100_000, repository.dao.getGoal(land).currentMinor); });
            eventually(() -> onView(withContentDescription("Save for Laptop")).perform(androidx.test.espresso.action.ViewActions.scrollTo(), click()));
            eventually(() -> onView(withHint("Amount (UGX)")).perform(androidx.test.espresso.action.ViewActions.scrollTo(), androidx.test.espresso.action.ViewActions.replaceText("450000")));
            eventually(() -> onView(withText("Laptop is already full. 400,000 goes to Land. 50,000 goes to Bike.")).check(matches(isDisplayed())));
        }
    }

    private long wallet(String name, String type, long opening) {
        com.example.financebuddy.data.entity.Account a = new com.example.financebuddy.data.entity.Account(); a.name = name; a.type = type; a.currency = "UGX"; a.openingDate = "2026-01-01"; a.openingBalanceMinor = opening;
        return repository.saveAccount(a);
    }
    /** Salary in the bank, saved into the SACCO: both wallets are suggested, the form says what moves, and Save moves it. */
    @Test public void savingMovesMoneyFromTheBankToTheSacco() throws InterruptedException {
        long laptop = repository.dao.getGoals().get(0).id, bank = wallet("Equity", com.example.financebuddy.data.entity.Account.BANK, 500_000), sacco = wallet("Sacco", com.example.financebuddy.data.entity.Account.SACCO, 0);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            NavigationSmokeTest.windowFocused(scenario);
            onView(Nav.tab(R.id.nav_goals)).perform(click());
            eventually(() -> onView(withContentDescription("Save for Laptop")).perform(androidx.test.espresso.action.ViewActions.scrollTo(), click()));
            eventually(() -> onView(withHint("Amount (UGX)")).perform(androidx.test.espresso.action.ViewActions.replaceText("900000")));
            eventually(() -> onView(withText("Only UGX 500,000 is free in Equity.")).check(matches(isDisplayed())));
            onView(withHint("Amount (UGX)")).perform(androidx.test.espresso.action.ViewActions.replaceText("200000"), androidx.test.espresso.action.ViewActions.closeSoftKeyboard());
            eventually(() -> onView(withText("200,000 moves from Equity to Sacco and is kept there for Laptop.")).check(matches(isDisplayed())));
            onView(withText("Save")).perform(click());
            eventually(() -> assertEquals(200_000, repository.dao.reservedForGoalIn(laptop, sacco)));
            com.example.financebuddy.data.entity.Transfer t = repository.dao.getTransfers().get(0);
            assertEquals(bank, t.fromAccountId); assertEquals(sacco, t.toAccountId); assertEquals(200_000, t.amountMinor);
        }
    }
}
