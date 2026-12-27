package com.example.financebuddy.domain;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class SpendingSummaryTest {
    private static final List<SpendingSummary.Item> PLAN = Arrays.asList(
            new SpendingSummary.Item("lunch", "Lunch", "Food", 4_000),
            new SpendingSummary.Item("bus", "Bus", "Transport", 5_000),
            new SpendingSummary.Item("snack", "Snack", "Food", 1_000));
    private static SpendingSummary.Entry entry(String key, String date, String status, long planned, long paid) {
        return new SpendingSummary.Entry(key, key, "Any", date, status, planned, paid);
    }

    @Test public void bestUsualAndWorstComeFromWhatWasPaid() {
        SpendingSummary.Range r = SpendingSummary.range(Arrays.asList(4_000L, 3_000L, 6_000L, 4_001L));
        assertEquals(3_000, r.best); assertEquals(4_250, r.usual); assertEquals(6_000, r.worst);   // 17,001 / 4
        SpendingSummary.Range one = SpendingSummary.range(Collections.singletonList(500L));
        assertEquals(500, one.best); assertEquals(500, one.usual); assertEquals(500, one.worst);
        assertEquals(3, SpendingSummary.range(Arrays.asList(2L, 3L)).usual);                       // 2.5 rounds up
        assertNull(SpendingSummary.range(Collections.emptyList()));
    }

    @Test public void freeSkippedAndPendingAreNeverAPrice() {
        SpendingSummary s = SpendingSummary.of(PLAN, Arrays.asList(
                entry("lunch", "2027-01-04", "PAID_MORE", 4_000, 6_000), entry("lunch", "2027-01-05", "FREE_OR_AVOIDED", 4_000, 0),
                entry("lunch", "2027-01-06", "SKIPPED", 4_000, 0), entry("lunch", "2027-01-07", "PENDING", 4_000, 0)));
        SpendingSummary.Line lunch = s.lines.get(0);
        assertEquals(6_000, lunch.range.best);
        assertEquals(1, lunch.paid); assertEquals(1, lunch.free); assertEquals(1, lunch.skipped);
        assertEquals(8_000, s.planned); assertEquals(6_000, s.paid);      // the paid and the free lunch, not the skipped one
        assertEquals("2027-01-04", s.cheapest.date);                      // the free day is not "cheapest: 0"
        assertEquals(Collections.singletonMap("lunch", 6_000L), s.best());
    }

    @Test public void biggestGapFirstAndNeverPaidLast() {
        SpendingSummary s = SpendingSummary.of(PLAN, Arrays.asList(
                entry("lunch", "2027-01-04", "PAID_MORE", 4_000, 4_500), entry("bus", "2027-01-04", "PAID_MORE", 5_000, 9_000),
                entry("lunch", "2027-01-05", "PAID_LESS", 4_000, 2_000), entry("gone", "2027-01-05", "PAID_LESS", 3_000, 1_000)));
        List<String> order = new ArrayList<>(); for (SpendingSummary.Line l : s.lines) order.add(l.key);
        assertEquals(Arrays.asList("bus", "lunch", "gone", "snack"), order);   // +4,000, +500, −2,000, never paid
        assertNull(s.lines.get(3).range);
        assertEquals("2027-01-05", s.cheapest.date); assertEquals(3_000, s.cheapest.total);
        assertEquals("2027-01-04", s.dearest.date); assertEquals(13_500, s.dearest.total);
    }

    @Test public void nothingTicked() {
        SpendingSummary s = SpendingSummary.of(PLAN, Collections.singletonList(entry("lunch", "2027-01-04", "PENDING", 4_000, 0)));
        assertTrue(s.isEmpty()); assertEquals(3, s.lines.size()); assertNull(s.cheapest); assertTrue(s.best().isEmpty());
    }
}
