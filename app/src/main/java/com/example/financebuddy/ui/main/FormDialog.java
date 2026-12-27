package com.example.financebuddy.ui.main;

import android.app.Dialog;
import android.os.Bundle;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentActivity;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.data.entity.Income;
import com.example.financebuddy.data.entity.LedgerTransaction;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * The expense and income forms as dialog fragments, so Android re-creates them after rotation.
 * Only the kind and the record id are saved; typed values come back through the views' own saved
 * state (MaterialForm gives each input a fixed id).
 */
public class FormDialog extends DialogFragment {
    public static final String EXPENSE = "expense", INCOME = "income";
    private static final String TAG = "form";

    /** id = -1 for a new record. */
    public static void open(FragmentActivity activity, String kind, long id) {
        if (activity.getSupportFragmentManager().isStateSaved()) return;   // the activity is going away
        FormDialog dialog = new FormDialog();
        Bundle args = new Bundle(); args.putString("kind", kind); args.putLong("id", id);
        dialog.setArguments(args);
        dialog.show(activity.getSupportFragmentManager(), TAG);
    }

    /** A new expense whose fields start with a quick-add draft ("More options"). */
    public static void openExpenseDraft(FragmentActivity activity, LedgerTransaction draft) {
        if (activity.getSupportFragmentManager().isStateSaved()) return;
        FormDialog dialog = new FormDialog();
        Bundle args = new Bundle(); args.putString("kind", EXPENSE); args.putLong("id", -1);
        Bundle d = new Bundle();
        d.putLong("amount", draft.amountMinor); d.putString("currency", draft.currency); d.putString("description", draft.description);
        d.putString("date", draft.date); d.putString("method", draft.paymentMethod);
        d.putLong("budget", draft.budgetId == null ? -1 : draft.budgetId); d.putLong("category", draft.globalCategoryId == null ? -1 : draft.globalCategoryId);
        d.putLong("wallet", draft.accountId == null ? -1 : draft.accountId);
        args.putBundle("draft", d);
        dialog.setArguments(args);
        dialog.show(activity.getSupportFragmentManager(), TAG);
    }

    private static LedgerTransaction draft(Bundle d) {
        LedgerTransaction t = new LedgerTransaction();
        t.amountMinor = d.getLong("amount"); t.currency = d.getString("currency", "UGX"); t.description = d.getString("description", "");
        t.date = d.getString("date", ""); t.paymentMethod = d.getString("method", "Cash");
        long b = d.getLong("budget", -1), c = d.getLong("category", -1), w = d.getLong("wallet", -1);
        t.budgetId = b < 0 ? null : b; t.globalCategoryId = c < 0 ? null : c; t.accountId = w < 0 ? null : w;
        return t;
    }

    @NonNull @Override public Dialog onCreateDialog(@Nullable Bundle saved) {
        Shell app = ((MainActivity) requireActivity()).shell();
        String kind = requireArguments().getString("kind");
        long id = requireArguments().getLong("id");
        Bundle draft = requireArguments().getBundle("draft");
        if (EXPENSE.equals(kind) && draft != null) return app.activityScreen.expenseDialog(null, draft(draft));
        if (EXPENSE.equals(kind)) {
            LedgerTransaction old = null;
            if (id >= 0) { for (LedgerTransaction t : app.data.transactions) if (t.id == id) old = t; if (old == null) return gone(); }
            return app.activityScreen.expenseDialog(old);
        }
        Income old = null;
        if (id >= 0) { for (Income i : app.data.income) if (i.id == id) old = i; if (old == null) return gone(); }
        return app.activityScreen.incomeDialog(old);
    }

    private Dialog gone() {
        return new MaterialAlertDialogBuilder(requireActivity()).setTitle("Entry not found")
                .setMessage("This entry was changed or removed. Open it again from Activity.").setPositiveButton("OK", null).create();
    }
}
