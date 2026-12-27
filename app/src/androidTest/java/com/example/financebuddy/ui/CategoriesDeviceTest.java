package com.example.financebuddy.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeFalse;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.entity.Category;
import com.example.financebuddy.platform.AppSecurity;
import org.junit.*;
import org.junit.runner.RunWith;

/** Settings › Categories: add, rename, archive and restore. In-memory database only. */
@RunWith(AndroidJUnit4.class)
public class CategoriesDeviceTest {
    private FinanceRepository repository;

    @Before public void open() {
        android.content.Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        repository = FinanceRepository.useInMemoryDatabaseForTesting(context);
        assumeFalse("Device credential prompts need manual testing", AppSecurity.isEnabled(context));
    }
    private static void eventually(Runnable check) {
        long end = System.currentTimeMillis() + 5000;
        while (true) try { check.run(); return; } catch (RuntimeException | AssertionError e) { if (System.currentTimeMillis() > end) throw e; android.os.SystemClock.sleep(200); }
    }
    private Category named(String key) { Category c = repository.dao.getGlobalCategoryByKey(key); assertNotNull(key, c); return c; }

    @Test public void addRenameArchiveRestore() {
        try (ActivityScenario<MainActivity> ignored = ActivityScenario.launch(MainActivity.class)) {
            Nav.settings();
            onView(withText("Categories")).perform(scrollTo(), click());
            onView(withText("Transport")).perform(scrollTo()).check(matches(isDisplayed()));   // a starter
            onView(withText("+ Category")).perform(scrollTo(), click());
            onView(isAssignableFrom(android.widget.EditText.class)).perform(replaceText("Boda"));
            onView(withText("Save")).perform(click());
            eventually(() -> onView(withText("Boda")).perform(scrollTo()).check(matches(isDisplayed())));
            onView(withText("Boda")).perform(click());
            onView(withText("Rename")).perform(click());
            onView(isAssignableFrom(android.widget.EditText.class)).perform(replaceText("Boda rides"));
            onView(withText("Save")).perform(click());
            eventually(() -> onView(withText("Boda rides")).perform(scrollTo(), click()));
            onView(withText("Archive")).perform(click());
            eventually(() -> assertEquals(Category.ARCHIVED, named("boda rides").status));
            eventually(() -> onView(withText("Archived")).perform(scrollTo()).check(matches(isDisplayed())));
            onView(withText("Boda rides")).perform(scrollTo(), click());
            onView(withText("Restore")).perform(click());
            eventually(() -> assertEquals(Category.ACTIVE, named("boda rides").status));
        }
    }
}
