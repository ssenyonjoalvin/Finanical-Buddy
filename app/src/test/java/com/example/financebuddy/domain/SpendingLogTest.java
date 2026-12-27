package com.example.financebuddy.domain;

import com.example.financebuddy.domain.FinanceMath.DateRange;
import com.example.financebuddy.domain.SpendingLog.*;
import java.time.LocalDate;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class SpendingLogTest {
    private static LocalDate d(String iso) { return LocalDate.parse(iso); }
    private static final LocalDate TODAY = d("2026-12-27");   // a Sunday
    private static final List<Expense> EXPENSES = Arrays.asList(
            new Expense(d("2026-12-27"), "Transport", 8_000), new Expense(d("2026-12-27"), "Meals", 10_000),
            new Expense(d("2026-12-25"), "Transport", 4_000), new Expense(d("2026-12-20"), "Meals", 1_000),
            new Expense(d("2026-11-30"), "Rent", 300_000));
    private static final DateRange DECEMBER = new DateRange(d("2026-12-01"), d("2026-12-31"));

    @Test public void daysNewestFirstWithEmptyOnesUpToToday() {
        List<Group> days = SpendingLog.of(EXPENSES, Size.DAY, DECEMBER, TODAY);
        assertEquals(27, days.size());                                             // not 28–31 Dec: they haven't happened
        assertEquals(TODAY, days.get(0).start); assertEquals(18_000, days.get(0).total);
        assertEquals(Arrays.asList("Meals", "Transport"), new ArrayList<>(days.get(0).categories.keySet()));   // biggest first
        assertEquals(0, days.get(1).total); assertTrue(days.get(1).categories.isEmpty());
        assertEquals(23_000, SpendingLog.total(days));
    }

    @Test public void weeksRunMondayToSundayAcrossMonths() {
        List<Group> weeks = SpendingLog.of(EXPENSES, Size.WEEK, new DateRange(d("2026-11-30"), d("2027-01-03")), TODAY);
        assertEquals(4, weeks.size());
        assertEquals(d("2026-12-21"), weeks.get(0).start); assertEquals(TODAY, weeks.get(0).end);
        assertEquals(22_000, weeks.get(0).total);                                  // Friday and Sunday
        assertEquals(1_000, weeks.get(1).total);                                   // Sunday 20 Dec is still the week before
        assertEquals(300_000, weeks.get(3).total);                                 // 30 Nov is a Monday: the week of 30 Nov – 6 Dec
    }

    @Test public void monthsStartAtTheFirstRecord() {
        List<Group> months = SpendingLog.of(EXPENSES, Size.MONTH, new DateRange(d("2026-01-01"), d("2026-12-31")), TODAY);
        assertEquals(2, months.size());                                            // nothing is known before November
        assertEquals(23_000, months.get(0).total); assertEquals(d("2026-12-31"), months.get(0).end);
        assertEquals(300_000, months.get(1).total);
    }

    @Test public void noExpensesNoGroups() { assertTrue(SpendingLog.of(Collections.emptyList(), Size.DAY, DECEMBER, TODAY).isEmpty()); }
}
