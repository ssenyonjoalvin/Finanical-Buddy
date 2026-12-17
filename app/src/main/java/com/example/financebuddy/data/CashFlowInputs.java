package com.example.financebuddy.data;

import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.CashFlow;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

/** Turns stored records into the cash-flow engine's inputs (stage 3.5). Reads only; never writes. */
public final class CashFlowInputs {
    private CashFlowInputs() {}

    /** L: the sum of today's balances of active, liquid wallets in {@code currency} (cash, mobile money, current accounts). */
    public static long liquid(List<Account> accounts, Map<Long, Long> balances, String currency) {
        long total = 0;
        for (Account a : accounts)
            if (a.liquid && "ACTIVE".equals(a.status) && a.currency.equals(currency))
                total = Math.addExact(total, balances.getOrDefault(a.id, a.openingBalanceMinor));
        return total;
    }

    /** v9: free to use: per active liquid wallet in {@code currency}, balance less reserved (never below 0), summed. */
    public static long free(List<Account> accounts, Map<Long, Long> balances, Map<Long, Long> reserved, String currency) {
        long total = 0;
        for (Account a : accounts)
            if (a.liquid && "ACTIVE".equals(a.status) && a.currency.equals(currency))
                total = Math.addExact(total, WalletMath.free(balances.getOrDefault(a.id, a.openingBalanceMinor), reserved.getOrDefault(a.id, 0L)));
        return total;
    }

    /**
     * What is still owed on each active debt with a repayment schedule: payments so far are taken off the
     * installments in order; any part of an installment that is overdue is due on {@code from}.
     */
    public static List<CashFlow.Event> debtInstallments(List<Debt> debts, List<DebtInstallment> installments, List<DebtPayment> payments,
                                                        String currency, LocalDate from) {
        List<CashFlow.Event> result = new ArrayList<>();
        for (Debt debt : debts) {
            if (!"ACTIVE".equals(debt.status) || !debt.currency.equals(currency) || debt.outstandingMinor <= 0) continue;
            List<DebtInstallment> schedule = new ArrayList<>();
            for (DebtInstallment i : installments) if (i.debtId == debt.id) schedule.add(i);
            schedule.sort(Comparator.comparingInt(i -> i.number));
            long paid = 0;
            for (DebtPayment p : payments) if (p.debtId == debt.id) paid = Math.addExact(paid, p.amountMinor);
            for (DebtInstallment i : schedule) {
                long total = Math.addExact(i.principalMinor, i.interestMinor), covered = Math.min(paid, total);
                paid -= covered;
                if (covered == total) continue;
                LocalDate due = LocalDate.parse(i.dueDate);
                result.add(new CashFlow.Event(due.isBefore(from) ? from : due, debt.creditor, total - covered));
            }
        }
        return result;
    }

    /** Active debts in {@code currency} with no repayment schedule: the check cannot date their payments, so the screen names them. */
    public static List<String> debtsWithoutSchedule(List<Debt> debts, List<DebtInstallment> installments, String currency) {
        Set<Long> scheduled = new HashSet<>(); for (DebtInstallment i : installments) scheduled.add(i.debtId);
        List<String> names = new ArrayList<>();
        for (Debt d : debts) if ("ACTIVE".equals(d.status) && d.currency.equals(currency) && d.outstandingMinor > 0 && !scheduled.contains(d.id)) names.add(d.creditor);
        return names;
    }

    /**
     * G: each active goal's monthly contribution, due on the 1st of each month after {@code from} up to
     * {@code to}, until what is left of the goal is covered.
     */
    public static List<CashFlow.Event> goalContributions(List<SavingsGoal> goals, String currency, LocalDate from, LocalDate to) {
        List<CashFlow.Event> result = new ArrayList<>();
        for (SavingsGoal g : goals) {
            if (!"ACTIVE".equals(g.status) || !g.currency.equals(currency) || g.monthlyContributionMinor <= 0) continue;
            long left = Math.max(0, g.targetMinor - g.currentMinor);
            for (YearMonth m = YearMonth.from(from).plusMonths(1); left > 0 && !m.atDay(1).isAfter(to); m = m.plusMonths(1)) {
                long amount = Math.min(left, g.monthlyContributionMinor);
                result.add(new CashFlow.Event(m.atDay(1), g.name, amount));
                left -= amount;
            }
        }
        return result;
    }
}
