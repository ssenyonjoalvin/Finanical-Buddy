package com.example.financebuddy.ui;

import android.content.Context;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.R;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.platform.AppSecurity;
import java.time.YearMonth;
import org.junit.Test;
import org.junit.runner.RunWith;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeFalse;

/** 4.6 rolling periods on a device: the card shows this month, ‹ goes back, a past month closes, the trend lists each month. */
@RunWith(AndroidJUnit4.class)
public class BudgetPeriodsDeviceTest {
    @Test public void browseCloseAndTrend() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        FinanceRepository finance = FinanceRepository.useInMemoryDatabaseForTesting(context);
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        YearMonth now = YearMonth.now(), first = now.minusMonths(2);
        Budget b = new Budget(); b.name = "Household"; b.currency = "UGX"; b.period = "MONTHLY"; b.repeats = true; b.incomeMinor = 1_000_000;
        b.startDate = first.atDay(1).toString(); b.endDate = first.atEndOfMonth().toString();
        long id = finance.saveBudget(b);
        BudgetCategory food = new BudgetCategory(); food.budgetId = id; food.name = "Food"; food.allocationType = "FIXED"; food.limitMinor = 300_000;
        long foodId = finance.saveCategory(food);
        LedgerTransaction lunch = new LedgerTransaction(); lunch.amountMinor = 50_000; lunch.currency = "UGX"; lunch.date = now.atDay(1).toString();
        lunch.description = "Lunch"; lunch.paymentMethod = "Cash"; lunch.budgetId = id; lunch.categoryId = foodId; finance.saveTransaction(lunch);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(allOf(withId(R.id.nav_plan), isDescendantOfA(withId(R.id.navigation)))).perform(click());
            onView(withText(containsString("current period"))).perform(scrollTo()).check(matches(isDisplayed()));
            onView(withText(allOf(startsWith("Food · "), containsString("50,000"), containsString("300,000")))).perform(scrollTo()).check(matches(isDisplayed()));
            onView(withContentDescription("Previous period")).perform(scrollTo(), click());
            onView(withText(containsString("past period"))).perform(scrollTo()).check(matches(isDisplayed()));
            onView(withText("Close period")).perform(scrollTo(), click());
            onView(withText("Continue")).perform(click());
            String start = now.minusMonths(1).atDay(1).toString();
            for (int n = 0; n < 50 && (finance.dao.getPeriod(id, start) == null); n++) Thread.sleep(100);
            assertEquals(BudgetPeriod.CLOSED, finance.dao.getPeriod(id, start).status);
            onView(withText("Reopen period")).perform(scrollTo()).check(matches(isDisplayed()));
            onView(withText(containsString("last 6 periods"))).perform(scrollTo(), click());
            onView(withText(allOf(startsWith("Planned"), containsString("300,000"), containsString("spent"), containsString("50,000")))).check(matches(isDisplayed()));
        }
    }
}
