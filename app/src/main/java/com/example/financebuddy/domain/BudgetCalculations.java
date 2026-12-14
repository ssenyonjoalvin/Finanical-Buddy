package com.example.financebuddy.domain;

import java.math.BigDecimal;

/** Budget planning stays separate from actual ledger movements; no currency conversion occurs. */
public final class BudgetCalculations {
    private BudgetCalculations() { }

    /** Resolve the persisted allocation format, rejecting unknown types instead of treating as fixed. */
    public static long categoryLimit(long plannedIncome, String type, long fixedMinor, int basisPoints) {
        if (plannedIncome < 0 || fixedMinor < 0) throw new IllegalArgumentException("Negative allocation");
        if ("FIXED".equals(type)) return fixedMinor;
        if (!"PERCENTAGE".equals(type)) throw new IllegalArgumentException("Unknown allocation type");
        if (basisPoints < 0 || basisPoints > 10000) throw new IllegalArgumentException("Percentage must be between 0 and 100");
        return FinanceMath.allocatePercent(plannedIncome, BigDecimal.valueOf(basisPoints, 2));
    }

    /** Category limits are resolved before passing here; rounding therefore matches displayed limits. */
    public static Plan summarizePlan(long income, long savingsReserve, long debtReserve, Iterable<Long> categoryLimits) {
        if (income < 0 || savingsReserve < 0 || debtReserve < 0) throw new IllegalArgumentException("Negative plan amount");
        if (categoryLimits == null) throw new IllegalArgumentException("Category limits required");
        long categories = 0;
        for (Long limit : categoryLimits) {
            if (limit == null || limit < 0) throw new IllegalArgumentException("Invalid category allocation");
            categories = Math.addExact(categories, limit);
        }
        long reserves = Math.addExact(savingsReserve, debtReserve);
        long allocated = Math.addExact(categories, reserves);
        return new Plan(categories, reserves, allocated, Math.subtractExact(income, allocated));
    }

    /** A negative savings transfer is a withdrawal and increases available cash. */
    public static long actualAvailable(long income, long expenses, long netSavingsTransfers, long debtPayments) {
        if (income < 0 || expenses < 0 || debtPayments < 0) throw new IllegalArgumentException("Negative ledger amount");
        return Math.subtractExact(Math.subtractExact(Math.subtractExact(income, expenses), netSavingsTransfers), debtPayments);
    }

    public static final class Plan {
        public final long categoriesMinor;
        public final long reservesMinor;
        public final long allocatedMinor;
        public final long unallocatedMinor;
        private Plan(long categories, long reserves, long allocated, long unallocated) {
            categoriesMinor = categories;
            reservesMinor = reserves;
            allocatedMinor = allocated;
            unallocatedMinor = unallocated;
        }
        public boolean isOverallocated() { return unallocatedMinor < 0; }
        public void requireWithinIncome() {
            if (isOverallocated()) throw new IllegalArgumentException("Category allocations and reserves exceed planned income");
        }
    }
}
