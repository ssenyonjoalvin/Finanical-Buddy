package com.example.financebuddy.ui.main;

import static org.junit.Assert.*;

import java.time.LocalDate;
import org.junit.Test;

public class HistoryFilterTest {
    private final LocalDate day = LocalDate.of(2027, 1, 10);

    @Test public void summaryNamesEveryFilterInUse() {
        assertEquals("All entries · This month · UGX", new HistoryFilter(0, "This month", "UGX", day, day).summary());
        assertEquals("Expenses · Last month · USD", new HistoryFilter(2, "Last month", "USD", day, day).summary());
    }
    @Test public void resetKeepsTheCurrency() {
        HistoryFilter f = new HistoryFilter(1, "Last month", "USD", day, day);
        f.reset();
        assertEquals("All entries · This month · USD", f.summary());
    }
    @Test public void onlyACustomRangeCanBeBackwards() {
        assertNotNull(new HistoryFilter(0, HistoryFilter.CUSTOM, "UGX", day, day.minusDays(1)).problem());
        assertNull(new HistoryFilter(0, HistoryFilter.CUSTOM, "UGX", day, day).problem());
        assertNull(new HistoryFilter(0, "This month", "UGX", day, day.minusDays(1)).problem());
    }
}
