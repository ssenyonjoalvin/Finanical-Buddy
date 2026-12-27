package com.example.financebuddy.ui.main;

import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.example.financebuddy.R;
import com.example.financebuddy.data.CashFlowInputs;
import com.example.financebuddy.data.WalletMath;
import com.example.financebuddy.data.entity.*;
import java.util.*;

/**
 * Refocus P1.1, the Money page, in two tabs. Money: what there is and where it is kept (total, free to use, reserved,
 * the actions, wallet cards). History: where it went, with its filters behind the floating button.
 */
public final class MoneyScreen extends AppScreen {
    public MoneyScreen(Shell app) { super(app); }

    /** Back on History returns to Money first; on Money it leaves the page as usual. */
    private final androidx.activity.OnBackPressedCallback back = new androidx.activity.OnBackPressedCallback(false) {
        @Override public void handleOnBackPressed() { show(0); }
    };
    void handleBack(androidx.lifecycle.LifecycleOwner owner) { activity.getOnBackPressedDispatcher().addCallback(owner, back); }

    private void show(int tab) {
        app.moneyTab = tab;
        activity.render();
        app.syncAddButton();   // + on Money, Filter on History
        if (app.content != null && app.content.getParent() instanceof ScrollView) ((ScrollView) app.content.getParent()).scrollTo(0, 0);
    }

    public void money() {
        boolean history = app.moneyTab == 1;
        back.setEnabled(history);
        if (history) app.activityScreen.historyTitle("Money");
        else {
            TextView title = text(app.content, "Money", 24, true, 0); title.setMinHeight(dp(56)); title.setGravity(Gravity.CENTER_VERTICAL);   // as tall as History's title row, so the tabs don't jump
            androidx.core.view.ViewCompat.setAccessibilityHeading(title, true);
        }
        app.homeWidgets.segmented(app.content, new String[]{"Money", "History"}, app.moneyTab, this::show);
        if (history) { app.spendingLogScreen.link(); app.activityScreen.history(); }
        else overview();
    }

    private void overview() {
        String cur = app.currency;
        Map<Long, Long> balances = WalletMath.balances(app.data.accounts, app.data.income, app.data.transactions, app.data.payments, app.data.transfers);
        Map<Long, Long> reserved = WalletMath.reserved(app.data.reservations);
        List<Account> wallets = new ArrayList<>();
        long total = 0, reservedTotal = 0, reservedShort = 0;
        for (Account a : app.data.accounts) {
            if (!a.currency.equals(cur) || !"ACTIVE".equals(a.status)) continue;
            wallets.add(a);
            long balance = balances.getOrDefault(a.id, a.openingBalanceMinor);
            total = add(total, balance);
            long wanted = Math.max(0, reserved.getOrDefault(a.id, 0L)), held = WalletMath.held(balance, wanted);
            reservedTotal = add(reservedTotal, held); reservedShort = add(reservedShort, wanted - held);
        }
        long free = CashFlowInputs.free(app.data.accounts, balances, reserved, cur);
        long aside = Math.max(0, total - free - reservedTotal);   // savings wallets' money that is not reserved for anything

        LinearLayout hero = app.homeWidgets.gradientCard(app.content);
        text(hero, "All your money · " + cur, 13, false, app.homeWidgets.onCardMuted());
        TextView big = text(hero, "", 32, true, app.homeWidgets.onCard());
        app.kit.countUp(big, total, v -> money(v, cur));
        LinearLayout split = new LinearLayout(activity); split.setPadding(0, dp(10), 0, 0); hero.addView(split);
        heroStat(split, "Free to use", free);
        heroStat(split, "Reserved", reservedTotal);
        if (aside > 0) heroStat(split, "In savings", aside);
        if (reservedShort > 0) text(hero, shortNote(reservedShort, cur), 12, false, app.homeWidgets.onCard());
        hero.setFocusable(true);
        hero.setContentDescription("All your money " + money(total, cur) + ", free to use " + money(free, cur) + ", reserved " + money(reservedTotal, cur)
                + (aside > 0 ? ", in savings " + money(aside, cur) : ""));

        LinearLayout actions = new LinearLayout(activity); actions.setPadding(0, dp(4), 0, 0); app.content.addView(actions);
        action(actions, "Income", "Record income", () -> app.activityScreen.incomeForm(null));
        action(actions, "Move", "Move money between wallets", () -> app.walletsScreen.transferForm());
        action(actions, "Allocate", "Decide what your free money is for", () -> activity.openAllocate(null));

        List<Account> others = new ArrayList<>(), archived = new ArrayList<>();
        for (Account a : app.data.accounts) {
            if (!"ACTIVE".equals(a.status)) archived.add(a);
            else if (!a.currency.equals(cur)) others.add(a);
        }
        app.homeWidgets.sectionHeader(app.content, "Wallets", null, null);
        LinearLayout header = (LinearLayout) app.content.getChildAt(app.content.getChildCount() - 1);
        app.ui.outlinedButton(header, "+ Wallet", () -> app.walletsScreen.walletForm(null)).setContentDescription("Add a wallet");
        if (wallets.isEmpty()) text(app.content, "Add where you keep money: bank, mobile money, cash, SACCO.", 14, false, muted());
        walletCards(wallets, balances, reserved);
        if (!others.isEmpty()) {
            text(app.content, "In other currencies", 14, true, muted()).setPadding(0, dp(12), 0, 0);
            walletCards(others, balances, reserved);
        }
        if (!archived.isEmpty()) {
            toggle(app.content, showArchived ? "Hide archived" : "Show archived (" + archived.size() + ")", () -> showArchived = !showArchived);
            if (showArchived) walletCards(archived, balances, reserved);
        }
        transfers();
    }

    private boolean showArchived, allTransfers;
    private static final int RECENT = 5;

    /** Two cards to a row, so every wallet is in view without swiping sideways. */
    private void walletCards(List<Account> wallets, Map<Long, Long> balances, Map<Long, Long> reserved) {
        LinearLayout row = null;
        for (int i = 0; i < wallets.size(); i++) {
            if (i % 2 == 0) { row = new LinearLayout(activity); row.setBaselineAligned(false); app.content.addView(row); }
            Account a = wallets.get(i);
            app.kit.rise(walletCard(row, a, balances.getOrDefault(a.id, a.openingBalanceMinor), reserved.getOrDefault(a.id, 0L)), i);
        }
        if (wallets.size() % 2 == 1) {   // an odd last card keeps its half; the gap must fill the row too, or the row shrinks to the gap's height
            LinearLayout.LayoutParams empty = new LinearLayout.LayoutParams(0, -1, 1); empty.setMarginStart(dp(10)); row.addView(new Space(activity), empty);
        }
    }

    /** The newest transfers; tap one to void it. */
    private void transfers() {
        app.homeWidgets.sectionHeader(app.content, "Transfers", "Fees", () -> app.walletsScreen.feeBands());
        LinearLayout box = card();
        List<Transfer> all = app.data.transfers;
        if (all.isEmpty()) { text(box, "Money you move between wallets shows here. It is neither income nor spending; only its fee is an expense.", 14, false, muted()); return; }
        for (Transfer t : allTransfers ? all : all.subList(0, Math.min(RECENT, all.size()))) app.walletsScreen.transferRow(box, t);
        if (all.size() > RECENT) toggle(box, allTransfers ? "Show fewer" : "Show all (" + all.size() + ")", () -> allTransfers = !allTransfers);
    }

    private void toggle(LinearLayout into, String label, Runnable flip) {
        TextView t = text(into, label, 14, true, app.homeWidgets.color(R.color.fb_on_tint));
        t.setMinHeight(dp(48)); t.setGravity(Gravity.CENTER_VERTICAL);
        t.setOnClickListener(v -> { flip.run(); activity.render(); });
    }

    /** Goals can be promised more than the wallets hold; say so rather than showing a reserved amount that isn't there. */
    private String shortNote(long amount, String cur) { return money(amount, cur) + " set aside for goals isn't in your wallets yet."; }

    private void heroStat(LinearLayout row, String label, long amount) {
        LinearLayout box = new LinearLayout(activity); box.setOrientation(LinearLayout.VERTICAL);
        row.addView(box, new LinearLayout.LayoutParams(0, -2, 1));
        TextView l = new TextView(activity); l.setText(label); l.setTextSize(12); l.setTextColor(app.homeWidgets.onCardMuted()); box.addView(l);
        TextView v = new TextView(activity); v.setText(money(amount, app.currency)); v.setTextSize(16); v.setTypeface(null, android.graphics.Typeface.BOLD);
        v.setTextColor(app.homeWidgets.onCard()); box.addView(v);
    }

    private void action(LinearLayout row, String label, String description, Runnable run) {
        com.google.android.material.button.MaterialButton b = app.ui.outlinedButton(row, label, run);
        b.setContentDescription(description); b.setTextSize(14); b.setPadding(dp(4), b.getPaddingTop(), dp(4), b.getPaddingBottom());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1); lp.setMargins(row.getChildCount() > 1 ? dp(8) : 0, dp(8), 0, 0); b.setLayoutParams(lp);
    }

    /** A wallet card: name, kind, balance, and a thin bar of how much of it is reserved. */
    private View walletCard(LinearLayout row, Account a, long balance, long reservedHere) {
        LinearLayout c = new LinearLayout(activity); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(dp(16), dp(14), dp(16), dp(14));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(app.homeWidgets.color(R.color.fb_surface)); bg.setCornerRadius(dp(com.example.financebuddy.ui.common.Ui.CARD)); c.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1); lp.setMargins(row.getChildCount() == 0 ? 0 : dp(10), dp(5), 0, dp(5)); row.addView(c, lp);
        LinearLayout top = new LinearLayout(activity); top.setGravity(Gravity.CENTER_VERTICAL); c.addView(top);
        top.addView(app.kit.tile(new com.example.financebuddy.ui.common.Kit.Icon(icon(a.type), GREEN), 32), new LinearLayout.LayoutParams(dp(32), dp(32)));
        TextView n = new TextView(activity); n.setText(a.name); n.setTextSize(14); n.setTypeface(null, android.graphics.Typeface.BOLD); n.setSingleLine();
        n.setEllipsize(android.text.TextUtils.TruncateAt.END); n.setPadding(dp(8), 0, 0, 0); top.addView(n, new LinearLayout.LayoutParams(0, -2, 1));
        String kind = walletType(a.type) + (a.provider.isEmpty() ? "" : " · " + a.provider);
        TextView k = new TextView(activity); k.setText(kind); k.setTextSize(12); k.setTextColor(muted()); k.setSingleLine(); k.setEllipsize(android.text.TextUtils.TruncateAt.END);
        k.setPadding(0, dp(8), 0, 0); c.addView(k);
        TextView v = new TextView(activity); v.setText(money(balance, a.currency)); v.setTextSize(18); v.setTypeface(null, android.graphics.Typeface.BOLD);
        v.setPadding(0, dp(2), 0, 0); if (balance < 0) v.setTextColor(RED); c.addView(v);
        long r = WalletMath.held(balance, reservedHere);
        long free = WalletMath.free(balance, reservedHere);
        if (r > 0) {
            com.google.android.material.progressindicator.LinearProgressIndicator bar = new com.google.android.material.progressindicator.LinearProgressIndicator(activity);
            bar.setMax(100); bar.setProgress(balance <= 0 ? 100 : (int) Math.min(100, r * 100 / balance)); bar.setTrackThickness(dp(6)); bar.setTrackCornerRadius(dp(3)); bar.setTrackStopIndicatorSize(0); bar.setIndicatorTrackGapSize(0);
            bar.setIndicatorColor(ORANGE); bar.setTrackColor(app.homeWidgets.color(R.color.fb_tint)); bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(8)); bp.setMargins(0, dp(8), 0, dp(4)); c.addView(bar, bp);
        }
        boolean archived = !"ACTIVE".equals(a.status);
        if (archived) c.setAlpha(0.6f);
        String sub = archived ? "Archived" : balance < 0 ? "Below zero · check its entries" : balance == 0 ? "Empty" : !a.liquid ? (r > 0 ? money(r, a.currency) + " reserved" : "Savings · not for spending") : r > 0 ? money(free, a.currency) + " free · " + money(r, a.currency) + " reserved" : "All free to use";
        TextView s = new TextView(activity); s.setText(sub); s.setTextSize(12); s.setTextColor(muted()); s.setMaxLines(2); c.addView(s);
        c.setClickable(true); c.setFocusable(true);
        c.setContentDescription(a.name + ", " + kind + ", " + money(balance, a.currency) + ", " + sub);
        c.setOnClickListener(x -> app.walletsScreen.walletMenu(a));
        com.example.financebuddy.ui.common.A11y.onTap(c, archived ? "edit or restore this wallet" : "edit or archive this wallet");
        return c;
    }

    static int icon(String type) {
        switch (type) {
            case Account.BANK: return R.drawable.ic_k_bills;
            case Account.MOBILE_MONEY: return R.drawable.ic_k_phone;
            case Account.SACCO: case Account.SAVINGS: return R.drawable.ic_k_savings;
            default: return R.drawable.ic_k_wallet;
        }
    }
}
