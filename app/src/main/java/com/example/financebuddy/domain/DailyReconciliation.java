package com.example.financebuddy.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/** Monetary totals never count pending expenses as savings. All additions check overflow. */
public final class DailyReconciliation {
    private DailyReconciliation() {}
    public static final List<String> STATUSES = Collections.unmodifiableList(Arrays.asList(
            "PENDING", "PAID_AS_PLANNED", "PAID_LESS", "PAID_MORE", "FREE_OR_AVOIDED", "SKIPPED", "CANCELLED", "OTHER"));
    public static boolean payment(String status) {
        return status.equals("PAID_AS_PLANNED") || status.equals("PAID_LESS") || status.equals("PAID_MORE") || status.equals("OTHER");
    }
    public static void validate(long planned, long actual, String status, String custom, String explanation) {
        if (planned < 0 || actual < 0 || !STATUSES.contains(status)) throw new IllegalArgumentException("Check outcome and amounts");
        switch (status) {
            case "PAID_AS_PLANNED": if (actual != planned || actual == 0) throw new IllegalArgumentException("Paid as planned must equal a positive planned amount"); break;
            case "PAID_LESS": if (actual <= 0 || actual >= planned) throw new IllegalArgumentException("Paid less must be positive and below the plan; use Free or avoided for zero"); break;
            case "PAID_MORE": if (actual <= planned) throw new IllegalArgumentException("Paid more must exceed the planned amount"); break;
            case "OTHER": if (custom.trim().isEmpty() || explanation.trim().isEmpty()) throw new IllegalArgumentException("Other needs a custom outcome and explanation"); break;
            default: if (actual != 0) throw new IllegalArgumentException("Pending, free, skipped and cancelled outcomes must have zero actual spending");
        }
    }
    public static final class Entry {
        public long planned, actual;
        public String status = "PENDING", category = "", name = "", date = "";
        public boolean unplanned, alternativeTransport;
    }
    public static final class Summary {
        public long planned, actual, pending, savings, overspending, unplanned, resolvedPlanned, variance;
        public int count, resolved, pendingCount;
        public int completion() { return count == 0 ? 100 : (int) ((long) resolved * 100 / count); }
    }
    public static Summary summarize(List<Entry> entries) {
        Summary result = new Summary();
        for (Entry e : entries) {
            if (e.planned < 0 || e.actual < 0 || !STATUSES.contains(e.status)) throw new IllegalArgumentException("Invalid daily expense");
            if (!payment(e.status) && e.actual != 0) throw new IllegalArgumentException("Unpaid outcomes cannot contain actual payments");
            result.count++;
            result.planned = Math.addExact(result.planned, e.planned);
            if (e.status.equals("PENDING")) { result.pending = Math.addExact(result.pending, e.planned); result.pendingCount++; continue; }
            result.resolved++;
            result.resolvedPlanned = Math.addExact(result.resolvedPlanned, e.planned);
            result.actual = Math.addExact(result.actual, e.actual);
            if (e.unplanned) result.unplanned = Math.addExact(result.unplanned, e.actual);
            long difference = Math.subtractExact(e.planned, e.actual);
            // Skipping/cancelling are visible in variance but are not claimed as genuine savings.
            if (e.status.equals("PAID_LESS") || e.status.equals("FREE_OR_AVOIDED")) result.savings = Math.addExact(result.savings, Math.max(0, difference));
            if (difference < 0) result.overspending = Math.addExact(result.overspending, Math.negateExact(difference));
        }
        result.variance = Math.subtractExact(result.resolvedPlanned, result.actual);
        return result;
    }
    public static long average(long amount, int days) {
        if (amount < 0 || days <= 0) throw new IllegalArgumentException("Average requires tracked days and a non-negative total");
        return BigDecimal.valueOf(amount).divide(BigDecimal.valueOf(days), 0, RoundingMode.HALF_UP).longValueExact();
    }
}
