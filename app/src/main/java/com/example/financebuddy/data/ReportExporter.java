package com.example.financebuddy.data;

import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.Csv;
import com.example.financebuddy.ui.FinanceViewModel;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * The financial report (More → Export): CSV text, and how that text is laid out on PDF pages.
 * Plain Java so it can be unit-tested; the Android PDF drawing lives in platform/PdfReport.
 */
public final class ReportExporter {
    private ReportExporter() {}

    /** What the user asked to export. Kept while the document picker is open, instead of the report text itself. */
    public static final class Request {
        public final String currency;
        public final LocalDate start, end;
        public final boolean pdf;
        public Request(String currency, LocalDate start, LocalDate end, boolean pdf) {
            this.currency = currency; this.start = start; this.end = end; this.pdf = pdf;
        }
        public String fileName() { return "FinanceBuddy-" + currency + "-" + start + (pdf ? ".pdf" : ".csv"); }
        public String mimeType() { return pdf ? "application/pdf" : "text/csv"; }
    }

    /** Entries of one currency between start and end (inclusive), then budget, goal and debt balances. */
    public static String csv(FinanceViewModel.State data, Request request) {
        String currency = request.currency, from = request.start.toString(), to = request.end.toString();
        StringBuilder out = new StringBuilder("FinanceBuddy financial report\n");
        Csv.row(out, "Period", from + " to " + to, "Currency", currency);
        Csv.row(out, "Type", "Date", "Description", "Amount", "Currency", "Budget / goal", "Category", "Payment method");
        long income = 0, expenses = 0, savings = 0, payments = 0;
        for (Income i : data.income) if (in(i.currency, i.date, request)) {
            Csv.row(out, "INCOME", i.date, i.source, amount(i.amountMinor, i.currency), i.currency, budgetName(data, i.budgetId));
            income = Math.addExact(income, i.amountMinor);
        }
        for (LedgerTransaction t : data.transactions) if (in(t.currency, t.date, request)) {
            Csv.row(out, "EXPENSE", t.date, t.description, amount(t.amountMinor, t.currency), t.currency, budgetName(data, t.budgetId), categoryName(data, t.categoryId), t.paymentMethod);
            expenses = Math.addExact(expenses, t.amountMinor);
        }
        for (SavingsContribution c : data.contributions) if (in(c.currency, c.date, request)) {
            Csv.row(out, "SAVINGS_TRANSFER", c.date, c.notes, amount(c.amountMinor, c.currency), c.currency, goalName(data, c.goalId));
            savings = Math.addExact(savings, c.amountMinor);
        }
        for (DebtPayment p : data.payments) if (in(p.currency, p.date, request)) {
            Csv.row(out, "DEBT_PAYMENT", p.date, p.notes, amount(p.amountMinor, p.currency), p.currency, debtName(data, p.debtId));
            payments = Math.addExact(payments, p.amountMinor);
        }
        Csv.row(out, "SUMMARY", "Income", amount(income, currency));
        Csv.row(out, "SUMMARY", "Expenses", amount(expenses, currency));
        Csv.row(out, "SUMMARY", "Net savings transfers", amount(savings, currency));
        Csv.row(out, "SUMMARY", "Debt payments", amount(payments, currency));
        Csv.row(out, "SUMMARY", "Available cash", amount(Math.subtractExact(Math.subtractExact(Math.subtractExact(income, expenses), savings), payments), currency));
        Csv.row(out, "BUDGET VS ACTUAL (full budget period)", "Planned income", "Actual income", "Actual expenses", "Savings reserve", "Debt reserve");
        for (Budget b : data.budgets) if (b.currency.equals(currency))
            Csv.row(out, b.name, amount(b.incomeMinor, currency), amount(budgetIncome(data, b), currency), amount(budgetExpenses(data, b), currency), amount(b.savingsAllocationMinor, currency), amount(b.debtAllocationMinor, currency));
        Csv.row(out, "SAVINGS GOALS (current balances)", "Target", "Saved", "Target date");
        for (SavingsGoal g : data.goals) if (g.currency.equals(currency))
            Csv.row(out, g.name, amount(g.targetMinor, currency), amount(g.currentMinor, currency), g.targetDate);
        Csv.row(out, "DEBTS (current balances)", "Original", "Outstanding", "Deadline");
        for (Debt d : data.debts) if (d.currency.equals(currency))
            Csv.row(out, d.creditor, amount(d.originalMinor, currency), amount(d.outstandingMinor, currency), d.deadline);
        return out.toString();
    }

    // ---- PDF layout: A4 at 72 dpi (595 × 842 points), 10 pt text
    public static final int PAGE_WIDTH = 595, PAGE_HEIGHT = 842, MARGIN_LEFT = 32, FIRST_LINE_Y = 45, LINE_HEIGHT = 16, LAST_LINE_Y = 800;
    /** Characters per printed line. */
    public static final int LINE_CHARS = 92;
    public static final int LINES_PER_PAGE = (LAST_LINE_Y - FIRST_LINE_Y) / LINE_HEIGHT + 1;

    /** CSV lines cut into printable pieces: cells separated by " | ", quotes removed, blank lines skipped. */
    public static List<String> printLines(String csv) {
        List<String> lines = new ArrayList<>();
        for (String line : csv.split("\n")) {
            while (!line.isEmpty()) {
                int end = Math.min(LINE_CHARS, line.length());
                lines.add(line.substring(0, end).replace("\",\"", "  |  ").replace("\"", ""));
                line = line.substring(end);
            }
        }
        return lines;
    }
    /** Printable lines grouped into pages; always at least one (possibly empty) page. */
    public static List<List<String>> pages(List<String> lines) {
        List<List<String>> pages = new ArrayList<>();
        for (int from = 0; from < lines.size(); from += LINES_PER_PAGE)
            pages.add(lines.subList(from, Math.min(lines.size(), from + LINES_PER_PAGE)));
        if (pages.isEmpty()) pages.add(Collections.emptyList());
        return pages;
    }

    private static boolean in(String currency, String date, Request r) {
        return r.currency.equals(currency) && date.compareTo(r.start.toString()) >= 0 && date.compareTo(r.end.toString()) <= 0;
    }
    private static boolean within(String date, Budget b) { return date.compareTo(b.startDate) >= 0 && date.compareTo(b.endDate) <= 0; }
    private static long budgetExpenses(FinanceViewModel.State data, Budget b) {
        long sum = 0;
        for (LedgerTransaction t : data.transactions) if (Objects.equals(t.budgetId, b.id) && t.currency.equals(b.currency) && within(t.date, b)) sum = Math.addExact(sum, t.amountMinor);
        return sum;
    }
    private static long budgetIncome(FinanceViewModel.State data, Budget b) {
        long sum = 0;
        for (Income i : data.income) if (Objects.equals(i.budgetId, b.id) && i.currency.equals(b.currency) && within(i.date, b)) sum = Math.addExact(sum, i.amountMinor);
        return sum;
    }
    private static String budgetName(FinanceViewModel.State data, Long id) { if (id != null) for (Budget b : data.budgets) if (b.id == id) return b.name; return "No budget"; }
    private static String categoryName(FinanceViewModel.State data, Long id) { if (id != null) for (BudgetCategory c : data.categories) if (c.id == id) return c.name; return "Uncategorized"; }
    private static String goalName(FinanceViewModel.State data, long id) { for (SavingsGoal g : data.goals) if (g.id == id) return g.name; return "Savings"; }
    private static String debtName(FinanceViewModel.State data, long id) { for (Debt d : data.debts) if (d.id == id) return d.creditor; return "Debt"; }
    /** "414000" / "12.50": exact, from minor units. */
    static String amount(long minor, String currency) { return BigDecimal.valueOf(minor, Currency.getInstance(currency).getDefaultFractionDigits()).toPlainString(); }
}
