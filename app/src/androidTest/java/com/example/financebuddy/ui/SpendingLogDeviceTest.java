package com.example.financebuddy.ui;

import android.content.Context;
import android.view.View;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.Espresso;
import androidx.test.espresso.NoMatchingViewException;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.entity.LedgerTransaction;
import com.example.financebuddy.platform.AppSecurity;
import java.time.LocalDate;
import org.hamcrest.Matcher;
import org.junit.Test;
import org.junit.runner.RunWith;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.*;
import static org.junit.Assume.assumeFalse;

/** The spending log on a real device: days, weeks and months, going in and coming back. In-memory database only. */
@RunWith(AndroidJUnit4.class)
public class SpendingLogDeviceTest {
    private static void shown(Matcher<View> view) throws InterruptedException {
        for (int n = 0; ; n++) try { onView(view).perform(scrollTo()).check(matches(isDisplayed())); return; }
        catch (NoMatchingViewException | androidx.test.espresso.PerformException | AssertionError notYet) { if (n == 50) throw notYet; Thread.sleep(100); }
    }
    private static void spend(FinanceRepository finance, LocalDate day, String what, long amount) {
        LedgerTransaction t = new LedgerTransaction(); t.description = what; t.amountMinor = amount; t.currency = "UGX"; t.date = day.toString(); finance.saveTransaction(t);
    }
    @Test public void daysWeeksAndMonthsAndBackAgain() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        FinanceRepository finance = FinanceRepository.useInMemoryDatabaseForTesting(context);
        LocalDate today = LocalDate.now();
        spend(finance, today, "Lunch", 10_000); spend(finance, today, "Taxi", 8_000);
        spend(finance, today.minusDays(1), "Bus", 4_000); spend(finance, today.minusMonths(2), "Rent", 300_000);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            shown(withText("Spent this week")); onView(withText("Spent this week")).perform(click());
            shown(withContentDescription(startsWith("Today, UGX 18,000")));
            onView(withContentDescription(startsWith("Today, UGX 18,000"))).perform(click());
            onView(withText("Lunch")).check(matches(isDisplayed())); onView(withText("Taxi")).check(matches(isDisplayed()));
            Espresso.pressBack();                                                   // closes the day's list
            shown(withText("Monthly")); onView(withText("Monthly")).perform(scrollTo(), click());
            shown(withText(String.valueOf(today.getYear())));
            onView(withContentDescription("Next year")).check(matches(not(isEnabled())));
            String month = today.format(java.time.format.DateTimeFormatter.ofPattern("LLLL", java.util.Locale.getDefault()));
            shown(withContentDescription(startsWith(month + ", UGX")));
            onView(withContentDescription(startsWith(month + ", UGX"))).perform(click());
            shown(withContentDescription("Weekly, selected"));
            scenario.recreate();                                                    // rotation keeps the period
            shown(withContentDescription("Weekly, selected"));
            onView(withContentDescription("Monthly")).perform(scrollTo(), click());
            onView(withContentDescription(startsWith(month + ", UGX"))).perform(scrollTo(), click());
            Espresso.pressBack();                                                   // one level out, not off the screen
            shown(withContentDescription("Monthly, selected"));
            Espresso.pressBack();
            shown(withText("Spent this week"));
        }
    }
}
