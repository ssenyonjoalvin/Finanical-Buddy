package com.example.financebuddy.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.allOf;
import static org.junit.Assert.assertEquals;

import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import androidx.test.core.app.ActivityScenario;
import androidx.test.espresso.UiController;
import androidx.test.espresso.ViewAction;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.R;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.entity.SavingsGoal;
import org.hamcrest.Matcher;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/** P1.3 on a device: the first goal is the top priority; Move to top (the screen-reader action, same as dragging) changes it. */
@RunWith(AndroidJUnit4.class)
public class GoalOrderDeviceTest {
    private FinanceRepository repository;
    private long bike;

    @Before public void seed() {
        repository = FinanceRepository.useInMemoryDatabaseForTesting(InstrumentationRegistry.getInstrumentation().getTargetContext());
        for (String name : new String[]{"Laptop", "Land", "Bike"}) {
            SavingsGoal g = new SavingsGoal(); g.name = name; g.currency = "UGX"; g.targetMinor = 500_000; g.targetDate = "2027-12-31";
            long id = repository.createGoal(g);
            if (name.equals("Bike")) bike = id;
        }
    }

    /** Runs the row's custom accessibility action with this label, as TalkBack would. */
    static ViewAction accessibilityAction(String label) {
        return new ViewAction() {
            @Override public Matcher<View> getConstraints() { return isDisplayed(); }
            @Override public String getDescription() { return "accessibility action " + label; }
            @Override public void perform(UiController ui, View view) {
                AccessibilityNodeInfo info = view.createAccessibilityNodeInfo();
                for (AccessibilityNodeInfo.AccessibilityAction a : info.getActionList())
                    if (label.contentEquals(String.valueOf(a.getLabel()))) { view.performAccessibilityAction(a.getId(), null); ui.loopMainThreadUntilIdle(); return; }
                throw new AssertionError("No action " + label);
            }
        };
    }

    private static void eventually(Runnable check) {
        long end = System.currentTimeMillis() + 5000;
        while (true) {
            try { check.run(); return; }
            catch (RuntimeException | AssertionError e) { if (System.currentTimeMillis() > end) throw e; android.os.SystemClock.sleep(200); }
        }
    }

    @Test public void movingAGoalToTheTopMakesItTheTopPriority() {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            onView(Nav.tab(R.id.nav_goals)).perform(click());
            onView(allOf(withText("Laptop"), hasSibling(withText("TOP PRIORITY")))).check(matches(isDisplayed()));
            onView(allOf(isClickable(), hasDescendant(withText("Bike")))).perform(accessibilityAction("Move to top"));
            eventually(() -> assertEquals("Bike", repository.dao.getGoals().get(0).name));
            assertEquals(1, repository.dao.getGoal(bike).priority);
            eventually(() -> onView(allOf(withText("Bike"), hasSibling(withText("TOP PRIORITY")))).check(matches(isDisplayed())));
        }
    }
}
