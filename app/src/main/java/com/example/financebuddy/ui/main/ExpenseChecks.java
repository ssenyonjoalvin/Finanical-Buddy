package com.example.financebuddy.ui.main;

import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.BudgetCalculations;
import com.example.financebuddy.ui.FinanceViewModel;
import java.time.LocalDate;
import java.util.*;

/**
 * Plain-Java rules for recording an expense, shared by the full expense form and the quick-add sheet.
 * Hard rules (positive amount, valid wallet and category) stay in the repository; this class holds the
 * soft warning and the quick-add defaults. No Android types, so every rule is unit-tested.
 */
public final class ExpenseChecks {
    private ExpenseChecks() {}

    /** The categories a form offers: active ones, most recently used first, then by name. */
    public static List<Category> categoryChoices(FinanceViewModel.State data) {
        Map<Long, LedgerTransaction> last = new HashMap<>();
        for (LedgerTransaction t : data.transactions)
            if (t.globalCategoryId != null) last.merge(t.globalCategoryId, t, (a, b) -> LATEST.compare(a, b) >= 0 ? a : b);
        List<Category> result = new ArrayList<>();
        for (Category c : data.globalCategories) if (Category.ACTIVE.equals(c.status)) result.add(c);
        result.sort(Comparator.comparing((Category c) -> last.get(c.id), Comparator.nullsFirst(LATEST)).reversed().thenComparing(c -> c.nameKey));
        return result;
    }
    private static final Comparator<LedgerTransaction> LATEST = Comparator.comparing((LedgerTransaction t) -> t.date).thenComparing(t -> t.id);

    /** Active wallets of the currency. */
    public static List<Account> wallets(FinanceViewModel.State data, String currency) {
        List<Account> result = new ArrayList<>();
        for (Account a : data.accounts) if ("ACTIVE".equals(a.status) && a.currency.equals(currency)) result.add(a);
        return result;
    }

    /** The wallet of the newest expense in this currency if it is still active, else the first cash wallet, else the first wallet, else null. */
    public static Account defaultWallet(FinanceViewModel.State data, String currency) {
        List<Account> active = wallets(data, currency);
        if (active.isEmpty()) return null;
        LedgerTransaction newest = null;
        for (LedgerTransaction t : data.transactions)
            if (t.currency.equals(currency) && t.accountId != null
                    && (newest == null || t.date.compareTo(newest.date) > 0 || (t.date.equals(newest.date) && t.id > newest.id))) newest = t;
        if (newest != null) for (Account a : active) if (a.id == newest.accountId) return a;
        for (Account a : active) if (Account.CASH.equals(a.type)) return a;
        return active.get(0);
    }

    /** Cash recorded up to and including {@code day}: income less expenses, savings and debt payments (one expense may be left out, e.g. the one being edited). */
    public static long cashBefore(FinanceViewModel.State data, String currency, String day, Long excludedExpense) {
        long income = 0, expenses = 0, savings = 0, debtPayments = 0;
        for (Income i : data.income) if (i.currency.equals(currency) && i.date.compareTo(day) <= 0) income = Math.addExact(income, i.amountMinor);
        for (LedgerTransaction t : data.transactions)
            if (t.currency.equals(currency) && t.date.compareTo(day) <= 0 && (excludedExpense == null || t.id != excludedExpense)) expenses = Math.addExact(expenses, t.amountMinor);
        for (SavingsContribution c : data.contributions) if (c.currency.equals(currency) && c.date.compareTo(day) <= 0) savings = Math.addExact(savings, c.amountMinor);
        for (DebtPayment p : data.payments) if (p.currency.equals(currency) && p.date.compareTo(day) <= 0) debtPayments = Math.addExact(debtPayments, p.amountMinor);
        return BudgetCalculations.actualAvailable(income, expenses, savings, debtPayments);
    }

    /**
     * How much of {@code amount} is more than the cash recorded so far, or 0 when it fits. {@code old} is the expense being
     * edited (its amount is taken out first), or null. Only a warning: a genuine expense can always be saved.
     */
    public static long overCash(FinanceViewModel.State data, String currency, String day, long amount, LedgerTransaction old) {
        long cash = cashBefore(data, currency, day, old == null ? null : old.id);
        return amount > cash ? amount - Math.max(0, cash) : 0;
    }

    /** The date a quick expense may use: not in the future. */
    public static boolean allowedDate(LocalDate date, LocalDate today) { return !date.isAfter(today); }
}
