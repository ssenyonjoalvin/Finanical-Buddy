package com.example.financebuddy.gate;

import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.WalletMath;
import com.example.financebuddy.data.entity.*;
import java.io.File;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

/**
 * Gate 2: after installing the v5 APK over a populated v4 install, every v4 row is unchanged and every money row has a wallet.
 * Reads the REAL database, so it runs only when asked: {@code am instrument -e gate2 true ...} on a phone without personal data.
 * The v4 snapshot {@code gate2-v4.json} is written by the v4 build's seeding step.
 */
@RunWith(AndroidJUnit4.class)
public class Gate2UpgradeCheck {
    @Test public void upgradeKeptEveryRowAndAddedWallets() throws Exception {
        assumeTrue("Gate 2 only: pass -e gate2 true", "true".equals(InstrumentationRegistry.getArguments().getString("gate2")));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File snapshot = new File(context.getFilesDir(), "gate2-v4.json");
        assumeTrue("no v4 snapshot", snapshot.exists());
        JSONObject before = new JSONObject(new String(Files.readAllBytes(snapshot.toPath()), StandardCharsets.UTF_8));
        FinanceRepository r = FinanceRepository.getInstance(context);
        JSONObject after = new JSONObject(r.exportBackup());

        assertEquals(4, before.getInt("formatVersion"));
        int compared = 0;
        for (Iterator<String> tables = before.keys(); tables.hasNext(); ) {
            String table = tables.next();
            if (!(before.get(table) instanceof JSONArray)) continue;
            JSONArray old = before.getJSONArray(table), now = after.getJSONArray(table);
            assertEquals(table + " row count", old.length(), now.length());
            Map<Long, JSONObject> byId = new HashMap<>();
            for (int n = 0; n < now.length(); n++) byId.put(now.getJSONObject(n).optLong("id", n), now.getJSONObject(n));
            for (int n = 0; n < old.length(); n++) {
                JSONObject o = old.getJSONObject(n), v = byId.get(o.optLong("id", n));
                assertNotNull(table + " row " + o.opt("id") + " missing", v);
                for (Iterator<String> f = o.keys(); f.hasNext(); ) {
                    String field = f.next();
                    assertEquals(table + "." + field + " of row " + o.opt("id"), String.valueOf(o.get(field)), String.valueOf(v.get(field)));
                    compared++;
                }
            }
        }
        assertTrue("compared " + compared + " values", compared > 200);

        for (LedgerTransaction t : r.dao.getAllTransactions()) { assertNotNull(t.description, t.accountId); assertEquals("POSTED", t.status); }
        for (Income i : r.dao.getAllIncome()) { assertNotNull(i.source, i.accountId); assertNotNull(i.source, i.incomeSourceId); }
        for (DebtPayment p : r.dao.getDebtPayments()) assertNotNull(p.accountId);
        for (SavingsContribution c : r.dao.getContributions()) assertNotNull(c.accountId);
        for (RecurringTransaction s : r.dao.getRecurringTransactions()) assertNotNull(s.accountId);

        Map<String, Account> wallets = new HashMap<>();
        for (Account a : r.dao.getAccounts()) { wallets.put(a.name + "/" + a.currency, a); assertEquals(0, a.openingBalanceMinor); }
        assertEquals(new TreeSet<>(Arrays.asList("Cash/UGX", "Mobile Money/UGX", "Bank/UGX", "Cash/USD", "Bank/USD")), new TreeSet<>(wallets.keySet()));
        assertEquals("2026-11-28", wallets.get("Cash/UGX").openingDate);
        Map<String, String> walletOf = new HashMap<>();
        for (LedgerTransaction t : r.dao.getAllTransactions()) for (Account a : wallets.values()) if (a.id == t.accountId) walletOf.put(t.description, a.name);
        assertEquals("Cash", walletOf.get("Boda to town"));
        assertEquals("Mobile Money", walletOf.get("Lunch"));
        assertEquals("Bank", walletOf.get("Groceries"));
        assertEquals("Cash", walletOf.get("Airtime"));
        assertEquals("Bank", walletOf.get("Taxi"));
        for (LedgerTransaction t : r.dao.getAllTransactions())
            if (t.categoryId != null) assertFalse(t.categoryNameSnapshot.isEmpty()); else assertEquals("", t.categoryNameSnapshot);

        Set<String> sources = new TreeSet<>();
        for (IncomeSource s : r.dao.getIncomeSources()) sources.add(s.name + "/" + s.currency);
        assertEquals(new TreeSet<>(Arrays.asList("Salary/UGX", "Side gig/UGX", "Freelance/USD")), sources);

        Map<Long, Long> balances = WalletMath.balances(r.dao.getAccounts(), r.dao.getIncome(), r.dao.getTransactions(), r.dao.getDebtPayments(), r.dao.getTransfers());
        long ugx = 0, usd = 0, savingsWallet = 0;   // v9: net savings now sit in the "Savings (before update)" wallet
        for (Account a : r.dao.getAccounts()) if (Account.SAVINGS.equals(a.type)) savingsWallet += balances.get(a.id); else if (a.currency.equals("UGX")) ugx += balances.get(a.id); else usd += balances.get(a.id);
        assertEquals(250_000, savingsWallet);
        assertEquals(1_700_000 - 68_500 - 200_000 - 250_000, ugx);   // income − expenses − debt repayment − net savings
        assertEquals(50_000 - 2_500, usd);
        for (ScenarioItem i : r.scenarios().dao.items()) assertEquals(32, i.itemKey.length());
        for (Transfer t : r.dao.getTransfers()) assertTrue(t.clientReference.startsWith("v9-contribution-"));   // only the moved savings
    }
}
