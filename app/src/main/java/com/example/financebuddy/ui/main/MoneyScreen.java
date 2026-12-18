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
 * Refocus P1.1, the Money tab: what money there is, where it is kept, and where it went.
 * Hero (total, free to use, reserved), the period's flows, the actions, wallet cards, then the history.
 */
public final class MoneyScreen extends AppScreen {
    public MoneyScreen(Shell app) { super(app); }

    public void money() {
        app.goalsScreen.titleRow("Money", "+ Wallet", "Add a wallet", () -> app.walletsScreen.walletForm(null));
        String cur = app.currency;
        Map<Long, Long> balances = WalletMath.balances(app.data.accounts, app.data.income, app.data.transactions, app.data.payments, app.data.transfers);
        Map<Long, Long> reserved = WalletMath.reserved(app.data.reservations);
        List<Account> wallets = new ArrayList<>();
        long total = 0, reservedTotal = 0;
        for (Account a : app.data.accounts) {
            if (!a.currency.equals(cur) || !"ACTIVE".equals(a.status)) continue;
            wallets.add(a);
            long balance = balances.getOrDefault(a.id, a.openingBalanceMinor);
            total = add(total, balance);
            reservedTotal = add(reservedTotal, Math.min(Math.max(0, reserved.getOrDefault(a.id, 0L)), Math.max(0, balance)));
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
        hero.setFocusable(true);
        hero.setContentDescription("All your money " + money(total, cur) + ", free to use " + money(free, cur) + ", reserved " + money(reservedTotal, cur)
                + (aside > 0 ? ", in savings " + money(aside, cur) : ""));

        LinearLayout actions = new LinearLayout(activity); actions.setPadding(0, dp(4), 0, 0); app.content.addView(actions);
        action(actions, "+ Income", "Record income", () -> app.activityScreen.incomeForm(null));
        action(actions, "− Expense", "Record an expense", () -> QuickExpenseSheet.open(activity));
        action(actions, "Move", "Move money between wallets", () -> app.walletsScreen.transferForm());
        action(actions, "Allocate", "Decide what your free money is for", () -> activity.openAllocate(null));

        flows(cur);

        app.homeWidgets.sectionHeader(app.content, "Wallets", "Wallets & transfers", () -> activity.open(R.id.nav_wallets));
        if (wallets.isEmpty()) text(app.content, "Add where you keep money: bank, mobile money, cash, SACCO.", 14, false, muted());
        else {
            HorizontalScrollView scroll = new HorizontalScrollView(activity); scroll.setHorizontalScrollBarEnabled(false); scroll.setClipToPadding(false);
            LinearLayout row = new LinearLayout(activity); scroll.addView(row); app.content.addView(scroll);
            int order = 0;
            for (Account a : wallets) app.kit.rise(walletCard(row, a, balances.getOrDefault(a.id, a.openingBalanceMinor), reserved.getOrDefault(a.id, 0L)), order++);
        }

        app.activityScreen.transactions("History", 20);
    }

    private void heroStat(LinearLayout row, String label, long amount) {
        LinearLayout box = new LinearLayout(activity); box.setOrientation(LinearLayout.VERTICAL);
        row.addView(box, new LinearLayout.LayoutParams(0, -2, 1));
        TextView l = new TextView(activity); l.setText(label); l.setTextSize(12); l.setTextColor(app.homeWidgets.onCardMuted()); box.addView(l);
        TextView v = new TextView(activity); v.setText(money(amount, app.currency)); v.setTextSize(15); v.setTypeface(null, android.graphics.Typeface.BOLD);
        v.setTextColor(app.homeWidgets.onCard()); box.addView(v);
    }

    private void action(LinearLayout row, String label, String description, Runnable run) {
        com.google.android.material.button.MaterialButton b = app.ui.outlinedButton(row, label, run);
        b.setContentDescription(description); b.setTextSize(13); b.setPadding(dp(4), b.getPaddingTop(), dp(4), b.getPaddingBottom());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1); lp.setMargins(row.getChildCount() > 1 ? dp(8) : 0, dp(8), 0, 0); b.setLayoutParams(lp);
    }

    /** The period's money in and out, by kind (the period and currency filters are in History below). */
    private void flows(String cur) {
        long received = 0, spent = 0, repaid = 0, reservedNet = 0;
        for (Income i : app.data.income) if ("POSTED".equals(i.status) && matches(i.currency, i.date)) received = add(received, i.amountMinor);
        for (LedgerTransaction t : app.data.transactions) if ("POSTED".equals(t.status) && matches(t.currency, t.date)) spent = add(spent, t.amountMinor);
        for (DebtPayment p : app.data.payments) if (matches(p.currency, p.date)) repaid = add(repaid, p.amountMinor);
        for (Reservation r : app.data.reservations) if (Reservation.ACTIVE.equals(r.status) && matches(r.currency, r.date)) reservedNet = add(reservedNet, r.amountMinor);
        TextView h = text(app.content, app.period, 13, true, muted()); h.setPadding(dp(4), dp(14), 0, 0);
        LinearLayout r1 = new LinearLayout(activity); app.content.addView(r1);
        LinearLayout r2 = new LinearLayout(activity); app.content.addView(r2);
        tile(r1, "Received", received, GREEN, cur);
        tile(r1, "Spent", spent, 0, cur);
        tile(r2, "Debt repaid", repaid, 0, cur);
        tile(r2, "Reserved", reservedNet, 0, cur);
    }

    private void tile(LinearLayout row, String label, long amount, int color, String cur) {
        LinearLayout t = new LinearLayout(activity); t.setOrientation(LinearLayout.VERTICAL); t.setPadding(dp(14), dp(10), dp(14), dp(10));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(app.homeWidgets.color(R.color.fb_surface)); bg.setCornerRadius(dp(18)); t.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMargins(row.getChildCount() > 0 ? dp(6) : 0, dp(6), row.getChildCount() > 0 ? 0 : dp(6), 0); row.addView(t, lp);
        TextView l = new TextView(activity); l.setText(label); l.setTextSize(12); l.setTextColor(muted()); t.addView(l);
        TextView v = new TextView(activity); v.setText(money(amount, cur)); v.setTextSize(16); v.setTypeface(null, android.graphics.Typeface.BOLD);
        if (color != 0) v.setTextColor(color); t.addView(v);
        t.setFocusable(true); t.setContentDescription(label + ", " + money(amount, cur));
    }

    /** A wallet card: name, kind, balance, and a thin bar of how much of it is reserved. */
    private View walletCard(LinearLayout row, Account a, long balance, long reservedHere) {
        LinearLayout c = new LinearLayout(activity); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(dp(16), dp(14), dp(16), dp(14));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(app.homeWidgets.color(R.color.fb_surface)); bg.setCornerRadius(dp(22)); c.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(176), -2); lp.setMargins(0, dp(6), dp(10), dp(6)); row.addView(c, lp);
        LinearLayout top = new LinearLayout(activity); top.setGravity(Gravity.CENTER_VERTICAL); c.addView(top);
        top.addView(app.kit.tile(new com.example.financebuddy.ui.common.Kit.Icon(icon(a.type), GREEN), 32), new LinearLayout.LayoutParams(dp(32), dp(32)));
        TextView n = new TextView(activity); n.setText(a.name); n.setTextSize(14); n.setTypeface(null, android.graphics.Typeface.BOLD); n.setSingleLine();
        n.setEllipsize(android.text.TextUtils.TruncateAt.END); n.setPadding(dp(8), 0, 0, 0); top.addView(n, new LinearLayout.LayoutParams(0, -2, 1));
        TextView v = new TextView(activity); v.setText(money(balance, a.currency)); v.setTextSize(18); v.setTypeface(null, android.graphics.Typeface.BOLD);
        v.setPadding(0, dp(10), 0, 0); if (balance < 0) v.setTextColor(RED); c.addView(v);
        long r = Math.max(0, Math.min(reservedHere, Math.max(0, balance)));
        long free = WalletMath.free(balance, reservedHere);
        if (r > 0) {
            com.google.android.material.progressindicator.LinearProgressIndicator bar = new com.google.android.material.progressindicator.LinearProgressIndicator(activity);
            bar.setMax(100); bar.setProgress(balance <= 0 ? 100 : (int) Math.min(100, r * 100 / balance)); bar.setTrackThickness(dp(6)); bar.setTrackCornerRadius(dp(3));
            bar.setIndicatorColor(ORANGE); bar.setTrackColor(app.homeWidgets.color(R.color.fb_tint)); bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(8)); bp.setMargins(0, dp(8), 0, dp(4)); c.addView(bar, bp);
        }
        String sub = !a.liquid ? (r > 0 ? money(r, a.currency) + " reserved" : "Savings · not for spending") : r > 0 ? money(free, a.currency) + " free · " + money(r, a.currency) + " reserved" : "All free to use";
        TextView s = new TextView(activity); s.setText(sub); s.setTextSize(12); s.setTextColor(muted()); s.setMaxLines(2); c.addView(s);
        c.setClickable(true); c.setFocusable(true);
        c.setContentDescription(a.name + ", " + money(balance, a.currency) + ", " + sub);
        c.setOnClickListener(x -> app.walletsScreen.walletMenu(a));
        com.example.financebuddy.ui.common.A11y.onTap(c, "edit or archive this wallet");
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
