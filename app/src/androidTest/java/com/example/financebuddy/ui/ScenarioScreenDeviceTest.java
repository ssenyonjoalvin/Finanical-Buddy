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
    private ScenarioRepository scenarios;
    private long planId;

    @Before public void seedWorkingDayPlan() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        scenarios = FinanceRepository.useInMemoryDatabaseForTesting(context).scenarios();
        ScenarioPlan plan = new ScenarioPlan();
        plan.name = "Normal working day"; plan.currency = "UGX"; plan.startDate = "2027-01-01"; plan.weekdays = 31;
        plan.id = scenarios.savePlan(plan); planId = plan.id;
        String[][] items = {{"Home → town taxi", "Transport", "2000"}, {"Town → work taxi", "Transport", "2000"},
                {"Snack", "Food", "1000"}, {"Lunch", "Food", "4000"}, {"Work → town taxi", "Transport", "2000"},
                {"Town → home taxi", "Transport", "3000"}};
        for (String[] row : items) {
            ScenarioItem i = new ScenarioItem(); i.scenarioId = plan.id; i.name = row[0]; i.category = row[1]; i.frequency = "DAILY";
            i.realisticMinor = Long.parseLong(row[2]); i.bestMinor = i.realisticMinor / 2; i.worstMinor = i.realisticMinor * 2;
            scenarios.saveItem(i);
        }
    }

    /** Saving happens off the main thread and the page redraws after it: wait up to 5 s for the text. */
    private static void shown(String text) {
        for (int n = 0; ; n++) try { onView(withText(text)).check(matches(isAssignableFrom(TextView.class))); return; }
        catch (androidx.test.espresso.NoMatchingViewException notYet) { if (n == 50) throw notYet; android.os.SystemClock.sleep(100); }
    }
    /** The amount appears in the same table row as the label (cells of a row are siblings). */
    private static void inRow(String label, String text) {
        onView(allOf(withText(text), hasSibling(withText(label)))).check(matches(isAssignableFrom(TextView.class)));
    }
    private static String ugx(long amount) { return FinanceMath.formatMoney(amount, "UGX"); }

    @Test public void detailShowsSpecWorkedExampleForJanuary2027() {
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            Nav.whatIf();   // Settings › Plan tools › What-if
            onView(withText(org.hamcrest.Matchers.startsWith("Normal working day"))).perform(scrollTo(), click());   // S1 card
            onView(withText("Project from another date")).perform(scrollTo(), click());
            onView(allOf(isAssignableFrom(EditText.class), withText(com.example.financebuddy.ui.common.Dates.field(LocalDate.now())))).perform(replaceText("2027-01-15"));
            onView(withText("Review / save")).perform(click());

            // S3's cards: this month (January 2027) as of the chosen date
            shown("2027-01-01 – 2027-01-31 · 21 planned days");
            shown(ugx(294_000));                                    // one planned figure, no best or worst guesses
            onView(withText(ugx(588_000))).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist());
            shown("Projected as of 2027-01-15, not today.");
            onView(withText("All windows, categories & planned vs actual")).perform(scrollTo(), click());
            shown("Projections · as of 2027-01-15");
            String january = "This month\n2027-01-01 – 2027-01-31", year = "This year\n2027-01-01 – 2027-12-31";
            inRow(january, "21");
            inRow(january, ugx(294_000));      // January 2027: 21 working days × 14,000 
            inRow(year, "261");
            inRow(year, ugx(3_654_000));       // calendar year 2027: 261 working days
            inRow("Average month\n(this year ÷ 12)", ugx(304_500));
            shown("Category estimates · 2027-01-01 – 2027-01-31");
            inRow("Transport", ugx(189_000));  // 9,000 a day × 21
            inRow("Food", ugx(105_000));       // 5,000 a day × 21
        }
    }

    private void openPage() {
        Nav.whatIf();
        onView(withText(org.hamcrest.Matchers.startsWith("Normal working day"))).perform(scrollTo(), click());
        shown("Expense items (6)");
    }
    private String order() {
        StringBuilder out = new StringBuilder();
        for (ScenarioItem i : scenarios.dao.activeItems(planId)) out.append(out.length() == 0 ? "" : "|").append(i.name);
        return out.toString();
    }
    /** Room writes happen off the main thread: wait up to 5 s for the expected order. */
    private void awaitOrder(String expected) throws InterruptedException {
        for (int n = 0; n < 50 && !order().equals(expected); n++) Thread.sleep(100);
        org.junit.Assert.assertEquals(expected, order());
    }
    /** Runs a row's accessibility action by its label, as TalkBack's actions menu would. */
    private static androidx.test.espresso.ViewAction accessibility(String label) {
        return new androidx.test.espresso.ViewAction() {
            @Override public org.hamcrest.Matcher<android.view.View> getConstraints() { return isDisplayed(); }
            @Override public String getDescription() { return "accessibility action " + label; }
            @Override public void perform(androidx.test.espresso.UiController ui, android.view.View view) {
                android.view.accessibility.AccessibilityNodeInfo info = view.createAccessibilityNodeInfo();
                for (android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction a : info.getActionList())
                    if (label.contentEquals(String.valueOf(a.getLabel()))) { view.performAccessibilityAction(a.getId(), null); ui.loopMainThreadUntilIdle(); return; }
                throw new AssertionError("No accessibility action " + label);
            }
        };
    }
    /** Waits (up to 5 s) until the view has stopped sliding in: animations stay on, as on a real phone. */
    private static void settled(org.hamcrest.Matcher<android.view.View> matcher) throws InterruptedException {
        for (int n = 0; n < 50; n++) {
            boolean[] still = {false};
            try {
                onView(matcher).check((view, missing) -> {
                    if (view == null) return;
                    android.view.View bar = view;
                    while (bar != null && !(bar instanceof com.google.android.material.snackbar.Snackbar.SnackbarLayout)) bar = bar.getParent() instanceof android.view.View ? (android.view.View) bar.getParent() : null;
                    still[0] = bar != null && bar.getTranslationY() == 0 && bar.getAlpha() == 1f && view.isShown();
                });
            } catch (RuntimeException notYet) { }
            if (still[0]) return;
            Thread.sleep(100);
        }
    }
    private static org.hamcrest.Matcher<android.view.View> row(String name) {
        return allOf(isAssignableFrom(android.widget.LinearLayout.class), hasDescendant(withText(name)), withParent(isAssignableFrom(androidx.recyclerview.widget.RecyclerView.class)));
    }

    @Test public void swipeRemovesAnItemAndUndoPutsItBack() throws Exception {
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            openPage();
            // from the row's centre: its right edge can sit under the + button
            onView(row("Snack")).perform(scrollTo(), new androidx.test.espresso.action.GeneralSwipeAction(androidx.test.espresso.action.Swipe.FAST,
                    androidx.test.espresso.action.GeneralLocation.CENTER, androidx.test.espresso.action.GeneralLocation.CENTER_LEFT, androidx.test.espresso.action.Press.FINGER));
            awaitOrder("Home → town taxi|Town → work taxi|Lunch|Work → town taxi|Town → home taxi");
            settled(withText("Undo"));
            onView(withText("Undo")).perform(click());
            awaitOrder("Home → town taxi|Town → work taxi|Snack|Lunch|Work → town taxi|Town → home taxi");
            shown("Expense items (6)");
        }
    }

    @Test public void moveDownReordersLikeADrag() throws Exception {
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            openPage();
            onView(row("Home → town taxi")).perform(scrollTo(), accessibility("Move down"));
            awaitOrder("Town → work taxi|Home → town taxi|Snack|Lunch|Work → town taxi|Town → home taxi");
            androidx.test.espresso.Espresso.pressBack();   // the page is its own screen: Back returns to the list
            onView(withText("+ New")).check(matches(isDisplayed()));
        }
    }

    @Test public void newScenarioScreenSavesRowsAndSurvivesRotation() throws Exception {
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            Nav.whatIf();
            onView(withText("+ New")).perform(click());
            onView(withHint("Name, e.g. Work day")).perform(replaceText("Weekend"));
            Nav.pick(withContentDescription("Category"), "Transport");
            onView(withHint("Name (optional)")).perform(scrollTo(), replaceText("Boda"));
            onView(withHint("Amount")).perform(scrollTo(), replaceText("7000"));
            onView(withText(org.hamcrest.Matchers.startsWith("A planned day UGX"))).check(matches(isAssignableFrom(TextView.class)));
            scenario.recreate();                                   // rotation: the draft comes back from the bundle
            onView(withHint("Amount")).perform(scrollTo()).check(matches(withText("7000")));
            onView(withContentDescription("Category")).check(matches(withSpinnerText("Transport")));
            onView(withHint("Name, e.g. Work day")).perform(scrollTo()).check(matches(withText("Weekend")));
            onView(withText("Save")).perform(scrollTo(), click());
            shown("Expense items (1)");                             // S3 page of the new plan
            ScenarioPlan saved = null;
            for (ScenarioPlan plan : scenarios.dao.plans()) if (plan.name.equals("Weekend")) saved = plan;
            org.junit.Assert.assertNotNull(saved);
            ScenarioItem item = scenarios.dao.activeItems(saved.id).get(0);
            org.junit.Assert.assertEquals("Transport", item.category);
            org.junit.Assert.assertEquals(7000, item.bestMinor);   // the one amount fills all three cases
            org.junit.Assert.assertEquals(7000, item.worstMinor);
            androidx.test.espresso.Espresso.pressBack();            // Back skips the finished form
            onView(withText("+ New")).check(matches(isDisplayed()));
        }
    }

    @Test public void whatIfSheetShowsLiveImpactAndAppliesToTheBase() throws Exception {
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            openPage();
            onView(withText("What if…?")).perform(scrollTo(), click());
            Thread.sleep(600);                                       // the sheet slides up (animations stay on)
            onView(A11yChecks.withA11yHint(org.hamcrest.Matchers.startsWith("Lunch amount"))).perform(replaceText("2000"));
            onView(withText("12 months")).perform(scrollTo(), click());   // the plan starts in 2027: this month has no spending
            // Lunch 4,000 → 2,000 on every planned day: spending goes down, shown with an arrow and words
            for (int n = 0; n < 50; n++) {
                try { onView(withText(org.hamcrest.Matchers.containsString("▼ lower (better)"))).check(matches(isDisplayed())); break; }
                catch (Throwable notYet) { if (n == 49) throw notYet; Thread.sleep(100); }
            }
            onView(withText(startsWithText("Apply to Normal working day"))).perform(scrollTo(), click());
            onView(withText("Confirm")).perform(click());
            for (int n = 0; n < 50; n++) {
                ScenarioItem lunch = null;
                for (ScenarioItem i : scenarios.dao.activeItems(planId)) if (i.name.equals("Lunch")) lunch = i;
                if (lunch.realisticMinor == 2000) return;
                Thread.sleep(100);
            }
            org.junit.Assert.fail("Lunch was not changed to 2,000");
        }
    }
    private static org.hamcrest.Matcher<String> startsWithText(String prefix) { return org.hamcrest.Matchers.startsWith(prefix); }

    @Test public void historyScreenRestoresAnOldVersionAsANewPlan() throws Exception {
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            openPage();
            onView(withText("Estimate history")).perform(scrollTo(), click());
            onView(withText("Version 7 · current")).check(matches(isDisplayed()));   // plan + 6 items = 7 versions
            onView(withText("Version 1")).perform(scrollTo());
            onView(allOf(withText("Restore as new plan"), hasSibling(withText("View")), withParent(withParent(hasDescendant(withText("Version 6"))))))   // the button's own card
                    .perform(scrollTo(), click());
            onView(withText("Review / save")).perform(click());
            shown("Expense items (5)");                                     // version 6 had five items
            int plans = 0; for (ScenarioPlan p : scenarios.dao.plans()) plans++;
            org.junit.Assert.assertEquals(2, plans);
            org.junit.Assert.assertEquals(6, scenarios.dao.activeItems(planId).size());   // the original keeps all six
        }
    }

    @Test public void proposeBudgetPreviewsThenCreatesOnlyABudget() throws Exception {
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            openPage();
            onView(withText("Propose a budget from this plan")).perform(scrollTo(), click());
            // January 2027 (the plan's first month): 21 working days
            shown("21 planned days");
            onView(allOf(withText("189,000"), hasSibling(withText("Transport")))).check(matches(isDisplayed()));
            onView(withText("Short by")).check(matches(isAssignableFrom(TextView.class)));      // no income entered yet
            onView(A11yChecks.withA11yHint(org.hamcrest.Matchers.startsWith("Planned income"))).perform(scrollTo(), replaceText("300000"));
            onView(allOf(withText("6,000"), hasSibling(withText("Unallocated")))).check(matches(isAssignableFrom(TextView.class)));
            onView(withText("Create budget")).perform(scrollTo(), click());
            for (int n = 0; n < 50; n++) {
                if (!FinanceRepository.getInstance(context).dao.getBudgets().isEmpty()) break;
                Thread.sleep(100);
            }
            java.util.List<com.example.financebuddy.data.entity.Budget> budgets = FinanceRepository.getInstance(context).dao.getBudgets();
            org.junit.Assert.assertEquals(1, budgets.size());
            org.junit.Assert.assertEquals(300000, budgets.get(0).incomeMinor);
            org.junit.Assert.assertTrue(FinanceRepository.getInstance(context).dao.getTransactions().isEmpty());
            shown("Expense items (6)");                                   // back on the plan's page
        }
    }
}
