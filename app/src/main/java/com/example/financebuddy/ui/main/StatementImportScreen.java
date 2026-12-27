package com.example.financebuddy.ui.main;

import android.content.Intent;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.example.financebuddy.R;
import com.example.financebuddy.data.Categories;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.StatementImport;
import com.example.financebuddy.ui.common.Kit;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Phase 5 (R3.2): More › Import statement, as three steps: File, Columns, Review, then a finish card.
 * Columns is skipped when they were matched with confidence; it's still one tap away ("Adjust").
 * Nothing is saved before "Import".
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
        /** Line key → app-wide category; and the budget picked when several limit that category. */
        final Map<String, Long> categories = new HashMap<>(), budgets = new HashMap<>();
        String error;
        /** 0 file, 1 columns, 2 review, 3 done. */
        int step;
        /** Review filter: 0 new, 1 check, 2 imported, 3 all. */
        int filter;
        int imported;
    }
    public static final int PICK_FILE = 704;
    private static final String NONE = "— none —";
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault());
    private static final DateTimeFormatter LONG_DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault());
    private static final String[] STEPS = {"File", "Columns", "Review"};

    public StatementImportScreen(Shell app) { super(app); }

    private State state() {
        if (app.model.statementImport == null) app.model.statementImport = new State();
        return (State) app.model.statementImport;
    }

    /** The file's text has been read (picker result or a test): detect its columns, and skip ahead when they're certain. */
    public void loaded(String name, String text) {
        State s = state();
        s.fileName = name; s.text = text; s.ticked.clear(); s.categories.clear(); s.budgets.clear(); s.error = null; s.table = null; s.mapping = null; s.filter = 0;
        try {
            s.table = StatementImport.read(text); s.mapping = StatementImport.detect(s.table);
            s.step = s.mapping.complete() && !s.mapping.dateFormat.isEmpty() && !s.mapping.dateAmbiguous ? 2 : 1;
        } catch (IllegalArgumentException e) { s.error = e.getMessage(); s.step = 0; }
        app.host.render();
    }

    public void page(LinearLayout content) {
        State s = state();
        List<Account> wallets = walletChoices(null);
        if (s.walletId == null || wallet(wallets, s.walletId) == null) s.walletId = wallets.isEmpty() ? null : wallets.get(0).id;
        if (s.table == null && s.step > 0 && s.step < 3) s.step = 0;
        if (s.step == 3) { done(s, wallet(wallets, s.walletId)); return; }
        heading(s.step == 0 ? "Import statement" : s.step == 1 ? "Columns" : "Review", "");
        app.kit.stepBar(content, STEPS, s.step);
        if (s.step == 0) { fileStep(s, wallets); return; }
        Account wallet = wallet(wallets, s.walletId);
        if (wallet == null) { s.step = 0; fileStep(s, wallets); return; }
        if (s.step == 1) { columns(s); return; }
        StatementImport.Result result;
        try { result = StatementImport.lines(s.table, s.mapping, wallet.currency); }
        catch (IllegalArgumentException e) { s.step = 1; columns(s); return; }
        review(s, wallet, result);
    }

    private static Account wallet(List<Account> wallets, Long id) { for (Account a : wallets) if (id != null && a.id == id) return a; return null; }

    // ---- 1. File ------------------------------------------------------------------------------------------------

    private void fileStep(State s, List<Account> wallets) {
        if (wallets.isEmpty()) {
            LinearLayout box = card();
            text(box, "Add the wallet this statement is for first.", 15, false, 0);
            button(box, "Wallets & transfers", () -> activity.open(R.id.nav_wallets));
            return;
        }
        text(app.content, "Which wallet is it for?", 15, true, 0).setPadding(0, dp(16), 0, 0);
        String[] names = new String[wallets.size()];
        int selected = 0;
        for (int i = 0; i < wallets.size(); i++) { names[i] = wallets.get(i).name; if (wallets.get(i).id == s.walletId) selected = i; }
        app.kit.pills(app.content, names, selected, i -> { s.walletId = wallets.get(i).id; s.budgetChoice = null; s.categories.clear(); s.budgets.clear(); app.host.render(); });
        // the big "drop in your statement" tile
        LinearLayout tile = card();
        tile.setGravity(Gravity.CENTER_HORIZONTAL); tile.setPadding(dp(20), dp(28), dp(20), dp(28));
        ImageView icon = app.kit.tile(new Kit.Icon(R.drawable.ic_k_import, GREEN), 64);
        tile.addView(icon, new LinearLayout.LayoutParams(dp(64), dp(64)));
        TextView title = text(tile, s.text == null ? "Choose a CSV statement" : s.fileName, 17, true, 0); title.setGravity(Gravity.CENTER);
        TextView sub = text(tile, s.error != null ? "Can't read this file: " + s.error : "From your bank or mobile-money app", 13, false, s.error != null ? RED : muted());
        sub.setGravity(Gravity.CENTER);
        ((View) tile.getParent()).setOnClickListener(v -> pick());
        ((View) tile.getParent()).setContentDescription(s.text == null ? "Choose a CSV statement" : "Choose another file, now " + s.fileName);
        app.kit.primary(app.content, s.text == null ? "Choose file" : "Choose another file", this::pick);
        if (s.table != null) button(app.content, "Continue with " + s.fileName, () -> { s.step = s.mapping.complete() && !s.mapping.dateAmbiguous ? 2 : 1; app.host.render(); });
    }

    private void pick() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"text/csv", "text/comma-separated-values", "text/plain", "application/csv", "application/vnd.ms-excel"});
        activity.startActivityForResult(intent, PICK_FILE);
    }

    // ---- 2. Columns ---------------------------------------------------------------------------------------------

    private void columns(State s) {
        StatementImport.Mapping m = s.mapping;
        String sample = "";
        if (m.date >= 0) for (List<String> r : s.table.rows) if (m.date < r.size() && !r.get(m.date).isEmpty()) { sample = r.get(m.date); break; }
        if (m.dateAmbiguous && !sample.isEmpty()) dateQuestion(s, sample);
        LinearLayout box = card();
        text(box, s.fileName + " · " + s.table.rows.size() + " rows", 13, false, muted());
        List<String> names = new ArrayList<>(); names.add(NONE);
        for (int i = 0; i < s.table.header.size(); i++) names.add(s.table.header.get(i).isEmpty() ? "Column " + (i + 1) : s.table.header.get(i));
        column(box, "Date", names, m.date, c -> { m.date = c; List<String> f = c < 0 ? Collections.emptyList() : StatementImport.dateFormats(s.table, c); m.dateFormat = f.isEmpty() ? "" : f.get(0); m.dateAmbiguous = f.size() > 1; });
        column(box, "Description", names, m.description, c -> m.description = c);
        column(box, "Amount", names, m.amount, c -> { m.amount = c; if (c >= 0) { m.debit = StatementImport.NONE; m.credit = StatementImport.NONE; } });
        column(box, "Money out", names, m.debit, c -> { m.debit = c; if (c >= 0) m.amount = StatementImport.NONE; });
        column(box, "Money in", names, m.credit, c -> { m.credit = c; if (c >= 0) m.amount = StatementImport.NONE; });
        column(box, "Fee", names, m.fee, c -> m.fee = c);
        column(box, "Reference", names, m.reference, c -> m.reference = c);
        if (m.amount >= 0) {
            CheckBox positive = new CheckBox(activity);
            positive.setText("Money out is positive");
            positive.setChecked(m.outIsPositive); positive.setMinHeight(dp(48)); box.addView(positive);
            positive.setOnCheckedChangeListener((b, on) -> { m.outIsPositive = on; app.host.render(); });
        }
        if (m.date >= 0 && !m.dateAmbiguous) {
            List<String> formats = new ArrayList<>(StatementImport.dateFormats(s.table, m.date));
            for (String f : StatementImport.DATE_FORMATS) if (!formats.contains(f)) formats.add(f);
            if (m.dateFormat.isEmpty()) m.dateFormat = formats.get(0);
            LinearLayout line = row(box, "Date format");
            Spinner format = spinner(line, formats, m.dateFormat);
            format.setContentDescription("Date format");
            format.setOnItemSelectedListener(new SimpleSelected() { public void selected(int p) {
                if (!formats.get(p).equals(m.dateFormat)) { m.dateFormat = formats.get(p); app.host.render(); } } });
            LocalDate read = sample.isEmpty() ? null : StatementImport.parseDate(sample, m.dateFormat);
            if (!sample.isEmpty()) text(box, "“" + sample + "” → " + (read == null ? "not a date in this format" : read.format(LONG_DAY)), 13, false, read == null ? RED : muted());
        }
        String missing = m.date < 0 ? "Pick the date column" : !m.complete() ? "Pick the amount, or money out and in" : m.dateAmbiguous ? "Answer the date question above" : null;
        com.google.android.material.button.MaterialButton go = app.kit.primary(app.content, missing == null ? "Continue" : missing, () -> { s.step = 2; app.host.render(); });
        go.setEnabled(missing == null);
    }

    /** "Is 03/04/2027 the 3 Apr or the 4 Mar?": one tap settles day/month order. */
    private void dateQuestion(State s, String sample) {
        StatementImport.Mapping m = s.mapping;
        List<String> fits = StatementImport.dateFormats(s.table, m.date);
        LinearLayout box = card();
        text(box, "Which date is “" + sample + "”?", 17, true, 0);
        LinearLayout answers = new LinearLayout(activity); box.addView(answers);
        Set<LocalDate> shown = new HashSet<>();
        for (String f : fits) {
            LocalDate d = StatementImport.parseDate(sample, f);
            if (d == null || !shown.add(d)) continue;
            com.google.android.material.button.MaterialButton b = app.ui.outlinedButton(answers, d.format(LONG_DAY), () -> { m.dateFormat = f; m.dateAmbiguous = false; app.host.render(); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1); p.setMargins(0, 0, dp(8), 0); b.setLayoutParams(p);
            if (shown.size() == 2) break;
        }
    }

    private interface Pick { void set(int column); }
    private LinearLayout row(LinearLayout box, String label) {
        LinearLayout line = new LinearLayout(activity); line.setGravity(Gravity.CENTER_VERTICAL); line.setMinimumHeight(dp(48));
        TextView t = new TextView(activity); t.setText(label); t.setTextSize(14); t.setTextColor(muted());
        line.addView(t, new LinearLayout.LayoutParams(dp(110), -2));
        box.addView(line); return line;
    }
    private void column(LinearLayout box, String label, List<String> names, int current, Pick pick) {
        Spinner sp = spinner(row(box, label), names, names.get(current + 1));
        sp.setContentDescription(label + " column");
        sp.setOnItemSelectedListener(new SimpleSelected() { public void selected(int p) {
            if (p - 1 != current) { pick.set(p - 1); app.host.render(); } } });
    }

    // ---- 3. Review ----------------------------------------------------------------------------------------------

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

    /** The budget a line goes into, now that its category is known. */
    private Budget target(State s, StatementImport.Line l, String currency) {
        Long category = s.categories.get(l.key);
        if (category == null || l.moneyIn || s.budgetChoice != null) return budgetFor(s, l, currency);
        Categories.Match m = Categories.match(app.data.budgets, app.data.categories, category, currency, l.date.toString());
        Long picked = s.budgets.get(l.key);
        for (Budget b : m.choices) if (picked != null && b.id == picked) return b;
        return m.mustAsk() ? null : m.line != null ? m.budget : budgetFor(s, l, currency);
    }

    private void review(State s, Account wallet, StatementImport.Result result) {
        List<StatementImport.Match> matches = StatementImport.match(result.lines, existing(wallet.currency, wallet.id));
        int fresh = 0, likely = 0, done = 0; long in = 0, out = 0; int count = 0;
        for (StatementImport.Match m : matches) {
            if (m.status == StatementImport.Status.NEW) fresh++; else if (m.status == StatementImport.Status.LIKELY_DUPLICATE) likely++; else done++;
            if (!s.ticked.containsKey(m.line.key)) s.ticked.put(m.line.key, m.status == StatementImport.Status.NEW);
            if (m.status != StatementImport.Status.ALREADY_IMPORTED && Boolean.TRUE.equals(s.ticked.get(m.line.key))) {
                count++; if (m.line.moneyIn) in = add(in, m.line.amount); else out = add(out, m.line.amount);
            }
        }
        // hero: what will be imported
        LinearLayout hero = app.homeWidgets.gradientCard(app.content);
        LinearLayout top = new LinearLayout(activity); top.setGravity(Gravity.CENTER_VERTICAL); hero.addView(top);
        TextView file = new TextView(activity); file.setText(s.fileName + " · " + wallet.name); file.setTextSize(14); file.setTextColor(app.homeWidgets.onCardMuted());
        top.addView(file, new LinearLayout.LayoutParams(0, -2, 1));
        TextView adjust = new TextView(activity); adjust.setText("Columns ✓ · Adjust"); adjust.setTextSize(12); adjust.setTextColor(app.homeWidgets.onCard());
        adjust.setMinHeight(dp(48)); adjust.setGravity(Gravity.CENTER_VERTICAL); adjust.setPadding(dp(8), 0, 0, 0);
        adjust.setOnClickListener(v -> { s.step = 1; app.host.render(); }); adjust.setContentDescription("Adjust columns");
        top.addView(adjust);
        TextView big = new TextView(activity); big.setTextSize(32); big.setTypeface(null, Typeface.BOLD); big.setTextColor(app.homeWidgets.onCard());
        big.setText(count + (count == 1 ? " line to import" : " lines to import")); hero.addView(big);
        TextView sums = new TextView(activity); sums.setTextSize(14); sums.setTypeface(null, Typeface.BOLD); sums.setTextColor(app.homeWidgets.onCard());
        sums.setText("+" + money(in, wallet.currency) + " in   −" + money(out, wallet.currency) + " out"); hero.addView(sums);
        if (!result.problems.isEmpty()) {
            TextView skipped = new TextView(activity); skipped.setText(result.problems.size() + " unreadable row(s) left out · See"); skipped.setTextSize(12);
            skipped.setTextColor(app.homeWidgets.onCardMuted()); skipped.setMinHeight(dp(48)); skipped.setGravity(Gravity.CENTER_VERTICAL);
            skipped.setOnClickListener(v -> { StringBuilder b = new StringBuilder(); int n = 0; for (StatementImport.Problem p : result.problems) { if (n++ == 20) { b.append("…"); break; } b.append("Row ").append(p.row).append(": ").append(p.message).append('\n'); } app.ui.info("Rows left out", b.toString().trim()); });
            hero.addView(skipped);
        }
        // filters and the budget chip
        String[] filters = {"New " + fresh, "Check " + likely, "Imported " + done, "All"};
        app.kit.pills(app.content, filters, s.filter, i -> { s.filter = i; app.host.render(); });
        List<Budget> budgets = new ArrayList<>();
        for (Budget b : app.data.budgets) if (!"ARCHIVED".equals(b.status) && b.currency.equals(wallet.currency)) budgets.add(b);
        List<String> choices = new ArrayList<>(Arrays.asList("Budget: automatic", "No budget"));
        for (Budget b : budgets) choices.add("Budget: " + b.name);
        String chosen = s.budgetChoice == null ? choices.get(0) : s.budgetChoice < 0 ? choices.get(1) : "Budget: " + budgetName(s.budgetChoice);
        Spinner budgetSpinner = spinner(app.content, choices, choices.contains(chosen) ? chosen : choices.get(0));
        budgetSpinner.setContentDescription("Budget for the imported lines");
        budgetSpinner.setOnItemSelectedListener(new SimpleSelected() { public void selected(int p) {
            Long next = p == 0 ? null : p == 1 ? Long.valueOf(-1) : Long.valueOf(budgets.get(p - 2).id);
            if (!Objects.equals(next, s.budgetChoice)) { s.budgetChoice = next; app.host.render(); } } });
        // the lines
        LinearLayout list = card();
        int shown = 0, order = 0;
        for (StatementImport.Match m : matches) {
            boolean show = s.filter == 3 || (s.filter == 0 && m.status == StatementImport.Status.NEW)
                    || (s.filter == 1 && m.status == StatementImport.Status.LIKELY_DUPLICATE) || (s.filter == 2 && m.status == StatementImport.Status.ALREADY_IMPORTED);
            if (!show) continue;
            shown++;
            lineRow(list, s, wallet, m, order++);
        }
        if (shown == 0) text(list, s.filter == 0 ? "Nothing new in this file." : s.filter == 1 ? "No possible duplicates." : s.filter == 2 ? "Nothing imported from this file yet." : "No lines.", 14, false, muted());
        final int chosenCount = count;
        com.google.android.material.button.MaterialButton go = app.kit.primary(app.content, chosenCount == 0 ? "Tick the lines to import" : "Import " + chosenCount + (chosenCount == 1 ? " line" : " lines"),
                () -> confirm("Import " + chosenCount + " into " + wallet.name + "?", "Importing this file again won't add them twice.", () -> save(s, wallet, matches)));
        go.setEnabled(chosenCount > 0);
    }

    private void lineRow(LinearLayout list, State s, Account wallet, StatementImport.Match m, int order) {
        StatementImport.Line l = m.line;
        boolean imported = m.status == StatementImport.Status.ALREADY_IMPORTED, likely = m.status == StatementImport.Status.LIKELY_DUPLICATE;
        String what = l.description.isEmpty() ? (l.moneyIn ? "Money in" : "Money out") : l.description;
        Budget b = target(s, l, wallet.currency);
        Category cat = app.data.category(s.categories.get(l.key));
        String sub = imported ? "Already imported · " + l.date.format(DAY)
                : likely ? "Possible duplicate of " + recorded(m.existing)
                : l.date.format(DAY) + (l.moneyIn ? " · Income" : cat != null ? " · " + cat.name + (b != null ? " · " + b.name : "") : b != null ? " · " + b.name : "");
        LinearLayout row = app.kit.row(list, app.kit.forName(cat != null ? cat.name : what, l.moneyIn), what, sub,
                (l.moneyIn ? "+" : "−") + money(l.amount, wallet.currency), l.moneyIn ? GREEN : RED, null);
        if (likely) ((TextView) ((LinearLayout) row.getChildAt(1)).getChildAt(1)).setTextColor(ORANGE);
        CheckBox tick = new CheckBox(activity);
        tick.setEnabled(!imported);
        tick.setChecked(!imported && Boolean.TRUE.equals(s.ticked.get(l.key)));
        tick.setContentDescription("Import " + what + ", " + l.date.format(LONG_DAY));
        tick.setOnCheckedChangeListener((v, on) -> { s.ticked.put(l.key, on); app.host.render(); });
        tick.setMinWidth(dp(48)); tick.setMinHeight(dp(48));
        row.addView(tick);
        if (!imported) { row.setClickable(true); row.setOnClickListener(v -> tick.toggle()); }
        // expense lines: long-press (or the category pill) picks a category
        if (!imported && !l.moneyIn && tick.isChecked()) {
            final String current = cat == null ? null : cat.name;
            row.setOnLongClickListener(v -> { chooseCategory(s, l, wallet.currency, cat); return true; });
            com.example.financebuddy.ui.common.A11y.onTap(row, "tick or untick");
            TextView pill = new TextView(activity); pill.setText((current == null ? "Pick a category" : current) + " ▾"); pill.setTextSize(12);
            pill.setTextColor(app.homeWidgets.color(R.color.fb_on_tint)); pill.setMinHeight(dp(48)); pill.setGravity(Gravity.CENTER_VERTICAL);
            pill.setPadding(dp(54), 0, 0, 0);
            pill.setContentDescription("Category for " + what + ", now " + (current == null ? "Uncategorized" : current));
            pill.setOnClickListener(v -> chooseCategory(s, l, wallet.currency, cat));
            list.addView(pill);
        }
        app.kit.rise(row, order);
    }

    private String recorded(StatementImport.Existing e) {
        if (e == null) return "";
        if (e.moneyIn) { for (Income i : app.data.income) if (i.id == e.id) return i.source + ", " + e.date.format(DAY); }
        else for (LedgerTransaction t : app.data.transactions) if (t.id == e.id) return (t.description.isEmpty() ? app.data.categoryName(t) : t.description) + ", " + e.date.format(DAY);
        return e.date.format(DAY);
    }

    private void chooseCategory(State s, StatementImport.Line l, String currency, Category current) {
        List<Category> cats = ExpenseChecks.categoryChoices(app.data);
        if (current != null && !cats.contains(current)) cats.add(0, current);
        String[] labels = new String[cats.size() + 2];
        labels[0] = "Uncategorized"; labels[labels.length - 1] = CategorySpinner.NEW;
        for (int i = 0; i < cats.size(); i++) labels[i + 1] = cats.get(i).name;
        new MaterialAlertDialogBuilder(activity).setTitle("Category").setSingleChoiceItems(labels, current == null ? 0 : cats.indexOf(current) + 1, (d, w) -> {
            d.dismiss();
            if (w == labels.length - 1) { CategorySpinner.create(app, c -> setCategory(s, l, currency, c)); return; }
            setCategory(s, l, currency, w == 0 ? null : cats.get(w - 1));
        }).show();
    }
    private void setCategory(State s, StatementImport.Line l, String currency, Category c) {
        s.budgets.remove(l.key);
        if (c == null) s.categories.remove(l.key); else s.categories.put(l.key, c.id);
        app.host.render();
        if (c == null || s.budgetChoice != null) return;
        List<Budget> choices = Categories.match(app.data.budgets, app.data.categories, c.id, currency, l.date.toString()).choices;
        if (choices.isEmpty()) return;
        String[] names = new String[choices.size()];
        for (int i = 0; i < names.length; i++) names[i] = choices.get(i).name;
        new MaterialAlertDialogBuilder(activity).setTitle("Which budget does this " + c.name + " count in?")
                .setItems(names, (d, w) -> { s.budgets.put(l.key, choices.get(w).id); app.host.render(); }).setNegativeButton("No budget", null).show();
    }

    private void save(State s, Account wallet, List<StatementImport.Match> matches) {
        List<FinanceRepository.ImportRow> rows = new ArrayList<>();
        for (StatementImport.Match m : matches) {
            if (m.status == StatementImport.Status.ALREADY_IMPORTED || !Boolean.TRUE.equals(s.ticked.get(m.line.key))) continue;
            Budget b = target(s, m.line, wallet.currency);
            Long cat = m.line.moneyIn ? null : s.categories.get(m.line.key);
            BudgetCategory limit = b == null ? null : Categories.line(app.data.categories, b.id, cat, null);
            rows.add(new FinanceRepository.ImportRow(m.line, b == null ? null : b.id, limit == null ? null : limit.id, cat));
        }
        int chosen = rows.size();
        app.model.repository.execute(() -> {
            try {
                int saved = app.model.repository.importStatement(wallet.id, rows);
                activity.runOnUiThread(() -> {
                    s.imported = saved; s.step = 3; app.host.render();
                    if (saved != chosen) toast((chosen - saved) + " had been imported before");
                });
            } catch (RuntimeException e) {
                activity.runOnUiThread(() -> toast("Nothing was imported: " + e.getMessage()));
            }
        });
    }

    // ---- Done ---------------------------------------------------------------------------------------------------

    private void done(State s, Account wallet) {
        LinearLayout box = card();
        box.setGravity(Gravity.CENTER_HORIZONTAL); box.setPadding(dp(20), dp(36), dp(20), dp(28));
        ImageView check = app.kit.tile(new Kit.Icon(R.drawable.ic_k_check, GREEN), 84);
        box.addView(check, new LinearLayout.LayoutParams(dp(84), dp(84)));
        if (app.kit.motion()) { check.setScaleX(0.4f); check.setScaleY(0.4f); check.animate().scaleX(1f).scaleY(1f).setInterpolator(new android.view.animation.OvershootInterpolator(2.2f)).setDuration(420).start(); }
        TextView t = text(box, s.imported + (s.imported == 1 ? " line imported" : " lines imported"), 22, true, 0); t.setGravity(Gravity.CENTER);
        TextView sub = text(box, "Into " + (wallet == null ? "your wallet" : wallet.name) + ". Importing this file again adds nothing.", 14, false, muted()); sub.setGravity(Gravity.CENTER);
        app.kit.primary(app.content, "See them in Money", () -> { s.step = 2; activity.selectTab(R.id.nav_money); });
        button(app.content, "Back to the review", () -> { s.step = 2; s.filter = 2; app.host.render(); });
    }
}
