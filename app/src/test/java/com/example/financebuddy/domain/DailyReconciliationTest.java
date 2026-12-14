package com.example.financebuddy.domain;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class DailyReconciliationTest {
    private DailyReconciliation.Entry entry(long plan, long actual, String status) {
        DailyReconciliation.Entry e = new DailyReconciliation.Entry(); e.planned = plan; e.actual = actual; e.status = status; return e;
    }
    @Test public void pendingIsAnObligationAndNeverSavings() {
        DailyReconciliation.Summary s = DailyReconciliation.summarize(Arrays.asList(entry(14000, 0, "PENDING")));
        assertEquals(14000, s.planned); assertEquals(14000, s.pending); assertEquals(0, s.savings); assertEquals(0, s.variance); assertEquals(0, s.completion());
    }
    @Test public void mixedWorkingDaySeparatesGenuineSavingsFromSkippedAndCancelledCosts() {
        DailyReconciliation.Summary s = DailyReconciliation.summarize(Arrays.asList(
                entry(2000, 2000, "PAID_AS_PLANNED"), entry(2000, 1000, "PAID_LESS"), entry(1000, 0, "SKIPPED"),
                entry(4000, 5000, "PAID_MORE"), entry(2000, 0, "FREE_OR_AVOIDED"), entry(3000, 0, "PENDING"), entry(500, 0, "CANCELLED")));
        assertEquals(14500, s.planned); assertEquals(8000, s.actual); assertEquals(3000, s.pending);
        assertEquals(3000, s.savings); assertEquals(1000, s.overspending); assertEquals(3500, s.variance);
        assertEquals(6, s.resolved); assertEquals(85, s.completion());
    }
    @Test public void unplannedSpendingContributesToActualAndNegativeVariance() {
        DailyReconciliation.Entry extra = entry(0, 1500, "PAID_MORE"); extra.unplanned = true;
        DailyReconciliation.Summary s = DailyReconciliation.summarize(Arrays.asList(entry(2000, 2000, "PAID_AS_PLANNED"), extra));
        assertEquals(3500, s.actual); assertEquals(1500, s.unplanned); assertEquals(-1500, s.variance); assertEquals(1500, s.overspending);
    }
    @Test public void skippedAndCancelledVarianceIsNotReportedAsGenuineSavings() {
        DailyReconciliation.Summary s = DailyReconciliation.summarize(Arrays.asList(entry(4000, 0, "SKIPPED"), entry(2000, 0, "CANCELLED")));
        assertEquals(6000, s.variance); assertEquals(0, s.savings); assertEquals(100, s.completion());
    }
    @Test public void otherZeroOutcomeDoesNotInventSavings() {
        DailyReconciliation.validate(2000, 0, "OTHER", "Deferred", "Service was postponed");
        DailyReconciliation.Summary s = DailyReconciliation.summarize(Arrays.asList(entry(2000, 0, "OTHER")));
        assertEquals(2000, s.variance); assertEquals(0, s.savings);
    }
    @Test public void emptyDayIsCompleteWithNoSpending() { assertEquals(100, DailyReconciliation.summarize(Collections.emptyList()).completion()); }
    @Test public void averageRoundsToMinorUnits() { assertEquals(334, DailyReconciliation.average(1001, 3)); }
    @Test(expected = IllegalArgumentException.class) public void paidAsPlannedRequiresExactAmount() { DailyReconciliation.validate(2000, 1999, "PAID_AS_PLANNED", "", ""); }
    @Test(expected = IllegalArgumentException.class) public void paidLessRequiresLessThanPlan() { DailyReconciliation.validate(2000, 2000, "PAID_LESS", "", ""); }
    @Test(expected = IllegalArgumentException.class) public void paidMoreRequiresMoreThanPlan() { DailyReconciliation.validate(2000, 2000, "PAID_MORE", "", ""); }
    @Test(expected = IllegalArgumentException.class) public void zeroPaidLessMustUseFreeOutcome() { DailyReconciliation.validate(2000, 0, "PAID_LESS", "", ""); }
    @Test(expected = IllegalArgumentException.class) public void pendingCannotContainActualSpending() { DailyReconciliation.validate(2000, 1, "PENDING", "", ""); }
    @Test(expected = IllegalArgumentException.class) public void skippedCannotContainActualSpending() { DailyReconciliation.validate(2000, 1, "SKIPPED", "", ""); }
    @Test(expected = IllegalArgumentException.class) public void otherRequiresExplanation() { DailyReconciliation.validate(2000, 1000, "OTHER", "Changed plan", ""); }
    @Test(expected = IllegalArgumentException.class) public void unknownStatusIsRejected() { DailyReconciliation.validate(2000, 0, "UNKNOWN", "", ""); }
    @Test(expected = ArithmeticException.class) public void overflowingTotalsAreRejected() { DailyReconciliation.summarize(Arrays.asList(entry(Long.MAX_VALUE, 0, "PENDING"), entry(1, 0, "PENDING"))); }
}
