package com.example.financebuddy.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * Debt payoff estimate, month by month, in minor units. Each month every debt gets its minimum (a loan with a
 * fixed schedule gets its next installment), and whatever is left of the monthly budget goes to one target debt
 * chosen by the strategy. The budget stays the same every month — all minimums plus the extra — so a cleared
 * debt's minimum rolls over to the next target. Interest is reducing-balance: balance × annual rate ÷ 12, half-up.
 * An estimate only: real lenders may charge differently.
 */
public final class DebtPlanner {
    private DebtPlanner() {}

    public enum Strategy { SNOWBALL, AVALANCHE }
    public static final int MAX_MONTHS = 600;

    public static final class Debt {
        public final long id; public final String name; public final long balance; public final int annualBasisPoints; public final long minimum;
        /** Remaining fixed installments (principal, interest), oldest first; null for an ordinary debt. */
        public final List<long[]> schedule;
        public Debt(long id, String name, long balance, int annualBasisPoints, long minimum, List<long[]> schedule) {
            if (balance < 0 || minimum < 0 || annualBasisPoints < 0) throw new IllegalArgumentException("Debt amounts must not be negative");
            this.id = id; this.name = name; this.balance = balance; this.annualBasisPoints = annualBasisPoints; this.minimum = minimum;
            this.schedule = schedule == null ? null : Collections.unmodifiableList(new ArrayList<>(schedule));
        }
        boolean scheduled() { return schedule != null && !schedule.isEmpty(); }
        /** What this debt adds to the monthly budget. */
        long share() { return scheduled() ? schedule.get(0)[0] + schedule.get(0)[1] : minimum; }
    }

    public static final class Payoff {
        public final long id; public final String name; public final int month; public final long interest;
        Payoff(long id, String name, int month, long interest) { this.id = id; this.name = name; this.month = month; this.interest = interest; }
    }

    public static final class Result {
        /** Months until every debt is paid (when finished). */
        public final int months;
        public final long interest, paid, monthlyBudget;
        public final boolean finished;
        /** In the order the debts are cleared. */
        public final List<Payoff> payoffs;
        /** Debts whose minimum does not cover the first month's interest. */
        public final List<String> notCovered;
        /** Remaining total balance at the end of each month (for a chart or table). */
        public final List<Long> balances;
        Result(int months, long interest, long paid, long budget, boolean finished, List<Payoff> payoffs, List<String> notCovered, List<Long> balances) {
            this.months = months; this.interest = interest; this.paid = paid; this.monthlyBudget = budget; this.finished = finished;
            this.payoffs = payoffs; this.notCovered = notCovered; this.balances = balances;
        }
    }

    static long monthlyInterest(long balance, int annualBasisPoints) {
        return BigDecimal.valueOf(balance).multiply(BigDecimal.valueOf(annualBasisPoints))
                .divide(BigDecimal.valueOf(120_000), 0, RoundingMode.HALF_UP).longValueExact();
    }

    public static Result plan(List<Debt> debts, Strategy strategy, long extra) {
        if (extra < 0) throw new IllegalArgumentException("Extra payment must not be negative");
        int n = debts.size();
        long[] balance = new long[n], interestSoFar = new long[n];
        int[] step = new int[n];
        boolean[] done = new boolean[n];
        long budget = extra;
        List<String> notCovered = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Debt d = debts.get(i);
            balance[i] = d.balance; done[i] = d.balance == 0;
            budget = Math.addExact(budget, d.share());
            if (!d.scheduled() && d.balance > 0 && d.minimum <= monthlyInterest(d.balance, d.annualBasisPoints)) notCovered.add(d.name);
        }
        List<Payoff> payoffs = new ArrayList<>();
        List<Long> balances = new ArrayList<>();
        long totalInterest = 0, totalPaid = 0;
        int month = 0;
        while (month < MAX_MONTHS && !allDone(done)) {
            month++;
            long left = budget;
            // 1. interest, then the minimum (or the scheduled installment) on every open debt
            for (int i = 0; i < n; i++) {
                if (done[i]) continue;
                Debt d = debts.get(i);
                long due;
                if (d.scheduled() && step[i] < d.schedule.size()) {
                    long[] inst = d.schedule.get(step[i]++);
                    balance[i] = Math.addExact(balance[i], inst[1]);
                    interestSoFar[i] = Math.addExact(interestSoFar[i], inst[1]); totalInterest = Math.addExact(totalInterest, inst[1]);
                    due = Math.addExact(inst[0], inst[1]);
                } else {
                    long interest = monthlyInterest(balance[i], d.annualBasisPoints);
                    balance[i] = Math.addExact(balance[i], interest);
                    interestSoFar[i] = Math.addExact(interestSoFar[i], interest); totalInterest = Math.addExact(totalInterest, interest);
                    due = d.minimum;
                }
                long pay = Math.min(due, balance[i]);
                balance[i] -= pay; left -= pay; totalPaid = Math.addExact(totalPaid, pay);
            }
            // 2. the rest of the budget to the target, then the next one if it clears (ordinary debts only:
            //    a loan with a fixed schedule follows its schedule)
            for (int t = target(debts, balance, done, step, strategy); left > 0 && t >= 0; t = target(debts, balance, done, step, strategy)) {
                long pay = Math.min(left, balance[t]);
                balance[t] -= pay; left -= pay; totalPaid = Math.addExact(totalPaid, pay);
                if (balance[t] > 0) break;
                done[t] = true; payoffs.add(new Payoff(debts.get(t).id, debts.get(t).name, month, interestSoFar[t]));
            }
            long remaining = 0;
            for (int i = 0; i < n; i++) {
                if (!done[i] && balance[i] == 0) { done[i] = true; payoffs.add(new Payoff(debts.get(i).id, debts.get(i).name, month, interestSoFar[i])); }
                remaining = Math.addExact(remaining, balance[i]);
            }
            balances.add(remaining);
        }
        return new Result(month, totalInterest, totalPaid, budget, allDone(done), payoffs, notCovered, balances);
    }

    private static boolean allDone(boolean[] done) { for (boolean d : done) if (!d) return false; return true; }

    /** Snowball: smallest balance first. Avalanche: highest rate first, then smallest balance. Ties by name. */
    private static int target(List<Debt> debts, long[] balance, boolean[] done, int[] step, Strategy s) {
        int best = -1;
        for (int i = 0; i < debts.size(); i++) {
            Debt d = debts.get(i);
            if (done[i] || balance[i] == 0 || (d.scheduled() && step[i] < d.schedule.size())) continue;
            if (best < 0 || better(debts.get(i), balance[i], debts.get(best), balance[best], s)) best = i;
        }
        return best;
    }
    private static boolean better(Debt a, long ba, Debt b, long bb, Strategy s) {
        if (s == Strategy.AVALANCHE && a.annualBasisPoints != b.annualBasisPoints) return a.annualBasisPoints > b.annualBasisPoints;
        if (ba != bb) return ba < bb;
        return a.name.compareToIgnoreCase(b.name) < 0;
    }
}
