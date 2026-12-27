package com.example.financebuddy.data;

import com.example.financebuddy.data.entity.*;
import java.time.LocalDate;
import java.util.*;

/** Pure wallet arithmetic over posted rows (checked long arithmetic, minor units). */
public final class WalletMath {
    private WalletMath() {}

    /**
     * Balance per wallet id = opening balance + income − expenses − debt payments + transfers in − transfers out.
     * Voided rows are ignored. Transfer fees are ordinary expenses of the sending wallet.
     * v9: saving for a goal is a reservation inside the wallet, so it no longer changes a balance (see {@link #reserved}).
     */
    public static Map<Long, Long> balances(List<Account> accounts, List<Income> income, List<LedgerTransaction> expenses,
                                           List<DebtPayment> payments, List<Transfer> transfers) {
        Map<Long, Long> result = new LinkedHashMap<>();
        for (Account a : accounts) result.put(a.id, a.openingBalanceMinor);
        for (Income i : income) if ("POSTED".equals(i.status)) add(result, i.accountId, i.amountMinor);
        for (LedgerTransaction t : expenses) if ("POSTED".equals(t.status)) add(result, t.accountId, Math.negateExact(t.amountMinor));
        for (DebtPayment p : payments) add(result, p.accountId, Math.negateExact(p.amountMinor));
        for (Transfer t : transfers) if ("POSTED".equals(t.status)) {
            add(result, t.fromAccountId, Math.negateExact(t.amountMinor));
            add(result, t.toAccountId, t.amountMinor);
        }
        return result;
    }

    /** v9: money reserved per wallet id (active reservations; releases are negative rows). Wallets with none are absent. */
    public static Map<Long, Long> reserved(List<Reservation> reservations) {
        Map<Long, Long> result = new LinkedHashMap<>();
        for (Reservation r : reservations)
            if (Reservation.ACTIVE.equals(r.status)) result.put(r.accountId, Math.addExact(result.getOrDefault(r.accountId, 0L), r.amountMinor));
        return result;
    }

    /** v9: what can be used from one wallet: its balance less what is reserved in it, never below 0. */
    public static long free(long balance, long reserved) {
        return Math.max(0, Math.subtractExact(balance, Math.max(0, reserved)));
    }

    /** How much of {@code reserved} a wallet can really hold: never more than its balance. Every screen shows this figure as "reserved". */
    public static long held(long balance, long reserved) {
        return Math.min(Math.max(0, reserved), Math.max(0, balance));
    }

    private static void add(Map<Long, Long> balances, Long accountId, long amount) {
        if (accountId == null || !balances.containsKey(accountId)) return;
        balances.put(accountId, Math.addExact(balances.get(accountId), amount));
    }

    /**
     * Provider names already used, A to Z, to suggest in forms. Names differing only in case count once, in the
     * fee band's spelling when there is one.
     */
    public static List<String> providers(List<Account> accounts, List<MobileMoneyFeeBand> bands) {
        Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);   // add() keeps the first spelling, so bands go first
        for (MobileMoneyFeeBand b : bands) names.add(b.provider.trim());
        for (Account a : accounts) names.add(a.provider.trim());
        names.remove("");
        return new ArrayList<>(names);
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
