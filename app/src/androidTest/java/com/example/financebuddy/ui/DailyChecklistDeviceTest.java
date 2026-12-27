package com.example.financebuddy.ui;

import android.content.Context;
import android.view.View;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.NoMatchingViewException;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.R;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.ScenarioRepository;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.platform.AppSecurity;
import java.time.LocalDate;
import org.hamcrest.Matcher;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.*;
import static org.junit.Assert.assertEquals;
import static org.junit.Assume.assumeFalse;

/** The day's checklist on Home and Routine, on a real device. In-memory database only. */
@RunWith(AndroidJUnit4.class)
public class DailyChecklistDeviceTest {
    private Context context;
    private FinanceRepository finance;

    @Before public void open() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        finance = FinanceRepository.useInMemoryDatabaseForTesting(context);
    }
    private void plan(String name, int weekdays, String... rows) {
        ScenarioRepository plans = finance.scenarios();
        ScenarioPlan plan = new ScenarioPlan(); plan.name = name; plan.currency = "UGX"; plan.startDate = LocalDate.now().minusDays(7).toString(); plan.weekdays = weekdays;
        plan.id = plans.savePlan(plan);
        for (int n = 0; n < rows.length; n += 3) {
            ScenarioItem i = new ScenarioItem(); i.scenarioId = plan.id; i.name = rows[n]; i.category = rows[n + 1];
            i.bestMinor = i.realisticMinor = i.worstMinor = Long.parseLong(rows[n + 2]); plans.saveItem(i);
        }
    }
    private static int bit(LocalDate day) { return 1 << (day.getDayOfWeek().getValue() - 1); }
    private static Matcher<View> tick(String name) { return allOf(isAssignableFrom(android.widget.CheckBox.class), withContentDescription(startsWith(name + ","))); }
    /** Data arrives a moment after the screen: wait for the view, then check it. */
    private static void shown(Matcher<View> view) throws InterruptedException {
        for (int n = 0; ; n++) try { onView(view).perform(scrollTo()).check(matches(isDisplayed())); return; }
        catch (NoMatchingViewException | androidx.test.espresso.PerformException | AssertionError notYet) { if (n == 50) throw notYet; Thread.sleep(100); }
    }
    private void posted(int count) throws InterruptedException { for (int n = 0; n < 50 && now() != count; n++) Thread.sleep(100); assertEquals(count, now()); }
    private int now() { int n = 0; for (LedgerTransaction t : finance.dao.getTransactions()) if (t.status.equals("POSTED")) n++; return n; }

    @Test public void theSummaryShowsWhatWasReallyPaid() throws Exception {
        LocalDate today = LocalDate.now();
        plan("My kind of day", 127, "Lunch", "Food", "4000", "Bus", "Transport", "5000");
        long id = finance.scenarios().dao.plans().get(0).id, lunch = finance.scenarios().dao.activeItems(id).get(0).id;
        long[] paid = {3000, 7000, 0};   // the last day was free
        for (int d = 0; d < paid.length; d++) finance.dailyScenarios().tick(
                new com.example.financebuddy.data.DailyScenarioRepository.Line(id, today.minusDays(d).toString(), lunch, null), paid[d], new com.example.financebuddy.data.DailyScenarioRepository.Choice());
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.nav_routine)).perform(click());
            onView(withContentDescription("Routine options")).perform(click());
            onView(withText("What I really spend")).perform(click());
            onView(withText("All time")).perform(click());
            shown(withContentDescription(allOf(containsString("Lunch"), containsString("paid 2 times, free once"), containsString("Best 3,000"), containsString("Usual 5,000"), containsString("Worst 7,000"))));
            shown(withContentDescription(allOf(containsString("Bus"), containsString("No records yet"))));
            shown(withText(startsWith("Most expensive day")));
        }
    }

    @Test public void theNextDayStartsUntickedWithThePlannedAmount() throws Exception {
        LocalDate today = LocalDate.now(), yesterday = today.minusDays(1);
        plan("My kind of day", 127, "Lunch", "Food", "4000");
        long id = finance.scenarios().dao.plans().get(0).id, lunch = finance.scenarios().dao.activeItems(id).get(0).id;
        finance.dailyScenarios().tick(new com.example.financebuddy.data.DailyScenarioRepository.Line(id, yesterday.toString(), lunch, null), 9000, new com.example.financebuddy.data.DailyScenarioRepository.Choice());
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.nav_routine)).perform(click());
            onView(withContentDescription("Previous day")).perform(click());
            shown(allOf(tick("Lunch"), isChecked(), withContentDescription(containsString("9,000"))));
            scenario.onActivity(a -> { a.checkDay(yesterday); a.checkDay(today); });   // midnight passes while yesterday is on screen
            shown(allOf(tick("Lunch"), isNotChecked(), withContentDescription(containsString("4,000"))));
            shown(withText("0 spent of UGX 4,000")); shown(withText("Today"));
        }
    }

    @Test public void homeShowsThePlanMadeForTodayAndATickComesOffTheBudget() throws Exception {
        LocalDate today = LocalDate.now();
        plan("My kind of day", bit(today), "To work", "Transport", "4000", "Back home", "Transport", "4000");
        plan("Other days", 127 & ~bit(today), "Party", "Fun", "9000");
        Budget b = new Budget(); b.name = "This month"; b.currency = "UGX"; b.incomeMinor = 100000; b.startDate = today.minusDays(3).toString(); b.endDate = today.plusDays(3).toString(); b.id = finance.saveBudget(b);
        BudgetCategory c = new BudgetCategory(); c.budgetId = b.id; c.name = "Transport"; c.limitMinor = 20000; finance.saveCategory(c);
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            shown(withText("Today · My kind of day"));
            onView(tick("Party")).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist());
            shown(withText("0 spent of UGX 8,000"));
            onView(tick("To work")).perform(scrollTo(), click());
            shown(withText("4,000 spent of UGX 8,000")); posted(1);
            shown(allOf(withContentDescription("To work, Transport · 16,000 left, UGX 4,000")));
            onView(tick("Back home")).perform(scrollTo(), click());                      // the same amount again
            shown(withText("8,000 spent of UGX 8,000")); posted(2);
            onView(tick("To work")).check(matches(isChecked())).perform(scrollTo(), click());   // untick
            shown(withText("4,000 spent of UGX 8,000")); posted(1);
        }
    }

    @Test public void tappingALineChangesTheAmountOrSkipsIt() throws Exception {
        plan("Every day", 127, "Lunch", "Food", "4000");
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            shown(withText("Today · Every day"));
            onView(withContentDescription("Lunch, Food, UGX 4,000")).perform(scrollTo(), click());
            onView(allOf(isAssignableFrom(android.widget.EditText.class), withText("4000"))).perform(replaceText("5500"));
            onView(withText("Save")).perform(click());
            shown(withText("5,500 spent of UGX 4,000")); posted(1);
            onView(withContentDescription(startsWith("Lunch, Food · planned"))).perform(scrollTo(), click());
            onView(withText("Skip this day")).perform(click());
            shown(withText("Skipped")); posted(0);
        }
    }

    @Test public void aSameAmountExpenseIsAskedAboutNotRecordedTwice() throws Exception {
        plan("Every day", 127, "Lunch", "Food", "4000");
        LedgerTransaction t = new LedgerTransaction(); t.description = "Lunch at work"; t.amountMinor = 4000; t.currency = "UGX"; t.date = LocalDate.now().toString(); finance.saveTransaction(t);
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            shown(withText("Today · Every day"));
            onView(tick("Lunch")).perform(scrollTo(), click());
            onView(withText("Yes, the same")).perform(click());
            shown(withText("4,000 spent of UGX 4,000")); posted(1);
        }
    }

    @Test public void routineMovesBetweenDaysAndTheFutureCannotBeTicked() throws Exception {
        LocalDate today = LocalDate.now();
        plan("Today only", bit(today), "Lunch", "Food", "4000"); plan("Tomorrow's kind", bit(today.plusDays(1)), "Picnic", "Food", "7000");
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(Nav.tab(R.id.nav_routine)).perform(click());
            shown(tick("Lunch"));
            onView(withContentDescription("Next day")).perform(scrollTo(), click());
            shown(tick("Picnic"));
            onView(tick("Picnic")).perform(scrollTo(), click());
            onView(withText(startsWith("You can tick this on"))).check(matches(isDisplayed()));
            posted(0);
        }
    }
}
