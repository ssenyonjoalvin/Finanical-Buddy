package com.example.financebuddy.data;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.example.financebuddy.data.entity.*;
import java.time.LocalDate;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Stage 3.6 (D21): payments made against a plan count towards the budget made from it. In-memory database only. */
@RunWith(AndroidJUnit4.class)
public class BudgetLinkRepositoryTest {
    private FinanceDatabase db;
    private ScenarioRepository plans;
    private ScenarioPlan plan;
    private ScenarioItem taxi;

    @Before public void open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FinanceDatabase.class).allowMainThreadQueries().build();
        plans = new ScenarioRepository(db);
        plan = new ScenarioPlan(); plan.name = "Work"; plan.startDate = LocalDate.now().withDayOfMonth(1).toString(); plan.weekdays = 127; plans.savePlan(plan);
        taxi = new ScenarioItem(); taxi.scenarioId = plan.id; taxi.name = "Taxi"; taxi.category = "Transport";
        taxi.bestMinor = 10_000; taxi.realisticMinor = 10_000; taxi.worstMinor = 10_000; plans.saveItem(taxi);
    }
    @After public void close() { db.close(); }

    private long pay(String date, String reference) {
        plans.recordActual(taxi.id, "REALISTIC", 10_000, 12_000, date, "", reference, plans.dao.latestRevision(plan.id));
        return db.dao().getTransactionByReference(reference).id;
    }

    @Test public void budgetCountsEarlierAndLaterPlanPayments() {
        String today = LocalDate.now().toString();
        long before = pay(today, "r1");
        assertNull(db.dao().getTransaction(before).budgetId);                         // no budget yet
        String from = LocalDate.now().withDayOfMonth(1).toString(), to = LocalDate.now().withDayOfMonth(LocalDate.now().lengthOfMonth()).toString();
        plans.createBudget(plan.id, "REALISTIC", from, to, 10_000_000, plans.dao.latestRevision(plan.id));
        Budget budget = db.dao().getBudgets().get(0);
        BudgetCategory transport = null;
        for (BudgetCategory c : db.dao().getCategories()) if (c.budgetId == budget.id) transport = c;
        LedgerTransaction earlier = db.dao().getTransaction(before);
        assertEquals(Long.valueOf(budget.id), earlier.budgetId);                       // joined when the budget was made
        assertEquals(Long.valueOf(transport.id), earlier.categoryId);
        assertEquals("Transport", earlier.categoryNameSnapshot);
        LedgerTransaction later = db.dao().getTransaction(pay(today, "r2"));
        assertEquals(Long.valueOf(transport.id), later.categoryId);                    // tagged when recorded
        assertTrue(db.dao().getAuditFor(LedgerWriter.EXPENSES, before).stream().anyMatch(e -> "UPDATE".equals(e.action)));
    }
}
