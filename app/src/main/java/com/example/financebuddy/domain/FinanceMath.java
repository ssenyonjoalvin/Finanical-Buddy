package com.example.financebuddy.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.time.DayOfWeek;
import java.util.Currency;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

/** Financial calculations operate on integer minor units and never convert currencies. */
public final class FinanceMath {
    private FinanceMath() {}

    public static long parseMoney(String amount, String currencyCode) {
        int digits = precision(currencyCode);
        return new BigDecimal(amount.trim()).movePointRight(digits)
                .setScale(0, RoundingMode.UNNECESSARY).longValueExact();
    }

    public static String formatMoney(long minorUnits, String currencyCode) {
        Currency currency = Currency.getInstance(currencyCode);
        NumberFormat format = NumberFormat.getCurrencyInstance(Locale.getDefault());
        format.setCurrency(currency);
        format.setMinimumFractionDigits(precision(currencyCode));
        format.setMaximumFractionDigits(precision(currencyCode));
        return format.format(BigDecimal.valueOf(minorUnits, precision(currencyCode)));
    }

    public static int precision(String currencyCode) {
        int digits = Currency.getInstance(currencyCode).getDefaultFractionDigits();
        if (digits < 0) throw new IllegalArgumentException("Currency must have a defined minor unit");
        return digits;
    }

    public static long available(long income, long expenses, long savings, long debtPayments) {
        nonNegative(income, expenses, savings, debtPayments);
        return Math.subtractExact(Math.subtractExact(Math.subtractExact(income, expenses), savings), debtPayments);
    }

    /** Percent is a human percentage, e.g. 25 means 25%; rounds half up to a minor unit. */
    public static long allocatePercent(long income, BigDecimal percent) {
        nonNegative(income);
        if (percent == null || percent.signum() < 0 || percent.compareTo(BigDecimal.valueOf(100)) > 0)
            throw new IllegalArgumentException("Percentage must be between 0 and 100");
        return BigDecimal.valueOf(income).multiply(percent).divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP).longValueExact();
    }

    public static boolean allocationsFit(long income, long... allocations) {
        nonNegative(income);
        long total = 0;
        for (long allocation : allocations) { nonNegative(allocation); total = Math.addExact(total, allocation); }
        return total <= income;
    }

    /** Uncapped percentage, allowing overspending to remain visible. Zero target has no progress. */
    public static BigDecimal progress(long current, long target) {
        nonNegative(current, target);
        if (target == 0) return BigDecimal.ZERO;
        return BigDecimal.valueOf(current).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(target), 2, RoundingMode.HALF_UP);
    }

    public static long repay(long outstanding, long payment) {
        nonNegative(outstanding);
        positive(payment);
        if (payment > outstanding) throw new IllegalArgumentException("Payment exceeds outstanding balance");
        return outstanding - payment;
    }

    public static long contribute(long balance, long contribution) {
        nonNegative(balance);
        positive(contribution);
        return Math.addExact(balance, contribution);
    }

    public static long withdraw(long balance, long withdrawal) {
        nonNegative(balance);
        positive(withdrawal);
        if (withdrawal > balance) throw new IllegalArgumentException("Withdrawal exceeds savings balance");
        return balance - withdrawal;
    }

    /** Fixed monthly payment estimate; annual rate is a percentage; interest rounds monthly. */
    public static OptionalInt debtFreeMonths(long outstanding, long monthlyPayment, BigDecimal annualRate) {
        nonNegative(outstanding, monthlyPayment);
        if (annualRate == null || annualRate.signum() < 0) throw new IllegalArgumentException("Negative interest rate");
        if (outstanding == 0) return OptionalInt.of(0);
        if (monthlyPayment == 0) return OptionalInt.empty();
        if (annualRate.signum() == 0) {
            long months = outstanding / monthlyPayment + (outstanding % monthlyPayment == 0 ? 0 : 1);
            return months > Integer.MAX_VALUE ? OptionalInt.empty() : OptionalInt.of((int) months);
        }
        BigDecimal balance = BigDecimal.valueOf(outstanding);
        BigDecimal rate = annualRate.divide(BigDecimal.valueOf(1200), 20, RoundingMode.HALF_UP);
        for (int month = 1; month <= 1200; month++) {
            BigDecimal interest = balance.multiply(rate).setScale(0, RoundingMode.HALF_UP);
            if (interest.compareTo(BigDecimal.valueOf(monthlyPayment)) >= 0) return OptionalInt.empty();
            balance = balance.add(interest).subtract(BigDecimal.valueOf(monthlyPayment));
            if (balance.signum() <= 0) return OptionalInt.of(month);
        }
        return OptionalInt.empty();
    }

    /** Assumes the first future contribution is one month from asOf. */
    public static Optional<LocalDate> savingsCompletion(long current, long target, long monthlyContribution, LocalDate asOf) {
        nonNegative(current, target, monthlyContribution);
        if (current >= target) return Optional.of(asOf);
        if (monthlyContribution == 0) return Optional.empty();
        long remaining = target - current;
        long months = remaining / monthlyContribution + (remaining % monthlyContribution == 0 ? 0 : 1);
        return Optional.of(asOf.plusMonths(months));
    }

    public static DateRange month(LocalDate date) {
        YearMonth month = YearMonth.from(date);
        return new DateRange(month.atDay(1), month.atEndOfMonth());
    }

    public static DateRange week(LocalDate date) {
        LocalDate start = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return new DateRange(start, start.plusDays(6));
    }

    public static BigDecimal savingsRate(long income, long savings) {
        return progress(savings, income);
    }

    /** Days of data needed before day-to-day spending is extrapolated; earlier paces swing too much. */
    public static final int MIN_DAYS_FOR_PACE = 7;

    /** Linear projection of all recorded expenses (no scheduled bills known). */
    public static long projectedMonthEndBalance(long income, long expensesSoFar, LocalDate asOf) {
        return projectedMonthEndBalance(income, 0, expensesSoFar, 0, asOf);
    }

    /**
     * Month-end cash = income − (scheduled spending + day-to-day spending at its current pace).
     * Scheduled spending (recurring entries already recorded this month plus those still due before month-end)
     * counts once; only day-to-day spending is extrapolated by days in month ÷ days elapsed. This keeps rent paid
     * on the 1st from being multiplied by 30.
     */
    public static long projectedMonthEndBalance(long income, long scheduledSoFar, long discretionarySoFar,
                                                long scheduledStillDue, LocalDate asOf) {
        nonNegative(income, scheduledSoFar, discretionarySoFar, scheduledStillDue);
        long pace = BigDecimal.valueOf(discretionarySoFar).multiply(BigDecimal.valueOf(asOf.lengthOfMonth()))
                .divide(BigDecimal.valueOf(asOf.getDayOfMonth()), 0, RoundingMode.HALF_UP).longValueExact();
        long spending = Math.addExact(Math.addExact(scheduledSoFar, scheduledStillDue), pace);
        return Math.subtractExact(income, spending);
    }

    public static String categoryInsight(String category, long spent, long limit, long daysRemaining) {
        nonNegative(spent, limit, daysRemaining);
        if (limit == 0) return spent > 0 ? category + " has spending without an allocation." : "";
        BigDecimal usage = progress(spent, limit);
        if (spent > limit) return category + " is over budget. Review spending or reallocate funds.";
        if (usage.compareTo(BigDecimal.valueOf(80)) >= 0 && daysRemaining > 0)
            return category + " has used " + usage.stripTrailingZeros().toPlainString() + "% of its budget with " + daysRemaining + " days remaining.";
        return "";
    }

    private static void positive(long value) {
        if (value <= 0) throw new IllegalArgumentException("Amount must be positive");
    }

    private static void nonNegative(long... values) {
        for (long value : values) if (value < 0) throw new IllegalArgumentException("Amount must not be negative");
    }

    public static final class DateRange {
        public final LocalDate start;
        public final LocalDate end;
        public DateRange(LocalDate start, LocalDate end) {
            if (start == null || end == null || start.isAfter(end)) throw new IllegalArgumentException("Invalid date range");
            this.start = start; this.end = end;
        }
        public boolean contains(LocalDate date) { return !date.isBefore(start) && !date.isAfter(end); }
    }
}
