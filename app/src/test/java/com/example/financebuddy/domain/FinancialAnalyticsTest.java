package com.example.financebuddy.domain;

import org.junit.Test;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;
import static com.example.financebuddy.domain.FinancialAnalytics.*;

public class FinancialAnalyticsTest {
    private final LocalDate first = LocalDate.of(2026, 1, 1);
    private final LocalDate last = LocalDate.of(2026, 1, 31);

    @Test public void summaryUsesInclusiveDatesAndIsolatesCurrencies() {
        Summary result = summarize(Arrays.asList(
                new Event(Type.INCOME, 1000, "USD", first),
                new Event(Type.EXPENSE, 200, "USD", last),
                new Event(Type.EXPENSE, 9999, "UGX", first),
                new Event(Type.EXPENSE, 9999, "USD", first.minusDays(1)),
                new Event(Type.SAVINGS, 100, "USD", first),
                new Event(Type.DEBT_PAYMENT, 50, "USD", first)), "USD", first, last);
        assertEquals(1000, result.income);
        assertEquals(200, result.expenses);
        assertEquals(650, result.availableCash);
    }

    @Test public void withdrawalsIncreaseCashWithoutBeingIncome() {
        Summary result = summarize(Collections.singletonList(new Event(Type.SAVINGS, -500, "UGX", first)),
                "UGX", first, last);
        assertEquals(0, result.income);
        assertEquals(-500, result.savingsTransfers);
        assertEquals(500, result.availableCash);
    }

    @Test public void zeroBaselineDoesNotInventPercentage() {
        assertFalse(compareExpenses(100, 0).percentageChange.isPresent());
        assertEquals("25.00", compareExpenses(125, 100).percentageChange.get().toPlainString());
        assertEquals(-25, compareExpenses(75, 100).deltaMinor);
        assertEquals("", spendingChangeInsight(0, 0, "UGX"));
    }

    @Test public void unusualExpenseNeedsHistoryAndUsesOverflowSafeMedian() {
        assertFalse(isUnusualExpense(1000, Arrays.asList(1L, 2L)));
        assertFalse(isUnusualExpense(300, Arrays.asList(90L, 100L, 110L)));
        assertTrue(isUnusualExpense(301, Arrays.asList(90L, 100L, 110L)));
        assertFalse(isUnusualExpense(Long.MAX_VALUE, Arrays.asList(Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE)));
    }

    @Test public void summaryRejectsArithmeticOverflow() {
        try {
            summarize(Arrays.asList(new Event(Type.INCOME, Long.MAX_VALUE, "UGX", first),
                    new Event(Type.INCOME, 1, "UGX", first)), "UGX", first, last);
            fail("Expected overflow");
        } catch (ArithmeticException expected) { }
    }
}
