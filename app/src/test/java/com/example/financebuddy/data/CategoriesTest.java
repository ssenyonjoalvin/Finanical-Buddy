package com.example.financebuddy.data;

import static org.junit.Assert.*;

import com.example.financebuddy.data.entity.*;
import java.util.*;
import org.junit.Test;

public class CategoriesTest {
    private static final long FOOD = 1, TRANSPORT = 2, RENT = 3;

    private static Budget budget(long id, String currency, String start, String end, String status) {
        Budget b = new Budget(); b.id = id; b.name = "B" + id; b.currency = currency; b.startDate = start; b.endDate = end; b.status = status; return b;
    }
    private static BudgetCategory line(long id, long budget, long global) {
        BudgetCategory c = new BudgetCategory(); c.id = id; c.budgetId = budget; c.globalCategoryId = global; return c;
    }
    private static final Budget DECEMBER = budget(1, "UGX", "2026-12-01", "2026-12-31", "ACTIVE"), SIDE = budget(2, "UGX", "2026-12-01", "2026-12-31", "ACTIVE"),
            NOVEMBER = budget(3, "UGX", "2026-11-01", "2026-11-30", "ACTIVE"), DOLLARS = budget(4, "USD", "2026-12-01", "2026-12-31", "ACTIVE"),
            ARCHIVED = budget(5, "UGX", "2026-12-01", "2026-12-31", "ARCHIVED"), COMPLETED = budget(6, "UGX", "2026-12-01", "2026-12-31", "COMPLETED");
    private static final List<Budget> ALL = Arrays.asList(DECEMBER, SIDE, NOVEMBER, DOLLARS, ARCHIVED, COMPLETED);
    private static final List<BudgetCategory> LINES = Arrays.asList(line(11, 1, FOOD), line(12, 1, TRANSPORT), line(13, 2, FOOD),
            line(14, 3, RENT), line(15, 4, TRANSPORT), line(16, 5, TRANSPORT), line(17, 6, TRANSPORT));

    @Test public void theOneBudgetThatLimitsTheCategoryIsUsed() {
        Categories.Match m = Categories.match(ALL, LINES, TRANSPORT, "UGX", "2026-12-16");
        assertFalse(m.mustAsk());
        assertEquals("dollar, archived and completed budgets are left out", 12, m.line.id);
        assertEquals(1, m.budget.id);
    }

    @Test public void twoBudgetsWithTheCategoryMeansAskingNotGuessing() {
        Categories.Match m = Categories.match(ALL, LINES, FOOD, "UGX", "2026-12-16");
        assertTrue(m.mustAsk());
        assertNull(m.budget); assertNull(m.line);
        assertEquals(Arrays.asList(DECEMBER, SIDE), m.choices);
    }

    @Test public void withoutALimitItJoinsABudgetOnlyWhenOneIsOpen() {
        Categories.Match two = Categories.match(ALL, LINES, RENT, "UGX", "2026-12-16");
        assertNull("two December budgets, neither limits rent", two.budget); assertFalse(two.mustAsk());
        Categories.Match one = Categories.match(ALL, LINES, TRANSPORT, "UGX", "2026-11-20");
        assertEquals(3, one.budget.id); assertNull(one.line);
        assertEquals("uncategorized follows the same rule", 3, Categories.match(ALL, LINES, null, "UGX", "2026-11-20").budget.id);
        assertNull(Categories.match(ALL, LINES, FOOD, "UGX", "2027-01-02").budget);
        assertNull(Categories.match(Collections.emptyList(), LINES, FOOD, "UGX", "2026-12-16").budget);
    }

    @Test public void anArchivedLimitIsNotUsedUnlessTheRecordAlreadyHasIt() {
        BudgetCategory gone = line(20, 1, RENT); gone.status = "ARCHIVED";
        List<BudgetCategory> lines = Collections.singletonList(gone);
        assertNull(Categories.line(lines, 1, RENT, null));
        assertEquals(20, Categories.line(lines, 1, RENT, 20L).id);
        assertNull(Categories.line(lines, 1, null, 20L));
    }

    @Test public void namesAreComparedIgnoringCaseAndSpacing() {
        assertEquals("food & groceries", Categories.key("  FOOD &   groceries "));
        assertEquals("", Categories.key(null));
        assertEquals("School fees", Categories.clean(" School   fees "));
    }
}
