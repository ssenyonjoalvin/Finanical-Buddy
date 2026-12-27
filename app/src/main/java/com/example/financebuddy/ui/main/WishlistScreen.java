package com.example.financebuddy.ui.main;

import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.example.financebuddy.R;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.ui.common.A11y;
import com.example.financebuddy.ui.common.Dates;
import com.example.financebuddy.ui.common.ReorderList;
import com.google.android.material.checkbox.MaterialCheckBox;
import java.time.LocalDate;
import java.util.*;

/**
 * Goals › Wish list: things to buy one day, ticked like the day's checklist. A wish is only an idea: a balance changes
 * when it is ticked and the price paid is entered, which records a real expense. "Start saving" turns a wish into a goal.
 */
public final class WishlistScreen extends AppScreen {
    private static final int RECENT = 5;
    private boolean reorder, allBought;
    public WishlistScreen(Shell app) { super(app); }

    /** Draws the list under the Goals page's title and tabs. */
    void wishes() {
        List<WishlistItem> open = new ArrayList<>(), bought = new ArrayList<>();
        for (WishlistItem w : app.data.wishlist) {
            if (WishlistItem.PURCHASED.equals(w.status)) bought.add(w);
            else if (!WishlistItem.DROPPED.equals(w.status)) open.add(w);
        }
        if (open.isEmpty() && bought.isEmpty()) {
            empty("Something you'd like?", "Add what you may want to buy one day. Tick it when you buy it, then enter the price.", "Add an item", () -> form(null));
            return;
        }
        bought.sort(Comparator.comparing((WishlistItem w) -> w.purchasedDate).thenComparing(w -> w.updatedAt).reversed());
        if (open.size() < 2) reorder = false;
        app.homeWidgets.sectionHeader(app.content, reorder ? "Drag ≡ to reorder" : open.isEmpty() ? "Bought" : "Tick what you buy", open.size() < 2 ? null : reorder ? "Done" : "Change order",
                () -> { reorder = !reorder; activity.render(); });
        LinearLayout list = card();
        if (reorder) {
            list.addView(ReorderList.create(activity, open, (w, into) -> line(into, w, false), w -> w.name, "item", muted(), inOrder -> {
                List<Long> ids = new ArrayList<>(); for (WishlistItem w : inOrder) ids.add(w.id);
                write(() -> app.model.repository.reorderWishes(ids));
            }));
            return;
        }
        long wanted = 0;
        for (WishlistItem w : open) { line(list, w, true); if (w.currency.equals(app.currency)) wanted = add(wanted, w.estimatedMinor); }
        for (int n = 0; n < bought.size() && (allBought || n < RECENT); n++) line(list, bought.get(n), true);
        if (bought.size() > RECENT) {
            TextView more = text(list, allBought ? "Show fewer" : "Show all bought (" + bought.size() + ")", 14, true, app.homeWidgets.color(R.color.fb_on_tint));
            more.setMinHeight(dp(48)); more.setGravity(Gravity.CENTER_VERTICAL); more.setOnClickListener(v -> { allBought = !allBought; activity.render(); });
        }
        if (wanted > 0) text(list, "Still wanted: about " + money(wanted, app.currency), 14, true, 0).setPadding(0, dp(12), 0, dp(2));
    }

    /** ☐ name over what is known about it, price: the look of the day's checklist. Returns the part that opens the actions. */
    private View line(LinearLayout box, WishlistItem w, boolean tickable) {
        boolean bought = WishlistItem.PURCHASED.equals(w.status);
        LedgerTransaction expense = bought ? expense(w) : null; SavingsGoal g = bought ? null : goal(w);
        String under = bought ? "Bought" + (w.purchasedDate.isEmpty() ? "" : " " + Dates.day(w.purchasedDate))
                : g == null ? w.description : g.currentMinor >= g.targetMinor ? "Saved, ready to buy" : "Saving · " + percent(g.currentMinor, g.targetMinor) + "%";
        String price = expense != null ? money(expense.amountMinor, expense.currency) : bought || w.estimatedMinor == 0 ? "" : "about " + money(w.estimatedMinor, w.currency);

        LinearLayout row = new LinearLayout(activity); row.setGravity(Gravity.CENTER_VERTICAL); row.setMinimumHeight(dp(60));
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
        if (tickable) {
            box.setClipToPadding(false); rl.setMarginStart(-dp(13));   // the box lines up with the text and keeps its whole 48 dp to tap
            MaterialCheckBox tick = new MaterialCheckBox(activity);
            tick.setSaveEnabled(false); tick.setChecked(bought); tick.setMinWidth(dp(48)); tick.setMinHeight(dp(48)); tick.setContentDescription(w.name + ", bought");
            tick.setOnClickListener(v -> { tick.setChecked(bought); if (bought) untick(w, expense); else buy(w); });   // redrawn once it is saved
            row.addView(tick, new LinearLayout.LayoutParams(dp(48), -2));
        }
        box.addView(row, rl);
        LinearLayout open = new LinearLayout(activity); open.setGravity(Gravity.CENTER_VERTICAL); open.setMinimumHeight(dp(60)); row.addView(open, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout words = new LinearLayout(activity); words.setOrientation(LinearLayout.VERTICAL); words.setPadding(dp(4), 0, dp(8), 0); open.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        one(words, w.name, 16, true, bought ? muted() : 0);
        if (!under.isEmpty()) one(words, under, 12, false, muted());
        if (!price.isEmpty()) one(open, price, bought ? 16 : 14, bought, bought ? app.GREEN : muted());
        open.setContentDescription(w.name + (under.isEmpty() ? "" : ", " + under) + (price.isEmpty() ? "" : ", " + price));
        open.setOnClickListener(v -> sheet(w, expense)); A11y.onTap(open, bought ? "see the expense or remove it" : "save for it, edit or remove it");
        if (g != null) progress(box, g.currentMinor, g.targetMinor, w.name + " saved");
        return open;
    }
    private void one(LinearLayout into, String value, int size, boolean bold, int color) {
        TextView t = new TextView(activity); t.setText(value); t.setTextSize(size); t.setSingleLine(); t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if (bold) t.setTypeface(null, android.graphics.Typeface.BOLD);
        if (color != 0) t.setTextColor(color);
        into.addView(t);
    }
    private LedgerTransaction expense(WishlistItem w) {
        for (LedgerTransaction t : app.data.transactions) if (Objects.equals(t.id, w.transactionId)) return t;
        return null;
    }

    /** The goal it is being saved for, or null (also when that goal no longer exists). */
    private SavingsGoal goal(WishlistItem w) {
        if (w.goalId != null) for (SavingsGoal g : app.data.goals) if (g.id == w.goalId) return g;
        return null;
    }

    private void sheet(WishlistItem w, LedgerTransaction expense) {
        List<String> labels = new ArrayList<>(); List<Runnable> actions = new ArrayList<>();
        SavingsGoal g = goal(w);
        if (WishlistItem.PURCHASED.equals(w.status)) {
            if (expense != null) { labels.add("See the expense"); actions.add(() -> app.activityScreen.expenseOptions(expense)); }
        } else {
            labels.add(g == null ? "Start saving" : "See its goal"); actions.add(() -> { if (g == null) app.goalsScreen.goalForm(null, w); else app.goalsScreen.goalSheet(g); });
            labels.add("Edit"); actions.add(() -> form(w));
        }
        labels.add("Remove from the list"); actions.add(() -> remove(w));
        app.kit.sheet(w.name, labels.toArray(new String[0]), actions.toArray(new Runnable[0]));
    }

    /** Only the name is needed: the price is asked for when the item is ticked. */
    void form(WishlistItem old) {
        Form f = new Form();
        EditText name = f.field("What would you like?", old == null ? "" : old.name, false),
                cost = f.extraField("Estimated cost (optional)", old == null || old.estimatedMinor == 0 ? "" : amount(old.estimatedMinor, old.currency), true),
                note = f.extraField("Note (optional)", old == null ? "" : old.description, false),
                code = f.extraField("Currency code", old == null ? app.currency : old.currency, false);
        if (old != null && goal(old) != null) { code.setEnabled(false); f.note("Its goal keeps its own target. Change that on the goal."); }
        f.show(old == null ? "Add to wish list" : "Edit item", () -> {
            WishlistItem w = old == null ? new WishlistItem() : detached(old);
            w.name = required(name); w.currency = currency(code); w.description = value(note);
            w.estimatedMinor = value(cost).isEmpty() ? 0 : minor(cost, w.currency, true);
            write(() -> app.model.repository.saveWish(w));
        });
    }

    private void remove(WishlistItem w) {
        app.ui.confirm("Remove " + w.name + "?", WishlistItem.PURCHASED.equals(w.status) ? "It leaves this list. The expense stays in your history."
                : goal(w) != null ? "It leaves this list. Its goal and the money saved for it stay." : "It leaves this list.", "Remove", () -> write(() -> app.model.repository.dropWish(w.id)));
    }

    /** Ticking: what it cost and which wallet paid. The expense and the tick are saved together; cancelling leaves it unticked. */
    private void buy(WishlistItem w) {
        Form f = new Form();
        EditText price = f.amountField("Price paid (" + w.currency + ")", w.estimatedMinor == 0 ? "" : amount(w.estimatedMinor, w.currency));
        List<Account> wallets = ExpenseChecks.wallets(app.data, w.currency); Spinner wallet = null;
        if (!wallets.isEmpty()) {
            Account usual = ExpenseChecks.defaultWallet(app.data, w.currency); List<String> names = new ArrayList<>(); int at = 0;
            for (int n = 0; n < wallets.size(); n++) { names.add(wallets.get(n).name); if (usual != null && wallets.get(n).id == usual.id) at = n; }
            wallet = f.choice("Paid from", names, names.get(at)); wallet.setSelection(at);
        }
        CategorySpinner category = f.add("Category", new CategorySpinner(app, "Uncategorized", (Long) null));
        Spinner source = wallet; SavingsGoal g = goal(w); String today = LocalDate.now().toString();
        f.show("Bought " + w.name + "?", () -> {
            LedgerTransaction t = new LedgerTransaction();
            t.amountMinor = minor(price, w.currency, false); t.currency = w.currency; t.description = w.name; t.date = today; t.globalCategoryId = category.categoryId();
            if (source != null) t.accountId = wallets.get(source.getSelectedItemPosition()).id;
            Runnable save = () -> write(() -> { app.model.repository.buyWish(w.id, t); if (g != null) activity.runOnUiThread(() -> afterPurchase(g)); });
            if (ExpenseChecks.overCash(app.data, w.currency, today, t.amountMinor, null) == 0) save.run();
            else confirm("This is more than the money you have recorded", "You can still save it. Check that all your income is recorded.", save);
        });
    }
    /** Unticking voids the expense, which puts the item back on the list and the money back in the wallet. */
    private void untick(WishlistItem w, LedgerTransaction expense) {
        if (expense == null) { toast("Its expense is no longer in your history."); return; }
        app.ui.confirm("Didn't buy " + w.name + "?", "The expense of " + money(expense.amountMinor, expense.currency) + " is undone and the item goes back on your list.", "Undo it",
                () -> write(() -> app.model.repository.voidTransaction(expense.id, "Unticked on the wish list")));
    }
    private void afterPurchase(SavingsGoal g) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        if (g.currentMinor > 0) app.ui.confirm("Use the money saved for " + g.name + "?", money(g.currentMinor, g.currency) + " is still kept for this goal. Withdraw it to make it free to use again.",
                "Withdraw", () -> app.goalsScreen.withdrawForm(g));
        else if (!"COMPLETED".equals(g.status)) app.goalsScreen.askCompleted(g);
    }
}
