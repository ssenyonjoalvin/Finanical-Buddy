package com.example.financebuddy.ui.common;

import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;

/** The planner's and daily checklist's form: the same fields as MaterialForm; Save runs the action and closes only if it succeeds. */
public class PlainForm {
    protected final Ui ui;
    public final LinearLayout body;
    private final String saveLabel;
    public PlainForm(Ui ui, String saveLabel) { this.ui = ui; this.saveLabel = saveLabel; body = ui.column(16, 16); }

    public EditText field(String label, String initial, boolean numeric) {
        EditText input = Fields.text(ui, body, label, initial, numeric, false);
        if (input.getId() == View.NO_ID) input.setId(View.generateViewId());
        return input;
    }
    /** Chosen on a calendar; {@code iso} is the stored date. */
    public EditText dateField(String label, String iso) { return Fields.date(ui, body, label, iso); }
    public Spinner choice(String label, String[] options, String selected) {
        java.util.List<String> list = java.util.Arrays.asList(options);
        return Fields.choice(ui, body, label, ui.adapter(list), list.indexOf(selected));
    }
    public <T extends Spinner> T add(String label, T spinner) { return Fields.choice(ui, body, label, spinner); }
    public void show(String title, Runnable save) { show(title, null, null, save); }
    /** With one more action beside Save (it closes the form); null for none. */
    public void show(String title, String other, Runnable onOther, Runnable save) {
        AlertDialog dialog = MaterialForm.dialog(ui, title, body, saveLabel);
        if (other != null) dialog.setButton(AlertDialog.BUTTON_NEUTRAL, other, (d, which) -> onOther.run());
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            try { save.run(); dialog.dismiss(); } catch (RuntimeException error) { ui.reviewInput(error); }
        }));
        dialog.show();
    }
}
