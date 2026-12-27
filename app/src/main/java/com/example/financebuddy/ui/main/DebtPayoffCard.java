package com.example.financebuddy.ui.main;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.example.financebuddy.data.entity.Debt;
import com.example.financebuddy.data.entity.DebtInstallment;
import com.example.financebuddy.data.entity.DebtPayment;
import com.example.financebuddy.domain.DebtPlanner;
import com.example.financebuddy.domain.FinanceMath;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Phase 4.5: the "Payoff plan" card on Goals &amp; Debts › Debts, and its month-by-month screen (16).
 * An estimate only: nothing is recorded.
 */
public final class DebtPayoffCard {
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault());
    private final Shell app;

    public DebtPayoffCard(Shell app) { this.app = app; }

    /**
     * The planner's view of the open debts in {@code currency}. A debt with saved loan terms keeps its unpaid
     * installments (payments so far cover installments in order, interest first) and its balance is their principal.
     */
    public static List<DebtPlanner.Debt> inputs(List<Debt> debts, List<DebtInstallment> installments, List<DebtPayment> payments, String currency) {
        List<DebtPlanner.Debt> out = new ArrayList<>();
        for (Debt d : debts) {
            if (!d.currency.equals(currency) || !d.status.equals("ACTIVE") || d.outstandingMinor <= 0) continue;
            List<DebtInstallment> mine = new ArrayList<>();
            for (DebtInstallment i : installments) if (i.debtId == d.id) mine.add(i);
            mine.sort(Comparator.comparingInt(i -> i.number));
            if (mine.isEmpty()) { out.add(new DebtPlanner.Debt(d.id, d.creditor, d.outstandingMinor, d.interestRateBasisPoints, d.minimumPaymentMinor, null)); continue; }
            long paid = 0;
            for (DebtPayment p : payments) if (p.debtId == d.id) paid = Math.addExact(paid, p.amountMinor);
            List<long[]> left = new ArrayList<>(); long principal = 0;
            for (DebtInstallment i : mine) {
                long total = Math.addExact(i.principalMinor, i.interestMinor);
                if (paid >= total) { paid -= total; continue; }
                long towardInterest = Math.min(paid, i.interestMinor);
                long[] rest = {i.principalMinor - (paid - towardInterest), i.interestMinor - towardInterest};
                paid = 0; left.add(rest); principal = Math.addExact(principal, rest[0]);
            }
            if (left.isEmpty()) continue;
            out.add(new DebtPlanner.Debt(d.id, d.creditor, principal, d.interestRateBasisPoints, d.minimumPaymentMinor, left));
        }
        return out;
    }

    private List<DebtPlanner.Debt> inputs() { return inputs(app.data.debts, app.data.installments, app.data.payments, app.currency); }
    private DebtPlanner.Strategy strategy() { return app.payoffStrategy == 0 ? DebtPlanner.Strategy.SNOWBALL : DebtPlanner.Strategy.AVALANCHE; }
    private long extra() { try { return app.payoffExtra.isEmpty() ? 0 : Math.max(0, FinanceMath.parseMoney(app.payoffExtra, app.currency)); } catch (RuntimeException e) { return -1; } }
    private String money(long minor) { return app.common.money(minor, app.currency); }

    /** One line under the debts: when they end at today's payments. The calculator is on its own screen (16). */
    public void card(LinearLayout parent) {
        List<DebtPlanner.Debt> debts = inputs();
        if (debts.isEmpty()) return;
        LinearLayout box = app.ui.card(parent);
        app.kit.row(box, new com.example.financebuddy.ui.common.Kit.Icon(com.example.financebuddy.R.drawable.ic_k_chart, app.GREEN), "Payoff plan", summary(debts).split("\n")[0], "›", app.ui.muted(), () -> app.host.openPayoff());
    }

    String summary(List<DebtPlanner.Debt> debts) {
        long extra = extra();
        if (extra < 0) return "Enter the extra amount as a number.";
        DebtPlanner.Result plan = DebtPlanner.plan(debts, strategy(), extra);
        StringBuilder s = new StringBuilder();
        if (plan.finished) s.append("Debt-free by ").append(YearMonth.now().plusMonths(plan.months).format(MONTH)).append(" (").append(months(plan.months)).append(")")
                .append("\nInterest ").append(money(plan.interest)).append(" · paying ").append(money(plan.monthlyBudget)).append(" a month");
        else s.append("Not paid off within ").append(DebtPlanner.MAX_MONTHS / 12).append(" years at these payments.");
        if (extra > 0) {
            DebtPlanner.Result base = DebtPlanner.plan(debts, strategy(), 0);
            if (plan.finished && base.finished) s.append("\nThe extra ").append(money(extra)).append(": ").append(months(base.months - plan.months)).append(" sooner, ").append(money(base.interest - plan.interest)).append(" less interest");
            else if (plan.finished) s.append("\nWithout the extra it would never be paid off.");
        }
        if (plan.payoffs.size() > 1) {
            s.append("\nOrder: ");
            for (int i = 0; i < plan.payoffs.size(); i++) s.append(i == 0 ? "" : " → ").append(plan.payoffs.get(i).name);
        }
        for (String name : plan.notCovered) s.append("\n⚠ The minimum on ").append(name).append(" doesn't cover its interest, so that balance never falls on its own.");
        return s.toString();
    }

    private static String months(int n) { return n == 1 ? "1 month" : n + " months"; }

    /** Screen 16: choose a strategy and an extra amount; see when each debt ends and what is owed each month. */
    public void page(LinearLayout into) {
        TextView title = app.ui.text(into, "Payoff plan", 24, 0, true, 0);
        androidx.core.view.ViewCompat.setAccessibilityHeading(title, true);
        List<DebtPlanner.Debt> debts = inputs();
        if (debts.isEmpty()) { app.ui.text(into, "No open debts in " + app.currency + ".", 16, 8, false, 0); return; }
        app.homeWidgets.segmented(into, new String[]{"Snowball · smallest first", "Avalanche · highest rate"}, app.payoffStrategy, i -> { app.payoffStrategy = i; app.host.render(); });
        LinearLayout box = app.ui.card(into);
        EditText extra = com.example.financebuddy.ui.common.Fields.text(app.ui, box, "Extra each month (" + app.currency + ", optional)", app.payoffExtra, true, true);
        extra.setSaveEnabled(false);
        TextView result = app.ui.text(box, "", 16, 10, false, 0);
        result.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        TextView heading = app.ui.text(into, "Month by month", 20, 0, true, 0); heading.setPadding(0, app.ui.dp(24), 0, 0);
        LinearLayout months = app.ui.card(into);
        Runnable draw = () -> { result.setText(summary(debts)); months(months, debts); };
        extra.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { app.payoffExtra = s.toString().trim(); draw.run(); }
        });
        draw.run();
        app.ui.text(into, "An estimate: interest is charged monthly on what is left. Nothing is recorded.", 12, 12, false, app.ui.muted());
    }

    private void months(LinearLayout box, List<DebtPlanner.Debt> debts) {
        box.removeAllViews();
        long extra = extra();
        if (extra < 0) return;
        DebtPlanner.Result plan = DebtPlanner.plan(debts, strategy(), extra);
        Map<Integer, List<String>> cleared = new HashMap<>();
        for (DebtPlanner.Payoff p : plan.payoffs) {
            List<String> list = cleared.get(p.month); if (list == null) cleared.put(p.month, list = new ArrayList<>());
            list.add(p.name + " paid off · its interest " + money(p.interest));
        }
        int shown = Math.min(plan.balances.size(), 120);
        for (int m = 1; m <= shown; m++) {
            LinearLayout line = new LinearLayout(app.host); line.setPadding(0, app.ui.dp(8), 0, app.ui.dp(8)); box.addView(line);
            boolean ends = cleared.containsKey(m);
            TextView month = app.ui.text(line, YearMonth.now().plusMonths(m).format(MONTH), 14, 0, ends, 0); month.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            app.ui.text(line, money(plan.balances.get(m - 1)) + " left", 14, 0, ends, ends ? 0 : app.ui.muted());
            if (ends) for (String done : cleared.get(m)) app.ui.text(box, "✓ " + done, 14, 2, false, app.GREEN);
        }
        if (plan.balances.size() > shown) app.ui.text(box, "… and " + (plan.balances.size() - shown) + " more months", 14, 4, false, app.ui.muted());
    }
}
