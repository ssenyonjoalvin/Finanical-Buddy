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
            onView(withContentDescription("Wallets & transfers: Wallets")).perform(scrollTo(), click());
            shown(ugx(500_000));
            shown(ugx(20_000));
            shown("Free to use · UGX");
            shown(ugx(520_000));

            onView(withText("Move money")).perform(scrollTo(), click());   // defaults: from MTN MoMo to Pocket
            onView(withHint("Amount")).perform(replaceText("100000"));
            onView(withHint("Fee (empty or 0 if none)")).perform(replaceText("2500"));
            onView(withText("Save")).perform(click());
            eventually(() -> onView(withText("MTN MoMo → Pocket")).perform(scrollTo()));   // saved on the app's background executor
            shown(ugx(397_500));                                     // 500,000 − 100,000 − 2,500 fee
            shown(ugx(120_000));                                     // 20,000 + 100,000
            shown(ugx(517_500));                                     // free to use: only the fee left the household
        }
    }
}
