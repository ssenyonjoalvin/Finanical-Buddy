package com.example.financebuddy.ui;

import android.content.Context;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.R;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.entity.Account;
import com.example.financebuddy.data.entity.Income;
import com.example.financebuddy.platform.AppSecurity;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.allOf;
import static org.junit.Assume.assumeFalse;

/** Stage 2.5: the Wallets screen shows balances, and a transfer with a fee moves them correctly. In-memory database only. */
@RunWith(AndroidJUnit4.class)
public class WalletScreenDeviceTest {
    private static final int MORE = R.id.nav_more;
    private Context context;
    private FinanceRepository repository;
    private long momo, cash;

    @Before public void seed() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        repository = FinanceRepository.useInMemoryDatabaseForTesting(context);
        Account m = new Account(); m.name = "MTN MoMo"; m.type = Account.MOBILE_MONEY; m.provider = "MTN"; m.currency = "UGX"; m.openingDate = "2026-12-01";
        momo = repository.saveAccount(m);
        Account c = new Account(); c.name = "Pocket"; c.type = Account.CASH; c.currency = "UGX"; c.openingDate = "2026-12-01"; c.openingBalanceMinor = 20_000;
        cash = repository.saveAccount(c);
        Income salary = new Income(); salary.amountMinor = 500_000; salary.currency = "UGX"; salary.date = "2026-12-01"; salary.source = "Salary"; salary.accountId = momo;
        repository.saveIncome(salary);
    }

    /** Same format as MainActivity.money: "UGX 500,000". */
    private static String ugx(long amount) { return "UGX " + java.text.NumberFormat.getNumberInstance().format(amount); }
    private static void shown(String text) { onView(withText(text)).check(matches(isAssignableFrom(TextView.class))); }

    /** Retries a check for up to 5 s: database writes and LiveData updates run off the main thread. */
    private static void eventually(Runnable check) {
        long end = System.currentTimeMillis() + 5000;
        while (true) {
            try { check.run(); return; }
            catch (RuntimeException | AssertionError e) { if (System.currentTimeMillis() > end) throw e; android.os.SystemClock.sleep(200); }
        }
    }

    @Test public void walletBalancesFollowATransferAndItsFee() {
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            onView(Nav.tab(R.id.nav_money)).perform(click());
            total(520_000);
            shown(ugx(500_000));
            shown(ugx(20_000));

            onView(withContentDescription("Move money between wallets")).perform(scrollTo(), click());   // defaults: from MTN MoMo to Pocket
            onView(withHint("Amount")).perform(replaceText("100000"));
            onView(withHint("Fee (empty or 0 if none)")).perform(replaceText("2500"));
            onView(withText("Save")).perform(click());
            eventually(() -> onView(withText("MTN MoMo → Pocket")).perform(scrollTo()));   // saved on the app's background executor
            shown(ugx(397_500));                                     // 500,000 − 100,000 − 2,500 fee
            shown(ugx(120_000));                                     // 20,000 + 100,000
            total(517_500);                                          // only the fee left the household
        }
    }

    /** The green card reads its amounts out, so its total is not confused with a wallet's. */
    private static void total(long amount) {
        eventually(() -> onView(withContentDescription(org.hamcrest.Matchers.startsWith("All your money " + ugx(amount) + ","))).check(matches(isAssignableFrom(android.view.View.class))));
    }

    /** Everything about wallets is on Money: other currencies, archived ones on request, the newest transfers first and the rest on request. */
    @Test public void moneyShowsEveryWalletAndTransfer() throws InterruptedException {
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        Account usd = new Account(); usd.name = "Dollar account"; usd.type = Account.BANK; usd.currency = "USD"; usd.openingDate = "2026-12-01";
        repository.saveAccount(usd);
        Account old = new Account(); old.name = "Old bank"; old.type = Account.BANK; old.currency = "UGX"; old.openingDate = "2026-12-01"; old.openingBalanceMinor = 5_000;
        long closed = repository.saveAccount(old);
        repository.recordTransfer(closed, cash, 5_000, 0, "2026-12-01", "", "t0");
        repository.archiveOrDeleteAccount(closed);
        for (int n = 1; n <= 5; n++) repository.recordTransfer(momo, cash, 1_000 * n, 0, "2026-12-0" + (n + 1), "", "t" + n);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            NavigationSmokeTest.windowFocused(scenario);
            onView(Nav.tab(R.id.nav_money)).perform(click());
            eventually(() -> onView(withText("Dollar account")).perform(scrollTo()).check(matches(isDisplayed())));
            onView(withText("Old bank")).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist());
            onView(withText("Show archived (1)")).perform(scrollTo(), click());
            eventually(() -> onView(withText("Old bank")).perform(scrollTo()).check(matches(isDisplayed())));

            onView(withText("Old bank → Pocket")).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist());   // the sixth newest
            onView(withText("Show all (6)")).perform(scrollTo(), click());
            eventually(() -> onView(withText("Old bank → Pocket")).perform(scrollTo()).check(matches(isDisplayed())));
            onView(withContentDescription("Fees: Transfers")).perform(scrollTo(), click());
            eventually(() -> onView(withText("Mobile money fees")).check(matches(isDisplayed())));
        }
    }
}
