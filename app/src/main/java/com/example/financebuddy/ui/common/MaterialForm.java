package com.example.financebuddy.ui.common;

import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.List;

/** The main app's form: Material text fields with floating hints; Save runs the action and closes only if it succeeds. */
public class MaterialForm {
    protected final Ui ui;
    public final LinearLayout body;
    public MaterialForm(Ui ui) {
        this.ui = ui;
        body = new LinearLayout(ui.activity); body.setOrientation(LinearLayout.VERTICAL); body.setPadding(ui.dp(20), ui.dp(8), ui.dp(20), ui.dp(16));
    }
    public EditText field(String hint, String initial, boolean number) { return Fields.text(ui, body, hint, initial, number, true); }
    /** The form's main amount: larger than the other fields. */
    public EditText amountField(String hint, String initial) {
        EditText input = field(hint, initial, true); input.setTextSize(24); input.setTypeface(null, android.graphics.Typeface.BOLD); return input;
    }
    public EditText suggestField(String hint, String initial, List<String> options) { return Fields.suggest(ui, body, hint, initial, options); }
    /** Chosen on a calendar; {@code iso} is the stored date. */
    public EditText dateField(String hint, String iso) { return Fields.date(ui, body, hint, iso); }
    public Spinner choice(String label, List<String> options, String selected) { return Fields.choice(ui, body, label, ui.adapter(options), options.indexOf(selected)); }
    public <T extends Spinner> T add(String label, T spinner) { return Fields.choice(ui, body, label, spinner); }
    public android.widget.TextView note(String note) { return ui.text(body, note, 12, 8, false, ui.muted()); }

    // ---- "More details": fields most entries don't need, folded away at the end of the form
    private LinearLayout extra;
    private LinearLayout extra() { if (extra == null) { extra = new LinearLayout(ui.activity); extra.setOrientation(LinearLayout.VERTICAL); } return extra; }
    public EditText extraField(String hint, String initial, boolean number) { return Fields.text(ui, extra(), hint, initial, number, true); }
    public EditText extraDate(String hint, String iso) { return Fields.date(ui, extra(), hint, iso); }
    public Spinner extraChoice(String label, List<String> options, String selected) { return Fields.choice(ui, extra(), label, ui.adapter(options), options.indexOf(selected)); }
    public CheckBox extraCheck(String label, boolean on) {
        CheckBox box = new CheckBox(ui.activity); box.setText(label); box.setTextSize(16); box.setMinHeight(ui.dp(48)); box.setChecked(on); extra().addView(box); return box;
    }
    private void foldExtra() {
        if (extra == null || extra.getParent() != null) return;
        TextView toggle = ui.text(body, "More details", 14, 0, true, androidx.core.content.ContextCompat.getColor(ui.activity, com.example.financebuddy.R.color.fb_on_tint));
        toggle.setMinHeight(ui.dp(48)); toggle.setGravity(android.view.Gravity.CENTER_VERTICAL);
        extra.setVisibility(android.view.View.GONE);
        toggle.setOnClickListener(v -> {
            boolean open = extra.getVisibility() != android.view.View.VISIBLE;
            extra.setVisibility(open ? android.view.View.VISIBLE : android.view.View.GONE); toggle.setText(open ? "Fewer details" : "More details");
        });
        body.addView(extra, new LinearLayout.LayoutParams(-1, -2));
    }

    /** Shows or hides a whole field (its label and box, not only the text input). */
    public void setVisible(android.view.View input, boolean visible) {
        android.view.View row = input;
        while (row.getParent() != body && row.getParent() != extra) row = (android.view.View) row.getParent();
        row.setVisibility(visible ? android.view.View.VISIBLE : android.view.View.GONE);
    }
    public void show(String title, Runnable save) { create(title, save).show(); }
    /** The dialog without showing it (a DialogFragment shows it). */
    public AlertDialog create(String title, Runnable save) {
        foldExtra();
        numberInputs(body, new int[]{0});
        AlertDialog dialog = dialog(ui, title, body, "Save");
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try { save.run(); dialog.dismiss(); }
            catch (Exception e) { new MaterialAlertDialogBuilder(ui.activity).setTitle("Check your entry").setMessage(e.getMessage() == null ? "Please check the entered values." : e.getMessage()).setPositiveButton("OK", null).show(); }
        }));
        return dialog;
    }
    /** The frame every form shares: wide, white, with one filled button. The caller sets what that button does. */
    static AlertDialog dialog(Ui ui, String title, LinearLayout body, String saveLabel) {
        ScrollView scroll = new ScrollView(ui.activity); scroll.addView(body);
        return new MaterialAlertDialogBuilder(ui.activity, com.example.financebuddy.R.style.ThemeOverlay_FinanceBuddy_Form)
                .setBackgroundInsetStart(ui.dp(16)).setBackgroundInsetEnd(ui.dp(16))
                .setTitle(title).setView(scroll).setNegativeButton("Cancel", null).setPositiveButton(saveLabel, null).create();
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
