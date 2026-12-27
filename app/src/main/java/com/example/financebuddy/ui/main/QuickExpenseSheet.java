package com.example.financebuddy.ui.main;

import android.app.DatePickerDialog;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.FragmentActivity;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.data.Categories;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.FinanceMath;
import com.example.financebuddy.ui.common.Money;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;
import java.time.LocalDate;
import java.util.*;

/**
 * Quick expense: amount (keyboard already open) → a category from the drop-down → Save.
 * Date (Today / Yesterday / Pick), wallet and an optional note are pre-filled and one tap to change.
 * Warnings appear inline as you type; they never block saving (decision 2026-12-16).
 * A BottomSheetDialogFragment, so it survives rotation: the chips' choices are saved in the bundle and
 * the typed text comes back through the fields' own saved state (fixed view ids).
 */
public class QuickExpenseSheet extends BottomSheetDialogFragment {
    private static final String TAG = "quick-expense";
    public static final int AMOUNT_ID = 0x00F10001, NOTE_ID = 0x00F10002, CATEGORY_ID = 0x00F10003;
    /** The answer to "which budget?" when several limit the category: not given yet, or none of them. */
    private static final long ASK = -2, NO_BUDGET = -1;

    private Shell app;
    private String currency, date;
    private long budgetPick = ASK, walletId = -1;
    private String method = "Cash";
    private EditText amount, note;
    private TextView warning, destination;
    private ChipGroup dateGroup;
    private CategorySpinner category;
    /** "Which budget?", shown only when there is something to choose. */
    private LinearLayout ask;
    private List<Long> asked = new ArrayList<>();

    public static void open(FragmentActivity activity) {
        if (activity.getSupportFragmentManager().isStateSaved() || activity.getSupportFragmentManager().findFragmentByTag(TAG) != null) return;
        new QuickExpenseSheet().show(activity.getSupportFragmentManager(), TAG);
    }

    @Override public void onCreate(@Nullable Bundle saved) {
        super.onCreate(saved);
        app = ((MainActivity) requireActivity()).shell();
        currency = app.currency;
        date = LocalDate.now().toString();
        Account wallet = ExpenseChecks.defaultWallet(app.data, currency);
        if (wallet != null) walletId = wallet.id;
        if (saved != null) {
            currency = saved.getString("currency", currency); date = saved.getString("date", date);
            budgetPick = saved.getLong("budget", ASK); walletId = saved.getLong("wallet", walletId); method = saved.getString("method", method);
        }
    }

    @Override public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("currency", currency); out.putString("date", date);
        out.putLong("budget", budgetPick); out.putLong("wallet", walletId); out.putString("method", method);
    }

    @Override public void onStart() {
        super.onStart();
        BottomSheetDialog dialog = (BottomSheetDialog) getDialog();
        if (dialog == null) return;
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        dialog.getBehavior().setSkipCollapsed(true);
        if (dialog.getWindow() != null)
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        amount.requestFocus();
    }

    @Nullable @Override public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle saved) {
        Context c = requireContext();
        ScrollView scroll = new ScrollView(c);
        LinearLayout box = new LinearLayout(c); box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(20));
        scroll.addView(box);

        // Save sits in the title row so the open keyboard never covers it: + → amount → category → Save.
        LinearLayout header = new LinearLayout(c); header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(c); title.setText("Quick expense"); title.setTextSize(20); title.setTypeface(null, Typeface.BOLD);
        ViewCompat.setAccessibilityHeading(title, true);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        MaterialButton save = new MaterialButton(c); save.setText("Save"); save.setAllCaps(false); save.setMinHeight(dp(48));
        save.setOnClickListener(v -> save());
        header.addView(save);
        box.addView(header);

        LinearLayout amountRow = new LinearLayout(c); amountRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView code = new TextView(c); code.setText(currency); code.setTextSize(20); code.setPadding(0, 0, dp(10), 0);
        amountRow.addView(code);
        amount = new EditText(c); amount.setId(AMOUNT_ID); amount.setHint("0"); amount.setTextSize(32); amount.setTypeface(null, Typeface.BOLD);
        amount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        amount.setImeOptions(EditorInfo.IME_ACTION_DONE);
        com.example.financebuddy.ui.common.A11y.label(amount, "Amount in " + currency);
        amountRow.addView(amount, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        box.addView(amountRow);
        warning = label(box, "", 14, false);
        warning.setTextColor(MaterialColors.getColor(box, androidx.appcompat.R.attr.colorError));
        warning.setVisibility(View.GONE);
        ViewCompat.setAccessibilityLiveRegion(warning, ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE);

        category = com.example.financebuddy.ui.common.Fields.choice(app.ui, box, "Category", new CategorySpinner(app, "Uncategorized", (Long) null));
        category.setId(CATEGORY_ID);   // keeps its own choice across a rotation
        category.onChange(this::refreshWarnings);
        ask = new LinearLayout(c); ask.setOrientation(LinearLayout.VERTICAL); box.addView(ask);
        destination = label(box, "", 12, false);
        destination.setTextColor(MaterialColors.getColor(box, android.R.attr.textColorSecondary));

        label(box, "Date", 14, true).setPadding(0, dp(12), 0, dp(4));
        dateGroup = chipGroup(box);

        List<Account> wallets = ExpenseChecks.wallets(app.data, currency);
        label(box, wallets.isEmpty() ? "Paid with" : "Wallet", 14, true).setPadding(0, dp(12), 0, dp(4));
        ChipGroup paid = chipGroup(box);
        if (wallets.isEmpty()) {
            for (String m : new String[]{"Cash", "Mobile Money", "Other"}) chip(paid, m, m.equals(method), () -> method = m);
        } else {
            for (Account a : wallets) chip(paid, a.name, a.id == walletId, () -> walletId = a.id);
        }

        note = new EditText(c); note.setMinimumHeight(dp(48)); note.setId(NOTE_ID); note.setHint("Note (optional)"); note.setSingleLine(true);
        note.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        box.addView(note);

        MaterialButton more = new MaterialButton(c, null, androidx.appcompat.R.attr.borderlessButtonStyle);
        more.setText("More options (budget, notes, recurring)"); more.setAllCaps(false); more.setOnClickListener(v -> moreOptions());
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); ml.gravity = Gravity.END;
        box.addView(more, ml);

        amount.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int d) {}
            public void onTextChanged(CharSequence s, int a, int b, int d) {}
            public void afterTextChanged(Editable s) { refreshWarnings(); }
        });
        amount.setOnEditorActionListener((v, action, event) -> { if (action == EditorInfo.IME_ACTION_DONE) { save(); return true; } return false; });
        drawDates();
        refreshWarnings();
        return scroll;
    }

    // ---- chips

    private void drawDates() {
        dateGroup.removeAllViews();
        LocalDate today = LocalDate.now(), chosen = LocalDate.parse(date);
        chip(dateGroup, "Today", chosen.equals(today), () -> setDate(today));
        chip(dateGroup, "Yesterday", chosen.equals(today.minusDays(1)), () -> setDate(today.minusDays(1)));
        boolean other = !chosen.equals(today) && !chosen.equals(today.minusDays(1));
        chip(dateGroup, other ? com.example.financebuddy.ui.common.Dates.day(chosen.toString()) : "Pick a date…", other, this::pickDate);
    }

    private void setDate(LocalDate d) {
        if (!ExpenseChecks.allowedDate(d, LocalDate.now())) return;
        date = d.toString();
        drawDates();
        refreshWarnings();
    }

    private void pickDate() {
        LocalDate d = LocalDate.parse(date);
        DatePickerDialog picker = new DatePickerDialog(requireContext(), (view, y, m, day) -> setDate(LocalDate.of(y, m + 1, day)), d.getYear(), d.getMonthValue() - 1, d.getDayOfMonth());
        picker.getDatePicker().setMaxDate(System.currentTimeMillis());   // no future expenses
        picker.setOnCancelListener(x -> drawDates());
        picker.show();
    }

    // ---- warnings and saving

    private Categories.Match match() { return Categories.match(app.data.budgets, app.data.categories, category.categoryId(), currency, date); }

    /** The budget it goes into: found by the rule, or the user's answer when several limit the category. */
    private Budget budget(Categories.Match m) {
        for (Budget b : m.choices) if (b.id == budgetPick) return b;
        return m.budget;
    }
    private BudgetCategory limit(Categories.Match m) {
        Budget b = budget(m);
        return b == null ? null : Categories.line(app.data.categories, b.id, category.categoryId(), null);
    }
    private boolean unanswered(Categories.Match m) { return m.mustAsk() && budget(m) == null && budgetPick != NO_BUDGET; }

    private void drawAsk(Categories.Match m) {
        List<Long> now = new ArrayList<>();
        for (Budget b : m.choices) now.add(b.id);
        if (now.equals(asked)) return;
        asked = now;
        ask.removeAllViews();
        if (now.isEmpty()) return;
        List<String> labels = new ArrayList<>(); labels.add("Choose a budget");
        for (Budget b : m.choices) labels.add(b.name);
        labels.add("No budget");
        int selected = budgetPick == NO_BUDGET ? labels.size() - 1 : now.indexOf(budgetPick) + 1;
        android.widget.Spinner which = com.example.financebuddy.ui.common.Fields.choice(app.ui, ask, "Count it in", app.ui.adapter(labels), selected);
        which.setSaveEnabled(false);   // the answer is restored from the bundle
        which.setOnItemSelectedListener(new AppScreen.SimpleSelected() { public void selected(int p) {
            budgetPick = p == 0 ? ASK : p > now.size() ? NO_BUDGET : now.get(p - 1);
            refreshWarnings();
        } });
    }

    /** The typed amount in minor units, or -1 while it is empty or not a valid amount yet. */
    private long typed() {
        try { long v = FinanceMath.parseMoney(Money.value(amount), currency); return v > 0 ? v : -1; }
        catch (RuntimeException e) { return -1; }
    }

    private void refreshWarnings() {
        if (warning == null) return;
        Categories.Match m = match();
        drawAsk(m);
        Budget b = budget(m); BudgetCategory limit = limit(m);
        destination.setText(unanswered(m) ? category.name() + " has a limit in more than one budget. Choose where this counts."
                : b == null ? "Not in a budget" : limit == null ? "Goes into the " + b.name + " budget" : "Counts against " + limit.name + " in " + b.name);
        long value = typed();
        if (value <= 0) { warning.setVisibility(View.GONE); return; }
        StringBuilder text = new StringBuilder();
        for (ExpenseChecks.Warning w : ExpenseChecks.warnings(app.data, currency, date, value, b, limit, null)) {
            if (text.length() > 0) text.append('\n');
            String over = Money.format(w.over, currency);
            if (w.kind == ExpenseChecks.Warning.CATEGORY) text.append("⚠ ").append(over).append(" over the ").append(w.name).append(" limit");
            else if (w.kind == ExpenseChecks.Warning.BUDGET) text.append("⚠ ").append(over).append(" over the ").append(w.name).append(" plan");
            else text.append("⚠ ").append(over).append(" more than the cash you have recorded");
        }
        if (text.length() > 0) text.append("\nYou can still save it.");
        warning.setText(text);
        warning.setVisibility(text.length() == 0 ? View.GONE : View.VISIBLE);
    }

    private void save() {
        long value = typed();
        if (value <= 0) { amount.setError("Enter an amount above 0"); amount.requestFocus(); return; }
        if (!ExpenseChecks.allowedDate(LocalDate.parse(date), LocalDate.now())) { app.activityScreen.toast("Recorded expenses cannot be future-dated."); return; }
        if (unanswered(match())) { warning.setText("Choose which budget this counts in, or No budget."); warning.setVisibility(View.VISIBLE); return; }
        LedgerTransaction t = draft(value);
        app.activityScreen.write(() -> app.model.repository.saveTransaction(t));
        dismiss();
    }

    private LedgerTransaction draft(long value) {
        LedgerTransaction t = new LedgerTransaction();
        t.amountMinor = Math.max(0, value); t.currency = currency; t.date = date;
        t.description = Money.value(note);
        Categories.Match m = match(); Budget b = budget(m); BudgetCategory limit = limit(m);
        t.globalCategoryId = category.categoryId();
        t.budgetId = b == null ? null : b.id;
        t.categoryId = limit == null ? null : limit.id;
        t.accountId = walletId < 0 ? null : walletId;   // the repository sets the payment method from the wallet
        t.paymentMethod = method;
        return t;
    }

    /** The full form, with what was typed here carried over. */
    private void moreOptions() {
        FormDialog.openExpenseDraft(requireActivity(), draft(Math.max(0, typed())));
        dismiss();
    }

    // ---- small view helpers

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView label(LinearLayout parent, String text, int sp, boolean bold) {
        TextView v = new TextView(requireContext()); v.setText(text); v.setTextSize(sp);
        if (bold) v.setTypeface(null, Typeface.BOLD);
        parent.addView(v); return v;
    }

    private ChipGroup chipGroup(LinearLayout parent) {
        ChipGroup g = new ChipGroup(requireContext()); g.setSingleSelection(true); g.setSelectionRequired(true);
        parent.addView(g); return g;
    }

    private void chip(ChipGroup group, String text, boolean checked, Runnable onPick) {
        Chip chip = new Chip(requireContext(), null, com.google.android.material.R.attr.chipStyle);
        chip.setText(text); chip.setCheckable(true); chip.setCheckedIconVisible(true);
        chip.setId(View.generateViewId());
        chip.setSaveEnabled(false);   // the choice is restored from the bundle, not from view state
        group.addView(chip);
        chip.setChecked(checked);
        chip.setOnClickListener(v -> { chip.setChecked(true); onPick.run(); });
    }
}
