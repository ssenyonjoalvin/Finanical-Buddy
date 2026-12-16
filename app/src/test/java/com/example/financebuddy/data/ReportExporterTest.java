package com.example.financebuddy.data;

import static org.junit.Assert.*;

import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.ui.FinanceViewModel;
import java.time.LocalDate;
import java.util.*;
import org.junit.Test;

public class ReportExporterTest {
    private static final ReportExporter.Request DECEMBER = new ReportExporter.Request("UGX", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), false);

    private static FinanceViewModel.State data() {
        FinanceViewModel.State s = new FinanceViewModel.State();
        Budget b = new Budget(); b.id = 1; b.name = "December"; b.currency = "UGX"; b.startDate = "2026-12-01"; b.endDate = "2026-12-31";
        b.incomeMinor = 800_000; b.savingsAllocationMinor = 100_000; b.debtAllocationMinor = 50_000; s.budgets = List.of(b);
        BudgetCategory food = new BudgetCategory(); food.id = 7; food.budgetId = 1; food.name = "Food"; s.categories = List.of(food);
        s.income = List.of(income("Salary", 800_000, "UGX", "2026-12-25", 1L), income("Old pay", 500_000, "UGX", "2026-11-25", null), income("Dollars", 10_000, "USD", "2026-12-02", null));
        s.transactions = List.of(expense("Lunch, office", 12_000, "2026-12-03", 1L, 7L), expense("=SUM(A1)", 3_000, "2026-12-04", null, null), expense("January", 9_000, "2027-01-01", 1L, null));
        SavingsGoal g = new SavingsGoal(); g.id = 3; g.name = "Laptop"; g.currency = "UGX"; g.targetMinor = 2_000_000; g.currentMinor = 150_000; g.targetDate = "2027-06-30"; s.goals = List.of(g);
        SavingsContribution c = new SavingsContribution(); c.goalId = 3; c.currency = "UGX"; c.date = "2026-12-05"; c.amountMinor = 50_000; c.notes = ""; s.contributions = List.of(c);
        Debt d = new Debt(); d.id = 4; d.creditor = "SACCO"; d.currency = "UGX"; d.originalMinor = 1_000_000; d.outstandingMinor = 800_000; d.deadline = "2027-03-31"; s.debts = List.of(d);
        DebtPayment p = new DebtPayment(); p.debtId = 4; p.currency = "UGX"; p.date = "2026-12-10"; p.amountMinor = 200_000; p.notes = "Dec"; s.payments = List.of(p);
        return s;
    }
    private static Income income(String source, long minor, String currency, String date, Long budget) {
        Income i = new Income(); i.source = source; i.amountMinor = minor; i.currency = currency; i.date = date; i.budgetId = budget; return i;
    }
    private static LedgerTransaction expense(String what, long minor, String date, Long budget, Long category) {
        LedgerTransaction t = new LedgerTransaction(); t.description = what; t.amountMinor = minor; t.date = date; t.budgetId = budget; t.categoryId = category; t.paymentMethod = "Mobile money"; return t;
    }

    @Test public void reportListsOnlyTheChosenCurrencyAndDates() {
        List<String> lines = Arrays.asList(ReportExporter.csv(data(), DECEMBER).split("\n"));
        assertEquals("FinanceBuddy financial report", lines.get(0));
        assertEquals("\"Period\",\"2026-12-01 to 2026-12-31\",\"Currency\",\"UGX\"", lines.get(1));
        assertTrue(lines.contains("\"INCOME\",\"2026-12-25\",\"Salary\",\"800000\",\"UGX\",\"December\""));
        assertTrue(lines.contains("\"EXPENSE\",\"2026-12-03\",\"Lunch, office\",\"12000\",\"UGX\",\"December\",\"Food\",\"Mobile money\""));
        assertTrue("formula text is neutralised", lines.contains("\"EXPENSE\",\"2026-12-04\",\"'=SUM(A1)\",\"3000\",\"UGX\",\"No budget\",\"Uncategorized\",\"Mobile money\""));
        assertTrue(lines.contains("\"SAVINGS_TRANSFER\",\"2026-12-05\",\"\",\"50000\",\"UGX\",\"Laptop\""));
        assertTrue(lines.contains("\"DEBT_PAYMENT\",\"2026-12-10\",\"Dec\",\"200000\",\"UGX\",\"SACCO\""));
        String all = String.join("\n", lines);
        assertFalse("November is outside the range", all.contains("Old pay"));
        assertFalse("January is outside the range", all.contains("\"January\""));
        assertFalse("other currencies are left out", all.contains("Dollars"));
    }

    @Test public void summaryAndBalances() {
        List<String> lines = Arrays.asList(ReportExporter.csv(data(), DECEMBER).split("\n"));
        assertTrue(lines.contains("\"SUMMARY\",\"Income\",\"800000\""));
        assertTrue(lines.contains("\"SUMMARY\",\"Expenses\",\"15000\""));
        assertTrue(lines.contains("\"SUMMARY\",\"Net savings transfers\",\"50000\""));
        assertTrue(lines.contains("\"SUMMARY\",\"Debt payments\",\"200000\""));
        assertTrue("800,000 − 15,000 − 50,000 − 200,000", lines.contains("\"SUMMARY\",\"Available cash\",\"535000\""));
        assertTrue("actual spending counts only dates inside the budget", lines.contains("\"December\",\"800000\",\"800000\",\"12000\",\"100000\",\"50000\""));
        assertTrue(lines.contains("\"Laptop\",\"2000000\",\"150000\",\"2027-06-30\""));
        assertTrue(lines.contains("\"SACCO\",\"1000000\",\"800000\",\"2027-03-31\""));
    }

    @Test public void amountsUseTheCurrencysDecimals() {
        assertEquals("12.50", ReportExporter.amount(1250, "USD"));
        assertEquals("1250", ReportExporter.amount(1250, "UGX"));
        assertEquals("-5", ReportExporter.amount(-5, "UGX"));
    }

    @Test public void requestNamesTheFile() {
        assertEquals("FinanceBuddy-UGX-2026-12-01.csv", DECEMBER.fileName());
        assertEquals("text/csv", DECEMBER.mimeType());
        ReportExporter.Request pdf = new ReportExporter.Request("UGX", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), true);
        assertEquals("FinanceBuddy-UGX-2026-12-01.pdf", pdf.fileName());
        assertEquals("application/pdf", pdf.mimeType());
    }

    @Test public void printLinesSeparateCellsAndWrapLongRows() {
        List<String> lines = ReportExporter.printLines("\"a\",\"b\"\n\n" + "x".repeat(200) + "\n");
        assertEquals(Arrays.asList("a  |  b", "x".repeat(92), "x".repeat(92), "x".repeat(16)), lines);
    }

    @Test public void pagesHoldFortyEightLines() {
        assertEquals(48, ReportExporter.LINES_PER_PAGE);
        List<String> lines = new ArrayList<>();
        for (int n = 0; n < 100; n++) lines.add("line " + n);
        List<List<String>> pages = ReportExporter.pages(lines);
        assertEquals(3, pages.size());
        assertEquals("line 47", pages.get(0).get(47));
        assertEquals("line 48", pages.get(1).get(0));
        assertEquals(4, pages.get(2).size());
        assertEquals("an empty report still has one page", 1, ReportExporter.pages(Collections.emptyList()).size());
    }
}
