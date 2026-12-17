package com.example.financebuddy.domain;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class BudgetProposalTest {
    private static Map<String, Long> cats(Object... pairs) {
        Map<String, Long> m = new LinkedHashMap<>();
        for (int n = 0; n < pairs.length; n += 2) m.put((String) pairs[n], ((Number) pairs[n + 1]).longValue());
        return m;
    }

    @Test public void wireframeExample() {
        BudgetProposal p = BudgetProposal.of(cats("Transport", 22_000, "Food", 170_000, "food ", 6_000, "Gifts", 0), 800_000, 100_000, 0);
        assertEquals(3, p.lines.size());                                  // Transport, Food (merged), Savings reserve; zero row dropped
        assertEquals("Food", p.lines.get(1).category);
        assertEquals(176_000, p.lines.get(1).amount);
        assertEquals("22.0%", p.lines.get(1).percent);
        assertEquals("2.8%", p.lines.get(0).percent);                     // 22,000 / 800,000 = 2.75% → half-up
        assertEquals(BudgetProposal.SAVINGS, p.lines.get(2).category);
        assertEquals(502_000, p.unallocated);
        assertTrue(p.fits());
        assertEquals(Collections.singletonList("Category \"food\" merged with \"Food\""), p.warnings);
    }

    @Test public void shortIncomeDoesNotFitAndNoIncomeShowsDash() {
        BudgetProposal p = BudgetProposal.of(cats("Rent", 300_000), 250_000, 0, 10_000);
        assertFalse(p.fits());
        assertEquals(-60_000, p.unallocated);
        assertEquals("—", BudgetProposal.of(cats("Rent", 1), 0, 0, 0).lines.get(0).percent);
    }

    @Test public void reserveNameClashIsRejected() {
        try { BudgetProposal.of(cats("Savings reserve", 5), 100, 10, 0); fail(); }
        catch (IllegalArgumentException expected) { }
        try { BudgetProposal.of(cats("A", 1), 100, -1, 0); fail(); }
        catch (IllegalArgumentException expected) { }
    }
}
