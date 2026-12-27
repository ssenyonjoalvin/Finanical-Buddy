package com.example.financebuddy.ui;

import android.content.Context;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.ScenarioRepository;
import com.example.financebuddy.data.entity.ScenarioItem;
import com.example.financebuddy.data.entity.ScenarioPlan;
import com.example.financebuddy.platform.AppSecurity;
import java.time.LocalDate;
import org.junit.Test;
import org.junit.runner.RunWith;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.Assert.assertEquals;
import static org.junit.Assume.assumeFalse;

/** 4.5: a savings idea from the least really paid on the checklist, tried in the what-if sheet without changing the plan. */
@RunWith(AndroidJUnit4.class)
public class SavingsIdeasDeviceTest {
    @Test public void tryItOpensTheWhatIfSheetWithTheCutAndSavesNothing() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        FinanceRepository finance = FinanceRepository.useInMemoryDatabaseForTesting(context);
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        ScenarioRepository plans = finance.scenarios();
        ScenarioPlan plan = new ScenarioPlan(); plan.name = "Every day"; plan.currency = "UGX";
        plan.startDate = LocalDate.now().withDayOfMonth(1).toString(); plan.weekdays = 127;
        plan.id = plans.savePlan(plan);
        ScenarioItem taxi = new ScenarioItem(); taxi.scenarioId = plan.id; taxi.name = "Taxi"; taxi.category = "Transport";
        taxi.bestMinor = taxi.realisticMinor = taxi.worstMinor = 10_000; plans.saveItem(taxi);
        finance.dailyScenarios().tick(new com.example.financebuddy.data.DailyScenarioRepository.Line(plan.id, LocalDate.now().toString(),
                plans.dao.activeItems(plan.id).get(0).id, null), 8_000, new com.example.financebuddy.data.DailyScenarioRepository.Choice());
        long revision = plans.dao.latestRevision(plan.id);
        int days = LocalDate.now().lengthOfMonth();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> a.openScenario(plan.id));
            onView(withText(startsWith("Cut Taxi by 2,000 · " + days + " times"))).perform(scrollTo()).check(matches(isDisplayed()));
            onView(withContentDescription(startsWith("Try Taxi at"))).perform(scrollTo(), click());
            onView(withText(containsString("lower (better)"))).check(matches(isDisplayed()));
        }
        assertEquals(revision, plans.dao.latestRevision(plan.id));   // only an idea: the plan is unchanged
    }
}
