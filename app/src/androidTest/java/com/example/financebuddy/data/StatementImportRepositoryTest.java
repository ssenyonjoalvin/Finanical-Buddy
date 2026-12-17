package com.example.financebuddy.data;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.StatementImport;
import java.util.*;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** v8 statement import: saved through the normal checks, never twice, all or nothing, kept by backups. */
@RunWith(AndroidJUnit4.class)
public class StatementImportRepositoryTest {
    private static final String CSV = "Transaction ID,Date,Description,Amount,Fee\n" +
            "1001,03/04/2027,Payment to shop,-12500,-250\n" +
            "1002,05/04/2027,Received from Jane,50000,0\n";
    private FinanceDatabase db;
    private FinanceRepository repository;
    private FinanceDao dao;
    private long wallet, budget, food;

    @Before public void open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FinanceDatabase.class).allowMainThreadQueries().build();
        repository = new FinanceRepository(db);
        dao = db.dao();
        Account a = new Account(); a.name = "MoMo"; a.type = Account.MOBILE_MONEY; a.currency = "UGX"; a.openingDate = "2027-01-01";
        wallet = repository.saveAccount(a);
        Budget b = new Budget(); b.name = "April"; b.currency = "UGX"; b.period = "MONTHLY"; b.startDate = "2027-04-01"; b.endDate = "2027-04-30"; b.incomeMinor = 500_000;
        budget = repository.saveBudget(b);
        BudgetCategory c = new BudgetCategory(); c.budgetId = budget; c.name = "Food"; c.allocationType = "FIXED"; c.limitMinor = 100_000;
        food = repository.saveCategory(c);
    }
    @After public void close() { db.close(); }

    private List<StatementImport.Line> lines() {
        StatementImport.Table t = StatementImport.read(CSV);
        return StatementImport.lines(t, StatementImport.detect(t), "UGX").lines;
    }
    private List<FinanceRepository.ImportRow> rows(List<StatementImport.Line> lines) {
        List<FinanceRepository.ImportRow> rows = new ArrayList<>();
        for (StatementImport.Line l : lines) rows.add(new FinanceRepository.ImportRow(l, budget, l.moneyIn ? null : food));
        return rows;
    }

    @Test public void importsIntoTheWalletOnceAndEditsKeepTheKey() {
        assertEquals(3, repository.importStatement(wallet, rows(lines())));
        List<LedgerTransaction> expenses = dao.getTransactions();
        assertEquals(2, expenses.size());
        for (LedgerTransaction t : expenses) {
            assertEquals(Long.valueOf(wallet), t.accountId);
            assertEquals("Mobile Money", t.paymentMethod);
            assertEquals("Food", t.categoryNameSnapshot);
            assertTrue(t.importKey.startsWith(wallet + ":ref:1001"));
        }
        Income in = dao.getIncome().get(0);
        assertEquals(50_000, in.amountMinor); assertEquals("Received from Jane", in.source); assertEquals("2027-04-05", in.date);
        assertEquals(0, repository.importStatement(wallet, rows(lines())));   // the same file again adds nothing
        assertEquals(2, dao.getTransactions().size());
        // an edit can't drop or change the key, and a voided import isn't brought back
        LedgerTransaction edited = dao.getTransactions().get(0); String key = edited.importKey;
        edited.importKey = null; edited.description = "Groceries"; repository.saveTransaction(edited);
        assertEquals(key, dao.getTransaction(edited.id).importKey);
        repository.voidTransaction(edited.id, "Wrong");
        assertEquals(0, repository.importStatement(wallet, rows(lines())));
        // matching sees them as already imported
        List<StatementImport.Existing> existing = new ArrayList<>();
        for (LedgerTransaction t : dao.getTransactions())
            existing.add(new StatementImport.Existing(t.id, java.time.LocalDate.parse(t.date), t.amountMinor, false, StatementImport.lineKey(wallet, t.importKey)));
        long already = StatementImport.match(lines(), existing).stream().filter(m -> m.status == StatementImport.Status.ALREADY_IMPORTED).count();
        assertEquals(1, already);   // the fee line; the payment was voided and isn't listed among posted expenses
    }

    @Test public void oneRefusedLineSavesNothing() {
        List<FinanceRepository.ImportRow> rows = rows(lines());
        StatementImport.Table t = StatementImport.read("Date,Description,Amount\n2027-05-02,Outside the budget,-100\n");
        StatementImport.Line may = StatementImport.lines(t, StatementImport.detect(t), "UGX").lines.get(0);
        rows.add(new FinanceRepository.ImportRow(may, budget, food));   // May is outside April's budget
        try { repository.importStatement(wallet, rows); fail(); } catch (IllegalArgumentException expected) {}
        assertEquals(0, dao.getTransactions().size());
        assertEquals(0, dao.getIncome().size());
        try { repository.importStatement(9999, rows(lines())); fail(); } catch (IllegalArgumentException expected) {}
    }

    @Test public void backupKeepsKeysAndRefusesDuplicates() throws Exception {
        repository.importStatement(wallet, rows(lines()));
        LedgerTransaction typed = new LedgerTransaction(); typed.amountMinor = 700; typed.currency = "UGX"; typed.date = "2027-04-09";
        typed.description = "Typed"; typed.paymentMethod = "Cash"; repository.saveTransaction(typed);   // no key: null
        String backup = repository.exportBackup();
        repository.restoreBackup(backup);
        assertEquals(1, dao.getIncome().stream().filter(i -> i.importKey != null).count());
        assertEquals(1, dao.getTransactions().stream().filter(x -> x.importKey == null).count());
        assertEquals(0, repository.importStatement(wallet, rows(lines())));
        org.json.JSONObject root = new org.json.JSONObject(backup);
        org.json.JSONArray expenses = root.getJSONArray("Transactions");
        String key = null;
        for (int i = 0; i < expenses.length(); i++) if (!expenses.getJSONObject(i).isNull("importKey")) key = expenses.getJSONObject(i).getString("importKey");
        for (int i = 0; i < expenses.length(); i++) if (expenses.getJSONObject(i).isNull("importKey")) expenses.getJSONObject(i).put("importKey", key);
        try { repository.restoreBackup(root.toString()); fail(); } catch (IllegalArgumentException expected) {}
        assertEquals(3, dao.getTransactions().size());   // a refused restore changes nothing
    }
}
