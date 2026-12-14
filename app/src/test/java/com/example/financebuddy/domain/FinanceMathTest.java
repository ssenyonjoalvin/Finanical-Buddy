package com.example.financebuddy.domain;

import org.junit.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import static org.junit.Assert.*;

public class FinanceMathTest {
    @Test public void moneyUsesCurrencyPrecision() {
        assertEquals(12345, FinanceMath.parseMoney("123.45", "USD"));
        assertEquals(123, FinanceMath.parseMoney("123", "UGX"));
        assertEquals(1234, FinanceMath.parseMoney("1.234", "KWD"));
        assertThrows(ArithmeticException.class, () -> FinanceMath.parseMoney("1.001", "USD"));
    }
    @Test public void availableDoesNotHideOverspending() {
        assertEquals(450, FinanceMath.available(1000, 300, 200, 50));
        assertEquals(-100, FinanceMath.available(100, 200, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> FinanceMath.available(100, -1, 0, 0));
    }
    @Test public void percentageAllocationRoundsExplicitlyAndDetectsOverAllocation() {
        assertEquals(34, FinanceMath.allocatePercent(101, new BigDecimal("33.333")));
        assertTrue(FinanceMath.allocationsFit(100, 20, 80));
        assertFalse(FinanceMath.allocationsFit(100, 60, 60));
        assertThrows(ArithmeticException.class, () -> FinanceMath.allocationsFit(Long.MAX_VALUE, Long.MAX_VALUE, 1));
    }
    @Test public void progressIsUncappedAndZeroTargetIsDefined() {
        assertEquals(new BigDecimal("125.00"), FinanceMath.progress(125, 100));
        assertEquals(BigDecimal.ZERO, FinanceMath.progress(1, 0));
    }
    @Test public void repaymentRejectsOverpaymentAndAllowsFinalPayment() {
        assertEquals(0, FinanceMath.repay(100, 100));
        assertEquals(75, FinanceMath.repay(100, 25));
        assertThrows(IllegalArgumentException.class, () -> FinanceMath.repay(100, 101));
        assertThrows(IllegalArgumentException.class, () -> FinanceMath.repay(100, 0));
    }
    @Test public void debtEstimateSupportsInterestFreeAndNonAmortizingDebts() {
        assertEquals(4, FinanceMath.debtFreeMonths(1000, 300, BigDecimal.ZERO).getAsInt());
        assertEquals(0, FinanceMath.debtFreeMonths(0, 0, BigDecimal.ZERO).getAsInt());
        assertFalse(FinanceMath.debtFreeMonths(10000, 100, new BigDecimal("24")).isPresent());
        assertEquals(11, FinanceMath.debtFreeMonths(10000, 1000, new BigDecimal("12")).getAsInt());
    }
    @Test public void savingsEstimatesAndWithdrawalsRespectBalances() {
        LocalDate now = LocalDate.of(2026, 1, 31);
        assertEquals(LocalDate.of(2026, 4, 30), FinanceMath.savingsCompletion(100, 1000, 300, now).get());
        assertFalse(FinanceMath.savingsCompletion(0, 100, 0, now).isPresent());
        assertEquals(150, FinanceMath.contribute(100, 50));
        assertEquals(60, FinanceMath.withdraw(100, 40));
        assertThrows(IllegalArgumentException.class, () -> FinanceMath.withdraw(100, 101));
        assertThrows(ArithmeticException.class, () -> FinanceMath.contribute(Long.MAX_VALUE, 1));
    }
    @Test public void dateRangesRespectLeapYearsAndYearBoundaries() {
        FinanceMath.DateRange feb = FinanceMath.month(LocalDate.of(2024, 2, 15));
        assertEquals(LocalDate.of(2024, 2, 29), feb.end);
        assertTrue(feb.contains(LocalDate.of(2024, 2, 1)));
        assertFalse(feb.contains(LocalDate.of(2024, 3, 1)));
        assertEquals(LocalDate.of(2025, 12, 29), FinanceMath.week(LocalDate.of(2026, 1, 1)).start);
    }
    @Test public void projectionAndInsightsUseRecordedData() {
        assertEquals(690, FinanceMath.projectedMonthEndBalance(1000, 100, LocalDate.of(2026, 1, 10)));
        assertTrue(FinanceMath.categoryInsight("Transport", 85, 100, 10).contains("85%"));
        assertEquals("", FinanceMath.categoryInsight("Transport", 20, 100, 10));
    }
    /** D11: rent recorded on the 1st is counted once, not multiplied by the month's pace. */
    @Test public void monthEndForecastCountsScheduledBillsOnce() {
        LocalDate fourteenthNovember = LocalDate.of(2026, 11, 14);
        // Old behaviour: everything extrapolated → (1,000,000 + 140,000) × 30 / 14 = 2,442,857 → −442,857.
        assertEquals(-442857, FinanceMath.projectedMonthEndBalance(2_000_000, 1_140_000, fourteenthNovember));
        // Rent is scheduled; only the 140,000 of day-to-day spending is extrapolated (300,000).
        assertEquals(700_000, FinanceMath.projectedMonthEndBalance(2_000_000, 1_000_000, 140_000, 0, fourteenthNovember));
        // A bill still due later this month is included once.
        assertEquals(650_000, FinanceMath.projectedMonthEndBalance(2_000_000, 1_000_000, 140_000, 50_000, fourteenthNovember));
    }
}
