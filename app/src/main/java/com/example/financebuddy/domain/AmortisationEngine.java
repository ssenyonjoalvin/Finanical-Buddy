package com.example.financebuddy.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Loan schedules and repayment splits (stage 3.2, spec §7, audit A.3(5)). Pure: no Android, no database.
 * Money is in integer minor units; rates are BigDecimal (DECIMAL128); arithmetic on money is checked.
 */
public final class AmortisationEngine {
    private AmortisationEngine() {}

    public static final String REDUCING = "REDUCING", FLAT = "FLAT", FIXED_FEE = "FIXED_FEE";
    private static final MathContext MC = MathContext.DECIMAL128;

    public static final class Terms {
        public final String method, frequency;
        public final long principal, financeFee, upfrontFee;
        /** Basis points: per year for REDUCING, per installment for FLAT, unused for FIXED_FEE. */
        public final int rateBasisPoints, count;
        public final LocalDate firstDue;
        public Terms(String method, long principal, int rateBasisPoints, int count, String frequency, LocalDate firstDue, long financeFee, long upfrontFee) {
            if (principal <= 0) throw new IllegalArgumentException("Loan amount must be positive");
            if (rateBasisPoints < 0 || financeFee < 0 || upfrontFee < 0) throw new IllegalArgumentException("Rates and fees must not be negative");
            if (count < 1 || count > 600) throw new IllegalArgumentException("Number of installments must be 1–600");
            if (!"MONTHLY".equals(frequency) && !"WEEKLY".equals(frequency)) throw new IllegalArgumentException("Installments are monthly or weekly");
            if (!REDUCING.equals(method) && !FLAT.equals(method) && !FIXED_FEE.equals(method)) throw new IllegalArgumentException("Choose a loan type");
            if (FIXED_FEE.equals(method) && count != 1) throw new IllegalArgumentException("A fixed-fee loan is repaid in one installment");
            if (firstDue == null) throw new IllegalArgumentException("First due date is required");
            this.method = method; this.principal = principal; this.rateBasisPoints = rateBasisPoints; this.count = count;
            this.frequency = frequency; this.firstDue = firstDue; this.financeFee = financeFee; this.upfrontFee = upfrontFee;
        }
        int periodsPerYear() { return "WEEKLY".equals(frequency) ? 52 : 12; }
    }

    public static final class Installment {
        public final int number;
        public final LocalDate due;
        public final long principal, interest, balanceAfter;
        public Installment(int number, LocalDate due, long principal, long interest, long balanceAfter) {
            this.number = number; this.due = due; this.principal = principal; this.interest = interest; this.balanceAfter = balanceAfter;
        }
        public long total() { return Math.addExact(principal, interest); }
    }

    public static final class Schedule {
        public final List<Installment> installments;
        public final long totalInterest, totalRepaid;
        /** True cost as a yearly rate (periodic IRR × periods per year), fees included. Percent, 2 decimals. */
        public final BigDecimal aprPercent;
        Schedule(List<Installment> installments, long totalInterest, long totalRepaid, BigDecimal aprPercent) {
            this.installments = Collections.unmodifiableList(installments);
            this.totalInterest = totalInterest; this.totalRepaid = totalRepaid; this.aprPercent = aprPercent;
        }
    }

    public static Schedule schedule(Terms t) {
        List<Installment> rows = new ArrayList<>();
        switch (t.method) {
            case FIXED_FEE:
                rows.add(new Installment(1, t.firstDue, t.principal, t.financeFee, 0));
                break;
            case FLAT: {
                // "3 % per month flat": the same interest on the original amount every period.
                long interest = BigDecimal.valueOf(t.principal).multiply(BigDecimal.valueOf(t.rateBasisPoints))
                        .divide(BigDecimal.valueOf(10_000), 0, RoundingMode.HALF_UP).longValueExact();
                long level = ceilDiv(Math.addExact(t.principal, Math.multiplyExact(interest, (long) t.count)), t.count);
                level(rows, t, level, balance -> interest);
                break;
            }
            default: {
                BigDecimal r = BigDecimal.valueOf(t.rateBasisPoints).divide(BigDecimal.valueOf(10_000L * t.periodsPerYear()), MC);
                long level = r.signum() == 0 ? ceilDiv(t.principal, t.count)
                        : BigDecimal.valueOf(t.principal).multiply(r, MC)
                            .divide(BigDecimal.ONE.subtract(BigDecimal.ONE.divide(BigDecimal.ONE.add(r).pow(t.count, MC), MC)), MC)
                            .setScale(0, RoundingMode.UP).longValueExact();
                level(rows, t, level, balance -> BigDecimal.valueOf(balance).multiply(r, MC).setScale(0, RoundingMode.HALF_UP).longValueExact());
            }
        }
        long interest = 0, repaid = 0;
        for (Installment row : rows) { interest = Math.addExact(interest, row.interest); repaid = Math.addExact(repaid, row.total()); }
        return new Schedule(rows, interest, repaid, apr(t, rows));
    }

    private interface InterestRule { long interest(long balance); }

    /** Level installments; the last one (or the one that clears the balance) absorbs the rounding residue. */
    private static void level(List<Installment> rows, Terms t, long level, InterestRule rule) {
        long balance = t.principal;
        for (int k = 1; k <= t.count && balance > 0; k++) {
            long interest = rule.interest(balance);
            if (k == 1 && level <= interest)
                throw new IllegalArgumentException("NON_AMORTISING: an installment of " + level + " does not cover the interest of " + interest + "; the loan would never be repaid");
            long principal = Math.subtractExact(level, interest);
            if (k == t.count || principal >= balance) principal = balance;
            balance = Math.subtractExact(balance, principal);
            rows.add(new Installment(k, RecurrenceEngine.occurrence(t.firstDue, t.frequency, k - 1), principal, interest, balance));
        }
    }

    /**
     * Periodic internal rate of return of: money received (principal − upfront fee) now, installments one period
     * apart afterwards; times periods per year. Newton's method from 0 converges monotonically here (the present
     * value is convex and decreasing in the rate). Stops when the step is below 1e-10, at most 100 iterations.
     */
    static BigDecimal apr(Terms t, List<Installment> rows) {
        BigDecimal received = BigDecimal.valueOf(Math.subtractExact(t.principal, t.upfrontFee));
        if (received.signum() <= 0) throw new IllegalArgumentException("Fees must be less than the loan amount");
        BigDecimal i = BigDecimal.ZERO, tolerance = new BigDecimal("1e-10");
        for (int iteration = 0; iteration < 100; iteration++) {
            BigDecimal f = received, slope = BigDecimal.ZERO, growth = BigDecimal.ONE.add(i);
            for (int k = 0; k < rows.size(); k++) {
                BigDecimal amount = BigDecimal.valueOf(rows.get(k).total()), discount = growth.pow(k + 1, MC);
                f = f.subtract(amount.divide(discount, MC));
                slope = slope.add(amount.multiply(BigDecimal.valueOf(k + 1)).divide(discount.multiply(growth, MC), MC));
            }
            if (slope.signum() == 0) break;
            BigDecimal step = f.negate().divide(slope, MC);
            i = i.add(step);
            if (step.abs().compareTo(tolerance) < 0) break;
        }
        return i.multiply(BigDecimal.valueOf(100L * t.periodsPerYear())).setScale(2, RoundingMode.HALF_UP);
    }

    /** How a repayment divides into interest and principal. */
    public static final class Split {
        public final long interest, principal;
        Split(long interest, long principal) { this.interest = interest; this.principal = principal; }
    }

    /**
     * Splits a repayment by walking the schedule in order, interest before principal for each installment, starting
     * after what earlier repayments covered. Interest is owed only for installments due on or before the payment
     * date plus the current one; paying further ahead reduces principal only. A payment covering only interest is
     * accepted. More than everything owed is refused.
     */
    public static Split split(List<Installment> schedule, long interestPaid, long principalPaid, LocalDate date, long amount) {
        if (amount <= 0) throw new IllegalArgumentException("Payment must be positive");
        long remaining = amount, interest = 0, principal = 0, cumulativeInterest = 0, cumulativePrincipal = 0;
        boolean currentSeen = false;
        for (Installment row : schedule) {
            boolean owesInterest = !row.due.isAfter(date) || !currentSeen;
            if (row.due.isAfter(date)) currentSeen = true;
            cumulativeInterest = Math.addExact(cumulativeInterest, row.interest);
            cumulativePrincipal = Math.addExact(cumulativePrincipal, row.principal);
            if (owesInterest) {
                long unpaid = clamp(cumulativeInterest - Math.addExact(interestPaid, interest), row.interest);
                long take = Math.min(remaining, unpaid);
                interest += take; remaining -= take;
            }
            long unpaid = clamp(cumulativePrincipal - Math.addExact(principalPaid, principal), row.principal);
            long take = Math.min(remaining, unpaid);
            principal += take; remaining -= take;
            if (remaining == 0) break;
        }
        if (remaining > 0) throw new IllegalArgumentException("Payment is more than what is owed on this loan");
        return new Split(interest, principal);
    }

    private static long clamp(long value, long max) { return Math.max(0, Math.min(value, max)); }
    private static long ceilDiv(long a, long b) { return Math.floorDiv(Math.addExact(a, b - 1), b); }
}
