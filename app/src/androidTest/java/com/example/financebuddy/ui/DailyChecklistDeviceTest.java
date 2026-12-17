package com.example.financebuddy.ui;

import android.content.Context;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.R;
import com.example.financebuddy.data.DailyScenarioRepository;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.ScenarioRepository;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.platform.AppSecurity;
import java.time.LocalDate;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.allOf;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeFalse;

/** S8 on a real device: one-tap outcomes, Undo, and the summary. In-memory database only. */
@RunWith(AndroidJUnit4.class)
public class DailyChecklistDeviceTest {
    private Context context;
    private FinanceRepository finance;
    private DailyScenarioRepository daily;
    private long sessionId;

    @Before public void seedToday() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        finance = FinanceRepository.useInMemoryDatabaseForTesting(context);
        ScenarioRepository plans = finance.scenarios();
        daily = finance.dailyScenarios();
        ScenarioPlan plan = new ScenarioPlan(); plan.name = "Every day"; plan.currency = "UGX";
        plan.startDate = LocalDate.now().minusDays(7).toString(); plan.weekdays = 127;
        plan.id = plans.savePlan(plan);
        for (String[] row : new String[][]{{"Lunch", "Food", "4000"}, {"Taxi", "Transport", "2000"}}) {
            ScenarioItem i = new ScenarioItem(); i.scenarioId = plan.id; i.name = row[0]; i.category = row[1];
            i.bestMinor = i.realisticMinor = i.worstMinor = Long.parseLong(row[2]); plans.saveItem(i);
        }
        sessionId = daily.start(plan.id, LocalDate.now().toString(), "REALISTIC", plans.dao.latestRevision(plan.id));
    }

    private String status(String name) {
        for (DailyScenarioItem i : daily.dao.items(sessionId)) if (i.name.equals(name))
            for (ActualExpenseRecord r : daily.dao.records()) if (r.dailyItemId == i.id) return r.status;
        return "none";
    }
    private void await(String name, String expected) throws InterruptedException {
        for (int n = 0; n < 50 && !status(name).equals(expected); n++) Thread.sleep(100);
        assertEquals(expected, status(name));
    }
    private void openDay(ActivityScenario<MainActivity> scenario) {
        scenario.onActivity(a -> a.openDaily(sessionId));
        onView(withText(org.hamcrest.Matchers.startsWith("Spent 0 of 6,000 planned · 2 pending"))).check(matches(isDisplayed()));
    }
    private static org.hamcrest.Matcher<android.view.View> chipOf(String description) { return withContentDescription(description); }

    @Test public void skipThenUndoThenPaidAsPlanned() throws Exception {
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            openDay(scenario);
            onView(chipOf("Skip Taxi")).perform(scrollTo(), click());
            await("Taxi", "SKIPPED");
            Thread.sleep(600);                                       // the Undo bar slides in (animations stay on)
            onView(withText("Undo")).perform(click());
            await("Taxi", "PENDING");
            onView(chipOf("Paid Lunch as planned")).perform(scrollTo(), click());
            await("Lunch", "PAID_AS_PLANNED");
            assertEquals(1, finance.dao.getTransactions().size());   // exactly the payment the user confirmed
            assertEquals(4000, finance.dao.getTransactions().get(0).amountMinor);
            onView(withText(org.hamcrest.Matchers.startsWith("Spent 4,000 of 6,000 planned"))).check(matches(isDisplayed()));
        }
    }

    @Test public void anExistingExpenseThatDayOpensTheLinkFormInsteadOfRecordingTwice() throws Exception {
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        LedgerTransaction lunch = new LedgerTransaction(); lunch.description = "Lunch at work"; lunch.amountMinor = 4000;
        lunch.currency = "UGX"; lunch.date = LocalDate.now().toString();
        finance.saveTransaction(lunch);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            openDay(scenario);
            onView(chipOf("Paid Lunch as planned")).perform(scrollTo(), click());
            onView(withText(org.hamcrest.Matchers.startsWith("Payment source"))).check(matches(isDisplayed()));   // the form, not a one-tap save
            assertEquals("PENDING", status("Lunch"));
            assertEquals(1, finance.dao.getTransactions().size());
        }
    }
}
