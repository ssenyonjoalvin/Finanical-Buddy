package com.example.financebuddy.ui.planner;

import com.example.financebuddy.data.entity.ScenarioItem;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class QuickPlanTest {
    @Test public void rowsBecomeItemsWithDefaults() {
        List<QuickPlan.Row> rows = Arrays.asList(
                new QuickPlan.Row("Transport", "Boda to work", "7,000", "DAILY"),
                new QuickPlan.Row(),                                              // blank: dropped
                new QuickPlan.Row("Food", "", "8000", "WEEKLY"));
        List<ScenarioItem> items = QuickPlan.items(rows, "UGX");
        assertEquals(2, items.size());
        assertEquals(7000, items.get(0).realisticMinor);
        assertEquals("Food", items.get(1).name);                                // name borrows the category
        assertEquals(8000, items.get(1).bestMinor);                             // all three cases get the one amount
        assertEquals(8000, items.get(1).worstMinor);
        assertEquals("WEEKLY", items.get(1).frequency);
        assertEquals(1250, QuickPlan.items(Collections.singletonList(new QuickPlan.Row("Coffee", "", "12.50", "DAILY")), "USD").get(0).realisticMinor);
    }

    @Test public void badRowsNameTheItem() {
        assertError("Item 2: enter the amount", new QuickPlan.Row("A", "a", "1", "DAILY"), new QuickPlan.Row("B", "", "", "DAILY"));
        assertError("Item 1: check the amount \"abc\"", new QuickPlan.Row("A", "", "abc", "DAILY"));
        assertError("Item 1: check the amount \"1.5\"", new QuickPlan.Row("A", "", "1.5", "DAILY"));   // UGX has no cents
    }
    private static void assertError(String message, QuickPlan.Row... rows) {
        try { QuickPlan.items(Arrays.asList(rows), "UGX"); fail(); }
        catch (IllegalArgumentException e) { assertEquals(message, e.getMessage()); }
    }

    @Test public void amountsAreGroupedWhileTyping() {
        assertEquals("100,000", QuickPlan.grouped("100000"));
        assertEquals("1,000,000", QuickPlan.grouped("1,00,0000"));   // commas left over from an edit
        assertEquals("999", QuickPlan.grouped("999")); assertEquals("", QuickPlan.grouped(""));
        assertEquals("1,234.56", QuickPlan.grouped("1234.56")); assertEquals("1,234.", QuickPlan.grouped("1234."));
        assertEquals("1.2.3", QuickPlan.grouped("1.2.3"));
    }
}
