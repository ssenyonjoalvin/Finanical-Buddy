package com.example.financebuddy.ui;

import android.content.Context;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.R;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.entity.Budget;
import com.example.financebuddy.data.entity.BudgetCategory;
import com.example.financebuddy.data.entity.ScenarioPlan;
import com.example.financebuddy.platform.AppSecurity;
import java.time.YearMonth;
import java.util.*;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeFalse;

/** 4.5 presets: opt-in starter categories, and a life-event preset that only fills the new-scenario form. */
@RunWith(AndroidJUnit4.class)
public class PresetsDeviceTest {
    private Context context;
    private FinanceRepository finance;

    @Before public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        finance = FinanceRepository.useInMemoryDatabaseForTesting(context);
    }
    private static void await(java.util.function.BooleanSupplier done) throws InterruptedException {
        for (int n = 0; n < 50 && !done.getAsBoolean(); n++) Thread.sleep(100);
        assertTrue(done.getAsBoolean());
    }

    @Test public void onlyTheTickedStarterCategoriesAreAdded() throws Exception {
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        Budget b = new Budget(); b.name = "December"; b.currency = "UGX"; b.incomeMinor = 1_000_000;
        b.startDate = YearMonth.now().atDay(1).toString(); b.endDate = YearMonth.now().atEndOfMonth().toString();
        long id = finance.saveBudget(b);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(allOf(withId(R.id.nav_plan), isDescendantOfA(withId(R.id.navigation)))).perform(click());
            onView(withText("Add starter categories")).perform(scrollTo(), click());
            onView(withText("Transport")).perform(click());
            onView(withText("Airtime & data")).perform(click());
            onView(withText("Add")).perform(click());
            await(() -> finance.dao.getCategories().size() == 2);
            Set<String> names = new HashSet<>();
            for (BudgetCategory c : finance.dao.getCategories()) { assertEquals(id, c.budgetId); assertEquals(0, c.limitMinor); names.add(c.name); }
            assertEquals(new HashSet<>(Arrays.asList("Transport", "Airtime & data")), names);
        }
    }

    @Test public void aPresetFillsTheFormAndSavesOnlyOnSave() throws Exception {
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(MainActivity::newScenario);
            onView(withText(startsWith("Life-event preset"))).perform(scrollTo(), click());
            onView(withText(startsWith("Boda boda loan"))).perform(click());
            assertTrue(finance.scenarios().dao.plans().isEmpty());              // filled, not saved
            onView(withText("Save scenario")).perform(scrollTo(), click());
            await(() -> !finance.scenarios().dao.plans().isEmpty());
            ScenarioPlan plan = finance.scenarios().dao.plans().get(0);
            assertEquals("Boda boda loan", plan.name);
            assertEquals(63, plan.weekdays);                                    // Monday to Saturday
            await(() -> finance.scenarios().dao.activeItems(plan.id).size() == 4);
        }
    }
}
