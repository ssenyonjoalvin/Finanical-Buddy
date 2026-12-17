package com.example.financebuddy.data;

import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.BudgetCalculations;
import com.example.financebuddy.domain.BudgetPeriods;
import java.time.LocalDate;
import java.util.*;

/**
 * Phase 4.6: what a budget plans for one of its periods. The result is an "effective" budget (a copy with the
 * period's dates and plan), so every existing sum (spent, limits, warnings) works on a period unchanged.
 */
public final class BudgetPeriodPlans {
    private BudgetPeriodPlans() {}

    /** The period containing {@code date}; for a one-off budget its own dates (or null outside them). */
    public static BudgetPeriods.Period periodAt(Budget b, LocalDate date) {
        LocalDate start = LocalDate.parse(b.startDate), end = LocalDate.parse(b.endDate);
        if (!b.repeats) return date.isBefore(start) || date.isAfter(end) ? null : BudgetPeriods.single(start, end);
        return BudgetPeriods.at(b.period, start, end, date);
    }

    /** Does the budget cover {@code date}? A repeating budget covers every day from its first start. */
    public static boolean covers(Budget b, String date) { return periodAt(b, LocalDate.parse(date)) != null; }

    /** The saved row for this period of the budget, if the user changed or closed it. */
    public static BudgetPeriod override(List<BudgetPeriod> periods, long budgetId, BudgetPeriods.Period p) {
        for (BudgetPeriod row : periods) if (row.budgetId == budgetId && row.periodStart.equals(p.start.toString())) return row;
        return null;
    }

    /** A copy of {@code b} for period {@code p}, with that period's income and reserves. */
    public static Budget effective(Budget b, BudgetPeriods.Period p, BudgetPeriod override) {
        Budget e = new Budget();
        e.id = b.id; e.createdAt = b.createdAt; e.updatedAt = b.updatedAt; e.userId = b.userId; e.name = b.name; e.description = b.description;
        e.period = b.period; e.currency = b.currency; e.status = b.status; e.sourceScenarioId = b.sourceScenarioId; e.sourceRevisionId = b.sourceRevisionId;
        e.sourceCase = b.sourceCase; e.repeats = b.repeats;
        e.startDate = p.start.toString(); e.endDate = p.end.toString();
        e.incomeMinor = override == null ? b.incomeMinor : override.incomeMinor;
        e.savingsAllocationMinor = override == null ? b.savingsAllocationMinor : override.savingsAllocationMinor;
        e.debtAllocationMinor = override == null ? b.debtAllocationMinor : override.debtAllocationMinor;
        return e;
    }

    /** Category limits for the period: a saved per-period limit, else the budget's rule applied to the period's income. */
    public static Map<Long, Long> limits(Budget effective, List<BudgetCategory> categories, BudgetPeriod override, List<BudgetPeriodCategory> overrides) {
        Map<Long, Long> saved = new HashMap<>();
        if (override != null) for (BudgetPeriodCategory c : overrides) if (c.periodId == override.id) saved.put(c.categoryId, c.limitMinor);
        Map<Long, Long> out = new LinkedHashMap<>();
        for (BudgetCategory c : categories) {
            if (c.budgetId != effective.id) continue;
            Long s = saved.get(c.id);
            out.put(c.id, s != null ? s : BudgetCalculations.categoryLimit(effective.incomeMinor, c.allocationType, c.limitMinor, c.allocationPercentBasisPoints));
        }
        return out;
    }

    /** Savings + debt reserves + every category limit: what the period's plan sets aside. */
    public static long allocated(Budget effective, Map<Long, Long> limits) {
        long total = Math.addExact(effective.savingsAllocationMinor, effective.debtAllocationMinor);
        for (long l : limits.values()) total = Math.addExact(total, l);
        return total;
    }
}
