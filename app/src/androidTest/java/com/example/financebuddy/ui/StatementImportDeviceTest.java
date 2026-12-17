package com.example.financebuddy.ui;

import android.content.Context;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.platform.AppSecurity;
import java.time.LocalDate;
import org.junit.Test;
import org.junit.runner.RunWith;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeFalse;

/** Phase 5: review a statement (new ticked, a typed duplicate not), import, and the same file shows as imported. */
@RunWith(AndroidJUnit4.class)
public class StatementImportDeviceTest {
    @Test public void reviewImportAndReimport() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        FinanceRepository finance = FinanceRepository.useInMemoryDatabaseForTesting(context);
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        LocalDate today = LocalDate.now(), yesterday = today.minusDays(1);
        Account a = new Account(); a.name = "MoMo"; a.type = Account.MOBILE_MONEY; a.currency = "UGX"; a.openingDate = today.minusDays(30).toString();
        long wallet = finance.saveAccount(a);
        LedgerTransaction taxi = new LedgerTransaction(); taxi.amountMinor = 5_000; taxi.currency = "UGX"; taxi.date = yesterday.toString();
        taxi.description = "Boda"; taxi.paymentMethod = "Mobile Money"; taxi.accountId = wallet; finance.saveTransaction(taxi);
        String csv = "Date,Description,Amount\n" + yesterday + ",Lunch,-15000\n" + today + ",Salary,300000\n" + yesterday + ",Taxi,-5000\n";
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> { activity.openImport(); activity.loadStatement("april.csv", csv); });
            // ISO dates and clear headers: straight to Review
            onView(withContentDescription("Step 3 of 3, Review")).check(matches(isDisplayed()));
            onView(withText(containsString("april.csv"))).check(matches(isDisplayed()));
            onView(withText("2 lines to import")).check(matches(isDisplayed()));
            onView(withText("Check 1")).perform(click());
            onView(withContentDescription(startsWith("Import Taxi"))).perform(scrollTo()).check(matches(isNotChecked()));
            onView(withText(containsString("Possible duplicate of Boda"))).perform(scrollTo()).check(matches(isDisplayed()));
            onView(withText("New 2")).perform(click());
            onView(withContentDescription(startsWith("Import Salary"))).perform(scrollTo()).check(matches(isChecked()));
            onView(withText("Import 2 lines")).perform(scrollTo(), click());
            onView(withText("Continue")).perform(click());
            for (int n = 0; n < 50 && finance.dao.getIncome().isEmpty(); n++) Thread.sleep(100);
            assertEquals(2, finance.dao.getTransactions().size());   // Boda + Lunch
            assertEquals(1, finance.dao.getIncome().size());
            onView(withText("2 lines imported")).check(matches(isDisplayed()));
            onView(withText("Back to the review")).perform(scrollTo(), click());
            onView(withText("Imported 2")).check(matches(isDisplayed()));
            onView(withContentDescription(startsWith("Import Lunch"))).perform(scrollTo()).check(matches(not(isEnabled())));
            onView(withText("Tick the lines to import")).perform(scrollTo()).check(matches(not(isEnabled())));
        }
    }
}
