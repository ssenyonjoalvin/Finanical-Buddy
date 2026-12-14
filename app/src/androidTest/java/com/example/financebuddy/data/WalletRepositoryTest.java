package com.example.financebuddy.data;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.example.financebuddy.data.entity.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import java.util.*;
import static org.junit.Assert.*;

/** Phase 2: wallets, void instead of delete, audit log, transfers with fees, income sources, backup format 5. */
@RunWith(AndroidJUnit4.class)
public class WalletRepositoryTest {
    private FinanceDatabase db;
    private FinanceRepository repository;
    private FinanceDao dao;

    @Before public void open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FinanceDatabase.class).allowMainThreadQueries().build();
        repository = new FinanceRepository(db);
        dao = db.dao();
    }
    @After public void close() { db.close(); }

    private LedgerTransaction expense(long amount, String method) {
        LedgerTransaction t = new LedgerTransaction(); t.amountMinor = amount; t.currency = "UGX"; t.date = "2026-12-10";
        t.description = "Test"; t.paymentMethod = method; t.id = repository.saveTransaction(t); return dao.getTransaction(t.id);
    }
    private long wallet(String name, String type, long opening) {
        Account a = new Account(); a.name = name; a.type = type; a.currency = "UGX"; a.openingDate = "2026-12-01"; a.openingBalanceMinor = opening;
        return repository.saveAccount(a);
    }
    private Map<Long, Long> balances() {
        return WalletMath.balances(dao.getAccounts(), dao.getIncome(), dao.getTransactions(), dao.getDebtPayments(), dao.getContributions(), dao.getTransfers());
    }

    @Test public void everyExpenseGetsAWalletMatchingItsPaymentMethod() {
        LedgerTransaction cash = expense(14000, "Cash"), momo = expense(5000, "Mobile Money"), card = expense(9000, "Debit card");
        assertEquals("Cash", dao.getAccount(cash.accountId).name);
        assertEquals("Mobile Money", dao.getAccount(momo.accountId).name);
        assertEquals("Bank", dao.getAccount(card.accountId).name);
        assertEquals(3, dao.getAccounts().size());
        assertEquals(cash.accountId, expense(1000, "Other").accountId);       // "Other" goes to Cash; no duplicate wallet
    }

    @Test public void walletMustMatchCurrencyAndArchivedWalletTakesNoNewEntries() {
        Account usd = new Account(); usd.name = "Dollar cash"; usd.currency = "USD"; usd.openingDate = "2026-12-01";
        long usdId = repository.saveAccount(usd);
        LedgerTransaction t = new LedgerTransaction(); t.amountMinor = 100; t.currency = "UGX"; t.date = "2026-12-10"; t.accountId = usdId;
        try { repository.saveTransaction(t); fail("currency mismatch"); } catch (IllegalArgumentException expected) { }
        long momo = wallet("MTN", Account.MOBILE_MONEY, 0);
        LedgerTransaction used = expense(2000, "Cash"); used.accountId = momo; repository.saveTransaction(used);
        repository.archiveOrDeleteAccount(momo);
        assertEquals("ARCHIVED", dao.getAccount(momo).status);               // in use → archived, not deleted
        LedgerTransaction next = new LedgerTransaction(); next.amountMinor = 100; next.currency = "UGX"; next.date = "2026-12-11"; next.accountId = momo;
        try { repository.saveTransaction(next); fail("archived wallet"); } catch (IllegalArgumentException expected) { }
        repository.archiveOrDeleteAccount(usdId);
        assertNull(dao.getAccount(usdId));                                    // unused → deleted
    }

    @Test public void voidKeepsHistoryLeavesTotalsAndIsAudited() {
        LedgerTransaction t = expense(14000, "Cash");
        repository.voidTransaction(t.id, "Entered twice");
        assertTrue(dao.getTransactions().isEmpty());
        LedgerTransaction voided = dao.getTransaction(t.id);
        assertEquals("VOID", voided.status); assertEquals("Entered twice", voided.voidReason); assertNotNull(voided.voidedAt);
        List<AuditEntry> audit = dao.getAuditFor("ledger_transactions", t.id);
        assertEquals(1, audit.size()); assertEquals("VOID", audit.get(0).action); assertTrue(audit.get(0).beforeJson.contains("\"POSTED\""));
        voided.amountMinor = 1; voided.status = "POSTED";
        try { repository.saveTransaction(voided); fail("voided rows cannot be edited"); } catch (IllegalArgumentException expected) { }
        try { repository.voidTransaction(expense(1, "Cash").id, " "); fail("a reason is required"); } catch (IllegalArgumentException expected) { }
        assertEquals(14000, dao.getTransaction(t.id).amountMinor);
    }

    @Test public void editsAreAuditedAndCategoryRenameKeepsTheRecordedName() {
        Budget b = new Budget(); b.name = "December"; b.currency = "UGX"; b.startDate = "2026-12-01"; b.endDate = "2026-12-31"; b.incomeMinor = 100000;
        b.id = repository.saveBudget(b);
        BudgetCategory c = new BudgetCategory(); c.budgetId = b.id; c.name = "Transport"; c.limitMinor = 50000; c.id = repository.saveCategory(c);
        LedgerTransaction t = new LedgerTransaction(); t.amountMinor = 14000; t.currency = "UGX"; t.date = "2026-12-10"; t.budgetId = b.id; t.categoryId = c.id;
        t.id = repository.saveTransaction(t);
        c.name = "Travel"; repository.saveCategory(c);
        assertEquals("Transport", dao.getTransaction(t.id).categoryNameSnapshot);
        LedgerTransaction edit = dao.getTransaction(t.id); edit.amountMinor = 15000; repository.saveTransaction(edit);
        List<AuditEntry> audit = dao.getAuditFor("ledger_transactions", t.id);
        assertEquals("UPDATE", audit.get(0).action);
        assertTrue(audit.get(0).beforeJson.contains("14000")); assertTrue(audit.get(0).afterJson.contains("15000"));
    }

    @Test public void incomeIsLinkedToItsSourceAndCanBeVoided() {
        Income salary = new Income(); salary.amountMinor = 1500000; salary.currency = "UGX"; salary.date = "2026-12-01"; salary.source = " Salary ";
        long id = repository.saveIncome(salary);
        Income again = new Income(); again.amountMinor = 1500000; again.currency = "UGX"; again.date = "2027-01-01"; again.source = "Salary";
        repository.saveIncome(again);
        assertEquals(1, dao.getIncomeSources().size());
        assertEquals((long) dao.getIncome(id).incomeSourceId, dao.getIncomeSources().get(0).id);
        repository.saveIncomeSourceExpectations(dao.getIncomeSources().get(0).id, "SALARY", 1400000, 1500000, 1600000);
        try { repository.saveIncomeSourceExpectations(dao.getIncomeSources().get(0).id, "SALARY", 2, 1, 3); fail(); } catch (IllegalArgumentException expected) { }
        repository.voidIncome(id, "Wrong month");
        assertEquals(1, dao.getIncome().size());
    }

    /** Stage 2.5 "done when": transfer and fee are atomic. */
    @Test public void transferMovesMoneyWithItsFeeAtomicallyAndOnlyOnce() {
        long momo = wallet("MTN", Account.MOBILE_MONEY, 300000), cash = wallet("Pocket", Account.CASH, 0);
        long id = repository.recordTransfer(momo, cash, 100000, 2500, "2026-12-10", "Withdraw at agent", "ref-1");
        assertEquals(id, repository.recordTransfer(momo, cash, 100000, 2500, "2026-12-10", "Withdraw at agent", "ref-1"));   // retried tap
        assertEquals(1, dao.getTransfers().size());
        Transfer transfer = dao.getTransfer(id);
        LedgerTransaction fee = dao.getTransaction(transfer.feeTransactionId);
        assertEquals(2500, fee.amountMinor); assertEquals(momo, (long) fee.accountId);
        assertEquals(1, dao.getTransactions().size());                       // the fee is the only expense; the transfer is not
        assertTrue(dao.getIncome().isEmpty());                               // and not income either
        assertEquals(197500L, (long) balances().get(momo));                  // 300,000 − 100,000 − 2,500
        assertEquals(100000L, (long) balances().get(cash));
        try { repository.voidTransaction(fee.id, "x"); fail("void the transfer, not its fee"); } catch (IllegalArgumentException expected) { }
        repository.voidTransfer(id, "Agent reversed it");
        assertEquals(300000L, (long) balances().get(momo));
        assertEquals(0L, (long) balances().get(cash));
        assertEquals("VOID", dao.getTransaction(fee.id).status);
    }

    @Test public void failedTransferWritesNothing() {
        long momo = wallet("MTN", Account.MOBILE_MONEY, 0), cash = wallet("Pocket", Account.CASH, 0);
        repository.archiveOrDeleteAccount(cash);   // unused → deleted
        try { repository.recordTransfer(momo, cash, 1000, 500, "2026-12-10", "", "ref-2"); fail(); } catch (IllegalArgumentException expected) { }
        long other = wallet("Pocket 2", Account.CASH, 0);
        LedgerTransaction use = expense(1, "Cash"); use.accountId = other; repository.saveTransaction(use);
        repository.archiveOrDeleteAccount(other);  // in use → archived
        try { repository.recordTransfer(momo, other, 1000, 500, "2026-12-10", "", "ref-3"); fail(); } catch (IllegalArgumentException expected) { }
        assertTrue(dao.getTransfers().isEmpty());
        assertEquals(1, dao.getTransactions().size());                       // only the setup expense; no orphan fee
    }

    @Test public void overlappingFeeBandsAreRejected() {
        MobileMoneyFeeBand a = new MobileMoneyFeeBand(); a.provider = "MTN"; a.currency = "UGX"; a.minAmountMinor = 500; a.maxAmountMinor = 2500; a.feeMinor = 500; a.effectiveFrom = "2026-01-01";
        repository.saveFeeBand(a);
        MobileMoneyFeeBand b = new MobileMoneyFeeBand(); b.provider = "mtn"; b.currency = "UGX"; b.minAmountMinor = 2500; b.maxAmountMinor = 5000; b.feeMinor = 700; b.effectiveFrom = "2026-01-01";
        try { repository.saveFeeBand(b); fail(); } catch (IllegalArgumentException expected) { }
        b.minAmountMinor = 2501; repository.saveFeeBand(b);
        assertEquals(2, dao.getFeeBands().size());
    }

    /** Stage 2.3: format 5 round trip keeps wallets, transfers, voided rows, sources and the audit log. */
    @Test public void backupRoundTripKeepsEverythingIncludingVoidedRows() {
        long momo = wallet("MTN", Account.MOBILE_MONEY, 50000), cash = wallet("Pocket", Account.CASH, 0);
        repository.recordTransfer(momo, cash, 20000, 1000, "2026-12-10", "", "ref-4");
        LedgerTransaction t = expense(7000, "Cash"); repository.voidTransaction(t.id, "Duplicate");
        Income salary = new Income(); salary.amountMinor = 900000; salary.currency = "UGX"; salary.date = "2026-12-01"; salary.source = "Salary"; repository.saveIncome(salary);
        Map<Long, Long> before = balances();
        String backup = repository.exportBackup();
        repository.restoreBackup(backup);
        assertEquals(before, balances());
        assertEquals(1, dao.getTransfers().size());
        assertEquals("VOID", dao.getTransaction(t.id).status);
        assertEquals(1, dao.getIncomeSources().size());
        assertEquals(1, dao.getAuditFor("ledger_transactions", t.id).size());
        String again = repository.exportBackup();
        assertEquals(backup.replaceAll("\"exportedAt\":\\d+", ""), again.replaceAll("\"exportedAt\":\\d+", ""));   // byte-identical apart from the time
    }

    /** Stage 2.3: a format-4 backup (no wallets yet) restores into v5 exactly like a migrated database. */
    @Test public void format4BackupRestoresWithWalletsLikeTheMigration() throws Exception {
        expense(14000, "Cash"); expense(5000, "Mobile Money");
        Income salary = new Income(); salary.amountMinor = 900000; salary.currency = "UGX"; salary.date = "2026-12-01"; salary.source = "Salary"; repository.saveIncome(salary);
        JSONObject root = new JSONObject(repository.exportBackup());
        root.put("formatVersion", 4);
        for (String table : new String[]{"Accounts", "Transfers", "FeeBands", "IncomeSources", "AuditLog"}) root.remove(table);
        String[][] v5Fields = {{"Transactions", "accountId", "categoryNameSnapshot", "voidedAt", "voidReason"},
                {"Income", "accountId", "incomeSourceId", "status", "voidedAt", "voidReason"}};
        for (String[] spec : v5Fields) {
            JSONArray rows = root.getJSONArray(spec[0]);
            for (int r = 0; r < rows.length(); r++) for (int f = 1; f < spec.length; f++) rows.getJSONObject(r).remove(spec[f]);
        }
        repository.restoreBackup(root.toString());
        assertEquals(2, dao.getAccounts().size());                            // Cash and Mobile Money, as the migration makes them
        for (LedgerTransaction t : dao.getTransactions()) assertNotNull(t.accountId);
        assertEquals("Mobile Money", dao.getAccount(dao.getTransactions().get(0).accountId).name);
        assertEquals(1, dao.getIncomeSources().size());
        assertEquals("POSTED", dao.getIncome().get(0).status);
        Map<Long, Long> b = balances();
        long total = 0; for (long v : b.values()) total += v;
        assertEquals(900000 - 14000 - 5000, total);                           // wallets open at 0: totals unchanged
    }
}
