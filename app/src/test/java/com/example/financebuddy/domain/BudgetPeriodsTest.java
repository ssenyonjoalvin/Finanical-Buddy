package com.example.financebuddy.domain;

import com.example.financebuddy.domain.BudgetPeriods.Period;
import java.time.LocalDate;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class BudgetPeriodsTest {
    private static LocalDate d(String s) { return LocalDate.parse(s); }

    @Test public void periodsFollowTheCalendarAfterAShortFirstOne() {
        LocalDate start = d("2026-12-17");   // a Thursday
        assertEquals(d("2026-12-31"), BudgetPeriods.nth("MONTHLY", start, start, 0).end);
        assertEquals(d("2027-01-01"), BudgetPeriods.nth("MONTHLY", start, start, 1).start);
        assertEquals(d("2027-02-28"), BudgetPeriods.nth("MONTHLY", start, start, 2).end);
        assertEquals(d("2026-12-20"), BudgetPeriods.nth("WEEKLY", start, start, 0).end);      // Sunday
        assertEquals(d("2026-12-21"), BudgetPeriods.nth("WEEKLY", start, start, 1).start);    // Monday
        assertEquals(d("2027-01-01"), BudgetPeriods.nth("QUARTERLY", start, start, 1).start);
        assertEquals(d("2027-03-31"), BudgetPeriods.nth("QUARTERLY", start, start, 1).end);
        assertEquals(d("2027-12-31"), BudgetPeriods.nth("YEARLY", start, start, 1).end);
        assertEquals(d("2026-12-01"), BudgetPeriods.nth("MONTHLY", d("2026-12-01"), d("2026-12-01"), 0).start);   // a full first month
    }

    @Test public void periodsAreBackToBackForEveryKind() {
        LocalDate start = d("2026-12-17"), customEnd = d("2026-12-26");   // custom: 10 days
        for (String kind : new String[]{"WEEKLY", "MONTHLY", "QUARTERLY", "YEARLY", "CUSTOM"})
            for (int n = 0; n < 40; n++)
                assertEquals(kind, BudgetPeriods.nth(kind, start, customEnd, n).end.plusDays(1), BudgetPeriods.nth(kind, start, customEnd, n + 1).start);
        assertEquals(d("2026-12-27"), BudgetPeriods.nth("CUSTOM", start, customEnd, 1).start);
    }

    @Test public void atFindsThePeriodForAnyDay() {
        LocalDate start = d("2027-01-31");
        for (LocalDate day = start; day.isBefore(d("2029-06-01")); day = day.plusDays(1))
            for (String kind : new String[]{"WEEKLY", "MONTHLY", "QUARTERLY", "YEARLY", "CUSTOM"}) {
                Period p = BudgetPeriods.at(kind, start, d("2027-02-06"), day);
                assertTrue(kind + " " + day + " " + p, p.contains(day));
                assertEquals(p, BudgetPeriods.nth(kind, start, d("2027-02-06"), p.index));
            }
        assertNull(BudgetPeriods.at("MONTHLY", start, start, d("2027-01-30")));
    }

    @Test public void startsAndRecentPeriods() {
        LocalDate start = d("2026-12-01");
        assertTrue(BudgetPeriods.isStart("MONTHLY", start, start, d("2027-03-01")));
        assertFalse(BudgetPeriods.isStart("MONTHLY", start, start, d("2027-03-02")));
        List<Period> last = BudgetPeriods.lastUpTo("MONTHLY", start, start, d("2027-03-15"), 6);
        assertEquals(4, last.size());                                  // only four exist so far
        assertEquals(d("2026-12-01"), last.get(0).start);
        assertEquals(d("2027-03-01"), last.get(3).start);
        assertEquals(3, BudgetPeriods.lastUpTo("MONTHLY", start, start, d("2027-03-15"), 3).size());
    }
}
