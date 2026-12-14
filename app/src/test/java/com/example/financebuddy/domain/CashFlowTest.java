package com.example.financebuddy.domain;

import com.example.financebuddy.domain.FinanceMath.DateRange;
import org.junit.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.Assert.*;

/** Stage 3.5 (R1.8): spec §8 and the daily cash-flow timeline. */
public class CashFlowTest {
    private static LocalDate d(String s) { return LocalDate.parse(s); }
    private static WhatIf.Plan plan(String start, List<WhatIf.Item> items, List<ScenarioEngine.IncomeLine> incomes) {
        return new WhatIf.Plan("UGX", d(start), 31, 0, Collections.emptyList(), items, incomes, Collections.emptyList(), Collections.emptyList());
    }
    private static WhatIf.Item daily(long best, long realistic, long worst) { return new WhatIf.Item("day", "Day costs", "Daily", "DAILY", 1, best, realistic, worst); }
    private static ScenarioEngine.IncomeLine salary(long min, long typical, long max) { return new ScenarioEngine.IncomeLine("s", "Salary", "MONTHLY", 25, min, typical, max); }

    /** Spec §8 example: H0 = 1,200,000 − 620,000 − 100,000 − 200,000 − 7,000 = 273,000 < 500,000. */
    @Test public void specExampleIsNotYetWithShortfall227000() {
        WhatIf.Plan p = plan("2027-01-01", Collections.singletonList(daily(20_000, 25_000, 30_000)), Collections.singletonList(salary(800_000, 800_000, 800_000)));
        LocalDate today = d("2027-01-04");
        List<CashFlow.Event> debts = Collections.singletonList(new CashFlow.Event(d("2027-01-15"), "SACCO", 140_000));
        List<CashFlow.Event> goals = Collections.singletonList(new CashFlow.Event(d("2027-01-20"), "School fees", 100_000));
        CashFlow.Check c = CashFlow.afford(p, 2, 1_200_000, today, 500_000, 7_000, 200_000, debts, goals);
        assertEquals(d("2027-01-25"), c.nextIncome);
        assertEquals(620_000, c.obligations);                 // 16 working days × 30,000 + 140,000
        assertEquals(100_000, c.goals);
        assertEquals(273_000, c.headroom);
        assertEquals(CashFlow.Verdict.NOT_YET, c.verdict);
        assertEquals(227_000, c.shortfall);
        assertNotNull(c.earliest);
        // The earliest day really is the first one where buying keeps 90 days at or above the buffer.
        List<CashFlow.Event> all = new ArrayList<>(debts); all.addAll(goals);
        CashFlow.Timeline path = CashFlow.timeline(p, 2, 1_200_000, new DateRange(today, today.plusDays(500)), all);
        int e = (int) java.time.temporal.ChronoUnit.DAYS.between(today, c.earliest);
        assertTrue(minFrom(path, e) - 507_000 >= 200_000);
        assertTrue(minFrom(path, e - 1) - 507_000 < 200_000);
    }
    private static long minFrom(CashFlow.Timeline t, int start) {
        long low = Long.MAX_VALUE; for (int n = start; n <= start + 90; n++) low = Math.min(low, t.days.get(n).balance); return low;
    }

    @Test public void yesWhenThereIsRoomNowAndLater() {
        WhatIf.Plan p = plan("2027-01-01", Collections.singletonList(daily(10_000, 10_000, 10_000)), Collections.singletonList(salary(800_000, 800_000, 800_000)));
        CashFlow.Check c = CashFlow.afford(p, 2, 2_000_000, d("2027-01-04"), 300_000, 0, 200_000, Collections.emptyList(), Collections.emptyList());
        assertEquals(CashFlow.Verdict.YES, c.verdict);
        assertEquals(2_000_000 - 160_000 - 200_000, c.headroom);
    }

    /** Enough now, but a large bill after payday would take the balance below the buffer. */
    @Test public void yesButShowsTheDateAndDepthOfTheDip() {
        WhatIf.Plan p = plan("2027-01-04", Collections.emptyList(), Collections.singletonList(new ScenarioEngine.IncomeLine("w", "Casual", "WEEKLY", 1, 10_000, 10_000, 10_000)));
        LocalDate today = d("2027-01-04");
        CashFlow.Check c = CashFlow.afford(p, 2, 1_000_000, today, 200_000, 0, 100_000,
                Collections.singletonList(new CashFlow.Event(today.plusDays(40), "Fees", 900_000)), Collections.emptyList());
        assertEquals(today.plusDays(7), c.nextIncome);
        assertEquals(900_000, c.headroom);
        assertEquals(CashFlow.Verdict.YES_BUT, c.verdict);
        assertEquals(today.plusDays(40), c.dipDate);
        assertEquals(140_000, c.dipDepth);                    // 1,000,000 + 6 × 10,000 − 900,000 − 200,000 = −40,000; buffer 100,000
    }

    @Test public void withoutGuaranteedIncomeObligationsCover90Days() {
        WhatIf.Plan p = plan("2027-01-01", Collections.singletonList(daily(0, 0, 1_000)), Collections.singletonList(new ScenarioEngine.IncomeLine("b", "Business", "WEEKLY", 1, 0, 50_000, 90_000)));
        CashFlow.Check c = CashFlow.afford(p, 2, 1_000_000, d("2027-01-04"), 1, 0, 0, Collections.emptyList(), Collections.emptyList());
        assertNull(c.nextIncome);                             // income that can be 0 is not guaranteed
        assertEquals(1_000 * ScenarioCalculations.occurrences(p.schedule(), "DAILY", 1, d("2027-01-04"), d("2027-04-04")).size(), c.obligations);
    }

    /** The day-by-day path adds up to the same totals as the projection, for every case. */
    @Test public void timelineAgreesWithTheProjection() {
        WhatIf.Plan base = plan("2027-01-01", Arrays.asList(daily(8_000, 10_000, 14_000), new WhatIf.Item("rent", "Rent", "Housing", "MONTHLY", 1, 200_000, 200_000, 200_000),
                        new WhatIf.Item("gas", "Gas", "Home", "WEEKLY", 1, 5_000, 6_000, 7_000)),
                Arrays.asList(salary(700_000, 800_000, 900_000), new ScenarioEngine.IncomeLine("w", "Side", "WEEKLY", 1, 0, 30_000, 50_000)));
        WhatIf.Plan p = WhatIf.apply(base, Arrays.asList(WhatIf.Delta.oneOff("Fridge", d("2027-03-14"), 250_000, 5_000),
                WhatIf.Delta.addLoan("SACCO", "FLAT", 600_000, 300, 6, "MONTHLY", d("2027-02-28"), 0, 0, false))).plan;
        for (int m = 1; m <= 12; m++) {
            DateRange month = Windows.calendarMonth(LocalDate.of(2027, m, 10));
            ScenarioEngine.Projection projection = WhatIf.project(p, month);
            for (int c = 0; c < 3; c++) {
                CashFlow.Timeline t = CashFlow.timeline(p, c, 0, month, Collections.emptyList());
                long in = 0, out = 0; for (CashFlow.Day day : t.days) { in += day.in; out += day.out; }
                assertEquals("spending " + m + "/" + c, projection.totals[c], out);
                assertEquals("income " + m + "/" + c, projection.income[c], in);
                assertEquals(in - out, t.days.get(t.days.size() - 1).balance);
            }
        }
    }

    @Test public void monthsChainAndFindTheirLowestDay() {
        WhatIf.Plan p = plan("2027-01-01", Collections.singletonList(daily(10_000, 10_000, 10_000)), Collections.singletonList(salary(800_000, 800_000, 800_000)));
        CashFlow.Timeline t = CashFlow.timeline(p, 1, 500_000, new DateRange(d("2027-01-04"), d("2027-03-31")), Collections.emptyList());
        List<CashFlow.Month> months = t.months();
        assertEquals(3, months.size());
        assertEquals(500_000, months.get(0).opening);
        assertEquals(months.get(0).closing, months.get(1).opening);
        assertEquals(d("2027-01-22"), months.get(0).lowestDate);  // the Friday before payday
        assertEquals(500_000 - 15 * 10_000, months.get(0).lowest);
        assertEquals(t.lowest().balance, Math.min(months.get(0).lowest, Math.min(months.get(1).lowest, months.get(2).lowest)));
        assertNull(t.firstBelow(0));
        assertEquals(d("2027-01-04"), t.firstBelow(500_000).date);
    }

    @Test public void aBorrowedLoanArrivesAMonthBeforeItsFirstInstallment() {
        WhatIf.Plan p = WhatIf.apply(plan("2027-01-01", Collections.emptyList(), Collections.emptyList()),
                Collections.singletonList(WhatIf.Delta.addLoan("SACCO", "FLAT", 600_000, 300, 6, "MONTHLY", d("2027-02-28"), 0, 10_000, true))).plan;
        CashFlow.Timeline t = CashFlow.timeline(p, 1, 0, new DateRange(d("2027-01-01"), d("2027-03-31")), Collections.emptyList());
        assertEquals(590_000, t.days.get(27).in);              // 28 January, less the 10,000 taken up front
        assertEquals(d("2027-01-28"), t.days.get(27).date);
        assertEquals(590_000 - 118_000 - 118_000, t.days.get(t.days.size() - 1).balance);
    }

    @Test public void savingNeededPerMonthIsRoundedUp() {
        WhatIf.Plan p = plan("2027-01-01", Collections.emptyList(), Collections.emptyList());
        assertEquals(100_000, CashFlow.savingPerMonth(p, 2, 0, d("2027-01-04"), d("2027-04-04"), 300_000, 0, Collections.emptyList()));
        assertEquals(100_001, CashFlow.savingPerMonth(p, 2, -2, d("2027-01-04"), d("2027-04-04"), 300_000, 0, Collections.emptyList()));
        assertEquals(0, CashFlow.savingPerMonth(p, 2, 1_000_000, d("2027-01-04"), d("2027-04-04"), 300_000, 0, Collections.emptyList()));
    }
}
