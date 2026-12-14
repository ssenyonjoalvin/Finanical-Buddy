package com.example.financebuddy.domain;

import com.example.financebuddy.domain.FinanceMath.DateRange;
import org.junit.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.Assert.*;

public class ScenarioEngineTest {
    private static final int MON_FRI = 31;
    private static LocalDate d(String s) { return LocalDate.parse(s); }
    private static ScenarioCalculations.Schedule schedule(String start, int weekdays, int cap) {
        ScenarioCalculations.Schedule s = new ScenarioCalculations.Schedule();
        s.start = d(start); s.weekdays = weekdays; s.monthlyDays = cap; return s;
    }
    private static ScenarioEngine.Item daily(String name, String category, long realistic) {
        return new ScenarioEngine.Item(name, category, "DAILY", 1, realistic, realistic, realistic);
    }
    /** Spec §3.2: the brief's normal working day, 14,000 UGX. */
    private static List<ScenarioEngine.Item> workingDay(long lunch) {
        return Arrays.asList(daily("Home → town taxi", "Transport", 2000), daily("Town → work taxi", "Transport", 2000),
                daily("Snack", "Food", 1000), daily("Lunch", "Food", lunch),
                daily("Work → town taxi", "Transport", 2000), daily("Town → home taxi", "Transport", 3000));
    }
    private static ScenarioEngine.Projection project(ScenarioCalculations.Schedule s, List<ScenarioEngine.Item> items, DateRange w) {
        return ScenarioEngine.project("UGX", s, items, w);
    }

    @Test public void specWorkedExampleIsExact() {
        ScenarioCalculations.Schedule s = schedule("2027-01-01", MON_FRI, 0);
        List<ScenarioEngine.Item> items = workingDay(4000);
        ScenarioEngine.Projection day = project(s, items, new DateRange(d("2027-01-04"), d("2027-01-04")));
        assertEquals(1, day.applicableDays); assertEquals(14000, day.total("REALISTIC"));
        ScenarioEngine.Projection week = project(s, items, Windows.isoWeek(d("2027-01-06")));
        assertEquals(5, week.applicableDays); assertEquals(70000, week.total("REALISTIC"));
        ScenarioEngine.Projection january = project(s, items, Windows.calendarMonth(d("2027-01-15")));
        assertEquals(21, january.applicableDays); assertEquals(294000, january.total("REALISTIC"));
        ScenarioEngine.Projection february = project(s, items, Windows.calendarMonth(d("2027-02-15")));
        assertEquals(20, february.applicableDays); assertEquals(280000, february.total("REALISTIC"));
        ScenarioEngine.Projection year = project(s, items, Windows.calendarYear(d("2027-06-01")));
        assertEquals(261, year.applicableDays); assertEquals(3654000, year.total("REALISTIC"));
        assertEquals(304500, ScenarioEngine.perMonth(year.total("REALISTIC"), 12));
        assertEquals(189000, january.byCategory.get("Transport")[1]);   // 9,000 a day × 21
        assertEquals(105000, january.byCategory.get("Food")[1]);
    }

    /** Acceptance 4: Lunch 8,000 → 5,000 on a 22-day month changes the total and Food by −66,000. */
    @Test public void comparisonShowsDeltaOverallAndByCategory() {
        ScenarioCalculations.Schedule s = schedule("2026-07-01", MON_FRI, 22);
        DateRange july = Windows.calendarMonth(d("2026-07-10"));
        ScenarioEngine.Comparison c = ScenarioEngine.compare(project(s, workingDay(8000), july), project(s, workingDay(5000), july));
        assertEquals(22, c.base.applicableDays);
        assertEquals(-66000, c.delta[1]);
        assertEquals(-66000, c.categoryDelta.get("Food")[1]);
        assertEquals(0, c.categoryDelta.get("Transport")[1]);
    }

    @Test(expected = IllegalArgumentException.class) public void comparisonNeverMixesCurrencies() {
        ScenarioCalculations.Schedule s = schedule("2026-07-01", MON_FRI, 0);
        DateRange july = Windows.calendarMonth(d("2026-07-10"));
        ScenarioEngine.compare(project(s, workingDay(4000), july), ScenarioEngine.project("USD", s, workingDay(4000), july));
    }

    @Test(expected = IllegalArgumentException.class) public void comparisonNeedsTheSameWindow() {
        ScenarioCalculations.Schedule s = schedule("2026-07-01", MON_FRI, 0);
        ScenarioEngine.compare(project(s, workingDay(4000), Windows.calendarMonth(d("2026-07-10"))),
                project(s, workingDay(4000), Windows.calendarMonth(d("2026-08-10"))));
    }

    @Test public void proposedBudgetMatchesProjectionTotal() {
        ScenarioCalculations.Schedule s = schedule("2027-01-01", MON_FRI, 0);
        ScenarioEngine.Projection january = project(s, workingDay(4000), Windows.calendarMonth(d("2027-01-15")));
        Map<String, Long> budget = ScenarioEngine.toProposedBudget(january, "REALISTIC");
        assertEquals(Arrays.asList("Transport", "Food"), new ArrayList<>(budget.keySet()));
        long sum = 0; for (long v : budget.values()) sum += v;
        assertEquals(january.total("REALISTIC"), sum);
    }

    /** D9: projections follow the as-of month, not the plan's start month. */
    @Test public void projectionFollowsAsOfDateNotPlanStart() {
        ScenarioCalculations.Schedule s = schedule("2026-01-15", MON_FRI, 0);
        ScenarioEngine.Projection december = project(s, workingDay(4000), Windows.calendarMonth(d("2026-12-14")));
        assertEquals(23, december.applicableDays);               // all of December, not 15–31 January
        assertEquals(322000, december.total("REALISTIC"));
        assertEquals(678000, ScenarioEngine.remaining(1000000, december.total("REALISTIC")));
    }

    @Test public void windowBeforePlanStartIsEmpty() {
        ScenarioCalculations.Schedule s = schedule("2027-03-01", MON_FRI, 0);
        DateRange january = Windows.calendarMonth(d("2027-01-15"));
        assertFalse(ScenarioEngine.startsBy(s, january));
        assertEquals(0, project(s, workingDay(4000), january).total("WORST"));
    }

    @Test(expected = ArithmeticException.class) public void overflowIsReportedNotWrapped() {
        ScenarioCalculations.Schedule s = schedule("2027-01-01", 127, 0);
        project(s, Collections.singletonList(daily("Huge", "X", Long.MAX_VALUE / 2)), Windows.calendarMonth(d("2027-01-15")));
    }

    @Test public void hundredItemsOverTwelveMonthsIsFast() {
        ScenarioCalculations.Schedule s = schedule("2020-01-01", MON_FRI, 22);
        List<ScenarioEngine.Item> items = new ArrayList<>();
        String[] f = {"DAILY", "WEEKLY", "MONTHLY", "CUSTOM", "ONCE"};
        for (int n = 0; n < 100; n++) items.add(new ScenarioEngine.Item("i" + n, "c" + n % 7, f[n % 5], 1 + n % 9, n, n * 2, n * 3));
        long started = System.nanoTime();
        project(s, items, Windows.next12Months(d("2026-12-14")));
        assertTrue((System.nanoTime() - started) / 1_000_000 < 300);
    }
}
