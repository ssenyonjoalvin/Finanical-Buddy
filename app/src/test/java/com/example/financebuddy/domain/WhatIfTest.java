package com.example.financebuddy.domain;

import com.example.financebuddy.domain.FinanceMath.DateRange;
import org.junit.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.Assert.*;

/** Stage 3.3 (R1.4): spec §5 and acceptance criteria 3–5. */
public class WhatIfTest {
    private static final int MON_FRI = 31, MON_THU = 15;
    private static LocalDate d(String s) { return LocalDate.parse(s); }
    private static DateRange month(String day) { return Windows.calendarMonth(d(day)); }
    private static WhatIf.Item daily(String key, String name, String category, long amount) {
        return new WhatIf.Item(key, name, category, "DAILY", 1, amount, amount, amount);
    }
    private static WhatIf.Plan plan(List<WhatIf.Item> items, List<ScenarioEngine.IncomeLine> incomes) {
        return new WhatIf.Plan("UGX", d("2027-01-01"), MON_FRI, 0, Collections.emptyList(), items, incomes, Collections.emptyList(), Collections.emptyList());
    }
    private static WhatIf.Plan workingDay() {
        return plan(Arrays.asList(daily("transport", "Transport", "Transport", 10_000), daily("lunch", "Lunch", "Food", 8_000),
                new WhatIf.Item("other", "Other", "Other", "MONTHLY", 1, 330_000, 330_000, 330_000)),
                Collections.singletonList(new ScenarioEngine.IncomeLine("salary", "Salary", "MONTHLY", 25, 700_000, 800_000, 900_000)));
    }
    private static ScenarioEngine.Comparison compare(WhatIf.Plan base, List<WhatIf.Delta> deltas, DateRange window) {
        return ScenarioEngine.compare(WhatIf.project(base, window), WhatIf.project(WhatIf.apply(base, deltas).plan, window));
    }

    /** Criterion 3: the base is deep-equal before and after any what-if. */
    @Test public void baseIsNeverChanged() {
        WhatIf.Plan base = workingDay();
        String before = base.toString();
        WhatIf.Result r = WhatIf.apply(base, Arrays.asList(WhatIf.Delta.setItemAmount("lunch", "ALL", 5_000), WhatIf.Delta.removeItem("transport"),
                WhatIf.Delta.scaleCategory("Other", 5000), WhatIf.Delta.setIncome("salary", 0, 1, 2), WhatIf.Delta.changePlanDays(MON_THU, 0),
                WhatIf.Delta.oneOff("Phone", d("2027-01-10"), 500_000, 0), WhatIf.Delta.addLoan("SACCO", "FLAT", 600_000, 300, 6, "MONTHLY", d("2027-02-28"), 0, 0, true)));
        assertEquals(before, base.toString());
        assertNotEquals(before, r.plan.toString());
        try { base.items.add(null); fail("immutable"); } catch (UnsupportedOperationException expected) { }
    }

    /** Criterion 4: Lunch 8,000 → 5,000 over a 22-day month is −66,000 overall and for Food. */
    @Test public void lunchChangeOverA22DayMonth() {
        ScenarioEngine.Comparison c = compare(workingDay(), Collections.singletonList(WhatIf.Delta.setItemAmount("lunch", "REALISTIC", 5_000)), month("2027-06-15"));
        assertEquals(22, c.base.applicableDays);
        assertEquals(-66_000, c.delta[1]);
        assertEquals(-66_000, c.categoryDelta.get("Food")[1]);
        assertEquals(0, c.delta[0]);                                       // only the realistic case changed
        assertEquals(66_000, c.netDelta[1]);
    }

    /** Spec §5.3 example: transport 10,000 → 14,000, January 2027 (21 days): +84,000 spending, −84,000 income left. */
    @Test public void transportIncreaseExample() {
        ScenarioEngine.Comparison c = compare(workingDay(), Collections.singletonList(WhatIf.Delta.setItemAmount("transport", "ALL", 14_000)), month("2027-01-15"));
        assertEquals(84_000, c.categoryDelta.get("Transport")[1]);
        assertEquals(-84_000, c.netDelta[1]);
        assertEquals(0, c.incomeDelta[1]);
    }

    /** Criterion 5: a one-off of 250,000 changes only its month. */
    @Test public void oneOffChangesOnlyItsMonth() {
        List<WhatIf.Delta> buy = Collections.singletonList(WhatIf.Delta.oneOff("Fridge", d("2027-03-14"), 250_000, 0));
        assertEquals(0, compare(workingDay(), buy, month("2027-02-15")).delta[1]);
        assertEquals(250_000, compare(workingDay(), buy, month("2027-03-15")).delta[1]);
        assertEquals(250_000, compare(workingDay(), buy, month("2027-03-15")).categoryDelta.get("One-off · Fridge")[1]);
        assertEquals(0, compare(workingDay(), buy, month("2027-04-15")).delta[1]);
    }

    @Test public void rentAddsTheSameInEveryMonth() {
        List<WhatIf.Delta> rent = Collections.singletonList(WhatIf.Delta.addItem("rent", "Rent", "Housing", "MONTHLY", 200_000, 200_000, 200_000));
        for (int m = 1; m <= 12; m++) assertEquals(200_000, compare(workingDay(), rent, Windows.calendarMonth(LocalDate.of(2027, m, 10))).delta[1]);
    }

    @Test public void laterChangeWinsAndOrderMatters() {
        WhatIf.Plan base = workingDay();
        assertEquals(6_000, WhatIf.apply(base, Arrays.asList(WhatIf.Delta.setItemAmount("lunch", "ALL", 5_000), WhatIf.Delta.setItemAmount("lunch", "ALL", 6_000))).plan.items.get(1).realistic);
        long setThenScale = WhatIf.apply(base, Arrays.asList(WhatIf.Delta.setItemAmount("lunch", "ALL", 5_000), WhatIf.Delta.scaleItem("lunch", 8000))).plan.items.get(1).realistic;
        long scaleThenSet = WhatIf.apply(base, Arrays.asList(WhatIf.Delta.scaleItem("lunch", 8000), WhatIf.Delta.setItemAmount("lunch", "ALL", 5_000))).plan.items.get(1).realistic;
        assertEquals(4_000, setThenScale); assertEquals(5_000, scaleThenSet);
    }

    @Test public void changeToARemovedItemNoLongerApplies() {
        WhatIf.Result r = WhatIf.apply(workingDay(), Arrays.asList(WhatIf.Delta.removeItem("lunch"), WhatIf.Delta.setItemAmount("lunch", "ALL", 1),
                WhatIf.Delta.scaleCategory("Food", 5000), WhatIf.Delta.setIncome("gone", 1, 1, 1)));
        assertEquals(3, r.notApplied.size());
        assertEquals(2, r.plan.items.size());
    }

    @Test public void scalingRoundsHalfUpIncluding0And100Percent() {
        WhatIf.Plan base = plan(Arrays.asList(daily("a", "A", "Food", 8_000), daily("b", "B", "Food", 1)), Collections.emptyList());
        WhatIf.Plan eighty = WhatIf.apply(base, Collections.singletonList(WhatIf.Delta.scaleCategory("Food", 8000))).plan;
        assertEquals(6_400, eighty.items.get(0).realistic);
        assertEquals(1, eighty.items.get(1).realistic);                     // 0.8 → 1 (half-up)
        assertEquals(1, WhatIf.apply(base, Collections.singletonList(WhatIf.Delta.scaleItem("b", 5000))).plan.items.get(1).realistic);   // 0.5 → 1
        assertEquals(0, WhatIf.apply(base, Collections.singletonList(WhatIf.Delta.scaleCategory("Food", 0))).plan.items.get(0).realistic);
        assertEquals(base.toString(), WhatIf.apply(base, Collections.singletonList(WhatIf.Delta.scaleCategory("Food", 10_000))).plan.toString());
    }

    @Test public void incomeChangesAndNewIncomeKeepTheirInvariant() {
        ScenarioEngine.Comparison raise = compare(workingDay(), Collections.singletonList(WhatIf.Delta.setIncome("salary", 800_000, 900_000, 1_000_000)), month("2027-01-15"));
        assertArrayEquals(new long[]{100_000, 100_000, 100_000}, raise.incomeDelta);
        ScenarioEngine.Comparison side = compare(workingDay(), Collections.singletonList(WhatIf.Delta.addIncome("side", "Side business", "WEEKLY", 1, 0, 50_000, 80_000)), month("2027-01-15"));
        assertEquals(5 * 50_000, side.incomeDelta[1]);                     // Fridays 1, 8, 15, 22, 29
        assertEquals(0, side.incomeDelta[2]);                              // casual income can be 0 in the worst case
        try { WhatIf.apply(workingDay(), Collections.singletonList(WhatIf.Delta.setIncome("salary", 9, 8, 10))); fail(); } catch (IllegalArgumentException expected) { }
    }

    @Test public void newLoanAddsItsInstallmentsOnTheirDueMonths() {
        List<WhatIf.Delta> loan = Collections.singletonList(WhatIf.Delta.addLoan("SACCO", "FLAT", 600_000, 300, 6, "MONTHLY", d("2027-02-28"), 0, 0, true));
        assertEquals(0, compare(workingDay(), loan, month("2027-01-15")).delta[1]);   // the money received is not spending
        assertEquals(118_000, compare(workingDay(), loan, month("2027-02-15")).delta[1]);   // 100,000 + 3 % of 600,000
        assertEquals(0, compare(workingDay(), loan, month("2027-08-15")).delta[1]);
    }

    @Test public void workingFourDaysInsteadOfFive() {
        ScenarioEngine.Comparison c = compare(workingDay(), Collections.singletonList(WhatIf.Delta.changePlanDays(MON_THU, 0)), month("2027-01-15"));
        assertEquals(16, c.other.applicableDays);                         // January 2027 has 5 Fridays: 1, 8, 15, 22, 29
        assertEquals(-5 * 18_000, c.delta[1]);
    }
}
