package com.example.financebuddy.domain;

import com.example.financebuddy.domain.FinanceMath.DateRange;
import org.junit.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.Assert.*;

/** Stage 3.1 (R1.6): plan income lines with min/typical/max and case pairing (spec §4, §5.3). */
public class ScenarioIncomeTest {
    private static final int MON_FRI = 31;
    private static LocalDate d(String s) { return LocalDate.parse(s); }
    private static DateRange w(String a, String b) { return new DateRange(d(a), d(b)); }
    private static ScenarioCalculations.Schedule monFri(String start) {
        ScenarioCalculations.Schedule s = new ScenarioCalculations.Schedule(); s.start = d(start); s.weekdays = MON_FRI; return s;
    }
    private static ScenarioEngine.IncomeLine monthly(String name, int day, long min, long typical, long max) {
        return new ScenarioEngine.IncomeLine(name, name, "MONTHLY", day, min, typical, max);
    }
    private static ScenarioEngine.Item item(String name, String category, String frequency, long best, long realistic, long worst) {
        return new ScenarioEngine.Item(name, category, frequency, 1, best, realistic, worst);
    }

    /** Spec §5.3 example, base side: salary 800,000, transport 10,000 a working day, other spending 330,000; January 2027. */
    @Test public void specIncomeLeftExample() {
        List<ScenarioEngine.IncomeLine> salary = Collections.singletonList(monthly("Salary", 25, 800_000, 800_000, 800_000));
        DateRange january = Windows.calendarMonth(d("2027-01-15"));
        ScenarioEngine.Projection base = ScenarioEngine.project("UGX", monFri("2027-01-01"), Arrays.asList(
                item("Transport", "Transport", "DAILY", 10_000, 10_000, 10_000), item("Other", "Other", "MONTHLY", 330_000, 330_000, 330_000)), salary, january);
        assertEquals(210_000, base.byCategory.get("Transport")[1]);
        assertEquals(260_000, base.net(1));
        ScenarioEngine.Projection variant = ScenarioEngine.project("UGX", monFri("2027-01-01"), Arrays.asList(
                item("Transport", "Transport", "DAILY", 14_000, 14_000, 14_000), item("Other", "Other", "MONTHLY", 330_000, 330_000, 330_000)), salary, january);
        assertEquals(294_000, variant.byCategory.get("Transport")[1]);
        assertEquals(176_000, variant.net(1));
        assertEquals(-84_000, variant.net(1) - base.net(1));
    }

    @Test public void casesPairIncomeWithSpending() {
        ScenarioEngine.Projection p = ScenarioEngine.project("UGX", monFri("2027-01-01"),
                Collections.singletonList(item("Lunch", "Food", "DAILY", 3_000, 4_000, 6_000)),
                Collections.singletonList(monthly("Salary", 1, 600_000, 800_000, 1_000_000)), Windows.calendarMonth(d("2027-01-15")));
        assertArrayEquals(new long[]{1_000_000, 800_000, 600_000}, p.income);             // BEST, REALISTIC, WORST
        assertEquals(1_000_000 - 63_000, p.net(0));                                         // max income, best spending
        assertEquals(800_000 - 84_000, p.net(1));
        assertEquals(600_000 - 126_000, p.net(2));                                          // min income, worst spending
        assertEquals(600_000 - 84_000, p.stress());                                         // min income, realistic spending
        assertTrue(p.hasIncome);
        assertFalse(ScenarioEngine.project("UGX", monFri("2027-01-01"), Collections.emptyList(), Windows.calendarMonth(d("2027-01-15"))).hasIncome);
    }

    @Test public void monthlyPayDayIsClampedAndCountedOnlyInsideTheWindow() {
        ScenarioEngine.IncomeLine endOfMonth = monthly("Salary", 31, 1, 1, 1);
        LocalDate start = d("2027-01-01");
        assertEquals(1, ScenarioEngine.paymentsIn(endOfMonth, start, w("2027-02-01", "2027-02-28"), 0));   // paid 28 Feb
        assertEquals(0, ScenarioEngine.paymentsIn(endOfMonth, start, w("2027-02-01", "2027-02-27"), 0));
        assertEquals(12, ScenarioEngine.paymentsIn(endOfMonth, start, Windows.calendarYear(d("2027-06-01")), 0));
        ScenarioEngine.IncomeLine midMonth = monthly("Salary", 15, 1, 1, 1);
        assertEquals(1, ScenarioEngine.paymentsIn(midMonth, start, w("2027-01-15", "2027-02-14"), 0));       // a 30-day window holds one pay day
        assertEquals(0, ScenarioEngine.paymentsIn(midMonth, start, w("2027-01-16", "2027-01-31"), 0));       // month remaining after pay day
    }

    @Test public void weeklyPayFollowsThePlanStartWeekday() {
        ScenarioEngine.IncomeLine weekly = new ScenarioEngine.IncomeLine("k", "Casual work", "WEEKLY", 1, 50_000, 70_000, 90_000);
        LocalDate friday = d("2027-01-01");
        assertEquals(5, ScenarioEngine.paymentsIn(weekly, friday, w("2027-01-01", "2027-01-31"), 0));      // 1, 8, 15, 22, 29
        assertEquals(0, ScenarioEngine.paymentsIn(weekly, friday, w("2027-01-02", "2027-01-07"), 0));
        assertEquals(1, ScenarioEngine.paymentsIn(weekly, friday, w("2027-01-02", "2027-01-08"), 0));
        assertEquals(0, ScenarioEngine.paymentsIn(weekly, friday, w("2026-12-01", "2026-12-31"), 0));      // before the plan starts: none
    }

    @Test public void dailyWageIsPaidOnPlannedDays() {
        ScenarioEngine.IncomeLine wage = new ScenarioEngine.IncomeLine("k", "Boda earnings", "DAILY", 1, 15_000, 20_000, 30_000);
        ScenarioEngine.Projection january = ScenarioEngine.project("UGX", monFri("2027-01-01"), Collections.emptyList(),
                Collections.singletonList(wage), Windows.calendarMonth(d("2027-01-15")));
        assertEquals(21, january.applicableDays);
        assertEquals(420_000, january.income[1]);
        assertEquals(315_000, january.income[2]);
        assertEquals(420_000, january.incomeByLine.get("Boda earnings")[1]);
    }

    @Test public void invalidRangesAreRejected() {
        try { monthly("x", 1, 2, 1, 3); fail(); } catch (IllegalArgumentException expected) { }
        try { monthly("x", 1, 1, 3, 2); fail(); } catch (IllegalArgumentException expected) { }
        try { monthly("x", 1, -1, 0, 0); fail(); } catch (IllegalArgumentException expected) { }
        try { monthly("x", 32, 1, 1, 1); fail(); } catch (IllegalArgumentException expected) { }
        try { new ScenarioEngine.IncomeLine("k", "x", "YEARLY", 1, 1, 1, 1); fail(); } catch (IllegalArgumentException expected) { }
    }

    /** A migrated plan (one monthly line, min = typical = max, pay day 1) gives the old "income left this month". */
    @Test public void migratedPlanMatchesTheOldFormula() {
        ScenarioCalculations.Schedule s = monFri("2026-12-14");   // starts mid-month: income is still the whole month's
        List<ScenarioEngine.Item> items = Collections.singletonList(item("Taxi", "Transport", "DAILY", 8_000, 10_000, 14_000));
        DateRange december = Windows.calendarMonth(d("2026-12-20"));
        ScenarioEngine.Projection now = ScenarioEngine.project("UGX", s, items, Collections.singletonList(monthly("Expected income", 1, 800_000, 800_000, 800_000)), december);
        ScenarioEngine.Projection old = ScenarioEngine.project("UGX", s, items, december);
        for (int c = 0; c < 3; c++) assertEquals(ScenarioEngine.remaining(800_000, old.totals[c]), now.net(c));
    }

    /** Gate 3 finding: a plan made in December had twelve salaries "this year" against one month of spending. */
    @Test public void noIncomeBeforeThePlanStarts() {
        ScenarioCalculations.Schedule s = monFri("2026-12-01");
        DateRange year = new DateRange(d("2026-01-01"), d("2026-12-31"));
        ScenarioEngine.Projection p = ScenarioEngine.project("UGX", s, Collections.emptyList(), Arrays.asList(monthly("Salary", 25, 700_000, 800_000, 900_000),
                new ScenarioEngine.IncomeLine("w", "Side", "WEEKLY", 1, 10_000, 10_000, 10_000)), year);
        assertEquals(800_000 + 5 * 10_000, p.income[1]);          // one salary; Tuesdays 1, 8, 15, 22, 29 December
        ScenarioCalculations.Schedule lateStart = monFri("2026-12-28");
        assertEquals(800_000, ScenarioEngine.project("UGX", lateStart, Collections.emptyList(),
                Collections.singletonList(monthly("Salary", 25, 700_000, 800_000, 900_000)), Windows.calendarMonth(d("2026-12-10"))).income[1]);   // its first month keeps its pay
    }

    @Test(expected = ArithmeticException.class) public void overflowIsReported() {
        ScenarioEngine.project("UGX", monFri("2027-01-01"), Collections.emptyList(),
                Collections.singletonList(new ScenarioEngine.IncomeLine("k", "x", "DAILY", 1, Long.MAX_VALUE / 2, Long.MAX_VALUE / 2, Long.MAX_VALUE / 2)),
                Windows.calendarMonth(d("2027-01-15")));
    }
}
