package com.example.financebuddy.data;

import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.ForecastVsActual;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class BudgetLinksTest {
    private static Budget budget(long id, Long plan, String status, String from, String to) {
        Budget b = new Budget(); b.id = id; b.sourceScenarioId = plan; b.status = status; b.currency = "UGX"; b.startDate = from; b.endDate = to; return b;
    }
    private static BudgetCategory category(long id, long budgetId, String name) { BudgetCategory c = new BudgetCategory(); c.id = id; c.budgetId = budgetId; c.name = name; return c; }

    @Test public void picksTheNewestActiveBudgetFromThePlanCoveringTheDate() {
        List<Budget> budgets = Arrays.asList(budget(1, 5L, "ACTIVE", "2027-01-01", "2027-01-31"), budget(2, 5L, "ACTIVE", "2027-01-01", "2027-03-31"),
                budget(3, 5L, "ARCHIVED", "2027-01-01", "2027-12-31"), budget(4, 6L, "ACTIVE", "2027-01-01", "2027-12-31"), budget(5, null, "ACTIVE", "2027-01-01", "2027-12-31"));
        List<BudgetCategory> categories = Arrays.asList(category(10, 2, "Transport"), category(11, 1, "Transport"));
        assertArrayEquals(new long[]{2, 10}, BudgetLinks.pick(budgets, categories, 5, "UGX", "2027-01-15", " transport"));
        assertArrayEquals(new long[]{2, 0}, BudgetLinks.pick(budgets, categories, 5, "UGX", "2027-02-15", "Gifts"));   // budget, no such category
        assertNull(BudgetLinks.pick(budgets, categories, 5, "UGX", "2027-04-01", "Transport"));
        assertNull(BudgetLinks.pick(budgets, categories, 5, "USD", "2027-01-15", "Transport"));
    }

    @Test public void collectsEachPlanPaymentOnceAndSkipsVoided() {
        ScenarioItem item = new ScenarioItem(); item.id = 1; item.scenarioId = 5;
        ScenarioActual a = new ScenarioActual(); a.itemId = 1; a.transactionId = 100; a.category = "Food";
        DailyScenarioSession s = new DailyScenarioSession(); s.id = 7; s.scenarioId = 5L;
        DailyScenarioItem d = new DailyScenarioItem(); d.id = 8; d.sessionId = 7; d.category = "Transport";
        ActualExpenseRecord r = new ActualExpenseRecord(); r.dailyItemId = 8; r.transactionId = 101L;
        ActualExpenseRecord linked = new ActualExpenseRecord(); linked.dailyItemId = 8; linked.transactionId = 100L;   // linked to the same payment
        Map<Long, String> payments = BudgetLinks.paymentsOf(5, Collections.singletonList(item), Collections.singletonList(a), Collections.singletonList(s),
                Collections.singletonList(d), Arrays.asList(r, linked));
        assertEquals(2, payments.size()); assertEquals("Food", payments.get(100L));
        LedgerTransaction t1 = tx(100, "POSTED"), t2 = tx(101, "VOID"), other = tx(102, "POSTED");
        List<ForecastVsActual.Actual> actuals = BudgetLinks.actuals(payments, Arrays.asList(t1, t2, other), "UGX");
        assertEquals(1, actuals.size()); assertEquals("Food", actuals.get(0).category);
        assertTrue(BudgetLinks.paymentsOf(6, Collections.singletonList(item), Collections.singletonList(a), Collections.singletonList(s),
                Collections.singletonList(d), Arrays.asList(r, linked)).isEmpty());
    }
    private static LedgerTransaction tx(long id, String status) {
        LedgerTransaction t = new LedgerTransaction(); t.id = id; t.status = status; t.currency = "UGX"; t.date = "2027-01-05"; t.amountMinor = 1_000; return t;
    }
}
