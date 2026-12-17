package com.example.financebuddy.ui;

import android.content.Context;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.R;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.entity.Debt;
import com.example.financebuddy.platform.AppSecurity;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assume.assumeFalse;

/** 4.5 on a device: the payoff card's estimate, the extra-payment saving and the month-by-month screen. */
@RunWith(AndroidJUnit4.class)
public class DebtPayoffDeviceTest {
    private Context context;

    @Before public void seed() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        FinanceRepository finance = FinanceRepository.useInMemoryDatabaseForTesting(context);
        for (Object[] row : new Object[][]{{"Small loan", 10_000L}, {"Big loan", 100_000L}}) {
            Debt d = new Debt(); d.creditor = (String) row[0]; d.currency = "UGX";
            d.originalMinor = d.outstandingMinor = (Long) row[1]; d.minimumPaymentMinor = 5_000;
            finance.createDebt(d);
        }
    }

    @Test public void extraPaymentShortensThePlanAndTheMonthsAreListed() {
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(allOf(withId(R.id.nav_goals), isDescendantOfA(withId(R.id.navigation)))).perform(click());
            onView(withText("Debts")).perform(click());
            // 10,000 a month in minimums: the small loan clears in month 2, then everything goes to the big one
            onView(withText(containsString("(11 months)"))).check(matches(isDisplayed()));
            onView(withHint(containsString("Extra each month"))).perform(replaceText("10000"));
            onView(withText(containsString("5 months sooner"))).check(matches(isDisplayed()));
            onView(withText(containsString("Small loan → Big loan"))).check(matches(isDisplayed()));
            onView(withText("Month by month")).perform(scrollTo(), click());
            onView(withText("Payoff plan · Snowball")).check(matches(isDisplayed()));
            onView(withText(containsString("Small loan paid off"))).check(matches(isDisplayed()));
        }
    }
}
