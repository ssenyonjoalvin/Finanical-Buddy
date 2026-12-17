package com.example.financebuddy.ui.planner;

import com.example.financebuddy.data.entity.LedgerTransaction;
import com.example.financebuddy.data.entity.ScenarioItem;
import java.time.LocalDate;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class QuickPlanTest {
    @Test public void rowsBecomeItemsWithDefaults() {
        List<QuickPlan.Row> rows = Arrays.asList(
                new QuickPlan.Row("Transport", "Boda to work", "5000", "7,000", "10000", "DAILY"),
                new QuickPlan.Row(),                                              // blank: dropped
                new QuickPlan.Row("Food", "", "", "8000", "", "WEEKLY"));
        List<ScenarioItem> items = QuickPlan.items(rows, "UGX");
        assertEquals(2, items.size());
        assertEquals(7000, items.get(0).realisticMinor);
        assertEquals("Food", items.get(1).name);                                // name borrows the category
        assertEquals(8000, items.get(1).bestMinor);                             // best and worst default to realistic
        assertEquals(8000, items.get(1).worstMinor);
        assertEquals("WEEKLY", items.get(1).frequency);
        assertEquals(1250, QuickPlan.items(Collections.singletonList(new QuickPlan.Row("Coffee", "", "", "12.50", "", "DAILY")), "USD").get(0).realisticMinor);
    }

    @Test public void badRowsNameTheRow() {
        assertError("Row 2: enter the realistic amount", new QuickPlan.Row("A", "a", "", "1", "", "DAILY"), new QuickPlan.Row("B", "", "", "", "", "DAILY"));
        assertError("Row 1: use best ≤ realistic ≤ worst", new QuickPlan.Row("A", "", "9", "5", "", "DAILY"));
        assertError("Row 1: check the amount \"abc\"", new QuickPlan.Row("A", "", "", "abc", "", "DAILY"));
        assertError("Row 1: check the amount \"1.5\"", new QuickPlan.Row("A", "", "", "1.5", "", "DAILY"));   // UGX has no cents
    }
    private static void assertError(String message, QuickPlan.Row... rows) {
        try { QuickPlan.items(Arrays.asList(rows), "UGX"); fail(); }
        catch (IllegalArgumentException e) { assertEquals(message, e.getMessage()); }
    }

    private static LedgerTransaction tx(String description, String category, long amount, String date) {
        LedgerTransaction t = new LedgerTransaction(); t.description = description; t.categoryNameSnapshot = category;
        t.amountMinor = amount; t.date = date; t.currency = "UGX"; return t;
    }

    @Test public void historyGroupsByDescriptionOverThirtyDays() {
        LocalDate today = LocalDate.of(2026, 12, 17);
        List<LedgerTransaction> all = new ArrayList<>();
        for (int d = 0; d < 12; d++) all.add(tx(d % 2 == 0 ? "Boda" : " boda ", "Transport", 3000 + d * 100, today.minusDays(d).toString()));
        all.add(tx("Rent", "Housing", 300000, "2026-12-01"));
        all.add(tx("Lunch", "Food", 5000, "2026-11-18"));                        // day 30: included
        all.add(tx("Lunch", "Food", 9000, "2026-11-17"));                        // day 31: too old
        LedgerTransaction voided = tx("Rent", "Housing", 1, "2026-12-02"); voided.status = "VOID"; all.add(voided);
        LedgerTransaction usd = tx("Rent", "Housing", 1, "2026-12-02"); usd.currency = "USD"; all.add(usd);
        List<QuickPlan.Suggestion> s = QuickPlan.fromHistory(all, "UGX", today, 10);
        assertEquals(3, s.size());
        assertEquals("Rent", s.get(0).name); assertEquals("MONTHLY", s.get(0).frequency); assertEquals(1, s.get(0).count);
        QuickPlan.Suggestion boda = s.get(1);
        assertEquals(12, boda.count); assertEquals("DAILY", boda.frequency); assertEquals("Transport", boda.category);
        assertEquals(3000, boda.best); assertEquals(4100, boda.worst); assertEquals(3550, boda.realistic);
        assertEquals("Lunch", s.get(2).name); assertEquals(5000, s.get(2).realistic);
        assertEquals("3550", boda.row("UGX").realistic);
        assertEquals(1, QuickPlan.fromHistory(all, "UGX", today, 1).size());
    }
}
