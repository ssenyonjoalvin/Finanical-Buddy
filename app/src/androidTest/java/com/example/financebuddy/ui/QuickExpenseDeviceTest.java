package com.example.financebuddy.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.action.ViewActions.typeText;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assume.assumeFalse;

import android.content.Context;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.R;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.platform.AppSecurity;
import com.example.financebuddy.ui.main.CategorySpinner;
import com.example.financebuddy.ui.main.QuickExpenseSheet;
import com.google.android.material.chip.Chip;
import java.time.LocalDate;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/** + → amount → category from the drop-down → Save records an expense. In-memory database only. */
@RunWith(AndroidJUnit4.class)
public class QuickExpenseDeviceTest {
    private Context context;
    private FinanceRepository repository;
    private long budget, food, pocket;

    @Before public void seed() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        repository = FinanceRepository.useInMemoryDatabaseForTesting(context);
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        LocalDate today = LocalDate.now();
        Account c = new Account(); c.name = "Pocket"; c.type = Account.CASH; c.currency = "UGX"; c.openingDate = today.withDayOfMonth(1).toString();
        pocket = repository.saveAccount(c);
        Budget b = new Budget(); b.name = "This month"; b.currency = "UGX"; b.status = "ACTIVE"; b.incomeMinor = 500_000;
        b.startDate = today.withDayOfMonth(1).toString(); b.endDate = today.withDayOfMonth(today.lengthOfMonth()).toString();
        budget = repository.dao.insertBudget(b);
        BudgetCategory f = new BudgetCategory(); f.budgetId = budget; f.name = "Food"; f.limitMinor = 10_000; f.allocationType = "FIXED";
        food = repository.saveCategory(f);
        Income salary = new Income(); salary.amountMinor = 300_000; salary.currency = "UGX"; salary.date = today.withDayOfMonth(1).toString(); salary.source = "Salary"; salary.accountId = pocket;
        repository.saveIncome(salary);
    }

    private static final org.hamcrest.Matcher<android.view.View> CATEGORY = withId(QuickExpenseSheet.CATEGORY_ID);
    private static org.hamcrest.Matcher<android.view.View> chip(String text) { return allOf(withText(text), isAssignableFrom(Chip.class)); }

    /** Retries for up to 5 s: writes run on the repository's background executor. */
    private static void eventually(Runnable check) {
        long end = System.currentTimeMillis() + 5000;
        while (true) {
            try { check.run(); return; }
            catch (RuntimeException | AssertionError e) { if (System.currentTimeMillis() > end) throw e; android.os.SystemClock.sleep(200); }
        }
    }

    /**
     * Waits until the quick sheet has finished sliding open. Animations are on on the test phone, and a tap
     * during the slide lands on the dimmed background, which closes the sheet without saving. After a rotation
     * the sheet reports EXPANDED at once while its window is still animating in, so this also waits for the
     * window to have focus and the sheet to stop moving.
     */
    private static void sheetSettled(ActivityScenario<MainActivity> scenario) {
        long end = System.currentTimeMillis() + 5000;
        float lastY = Float.NaN;
        while (true) {
            int[] state = {-1};
            float[] y = {Float.NaN};
            boolean[] focused = {false};
            scenario.onActivity(a -> {
                androidx.fragment.app.Fragment f = a.getSupportFragmentManager().findFragmentByTag("quick-expense");
                if (f instanceof com.google.android.material.bottomsheet.BottomSheetDialogFragment
                        && ((com.google.android.material.bottomsheet.BottomSheetDialogFragment) f).getDialog() != null) {
                    com.google.android.material.bottomsheet.BottomSheetDialog d = (com.google.android.material.bottomsheet.BottomSheetDialog) ((com.google.android.material.bottomsheet.BottomSheetDialogFragment) f).getDialog();
                    state[0] = d.getBehavior().getState();
                    android.view.View sheet = d.findViewById(com.google.android.material.R.id.design_bottom_sheet);
                    if (sheet != null) { int[] at = new int[2]; sheet.getLocationOnScreen(at); y[0] = at[1] + sheet.getTranslationY(); }
                    focused[0] = d.getWindow() != null && d.getWindow().getDecorView().hasWindowFocus();
                }
            });
            if (state[0] == com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED && focused[0] && y[0] == lastY) return;
            lastY = y[0];
            if (System.currentTimeMillis() > end) throw new AssertionError("quick sheet never settled open (state " + state[0] + ")");
            android.os.SystemClock.sleep(100);
        }
    }

    /** Taps + and waits for the sheet to finish opening. */
    private static void openSheet(ActivityScenario<MainActivity> scenario) {
        onView(withId(R.id.addButton)).perform(click());
        sheetSettled(scenario);
    }

    private LedgerTransaction onlyExpense() {
        List<LedgerTransaction> all = repository.dao.getTransactions();
        assertEquals(1, all.size());
        return all.get(0);
    }

    @Test public void amountAndCategoryRecordAnExpenseWithAnInlineWarning() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            openSheet(scenario);                                                              // tap 1
            onView(withId(QuickExpenseSheet.AMOUNT_ID)).perform(typeText("15000"));           // keyboard is already open
            Nav.pick(CATEGORY, "Food");                                            // tap 2
            onView(withText(containsString("over the Food limit"))).check(matches(isDisplayed()));   // 15,000 > 10,000: shown, not blocking
            onView(withText("Save")).perform(click());                                        // tap 3
            eventually(() -> {
                LedgerTransaction t = onlyExpense();
                assertEquals(15_000, t.amountMinor);
                assertEquals(Long.valueOf(food), t.categoryId);
                assertEquals(Long.valueOf(budget), t.budgetId);
                assertEquals(Long.valueOf(pocket), t.accountId);
                assertEquals(LocalDate.now().toString(), t.date);
                assertEquals("", t.description);
            });
        }
    }

    @Test public void yesterdayAndANoteAreOneTapAway() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            openSheet(scenario);
            onView(withId(QuickExpenseSheet.AMOUNT_ID)).perform(typeText("2500"));
            onView(chip("Yesterday")).perform(scrollTo(), click());
            onView(withId(QuickExpenseSheet.NOTE_ID)).perform(scrollTo(), typeText("Boda"));
            onView(withText("Save")).perform(click());
            eventually(() -> {
                LedgerTransaction t = onlyExpense();
                assertEquals(LocalDate.now().minusDays(1).toString(), t.date);
                assertEquals("Boda", t.description);
                assertNull("Uncategorized", t.categoryId);
            });
        }
    }

    @Test public void rotationKeepsTheAmountAndTheCategory() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            openSheet(scenario);
            onView(withId(QuickExpenseSheet.AMOUNT_ID)).perform(typeText("4000"));
            Nav.pick(CATEGORY, "Food");
            scenario.recreate();
            sheetSettled(scenario);
            onView(withId(QuickExpenseSheet.AMOUNT_ID)).check(matches(withText("4000")));
            onView(CATEGORY).check(matches(withSpinnerText("Food")));
            onView(withText("Save")).perform(click());
            eventually(() -> assertEquals(Long.valueOf(food), onlyExpense().categoryId));
        }
    }

    @Test public void moreOptionsOpensTheFullFormWithTheDraft() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            openSheet(scenario);
            onView(withId(QuickExpenseSheet.AMOUNT_ID)).perform(typeText("7000"));
            Nav.pick(CATEGORY, "Food");
            onView(withText(containsString("More options"))).perform(scrollTo(), click());
            onView(withText("Record expense")).check(matches(isDisplayed()));
            onView(withSpinnerText("Food")).check(matches(isDisplayed()));
            onView(withSpinnerText("This month · UGX")).check(matches(isDisplayed()));
        }
    }

    /** No budget is needed: a new category is made in the sheet, saved to the list, and the expense keeps it. */
    @Test public void aNewCategoryIsMadeWithoutLeavingTheSheetAndNeedsNoBudget() {
        Budget b = repository.dao.getBudget(budget); b.status = "ARCHIVED"; repository.dao.updateBudget(b);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            openSheet(scenario);
            onView(withId(QuickExpenseSheet.AMOUNT_ID)).perform(typeText("3000"));
            Nav.pick(CATEGORY, CategorySpinner.NEW);
            onView(allOf(isAssignableFrom(android.widget.EditText.class), isDisplayed())).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(replaceText("Boda rides"));
            onView(allOf(withText("Save"), withId(android.R.id.button1))).perform(click());
            eventually(() -> onView(CATEGORY).check(matches(withSpinnerText("Boda rides"))));
            onView(withText("Save")).perform(click());
            eventually(() -> {
                LedgerTransaction t = onlyExpense();
                assertEquals("Boda rides", repository.dao.getGlobalCategory(t.globalCategoryId).name);
                assertNull(t.budgetId); assertNull(t.categoryId);
            });
        }
    }

    /** Two budgets limit Food: saving waits for an answer instead of guessing. */
    @Test public void twoBudgetsWithTheCategoryAskWhichOne() {
        Budget b = repository.dao.getBudget(budget); b.id = 0; b.name = "Side business"; long side = repository.dao.insertBudget(b);
        BudgetCategory f = new BudgetCategory(); f.budgetId = side; f.name = "Food"; f.limitMinor = 50_000; long sideFood = repository.saveCategory(f);
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            openSheet(scenario);
            onView(withId(QuickExpenseSheet.AMOUNT_ID)).perform(typeText("3000"));
            Nav.pick(CATEGORY, "Food");
            onView(withText("Save")).perform(click());
            onView(withText(containsString("Choose which budget"))).check(matches(isDisplayed()));
            assertEquals(0, repository.dao.getTransactions().size());
            Nav.pick(withContentDescription("Count it in"), "Side business");
            onView(withText("Save")).perform(click());
            eventually(() -> { assertEquals(Long.valueOf(sideFood), onlyExpense().categoryId); assertEquals(Long.valueOf(side), onlyExpense().budgetId); });
        }
    }
}
