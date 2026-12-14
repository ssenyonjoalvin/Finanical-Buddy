package com.example.financebuddy.data;

import com.example.financebuddy.data.entity.*;
import java.time.LocalDate;
import java.util.*;

/** Pure wallet arithmetic over posted rows (checked long arithmetic, minor units). */
public final class WalletMath {
    private WalletMath() {}

    /**
     * Balance per wallet id = opening balance + income − expenses − debt payments − savings moved to goals
     * (a withdrawal is negative, so it returns) + transfers in − transfers out. Voided rows are ignored.
     * Transfer fees are ordinary expenses of the sending wallet.
     */
    public static Map<Long, Long> balances(List<Account> accounts, List<Income> income, List<LedgerTransaction> expenses,
                                           List<DebtPayment> payments, List<SavingsContribution> savings, List<Transfer> transfers) {
        Map<Long, Long> result = new LinkedHashMap<>();
        for (Account a : accounts) result.put(a.id, a.openingBalanceMinor);
        for (Income i : income) if ("POSTED".equals(i.status)) add(result, i.accountId, i.amountMinor);
        for (LedgerTransaction t : expenses) if ("POSTED".equals(t.status)) add(result, t.accountId, Math.negateExact(t.amountMinor));
        for (DebtPayment p : payments) add(result, p.accountId, Math.negateExact(p.amountMinor));
        for (SavingsContribution c : savings) add(result, c.accountId, Math.negateExact(c.amountMinor));
        for (Transfer t : transfers) if ("POSTED".equals(t.status)) {
            add(result, t.fromAccountId, Math.negateExact(t.amountMinor));
            add(result, t.toAccountId, t.amountMinor);
        }
        return result;
    }

    private static void add(Map<Long, Long> balances, Long accountId, long amount) {
        if (accountId == null || !balances.containsKey(accountId)) return;
        balances.put(accountId, Math.addExact(balances.get(accountId), amount));
    }

    /**
     * The fee the user recorded for this provider, operation and amount, from the newest band in effect on
     * {@code date}; empty when no band covers it (the app never guesses a tariff).
     */
    public static Optional<Long> suggestFee(List<MobileMoneyFeeBand> bands, String provider, String operation, String currency,
                                            long amountMinor, LocalDate date) {
        MobileMoneyFeeBand best = null;
        for (MobileMoneyFeeBand b : bands) {
            if (!b.provider.equalsIgnoreCase(provider == null ? "" : provider.trim()) || !b.operation.equals(operation) || !b.currency.equals(currency)) continue;
            if (amountMinor < b.minAmountMinor || amountMinor > b.maxAmountMinor || LocalDate.parse(b.effectiveFrom).isAfter(date)) continue;
            if (best == null || b.effectiveFrom.compareTo(best.effectiveFrom) > 0) best = b;
        }
        return best == null ? Optional.empty() : Optional.of(best.feeMinor);
    }
}
