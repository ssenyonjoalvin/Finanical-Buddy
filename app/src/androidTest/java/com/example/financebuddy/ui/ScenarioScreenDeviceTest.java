package com.example.financebuddy.ui;

import android.content.Context;
import android.widget.EditText;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.R;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.ScenarioRepository;
import com.example.financebuddy.data.entity.ScenarioItem;
import com.example.financebuddy.data.entity.ScenarioPlan;
import com.example.financebuddy.domain.FinanceMath;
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
import static org.junit.Assume.assumeFalse;

/**
 * Gate 1: the Scenario detail screen shows the specification's worked example (§3.2) on a real device.
 * Runs on an in-memory database; never touches the user's records.
 */
@RunWith(AndroidJUnit4.class)
public class ScenarioScreenDeviceTest {
    private static final int PLAN = R.id.nav_plan;
    private Context context;

    @Before public void seedWorkingDayPlan() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        ScenarioRepository scenarios = FinanceRepository.useInMemoryDatabaseForTesting(context).scenarios();
        ScenarioPlan plan = new ScenarioPlan();
        plan.name = "Normal working day"; plan.currency = "UGX"; plan.startDate = "2027-01-01"; plan.weekdays = 31;
        plan.id = scenarios.savePlan(plan);
        String[][] items = {{"Home → town taxi", "Transport", "2000"}, {"Town → work taxi", "Transport", "2000"},
                {"Snack", "Food", "1000"}, {"Lunch", "Food", "4000"}, {"Work → town taxi", "Transport", "2000"},
                {"Town → home taxi", "Transport", "3000"}};
        for (String[] row : items) {
            ScenarioItem i = new ScenarioItem(); i.scenarioId = plan.id; i.name = row[0]; i.category = row[1]; i.frequency = "DAILY";
            i.realisticMinor = Long.parseLong(row[2]); i.bestMinor = i.realisticMinor / 2; i.worstMinor = i.realisticMinor * 2;
            scenarios.saveItem(i);
        }
    }

    private static void shown(String text) { onView(withText(text)).check(matches(isAssignableFrom(TextView.class))); }
    /** The amount appears in the same table row as the label (cells of a row are siblings). */
    private static void inRow(String label, String text) {
        onView(allOf(withText(text), hasSibling(withText(label)))).check(matches(isAssignableFrom(TextView.class)));
    }
    private static String ugx(long amount) { return FinanceMath.formatMoney(amount, "UGX"); }

    @Test public void detailShowsSpecWorkedExampleForJanuary2027() {
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(allOf(withId(PLAN), isDescendantOfA(withId(R.id.navigation)))).perform(click());
            onView(withText("Scenarios")).perform(click());   // Plan tab: Budgets | Scenarios | Daily
            onView(withText(org.hamcrest.Matchers.startsWith("Normal working day"))).perform(scrollTo(), click());   // S1 card
            onView(withText("Project from another date")).perform(scrollTo(), click());
            onView(allOf(isAssignableFrom(EditText.class), withText(LocalDate.now().toString()))).perform(replaceText("2027-01-15"));
            onView(withText("Review / save")).perform(click());

            shown("Projections · as of 2027-01-15");
            String january = "This month\n2027-01-01 – 2027-01-31", year = "This year\n2027-01-01 – 2027-12-31";
            inRow(january, "21");
            inRow(january, ugx(294_000));      // January 2027: 21 working days × 14,000 (realistic)
            inRow(january, ugx(147_000));      // best case: half of each item
            inRow(january, ugx(588_000));      // worst case: double
            inRow(year, "261");
            inRow(year, ugx(3_654_000));       // calendar year 2027: 261 working days
            inRow("Average month\n(this year ÷ 12)", ugx(304_500));
            shown("Category estimates · 2027-01-01 – 2027-01-31");
            inRow("Transport", ugx(189_000));  // 9,000 a day × 21
            inRow("Food", ugx(105_000));       // 5,000 a day × 21
        }
    }
}
