package com.example.financebuddy.domain;

import com.example.financebuddy.domain.DebtPlanner.Debt;
import com.example.financebuddy.domain.DebtPlanner.Result;
import com.example.financebuddy.domain.DebtPlanner.Strategy;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class DebtPlannerTest {
    private static Debt debt(long id, String name, long balance, int bp, long min) { return new Debt(id, name, balance, bp, min, null); }

    @Test public void reducingBalanceInterestWorkedByHand() {
        // 12,000 at 12% a year, 6,000 a month: interest 120, then 61 (61.2), then 2 (1.81 half-up)
        Result r = DebtPlanner.plan(Collections.singletonList(debt(1, "Phone", 12_000, 1200, 6_000)), Strategy.AVALANCHE, 0);
        assertTrue(r.finished);
        assertEquals(3, r.months);
        assertEquals(183, r.interest);
        assertEquals(12_183, r.paid);
        assertEquals(Arrays.asList(6_120L, 181L, 0L), r.balances);
    }

    @Test public void aClearedDebtsMinimumRollsOverToTheNext() {
        // 10,000 a month in total. A clears in month 2; B then gets the whole 10,000 and clears in month 11.
        Result r = DebtPlanner.plan(Arrays.asList(debt(1, "A", 10_000, 0, 5_000), debt(2, "B", 100_000, 0, 5_000)), Strategy.SNOWBALL, 0);
        assertEquals(10_000, r.monthlyBudget);
        assertEquals(11, r.months);
        assertEquals("A", r.payoffs.get(0).name); assertEquals(2, r.payoffs.get(0).month);
        assertEquals(11, r.payoffs.get(1).month);
        assertEquals(110_000, r.paid);
    }

    @Test public void extraPaymentSavesMonthsAndInterest() {
        Debt loan = debt(1, "Loan", 1_000_000, 2400, 50_000);
        Result base = DebtPlanner.plan(Collections.singletonList(loan), Strategy.AVALANCHE, 0);
        Result extra = DebtPlanner.plan(Collections.singletonList(loan), Strategy.AVALANCHE, 50_000);
        assertTrue(base.finished && extra.finished);
        assertTrue(extra.months < base.months);
        assertTrue(extra.interest < base.interest);
        assertEquals(base.paid - base.interest, extra.paid - extra.interest);   // the principal is the same either way
    }

    @Test public void snowballAndAvalancheChooseDifferentTargets() {
        java.util.List<Debt> debts = Arrays.asList(debt(1, "Card", 50_000, 3000, 2_000), debt(2, "Friend", 20_000, 1000, 2_000));
        Result snowball = DebtPlanner.plan(debts, Strategy.SNOWBALL, 10_000);
        Result avalanche = DebtPlanner.plan(debts, Strategy.AVALANCHE, 10_000);
        assertEquals("Friend", snowball.payoffs.get(0).name);     // smallest balance first
        assertEquals("Card", avalanche.payoffs.get(0).name);      // highest rate first
        assertTrue(avalanche.interest < snowball.interest);
    }

    @Test public void aMinimumThatOnlyCoversInterestIsFlaggedAndNeverFinishes() {
        Result r = DebtPlanner.plan(Collections.singletonList(debt(1, "Lender", 100_000, 2400, 2_000)), Strategy.SNOWBALL, 0);
        assertEquals(Collections.singletonList("Lender"), r.notCovered);
        assertFalse(r.finished);
        assertEquals(DebtPlanner.MAX_MONTHS, r.months);
    }

    @Test public void aLoanWithFixedTermsFollowsItsSchedule() {
        Debt loan = new Debt(1, "Boda loan", 20_000, 0, 0, Arrays.asList(new long[]{10_000, 500}, new long[]{10_000, 300}));
        Result r = DebtPlanner.plan(Collections.singletonList(loan), Strategy.SNOWBALL, 0);
        assertEquals(2, r.months);
        assertEquals(800, r.interest);
        assertEquals(10_500, r.monthlyBudget);
    }

    @Test public void nothingOwedIsAlreadyFinished() {
        Result r = DebtPlanner.plan(Collections.singletonList(debt(1, "Paid", 0, 1000, 1_000)), Strategy.SNOWBALL, 0);
        assertTrue(r.finished); assertEquals(0, r.months); assertTrue(r.payoffs.isEmpty());
    }
}
