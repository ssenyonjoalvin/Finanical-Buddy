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
 * Quick expense: amount (keyboard already open) → a category chip → Save. Three taps from the + button.
 * Date (Today / Yesterday / Pick), wallet and an optional note are pre-filled and one tap to change.
 * Warnings appear inline as you type; they never block saving (decision 2026-12-16).
 * A BottomSheetDialogFragment, so it survives rotation: the chips' choices are saved in the bundle and
 * the typed text comes back through the fields' own saved state (fixed view ids).
 */
public class QuickExpenseSheet extends BottomSheetDialogFragment {
    private static final String TAG = "quick-expense";
    public static final int AMOUNT_ID = 0x00F10001, NOTE_ID = 0x00F10002;
    private static final int MAX_CHIPS = 8;

    private Shell app;
    private String currency, date;
    private long categoryId = -1, walletId = -1;
    private String method = "Cash";
    private EditText amount, note;
    private TextView warning, destination;
    private ChipGroup categoryGroup, dateGroup;
    private List<ExpenseChecks.Choice> choices = new ArrayList<>();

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
            categoryId = saved.getLong("category", -1); walletId = saved.getLong("wallet", walletId); method = saved.getString("method", method);
        }
    }

    @Override public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("currency", currency); out.putString("date", date);
        out.putLong("category", categoryId); out.putLong("wallet", walletId); out.putString("method", method);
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

        label(box, "Category", 14, true).setPadding(0, dp(12), 0, dp(4));
        categoryGroup = chipGroup(box);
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
        drawCategories();
        return scroll;
    }

    // ---- chips

    private void drawCategories() {
        categoryGroup.removeAllViews();
        choices = ExpenseChecks.categories(app.data, currency, date, MAX_CHIPS);
        boolean found = false;
        for (ExpenseChecks.Choice ch : choices) if (ch.category.id == categoryId) found = true;
        if (!found) categoryId = -1;   // not in a budget that fits the new date
        for (ExpenseChecks.Choice ch : choices) chip(categoryGroup, ch.label, ch.category.id == categoryId, () -> { categoryId = ch.category.id; refreshWarnings(); });
        chip(categoryGroup, "Uncategorized", categoryId == -1, () -> { categoryId = -1; refreshWarnings(); });
        refreshWarnings();
    }

    private void drawDates() {
        dateGroup.removeAllViews();
        LocalDate today = LocalDate.now(), chosen = LocalDate.parse(date);
        chip(dateGroup, "Today", chosen.equals(today), () -> setDate(today));
        chip(dateGroup, "Yesterday", chosen.equals(today.minusDays(1)), () -> setDate(today.minusDays(1)));
        boolean other = !chosen.equals(today) && !chosen.equals(today.minusDays(1));
        chip(dateGroup, other ? chosen.toString() : "Pick a date…", other, this::pickDate);
    }

    private void setDate(LocalDate d) {
        if (!ExpenseChecks.allowedDate(d, LocalDate.now())) return;
        date = d.toString();
        drawDates();
        drawCategories();
    }

    private void pickDate() {
        LocalDate d = LocalDate.parse(date);
        DatePickerDialog picker = new DatePickerDialog(requireContext(), (view, y, m, day) -> setDate(LocalDate.of(y, m + 1, day)), d.getYear(), d.getMonthValue() - 1, d.getDayOfMonth());
        picker.getDatePicker().setMaxDate(System.currentTimeMillis());   // no future expenses
        picker.setOnCancelListener(x -> drawDates());
        picker.show();
    }

    // ---- warnings and saving

    private ExpenseChecks.Choice chosen() {
        for (ExpenseChecks.Choice ch : choices) if (ch.category.id == categoryId) return ch;
        return null;
    }

    private Budget budget() {
        ExpenseChecks.Choice ch = chosen();
        return ch != null ? ch.budget : ExpenseChecks.onlyBudget(app.data, currency, date);
    }

    /** The typed amount in minor units, or -1 while it is empty or not a valid amount yet. */
    private long typed() {
        try { long v = FinanceMath.parseMoney(Money.value(amount), currency); return v > 0 ? v : -1; }
        catch (RuntimeException e) { return -1; }
    }

    private void refreshWarnings() {
        if (warning == null) return;
        Budget b = budget();
        destination.setText(b == null ? "Not in a budget" : "Goes into the " + b.name + " budget");
        long value = typed();
        if (value <= 0) { warning.setVisibility(View.GONE); return; }
        ExpenseChecks.Choice ch = chosen();
        StringBuilder text = new StringBuilder();
        for (ExpenseChecks.Warning w : ExpenseChecks.warnings(app.data, currency, date, value, b, ch == null ? null : ch.category, null)) {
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
        LedgerTransaction t = draft(value);
        app.activityScreen.write(() -> app.model.repository.saveTransaction(t));
        dismiss();
    }

    private LedgerTransaction draft(long value) {
        LedgerTransaction t = new LedgerTransaction();
        t.amountMinor = Math.max(0, value); t.currency = currency; t.date = date;
        t.description = Money.value(note);
        Budget b = budget(); ExpenseChecks.Choice ch = chosen();
        t.budgetId = b == null ? null : b.id;
        t.categoryId = ch == null ? null : ch.category.id;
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
