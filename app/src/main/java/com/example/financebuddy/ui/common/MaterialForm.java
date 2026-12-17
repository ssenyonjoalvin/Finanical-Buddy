package com.example.financebuddy.ui.common;

import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import java.util.List;

/** The main app's form: Material text fields with floating hints; Save runs the action and closes only if it succeeds. */
public class MaterialForm {
    protected final Ui ui;
    public final LinearLayout body;
    public MaterialForm(Ui ui) {
        this.ui = ui;
        body = new LinearLayout(ui.activity); body.setOrientation(LinearLayout.VERTICAL); body.setPadding(ui.dp(20), ui.dp(8), ui.dp(20), ui.dp(16));
    }
    public EditText field(String hint, String initial, boolean number) {
        TextInputLayout wrapper = new TextInputLayout(ui.activity); wrapper.setHint(hint);
        EditText input = new TextInputEditText(ui.activity); input.setText(initial); input.setTextSize(16); input.setSingleLine(); input.setMinimumHeight(ui.dp(48));
        if (number) input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        wrapper.addView(input);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(0, ui.dp(8), 0, 0);
        body.addView(wrapper, p); return input;
    }
    public Spinner choice(String label, List<String> options, String selected) { ui.text(body, label, 12, 5, true, ui.muted()); return ui.spinner(body, options, selected); }
    public void note(String note) { ui.text(body, note, 12, 5, false, ui.muted()); }
    public void show(String title, Runnable save) { create(title, save).show(); }
    /** The dialog without showing it (a DialogFragment shows it). */
    public AlertDialog create(String title, Runnable save) {
        numberInputs(body, new int[]{0});
        ScrollView scroll = new ScrollView(ui.activity); scroll.addView(body);
        AlertDialog dialog = new MaterialAlertDialogBuilder(ui.activity).setTitle(title).setView(scroll).setNegativeButton("Cancel", null).setPositiveButton("Save", null).create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try { save.run(); dialog.dismiss(); }
            catch (Exception e) { new MaterialAlertDialogBuilder(ui.activity).setTitle("Check your entry").setMessage(e.getMessage() == null ? "Please check the entered values." : e.getMessage()).setPositiveButton("OK", null).show(); }
        }));
        return dialog;
    }
    /** First of the fixed ids given to a form's inputs. Android saves a view's state only when it has an id. */
    static final int FIRST_INPUT_ID = 0x00F0_0000;
    /** Same form, same order, same ids: values typed before a rotation are restored into the right fields. */
    private static void numberInputs(android.view.View view, int[] next) {
        if ((view instanceof EditText || view instanceof Spinner || view instanceof CompoundButton) && view.getId() == android.view.View.NO_ID)
            view.setId(FIRST_INPUT_ID + next[0]++);
        if (view instanceof android.view.ViewGroup)
            for (int i = 0; i < ((android.view.ViewGroup) view).getChildCount(); i++) numberInputs(((android.view.ViewGroup) view).getChildAt(i), next);
    }
}
