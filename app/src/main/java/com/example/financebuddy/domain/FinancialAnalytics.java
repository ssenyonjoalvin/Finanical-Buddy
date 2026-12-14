package com.example.financebuddy.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Data-derived analytics. Every aggregate uses one currency and inclusive local dates. */
public final class FinancialAnalytics {
    private FinancialAnalytics() { }

    public enum Type { INCOME, EXPENSE, SAVINGS, DEBT_PAYMENT }

    /** Savings may be signed for withdrawals; all other event types require positive amounts. */
    public static final class Event {
        public final Type type;
        public final long amountMinor;
        public final String currency;
        public final LocalDate date;
        public Event(Type type, long amountMinor, String currency, LocalDate date) {
            this.type = Objects.requireNonNull(type, "Event type is required");
            if (type != Type.SAVINGS && amountMinor <= 0)
                throw new IllegalArgumentException("Income, expense and debt payment must be positive");
            if (type == Type.SAVINGS && amountMinor == 0)
                throw new IllegalArgumentException("Savings movement cannot be zero");
            FinanceMath.precision(currency);
            this.amountMinor = amountMinor;
            this.currency = currency;
            this.date = Objects.requireNonNull(date, "Event date is required");
        }
    }

    public static final class Summary {
        public final long income;
        public final long expenses;
        public final long savingsTransfers;
        public final long debtPayments;
        public final long availableCash;
        private Summary(long income, long expenses, long savings, long debt) {
            this.income = income;
            this.expenses = expenses;
            this.savingsTransfers = savings;
            this.debtPayments = debt;
            // Net savings may be negative when recorded withdrawals exceed contributions.
            this.availableCash = Math.subtractExact(Math.subtractExact(
                    Math.subtractExact(income, expenses), savings), debt);
        }
    }

    public static Summary summarize(List<Event> events, String currency, LocalDate start, LocalDate end) {
        FinanceMath.precision(currency);
        FinanceMath.DateRange range = new FinanceMath.DateRange(start, end);
        long income = 0, expenses = 0, savings = 0, debt = 0;
        for (Event event : Objects.requireNonNull(events)) {
            if (!currency.equals(event.currency) || !range.contains(event.date)) continue;
            switch (event.type) {
                case INCOME: income = Math.addExact(income, event.amountMinor); break;
                case EXPENSE: expenses = Math.addExact(expenses, event.amountMinor); break;
                case SAVINGS: savings = Math.addExact(savings, event.amountMinor); break;
                case DEBT_PAYMENT: debt = Math.addExact(debt, event.amountMinor); break;
            }
        }
        return new Summary(income, expenses, savings, debt);
    }

    public static final class Comparison {
        public final long deltaMinor;
        /** Empty if previous spending is zero: a percentage change would be undefined. */
        public final Optional<BigDecimal> percentageChange;
        private Comparison(long current, long previous) {
            deltaMinor = Math.subtractExact(current, previous);
            percentageChange = previous == 0 ? Optional.empty() : Optional.of(
                    BigDecimal.valueOf(deltaMinor).multiply(BigDecimal.valueOf(100))
                            .divide(BigDecimal.valueOf(previous), 2, RoundingMode.HALF_UP));
        }
    }

    public static Comparison compareExpenses(long current, long previous) {
        if (current < 0 || previous < 0) throw new IllegalArgumentException("Spending cannot be negative");
        return new Comparison(current, previous);
    }

    /** Caller must supply equally long, non-overlapping recorded-data windows. */
    public static String spendingChangeInsight(long current, long previous, String currency) {
        Comparison comparison = compareExpenses(current, previous);
        FinanceMath.precision(currency);
        if (current == 0 && previous == 0) return "";
        if (comparison.deltaMinor == 0) return "Recorded spending matches the preceding equal-length period.";
        long difference = comparison.deltaMinor < 0 ? Math.negateExact(comparison.deltaMinor) : comparison.deltaMinor;
        return "Recorded spending is " + FinanceMath.formatMoney(difference, currency)
                + (comparison.deltaMinor > 0 ? " higher" : " lower")
                + " than the preceding equal-length period.";
    }

    /** Flags an expense only against at least three earlier same-currency expenses. */
    public static boolean isUnusualExpense(long amount, List<Long> previousAmounts) {
        if (amount <= 0) throw new IllegalArgumentException("Expense must be positive");
        if (previousAmounts.size() < 3) return false;
        List<Long> sorted = new ArrayList<>(previousAmounts);
        for (Long value : sorted) if (value == null || value <= 0)
            throw new IllegalArgumentException("Historical expenses must be positive");
        Collections.sort(sorted);
        int middle = sorted.size() / 2;
        BigDecimal median = BigDecimal.valueOf(sorted.get(middle));
        if (sorted.size() % 2 == 0) median = median.add(BigDecimal.valueOf(sorted.get(middle - 1)))
                .divide(BigDecimal.valueOf(2));
        return BigDecimal.valueOf(amount).compareTo(median.multiply(BigDecimal.valueOf(3))) > 0;
    }
}
