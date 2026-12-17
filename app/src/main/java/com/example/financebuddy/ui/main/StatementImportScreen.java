package com.example.financebuddy.ui.main;

import android.content.Intent;
import android.view.View;
import android.widget.*;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.StatementImport;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Phase 5 (R3.2): More › Import statement. Choose the wallet and a CSV file, check the columns, review each line
 * (new ones ticked, likely duplicates and earlier imports not), then import. Nothing is saved before "Import".
 */
public final class StatementImportScreen extends AppScreen {
    /** Kept in the ViewModel so rotating the phone keeps the file and the choices. */
    public static final class State {
        String fileName = "", text;
        StatementImport.Table table;
        StatementImport.Mapping mapping;
        Long walletId;
        /** Budget for ticked lines: null = automatic (the budget covering each date), -1 = none, else the budget. */
        Long budgetChoice;
        final Map<String, Boolean> ticked = new HashMap<>();
        final Map<String, Long> categories = new HashMap<>();
        String error;
    }
    public static final int PICK_FILE = 704;
    private static final String NONE = "— none —";
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault());

    public StatementImportScreen(Shell app) { super(app); }

    private State state() {
        if (app.model.statementImport == null) app.model.statementImport = new State();
        return (State) app.model.statementImport;
    }

    /** The file's text has been read (picker result or a test): detect its columns. */
    public void loaded(String name, String text) {
        State s = state();
        s.fileName = name; s.text = text; s.ticked.clear(); s.categories.clear(); s.error = null; s.table = null; s.mapping = null;
        try { s.table = StatementImport.read(text); s.mapping = StatementImport.detect(s.table); }
        catch (IllegalArgumentException e) { s.error = e.getMessage(); }
        app.host.render();
    }

    public void page(LinearLayout content) {
        State s = state();
        heading("Import a statement", "A CSV file from your bank or mobile money. Nothing is saved until you press Import.");
        List<Account> wallets = walletChoices(null);
        LinearLayout first = card();
        text(first, "1 · Wallet and file", 18, true, 0);
        if (wallets.isEmpty()) {
            text(first, "Add the wallet this statement belongs to first (for example your MoMo account).", 14, false, muted());
            button(first, "Wallets & transfers", () -> activity.open(com.example.financebuddy.R.id.nav_wallets));
            return;
        }
        if (s.walletId == null || wallet(wallets, s.walletId) == null) s.walletId = wallets.get(0).id;
        text(first, "Statement for wallet", 12, false, muted());
        List<String> walletNames = new ArrayList<>();
        for (Account a : wallets) walletNames.add(a.name + " · " + a.currency);
        Spinner walletSpinner = spinner(first, walletNames, walletNames.get(wallets.indexOf(wallet(wallets, s.walletId))));
        walletSpinner.setContentDescription("Statement for wallet");
        walletSpinner.setOnItemSelectedListener(new SimpleSelected() { public void selected(int p) {
            if (wallets.get(p).id != s.walletId) { s.walletId = wallets.get(p).id; s.budgetChoice = null; s.categories.clear(); app.host.render(); } } });
        button(first, s.text == null ? "Choose CSV file" : "Choose another file", this::pick);
        if (s.text != null) text(first, s.fileName, 13, true, 0);
        if (s.error != null) { text(first, "This file can't be read: " + s.error, 14, false, RED); return; }
        if (s.table == null) { text(first, "Export a statement as CSV from your bank or mobile-money app or website, then choose it here.", 13, false, muted()); return; }
        Account wallet = wallet(wallets, s.walletId);
        columns(s);
        if (!s.mapping.complete() || s.mapping.dateFormat.isEmpty()) return;
        StatementImport.Result result;
        try { result = StatementImport.lines(s.table, s.mapping, wallet.currency); }
        catch (IllegalArgumentException e) { text(card(), e.getMessage(), 14, false, RED); return; }
        review(s, wallet, result);
    }

    private static Account wallet(List<Account> wallets, Long id) { for (Account a : wallets) if (id != null && a.id == id) return a; return null; }

    private void pick() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"text/csv", "text/comma-separated-values", "text/plain", "application/csv", "application/vnd.ms-excel"});
        activity.startActivityForResult(intent, PICK_FILE);
    }

    // ---- 2. Columns -----------------------------------------------------------------------------------------

    private void columns(State s) {
        StatementImport.Mapping m = s.mapping;
        LinearLayout box = card();
        text(box, "2 · Columns", 18, true, 0);
        text(box, s.table.rows.size() + " rows. Check what each column holds.", 13, false, muted());
        List<String> names = new ArrayList<>(); names.add(NONE);
        for (int i = 0; i < s.table.header.size(); i++) names.add(s.table.header.get(i).isEmpty() ? "Column " + (i + 1) : s.table.header.get(i));
        column(box, "Date", names, m.date, c -> { m.date = c; List<String> f = c < 0 ? Collections.emptyList() : StatementImport.dateFormats(s.table, c); m.dateFormat = f.isEmpty() ? "" : f.get(0); m.dateAmbiguous = f.size() > 1; });
        column(box, "Description", names, m.description, c -> m.description = c);
        column(box, "Amount (money in and out in one column)", names, m.amount, c -> { m.amount = c; if (c >= 0) { m.debit = StatementImport.NONE; m.credit = StatementImport.NONE; } });
        column(box, "Money out", names, m.debit, c -> { m.debit = c; if (c >= 0) m.amount = StatementImport.NONE; });
        column(box, "Money in", names, m.credit, c -> { m.credit = c; if (c >= 0) m.amount = StatementImport.NONE; });
        column(box, "Fee", names, m.fee, c -> m.fee = c);
        column(box, "Reference", names, m.reference, c -> m.reference = c);
        if (m.amount >= 0) {
            CheckBox positive = new CheckBox(activity);
            positive.setText("Money out is shown as a positive number");
            positive.setChecked(m.outIsPositive); positive.setMinHeight(dp(48)); box.addView(positive);
            positive.setOnCheckedChangeListener((b, on) -> { m.outIsPositive = on; app.host.render(); });
        }
        if (m.date < 0) { text(box, "Choose the date column.", 14, false, RED); return; }
        if (!m.complete()) { text(box, "Choose an amount column, or the money out and money in columns.", 14, false, RED); return; }
        List<String> fitting = StatementImport.dateFormats(s.table, m.date);
        List<String> formats = new ArrayList<>(fitting);
        for (String f : StatementImport.DATE_FORMATS) if (!formats.contains(f)) formats.add(f);
        text(box, "Date format", 12, false, muted());
        Spinner format = spinner(box, formats, m.dateFormat.isEmpty() ? formats.get(0) : m.dateFormat);
        format.setContentDescription("Date format");
        format.setOnItemSelectedListener(new SimpleSelected() { public void selected(int p) {
            if (!formats.get(p).equals(m.dateFormat)) { m.dateFormat = formats.get(p); m.dateAmbiguous = false; app.host.render(); } } });
        if (m.dateFormat.isEmpty()) m.dateFormat = formats.get(0);
        String sample = "";
        for (List<String> r : s.table.rows) if (m.date < r.size() && !r.get(m.date).isEmpty()) { sample = r.get(m.date); break; }
        LocalDate read = sample.isEmpty() ? null : StatementImport.parseDate(sample, m.dateFormat);
        if (!sample.isEmpty()) text(box, "\"" + sample + "\" reads as " + (read == null ? "nothing (wrong format)" : read.format(DAY)), 13, false, read == null ? RED : muted());
        if (m.dateAmbiguous) text(box, "These dates fit more than one format (day/month or month/day). Check the date above is right.", 13, true, RED);
    }

    private interface Pick { void set(int column); }
    private void column(LinearLayout box, String label, List<String> names, int current, Pick pick) {
        text(box, label, 12, false, muted());
        Spinner sp = spinner(box, names, names.get(current + 1));
        sp.setContentDescription(label + " column");
        sp.setOnItemSelectedListener(new SimpleSelected() { public void selected(int p) {
            if (p - 1 != current) { pick.set(p - 1); app.host.render(); } } });
    }

    // ---- 3. Review -------------------------------------------------------------------------------------------

    private List<StatementImport.Existing> existing(String currency, long walletId) {
        List<StatementImport.Existing> list = new ArrayList<>();
        for (LedgerTransaction t : app.data.transactions) if (t.currency.equals(currency)) list.add(existingKey(t.id, t.date, t.amountMinor, false, t.importKey, walletId));
        for (Income i : app.data.income) if (i.currency.equals(currency)) list.add(existingKey(i.id, i.date, i.amountMinor, true, i.importKey, walletId));
        return list;
    }
    /** An import from another wallet is not this file's, and not a typed record either: it never matches. */
    private static StatementImport.Existing existingKey(long id, String date, long amount, boolean in, String key, long walletId) {
        String own = StatementImport.lineKey(walletId, key);
        return new StatementImport.Existing(id, LocalDate.parse(date), amount, in, own != null ? own : key == null ? "" : "~other");
    }

    private Budget budgetFor(State s, StatementImport.Line l, String currency) {
        if (s.budgetChoice != null) {
            if (s.budgetChoice < 0) return null;
            for (Budget b : app.data.budgets) if (b.id == s.budgetChoice && ExpenseChecks.covers(l.date.toString(), b)) return b;
            return null;   // the chosen budget doesn't cover this date: imported without a budget
        }
        List<Budget> covering = ExpenseChecks.budgetsFor(app.data, currency, l.date.toString());
        for (Budget b : covering) if ("ACTIVE".equals(b.status)) return b;
        return null;
    }

    private void review(State s, Account wallet, StatementImport.Result result) {
        if (!result.problems.isEmpty()) {
            LinearLayout box = card();
            text(box, result.problems.size() + " row(s) can't be read and will be left out", 16, true, RED);
            int shown = 0;
            for (StatementImport.Problem p : result.problems) { if (shown++ == 10) { text(box, "…", 13, false, muted()); break; } text(box, "Row " + p.row + ": " + p.message, 13, false, muted()); }
        }
        List<StatementImport.Match> matches = StatementImport.match(result.lines, existing(wallet.currency, wallet.id));
        int fresh = 0, likely = 0, done = 0;
        for (StatementImport.Match m : matches) {
            if (m.status == StatementImport.Status.NEW) fresh++; else if (m.status == StatementImport.Status.LIKELY_DUPLICATE) likely++; else done++;
            if (!s.ticked.containsKey(m.line.key)) s.ticked.put(m.line.key, m.status == StatementImport.Status.NEW);
        }
        LinearLayout box = card();
        text(box, "3 · Review", 18, true, 0);
        text(box, fresh + " new · " + likely + " likely already recorded · " + done + " already imported", 14, true, 0);
        text(box, "Likely already recorded: you have the same amount within a day. Tick it only if it's really a different payment.", 12, false, muted());
        List<Budget> budgets = new ArrayList<>();
        for (Budget b : app.data.budgets) if (!"ARCHIVED".equals(b.status) && b.currency.equals(wallet.currency)) budgets.add(b);
        List<String> choices = new ArrayList<>(Arrays.asList("Automatic: the budget covering each date", "No budget"));
        for (Budget b : budgets) choices.add(b.name);
        String chosen = s.budgetChoice == null ? choices.get(0) : s.budgetChoice < 0 ? choices.get(1) : budgetName(s.budgetChoice);
        text(box, "Budget for the imported lines", 12, false, muted());
        Spinner budgetSpinner = spinner(box, choices, choices.contains(chosen) ? chosen : choices.get(0));
        budgetSpinner.setContentDescription("Budget for the imported lines");
        budgetSpinner.setOnItemSelectedListener(new SimpleSelected() { public void selected(int p) {
            Long next = p == 0 ? null : p == 1 ? Long.valueOf(-1) : Long.valueOf(budgets.get(p - 2).id);
            if (!Objects.equals(next, s.budgetChoice)) { s.budgetChoice = next; app.host.render(); } } });
        int count = 0;
        for (StatementImport.Match m : matches) {
            StatementImport.Line l = m.line;
            boolean imported = m.status == StatementImport.Status.ALREADY_IMPORTED;
            LinearLayout row = new LinearLayout(activity); row.setOrientation(LinearLayout.VERTICAL); row.setPadding(0, dp(6), 0, dp(6)); box.addView(row);
            CheckBox tick = new CheckBox(activity);
            String amount = (l.moneyIn ? "+" : "−") + money(l.amount, wallet.currency);
            String what = l.description.isEmpty() ? (l.moneyIn ? "Money in" : "Money out") : l.description;
            tick.setText(l.date.format(DAY) + " · " + amount + "\n" + what
                    + (imported ? "\nAlready imported" : m.status == StatementImport.Status.LIKELY_DUPLICATE ? "\nLikely already recorded: " + recorded(m.existing) : ""));
            if (l.moneyIn) tick.setTextColor(GREEN);
            tick.setMinHeight(dp(48));
            tick.setEnabled(!imported);
            tick.setChecked(!imported && Boolean.TRUE.equals(s.ticked.get(l.key)));
            tick.setOnCheckedChangeListener((b, on) -> { s.ticked.put(l.key, on); app.host.render(); });
            row.addView(tick);
            if (!imported && tick.isChecked()) {
                count++;
                Budget b = budgetFor(s, l, wallet.currency);
                if (!l.moneyIn && b != null) {
                    Long cat = s.categories.get(l.key);
                    if (cat != null && !categoryIn(cat, b)) { s.categories.remove(l.key); cat = null; }
                    final Long current = cat;
                    com.google.android.material.button.MaterialButton c = app.ui.outlinedButton(row, b.name + " · " + categoryName(current), () -> chooseCategory(s, l, b, current));
                    c.setContentDescription("Category for " + what + ", now " + categoryName(current));
                } else text(row, b == null ? "No budget" : b.name, 12, false, muted());
            }
        }
        final int chosenCount = count;
        com.google.android.material.button.MaterialButton go = app.ui.outlinedButton(box, chosenCount == 0 ? "Tick the lines to import" : "Import " + chosenCount + (chosenCount == 1 ? " line" : " lines"),
                () -> confirm("Import " + chosenCount + " into " + wallet.name + "?", "They're added as expenses and income in " + wallet.name + ". Importing this file again won't add them twice.", () -> save(s, wallet, matches)));
        go.setEnabled(chosenCount > 0);
    }

    private String recorded(StatementImport.Existing e) {
        if (e == null) return "";
        if (e.moneyIn) { for (Income i : app.data.income) if (i.id == e.id) return i.source + ", " + e.date.format(DAY); }
        else for (LedgerTransaction t : app.data.transactions) if (t.id == e.id) return (t.description.isEmpty() ? categoryName(t.categoryId) : t.description) + ", " + e.date.format(DAY);
        return e.date.format(DAY);
    }

    private boolean categoryIn(long categoryId, Budget b) { for (BudgetCategory c : app.data.categories) if (c.id == categoryId) return c.budgetId == b.id; return false; }

    private void chooseCategory(State s, StatementImport.Line l, Budget b, Long current) {
        List<BudgetCategory> cats = new ArrayList<>();
        for (BudgetCategory c : app.data.categories) if (c.budgetId == b.id) cats.add(c);
        String[] labels = new String[cats.size() + 1];
        labels[0] = "Uncategorized";
        int selected = 0;
        for (int i = 0; i < cats.size(); i++) { labels[i + 1] = cats.get(i).name; if (current != null && cats.get(i).id == current) selected = i + 1; }
        new MaterialAlertDialogBuilder(activity).setTitle("Category").setSingleChoiceItems(labels, selected, (d, w) -> {
            if (w == 0) s.categories.remove(l.key); else s.categories.put(l.key, cats.get(w - 1).id);
            d.dismiss(); app.host.render();
        }).show();
    }

    private void save(State s, Account wallet, List<StatementImport.Match> matches) {
        List<FinanceRepository.ImportRow> rows = new ArrayList<>();
        for (StatementImport.Match m : matches) {
            if (m.status == StatementImport.Status.ALREADY_IMPORTED || !Boolean.TRUE.equals(s.ticked.get(m.line.key))) continue;
            Budget b = budgetFor(s, m.line, wallet.currency);
            Long cat = m.line.moneyIn || b == null ? null : s.categories.get(m.line.key);
            rows.add(new FinanceRepository.ImportRow(m.line, b == null ? null : b.id, cat));
        }
        int chosen = rows.size();
        app.model.repository.execute(() -> {
            try {
                int saved = app.model.repository.importStatement(wallet.id, rows);
                activity.runOnUiThread(() -> toast(saved == chosen ? "Imported " + saved : "Imported " + saved + "; " + (chosen - saved) + " had been imported before"));
            } catch (RuntimeException e) {
                activity.runOnUiThread(() -> toast("Nothing was imported: " + e.getMessage()));
            }
        });
    }
}
