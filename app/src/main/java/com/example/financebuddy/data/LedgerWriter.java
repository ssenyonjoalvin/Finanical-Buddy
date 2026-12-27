package com.example.financebuddy.data;

import com.example.financebuddy.data.entity.*;

/**
 * The one place money rows are prepared before they are written, whoever writes them (forms, schedules,
 * scenario actuals, the daily checklist, transfers). Callers must already be inside a database transaction.
 *
 * Rules: every row has a wallet in its own currency; a new or re-categorised expense remembers its category's
 * name; income is linked to its source; voided rows are never edited; every change and void leaves an
 * audit entry with the before and after values.
 */
final class LedgerWriter {
    private LedgerWriter() {}

    static final String EXPENSES = "ledger_transactions", INCOME = "income", TRANSFERS = "transfers", ACCOUNTS = "accounts";

    /** Wallet for a payment method in a currency; created on first use (opening balance 0). */
    static long defaultAccount(FinanceDatabase db, String currency, String paymentMethod) {
        String name = SchemaV5.walletFor(paymentMethod);
        Account existing = db.dao().getAccountByName(name, currency);
        if (existing != null) return existing.id;
        Account account = new Account();
        account.name = name; account.currency = currency;
        account.type = name.equals("Mobile Money") ? Account.MOBILE_MONEY : name.equals("Bank") ? Account.BANK : Account.CASH;
        account.openingDate = java.time.LocalDate.now().toString();
        return db.dao().insertAccount(account);
    }

    /** Payment method shown on an expense, derived from its wallet type. */
    static String paymentMethodFor(Account account) {
        switch (account.type) {
            case Account.MOBILE_MONEY: return "Mobile Money";
            case Account.BANK: return "Bank transfer";
            case Account.CASH: return "Cash";
            default: return "Other";
        }
    }

    private static Long resolveAccount(FinanceDatabase db, Long accountId, Long previousAccountId, String currency, String paymentMethod) {
        if (accountId == null) return defaultAccount(db, currency, paymentMethod);
        Account account = db.dao().getAccount(accountId);
        if (account == null) throw new IllegalArgumentException("Wallet no longer exists");
        if (!account.currency.equals(currency)) throw new IllegalArgumentException("Choose a wallet in " + currency);
        // An archived wallet keeps its old rows but takes no new ones.
        if (!"ACTIVE".equals(account.status) && !accountId.equals(previousAccountId))
            throw new IllegalArgumentException(account.name + " is archived; restore it first");
        return accountId;
    }

    static void prepareExpense(FinanceDatabase db, LedgerTransaction t, LedgerTransaction before) {
        if (!"POSTED".equals(t.status)) throw new IllegalArgumentException("Only posted expenses can be saved");
        t.accountId = resolveAccount(db, t.accountId, before == null ? null : before.accountId, t.currency, t.paymentMethod);
        Account account = db.dao().getAccount(t.accountId);
        t.paymentMethod = paymentMethodFor(account);
        BudgetCategory line = t.categoryId == null ? null : db.dao().getCategory(t.categoryId);
        if (line != null) t.globalCategoryId = Categories.ofLine(db, line);   // the limit decides the category, so the two never disagree
        Category category = t.globalCategoryId == null ? null : db.dao().getGlobalCategory(t.globalCategoryId);
        if (t.globalCategoryId != null && category == null) throw new IllegalArgumentException("Category no longer exists");
        boolean categoryChanged = before == null || !java.util.Objects.equals(before.categoryId, t.categoryId) || !java.util.Objects.equals(before.globalCategoryId, t.globalCategoryId);
        if (categoryChanged) t.categoryNameSnapshot = category != null ? category.name : line != null ? line.name : "";
    }

    static long insertExpense(FinanceDatabase db, LedgerTransaction t) {
        prepareExpense(db, t, null);
        t.updatedAt = System.currentTimeMillis();
        return db.dao().insertTransaction(t);
    }

    static void updateExpense(FinanceDatabase db, LedgerTransaction t, String reason) {
        LedgerTransaction before = db.dao().getTransaction(t.id);
        if (before == null) throw new IllegalArgumentException("Expense no longer exists");
        if ("VOID".equals(before.status)) throw new IllegalArgumentException("A voided expense cannot be changed");
        t.voidedAt = before.voidedAt; t.voidReason = before.voidReason; t.status = before.status; t.importKey = before.importKey;
        prepareExpense(db, t, before);
        t.updatedAt = System.currentTimeMillis();
        db.dao().updateTransaction(t);
        audit(db, EXPENSES, t.id, "UPDATE", before, t, reason);
    }

    static void prepareIncome(FinanceDatabase db, Income i, Income before) {
        if (!"POSTED".equals(i.status)) throw new IllegalArgumentException("Only posted income can be saved");
        i.accountId = resolveAccount(db, i.accountId, before == null ? null : before.accountId, i.currency, "Cash");
        String name = i.source.trim();
        if (name.isEmpty()) { i.incomeSourceId = null; return; }
        IncomeSource source = db.dao().getIncomeSourceByName(name, i.currency);
        if (source == null) {
            source = new IncomeSource(); source.name = name; source.currency = i.currency;
            source.id = db.dao().insertIncomeSource(source);
        }
        i.incomeSourceId = source.id;
    }

    static long insertIncome(FinanceDatabase db, Income i) {
        prepareIncome(db, i, null);
        i.updatedAt = System.currentTimeMillis();
        return db.dao().insertIncome(i);
    }

    static void updateIncome(FinanceDatabase db, Income i, String reason) {
        Income before = db.dao().getIncome(i.id);
        if (before == null) throw new IllegalArgumentException("Income no longer exists");
        if ("VOID".equals(before.status)) throw new IllegalArgumentException("Voided income cannot be changed");
        i.voidedAt = before.voidedAt; i.voidReason = before.voidReason; i.status = before.status; i.importKey = before.importKey;
        prepareIncome(db, i, before);
        i.updatedAt = System.currentTimeMillis();
        db.dao().updateIncome(i);
        audit(db, INCOME, i.id, "UPDATE", before, i, reason);
    }

    static Long accountFor(FinanceDatabase db, Long accountId, String currency) {
        return resolveAccount(db, accountId, null, currency, "Cash");
    }

    static void audit(FinanceDatabase db, String table, long id, String action, Object before, Object after, String reason) {
        AuditEntry entry = new AuditEntry();
        entry.entityTable = table; entry.entityId = id; entry.action = action;
        entry.beforeJson = before == null ? "" : DailyScenarioRepository.json(before);
        entry.afterJson = after == null ? "" : DailyScenarioRepository.json(after);
        entry.reason = reason == null ? "" : reason;
        db.dao().insertAudit(entry);
    }
}
