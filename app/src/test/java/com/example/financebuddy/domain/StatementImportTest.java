package com.example.financebuddy.domain;

import java.time.LocalDate;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** Phase 5 statement import: reading, detecting, turning into lines, matching. Sample files are made up. */
public class StatementImportTest {
    private static final String MOMO =
            "﻿Mobile Money statement\n" +
            "Account,0700000000\n" +
            "\n" +
            "Transaction ID,Date,Description,Amount,Fee,Balance\n" +
            "1001,03/04/2027 14:05,\"Payment to SHOP, Kampala\",-12500,-250,90000\n" +
            "1002,05/04/2027 09:00,Received from Jane,50000,0,140000\n" +
            "1003,13/04/2027 18:30,Airtime,-2000,,138000\n" +
            ",,Closing balance,,,138000\n";

    @Test public void readsQuotedFieldsSkipsTitleLinesAndBom() {
        StatementImport.Table t = StatementImport.read(MOMO);
        assertEquals(Arrays.asList("Transaction ID", "Date", "Description", "Amount", "Fee", "Balance"), t.header);
        assertEquals(4, t.rows.size());
        assertEquals("Payment to SHOP, Kampala", t.rows.get(0).get(2));
    }

    @Test public void semicolonsTabsQuotesAndLineBreaks() {
        StatementImport.Table semi = StatementImport.read("Date;Details;Amount\r\n2027-01-02;\"Say \"\"hi\"\"\nthere\";-1,5\r\n");
        assertEquals("Say \"hi\"\nthere", semi.rows.get(0).get(1));
        StatementImport.Table tab = StatementImport.read("Date\tNarration\tDebit\tCredit\n2027-01-02\tRent\t500000\t\n");
        assertEquals(4, tab.header.size());
        try { StatementImport.read("Date,Amount\n2027-01-01,\"5"); fail(); } catch (IllegalArgumentException expected) {}
        try { StatementImport.read("\n\n"); fail(); } catch (IllegalArgumentException expected) {}
    }

    @Test public void detectsColumnsAndDayFirstDates() {
        StatementImport.Mapping m = StatementImport.detect(StatementImport.read(MOMO));
        assertEquals(1, m.date); assertEquals(2, m.description); assertEquals(3, m.amount); assertEquals(4, m.fee); assertEquals(0, m.reference);
        assertEquals("dd/MM/yyyy", m.dateFormat);   // 13/04 rules out month-first
        assertFalse(m.dateAmbiguous);
        StatementImport.Mapping bank = StatementImport.detect(StatementImport.read("Value Date,Narration,Withdrawals,Deposits,Ref No\n02/03/2027,Rent,500000,,A1\n"));
        assertEquals(StatementImport.NONE, bank.amount); assertEquals(2, bank.debit); assertEquals(3, bank.credit); assertEquals(4, bank.reference);
        assertTrue(bank.dateAmbiguous);   // 02/03 fits day-first and month-first: the user confirms
        assertEquals("dd/MM/yyyy", bank.dateFormat);
    }

    @Test public void amountsInEveryCommonShape() {
        assertEquals(Long.valueOf(150_000), StatementImport.parseAmount("1,500.00", "USD"));
        assertEquals(Long.valueOf(-1_500), StatementImport.parseAmount("(1,500)", "UGX"));
        assertEquals(Long.valueOf(-1_500), StatementImport.parseAmount("1,500 DR", "UGX"));
        assertEquals(Long.valueOf(1_500), StatementImport.parseAmount("UGX 1 500", "UGX"));
        assertEquals(Long.valueOf(-1_500), StatementImport.parseAmount("1500-", "UGX"));
        assertEquals(Long.valueOf(1_500), StatementImport.parseAmount("1500.00", "UGX"));   // zero decimals are fine
        assertNull(StatementImport.parseAmount(" ", "UGX"));
        assertEquals(LocalDate.of(2027, 4, 3), StatementImport.parseDate("03-APR-2027", "dd-MMM-yyyy"));
        assertEquals(LocalDate.of(2027, 4, 3), StatementImport.parseDate("2027-04-03T09:15:00", "yyyy-MM-dd"));
        assertEquals(LocalDate.of(2027, 4, 3), StatementImport.parseDate("3 Apr 2027 2:05 PM", "d MMM yyyy"));
        assertNull(StatementImport.parseDate("29/02/2027", "dd/MM/yyyy"));
        try { StatementImport.parseAmount("1500.50", "UGX"); fail(); } catch (IllegalArgumentException expected) {}
        try { StatementImport.parseAmount("abc", "UGX"); fail(); } catch (IllegalArgumentException expected) {}
    }

    @Test public void linesWithFeesSkippedTotalsAndReportedProblems() {
        StatementImport.Table t = StatementImport.read(MOMO + "1004,31/02/2027,Bad date,-100,,\n1005,14/04/2027,Bad amount,ten,,\n");
        StatementImport.Result r = StatementImport.lines(t, StatementImport.detect(t), "UGX");
        assertEquals(4, r.lines.size());   // payment, its fee, receipt, airtime; closing balance skipped
        StatementImport.Line pay = r.lines.get(0), fee = r.lines.get(1), in = r.lines.get(2);
        assertEquals(LocalDate.of(2027, 4, 3), pay.date); assertEquals(12_500, pay.amount); assertFalse(pay.moneyIn); assertEquals("ref:1001", pay.key);
        assertTrue(fee.fee); assertEquals(250, fee.amount); assertEquals("Fee: Payment to SHOP, Kampala", fee.description); assertEquals("ref:1001#fee", fee.key);
        assertTrue(in.moneyIn); assertEquals(50_000, in.amount);
        assertEquals(2, r.problems.size());
        assertEquals(5, r.problems.get(0).row); assertTrue(r.problems.get(0).message.startsWith("Date not read"));
    }

    @Test public void debitCreditColumnsAndRepeatedRowsWithoutReference() {
        String csv = "Date,Details,Money out,Money in\n2027-01-05,Taxi,3000,\n2027-01-05,Taxi,3000,\n2027-01-06,Salary,,900000\n";
        StatementImport.Table t = StatementImport.read(csv);
        StatementImport.Result r = StatementImport.lines(t, StatementImport.detect(t), "UGX");
        assertEquals(3, r.lines.size());
        assertNotEquals(r.lines.get(0).key, r.lines.get(1).key);   // two identical taxi rides stay two
        assertTrue(r.lines.get(2).moneyIn);
        // signed column where money out is positive
        StatementImport.Table s = StatementImport.read("Date,Description,Amount\n2027-01-05,Taxi,3000\n");
        StatementImport.Mapping m = StatementImport.detect(s); m.outIsPositive = true;
        assertFalse(StatementImport.lines(s, m, "UGX").lines.get(0).moneyIn);
    }

    @Test public void matchingAlreadyImportedLikelyDuplicatesAndNew() {
        StatementImport.Table t = StatementImport.read(MOMO);
        List<StatementImport.Line> lines = StatementImport.lines(t, StatementImport.detect(t), "UGX").lines;
        List<StatementImport.Existing> recorded = Arrays.asList(
                new StatementImport.Existing(1, LocalDate.of(2027, 4, 3), 12_500, false, "ref:1001"),   // imported earlier
                new StatementImport.Existing(2, LocalDate.of(2027, 4, 4), 50_000, true, ""),            // typed in a day later
                new StatementImport.Existing(3, LocalDate.of(2027, 4, 13), 2_000, true, ""));           // same amount, but money in
        List<StatementImport.Match> m = StatementImport.match(lines, recorded);
        assertEquals(StatementImport.Status.ALREADY_IMPORTED, m.get(0).status);
        assertEquals(StatementImport.Status.NEW, m.get(1).status);   // the fee: nothing matches
        assertEquals(StatementImport.Status.LIKELY_DUPLICATE, m.get(2).status); assertEquals(2, m.get(2).existing.id);
        assertEquals(StatementImport.Status.NEW, m.get(3).status);
    }

    @Test public void oneRecordPairsWithOneLineNearestFirst() {
        StatementImport.Table t = StatementImport.read("Date,Details,Amount\n2027-01-05,Taxi,-3000\n2027-01-06,Taxi,-3000\n");
        List<StatementImport.Line> lines = StatementImport.lines(t, StatementImport.detect(t), "UGX").lines;
        List<StatementImport.Match> m = StatementImport.match(lines, Collections.singletonList(
                new StatementImport.Existing(7, LocalDate.of(2027, 1, 6), 3_000, false, "")));
        assertEquals(StatementImport.Status.NEW, m.get(0).status);              // a day away: the exact day took it
        assertEquals(StatementImport.Status.LIKELY_DUPLICATE, m.get(1).status);
    }
}
