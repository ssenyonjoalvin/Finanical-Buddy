package com.example.financebuddy.ui.main;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import com.example.financebuddy.R;
import com.example.financebuddy.data.CashFlowInputs;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.WalletMath;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.GoalWaterfall;
import java.time.LocalDate;
import java.util.*;

/**
 * Refocus P1.2: decide what new (or free) money is for. Suggestions come from the user's own top goals, the next
 * debt in their order and bills still due this month; every amount is typed by the user and nothing is saved until
 * they confirm. Paying a debt moves money out of a wallet; reserving keeps it in the wallet, marked for its purpose.
 * Like the scenario form, the page is not redrawn by data changes while the user types.
 */
public final class AllocateScreen extends AppScreen {
    public AllocateScreen(Shell app) { super(app); }

    /** One line of the page. Survives rotation inside {@link State}. */
    static final class Row implements java.io.Serializable {
        String purpose;          // Reservation.GOAL, DEBT, BILL or OTHER
        Long goalId, debtId;
        String title = "", sub = "", amount = "";
        boolean pay;             // debts: pay now (true) or reserve (false)
        boolean custom;          // the user's own purpose: the title is editable
        long walletId;           // pays or keeps the money; goals: the savings wallet it goes into
        long fromId;             // goals only: the wallet the money is in now
        long suggestMinor;       // what a "fill" chip puts in (remaining, outstanding, bill amount); 0 = none
    }
    static final class State {
        Long incomeId;
        String currency = "UGX";
        long newMoney;           // the income's amount; 0 when allocating money that is already free
        String intro = "";
        final List<Row> rows = new ArrayList<>();
    }

    private LinearLayout content;
    private TextView left;

    private State state() {
        if (!(app.model.allocate instanceof State)) app.model.allocate = new State();
        return (State) app.model.allocate;
    }

    /** Fresh suggestions for this income (null: money already free). */
    public void start(Long incomeId) {
        State s = new State();
        app.model.allocate = s;
        s.incomeId = incomeId;
        Income income = null;
        if (incomeId != null) for (Income i : app.data.income) if (i.id == incomeId) income = i;
        s.currency = income != null ? income.currency : app.currency;
        long defaultWallet = income != null && income.accountId != null ? income.accountId : bestWallet(s.currency);
        if (income != null) { s.newMoney = income.amountMinor; s.intro = (income.source.isEmpty() ? "Income" : income.source) + " into " + walletName(income.accountId); }

        List<SavingsGoal> goals = new ArrayList<>();
        for (SavingsGoal g : app.data.goals)
            if (g.currency.equals(s.currency) && ("ACTIVE".equals(g.status) || "NOT_STARTED".equals(g.status)) && g.currentMinor < g.targetMinor) goals.add(g);
        goals.sort(Comparator.comparingInt((SavingsGoal g) -> g.position).thenComparingLong(g -> g.id));
        for (SavingsGoal g : goals.subList(0, Math.min(3, goals.size()))) {
            Row r = new Row(); r.purpose = Reservation.GOAL; r.goalId = g.id; r.title = g.name;
            r.suggestMinor = g.targetMinor - g.currentMinor;
            r.sub = (goals.indexOf(g) == 0 ? "Top goal · " : "") + money(g.currentMinor, g.currency) + " of " + money(g.targetMinor, g.currency);
            r.fromId = defaultWallet; r.walletId = app.goalsScreen.savingsWallet(g, defaultWallet);
            s.rows.add(r);
        }
        List<Debt> debts = new ArrayList<>();
        for (Debt d : app.data.debts) if (d.currency.equals(s.currency) && "ACTIVE".equals(d.status) && d.outstandingMinor > 0) debts.add(d);
        debts.sort(Comparator.comparingInt((Debt d) -> d.position).thenComparingLong(d -> d.id));
        for (Debt d : debts.subList(0, Math.min(2, debts.size()))) {
            Row r = new Row(); r.purpose = Reservation.DEBT; r.debtId = d.id; r.title = d.creditor; r.pay = true;
            r.suggestMinor = d.outstandingMinor;
            r.sub = (debts.indexOf(d) == 0 ? "Next to clear · " : "") + money(d.outstandingMinor, d.currency) + " owed";
            r.walletId = defaultWallet;
            s.rows.add(r);
        }
        LocalDate today = LocalDate.now(), monthEnd = today.withDayOfMonth(today.lengthOfMonth());
        for (RecurringTransaction b : app.data.recurring) {
            if (s.rows.size() >= 8) break;
            if (!b.enabled || !"ACTIVE".equals(b.status) || !"EXPENSE".equals(b.type) || !b.currency.equals(s.currency)) continue;
            try {
                LocalDate next = LocalDate.parse(b.nextDate);
                if (next.isAfter(monthEnd)) continue;
                long count = com.example.financebuddy.domain.RecurrenceEngine.countBetween(
                        com.example.financebuddy.domain.RecurrenceEngine.anchorOrDefault(b.anchorDate, next), b.frequency, next.isBefore(today) ? today : next, monthEnd);
                if (count <= 0) continue;
                Row r = new Row(); r.purpose = Reservation.BILL; r.title = b.name; r.walletId = b.accountId != null && isActive(b.accountId) ? b.accountId : defaultWallet;
                r.suggestMinor = Math.multiplyExact(b.amountMinor, count);
                r.sub = "Bill · due " + next.format(java.time.format.DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())) + " · " + money(r.suggestMinor, b.currency);
                s.rows.add(r);
            } catch (RuntimeException skipped) { /* a schedule with a bad date is not suggested */ }
        }
        content = null;   // draw afresh
    }

    /** Draws the page unless it is already showing in {@code into} (data changes must not wipe what is being typed). */
    public void show(LinearLayout into) {
        if (into == content) return;
        content = into;
        draw();
    }

    private void draw() {
        LinearLayout into = content;
        if (into == null) return;
        into.removeAllViews();
        State s = state();
        LinearLayout before = app.content; app.content = into;   // AppScreen helpers draw into app.content
        try {
            app.goalsScreen.titleRow("Decide what it's for", "Not now", "Leave without saving", () -> app.nav.popBackStack());

            LinearLayout hero = app.homeWidgets.gradientCard(into);
            text(hero, s.newMoney > 0 ? "New money" : "Free to use", 13, false, app.homeWidgets.onCardMuted());
            text(hero, money(s.newMoney > 0 ? s.newMoney : freeTotal(s.currency), s.currency), 30, true, app.homeWidgets.onCard());
            if (!s.intro.isEmpty()) text(hero, s.intro, 13, false, app.homeWidgets.onCardMuted());
            left = text(hero, "", 15, true, app.homeWidgets.onCard());
            left.setPadding(0, dp(10), 0, 0);
            left.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            text(hero, "Pay = money leaves the wallet now. Reserve = it stays in the wallet, kept for that purpose. Goals = it moves into your savings wallet.", 12, false, app.homeWidgets.onCardMuted());

            position(s.currency);

            section("Suggestions");
            LinearLayout box = card();
            if (s.rows.isEmpty()) text(box, "No goals, debts or bills to suggest. Add your own purpose below.", 14, false, muted());
            for (Row r : s.rows) row(box, r, s);
            TextView addOwn = text(box, "+ Add a purpose (rent, transport…)", 14, true, app.homeWidgets.color(R.color.fb_on_tint));
            addOwn.setMinHeight(dp(48)); addOwn.setGravity(Gravity.CENTER_VERTICAL);
            addOwn.setOnClickListener(v -> { Row r = new Row(); r.purpose = Reservation.OTHER; r.custom = true; r.walletId = bestWallet(s.currency); s.rows.add(r); draw(); });

            reserved(s.currency);

            app.kit.primary(into, "Save decisions", this::confirmAndSave);
            updateLeft();
        } finally { app.content = before; }
    }

    /** Where the money is now: each wallet's free amount, what is owed, bills still due. */
    private void position(String cur) {
        section("Where your money is");
        LinearLayout box = card();
        Map<Long, Long> balances = balances();
        Map<Long, Long> reserved = WalletMath.reserved(app.data.reservations);
        for (Account a : app.data.accounts) {
            if (!a.currency.equals(cur) || !"ACTIVE".equals(a.status)) continue;
            long b = balances.getOrDefault(a.id, a.openingBalanceMinor), r = reserved.getOrDefault(a.id, 0L);
            app.kit.row(box, new com.example.financebuddy.ui.common.Kit.Icon(MoneyScreen.icon(a.type), GREEN), a.name,
                    money(b, cur) + (r > 0 ? " · " + money(r, cur) + " reserved" : "") + (a.liquid ? "" : " · savings"), money(WalletMath.free(b, r), cur) + " free", muted(), null);
        }
        long owed = 0; for (Debt d : app.data.debts) if (d.currency.equals(cur) && "ACTIVE".equals(d.status)) owed = add(owed, d.outstandingMinor);
        long bills = OverviewCalculator.billsStillDue(app.data, cur, LocalDate.now());
        text(box, "Owed " + money(owed, cur) + " · bills still due this month " + money(bills, cur), 13, false, muted());
    }

    /** Money already set aside for bills, debts or other purposes; a tap gives it back. Goal money is managed in Goals. */
    private void reserved(String cur) {
        List<Reservation> list = new ArrayList<>();
        for (Reservation r : app.data.reservations)
            if (Reservation.ACTIVE.equals(r.status) && r.currency.equals(cur) && !Reservation.GOAL.equals(r.purpose) && r.amountMinor > 0) list.add(r);
        if (list.isEmpty()) return;
        section("Already set aside");
        LinearLayout box = card();
        for (Reservation r : list) {
            LinearLayout row = app.kit.row(box, app.kit.forName(r.label, false), r.label, walletName(r.accountId) + " · " + r.date, money(r.amountMinor, cur), ORANGE,
                    () -> app.ui.confirm("Give back " + money(r.amountMinor, cur) + "?", "It stops being set aside for " + r.label + " and becomes free to use in " + walletName(r.accountId) + ".", "Give back",
                            () -> write(() -> app.model.repository.releaseReservation(r.id, "Given back"))));
            com.example.financebuddy.ui.common.A11y.onTap(row, "give this money back");
        }
    }

    private void row(LinearLayout box, Row r, State s) {
        LinearLayout wrap = new LinearLayout(activity); wrap.setOrientation(LinearLayout.VERTICAL); wrap.setPadding(0, dp(8), 0, dp(10));
        box.addView(wrap);
        LinearLayout top = new LinearLayout(activity); top.setGravity(Gravity.CENTER_VERTICAL); wrap.addView(top);
        top.addView(app.kit.tile(app.kit.forName(r.title + (Reservation.DEBT.equals(r.purpose) ? " loan" : Reservation.GOAL.equals(r.purpose) ? " savings" : ""), false), 36),
                new LinearLayout.LayoutParams(dp(36), dp(36)));
        LinearLayout middle = new LinearLayout(activity); middle.setOrientation(LinearLayout.VERTICAL); middle.setPadding(dp(10), 0, 0, 0);
        top.addView(middle, new LinearLayout.LayoutParams(0, -2, 1));
        if (r.custom) {
            EditText name = new EditText(activity); name.setSingleLine(); name.setHint("What is it for?"); name.setText(r.title); name.setMinHeight(dp(48));
            com.example.financebuddy.ui.common.A11y.label(name, "What the money is for");
            name.addTextChangedListener(watcher(t -> r.title = t));
            middle.addView(name);
        } else {
            TextView t = new TextView(activity); t.setText(r.title); t.setTextSize(16); t.setTypeface(null, android.graphics.Typeface.BOLD); middle.addView(t);
            TextView sub = new TextView(activity); sub.setText(r.sub); sub.setTextSize(12); sub.setTextColor(muted()); middle.addView(sub);
        }

        LinearLayout line = new LinearLayout(activity); line.setGravity(Gravity.CENTER_VERTICAL); line.setPadding(0, dp(6), 0, 0); wrap.addView(line);
        EditText amount = new EditText(activity); amount.setSingleLine(); amount.setHint("Amount"); amount.setText(r.amount); amount.setMinHeight(dp(48));
        amount.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        com.example.financebuddy.ui.common.A11y.label(amount, "Amount for " + (r.title.isEmpty() ? "this purpose" : r.title));
        amount.addTextChangedListener(watcher(t -> { r.amount = t; updateLeft(); }));
        line.addView(amount, new LinearLayout.LayoutParams(0, -2, 1));
        if (r.suggestMinor > 0) {
            String chip = Reservation.DEBT.equals(r.purpose) ? "All" : Reservation.GOAL.equals(r.purpose) ? "Remaining" : "Bill";
            com.google.android.material.button.MaterialButton fill = app.ui.outlinedButton(line, chip, () -> amount.setText(com.example.financebuddy.ui.common.Money.plain(r.suggestMinor, s.currency)));
            app.ui.gap(fill); fill.setTextSize(12); fill.setContentDescription(chip + ", " + money(r.suggestMinor, s.currency));
        }

        LinearLayout opts = new LinearLayout(activity); opts.setGravity(Gravity.CENTER_VERTICAL); wrap.addView(opts); app.ui.gap(opts);
        if (Reservation.DEBT.equals(r.purpose)) {
            RadioGroup mode = new RadioGroup(activity); mode.setOrientation(RadioGroup.HORIZONTAL);
            RadioButton pay = new RadioButton(activity); pay.setText("Pay now"); pay.setId(View.generateViewId()); pay.setMinHeight(dp(48));
            RadioButton keep = new RadioButton(activity); keep.setText("Reserve"); keep.setId(View.generateViewId()); keep.setMinHeight(dp(48));
            mode.addView(pay); mode.addView(keep); mode.check(r.pay ? pay.getId() : keep.getId());
            mode.setOnCheckedChangeListener((g, id) -> r.pay = id == pay.getId());
            opts.addView(mode, new LinearLayout.LayoutParams(-1, -2));   // its own line: beside the wallet, "Reserve" breaks in two
            opts = new LinearLayout(activity); opts.setGravity(Gravity.CENTER_VERTICAL); wrap.addView(opts); app.ui.gap(opts);
        }
        TextView kind = new TextView(activity); kind.setText(Reservation.DEBT.equals(r.purpose) ? "Wallet" : "Reserve in"); kind.setTextSize(14); kind.setTextColor(muted());
        opts.addView(kind, new LinearLayout.LayoutParams(0, -2, 1));
        boolean goal = Reservation.GOAL.equals(r.purpose);
        if (goal) {   // two wallets: where the money is, and where it is saved
            kind.setText("From");
            walletChoice(opts, s, r.fromId, "Take from, for " + r.title, id -> r.fromId = id);
            opts = new LinearLayout(activity); opts.setGravity(Gravity.CENTER_VERTICAL); wrap.addView(opts); app.ui.gap(opts);
            TextView into = new TextView(activity); into.setText("Save into"); into.setTextSize(14); into.setTextColor(muted()); opts.addView(into, new LinearLayout.LayoutParams(0, -2, 1));
        }
        walletChoice(opts, s, r.walletId, (goal ? "Save into, for " : "Wallet for ") + (r.title.isEmpty() ? "this purpose" : r.title), id -> r.walletId = id);
    }
    private void walletChoice(LinearLayout opts, State s, long chosen, String spoken, java.util.function.LongConsumer onChoose) {
        List<Account> wallets = wallets(s.currency);
        List<String> names = new ArrayList<>(); int at = 0;
        for (int i = 0; i < wallets.size(); i++) { names.add(wallets.get(i).name); if (wallets.get(i).id == chosen) at = i; }
        if (!wallets.isEmpty()) {
            Spinner w = app.ui.spinner(opts, names, names.get(at)); w.setSelection(at);
            w.setMinimumHeight(dp(48)); w.setContentDescription(spoken);
            w.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { onChoose.accept(wallets.get(pos).id); }
                @Override public void onNothingSelected(AdapterView<?> p) {}
            });
        }
    }

    private void updateLeft() {
        if (left == null) return;
        State s = state();
        long total = 0;
        for (Row r : s.rows) { Long m = parse(r.amount, s.currency); if (m != null && m > 0) total = add(total, m); }
        long base = s.newMoney > 0 ? s.newMoney : freeTotal(s.currency);
        long rest = base - total;
        left.setText(rest >= 0 ? "Still to decide: " + money(rest, s.currency) : "Over by " + money(-rest, s.currency) + (s.newMoney > 0 ? " (uses money you already had)" : ""));
    }

    private void confirmAndSave() {
        State s = state();
        List<FinanceRepository.Allocation> parts = new ArrayList<>();
        StringBuilder summary = new StringBuilder();
        List<GoalWaterfall.Request> forGoals = new ArrayList<>();
        for (Row r : s.rows) {
            Long m = parse(r.amount, s.currency);
            if (r.amount.trim().isEmpty()) continue;
            if (m == null || m <= 0) { toast("Check the amount for " + (r.title.isEmpty() ? "your own purpose" : r.title)); return; }
            if (r.custom && r.title.trim().isEmpty()) { toast("Name what the " + money(m, s.currency) + " is for"); return; }
            String wallet = walletName(r.walletId);
            if (Reservation.GOAL.equals(r.purpose)) { parts.add(FinanceRepository.Allocation.forGoal(r.fromId, r.walletId, m, r.goalId)); forGoals.add(new GoalWaterfall.Request(r.goalId, r.fromId, r.walletId, m)); continue; }
            else if (Reservation.DEBT.equals(r.purpose) && r.pay) { parts.add(FinanceRepository.Allocation.payDebt(r.walletId, m, r.debtId)); summary.append("Pay ").append(money(m, s.currency)).append(" to ").append(r.title).append(" from ").append(wallet); }
            else { parts.add(FinanceRepository.Allocation.reserve(r.purpose, r.walletId, m, r.debtId, r.title)); summary.append("Reserve ").append(money(m, s.currency)).append(" in ").append(wallet).append(" for ").append(r.title); }
            summary.append("\n");
        }
        if (parts.isEmpty()) { toast("Type an amount next to at least one purpose"); return; }
        GoalWaterfall.Split split = GoalWaterfall.split(forGoals, FinanceRepository.waterfallGoals(app.data.goals));   // the same split allocate() saves
        for (GoalWaterfall.Part p : split.parts)
            summary.append(p.from == p.wallet ? "Reserve " : "Move ").append(money(p.amount, s.currency)).append(p.from == p.wallet ? " in " : " from " + walletName(p.from) + " to ").append(walletName(p.wallet)).append(" for ").append(goalName(p.goalId))
                    .append(p.extraFrom == null ? "" : " (extra from " + goalName(p.extraFrom) + ")").append("\n");
        if (split.left > 0) summary.append(money(split.left, s.currency)).append(" stays free: your goals don't need it\n");
        Long incomeId = s.incomeId;
        List<Long> paidDebts = new ArrayList<>();
        for (FinanceRepository.Allocation a : parts) if (FinanceRepository.Allocation.PAY_DEBT.equals(a.kind)) paidDebts.add(a.debtId);
        app.ui.confirm("Save these decisions?", summary.toString().trim(), "Save", () -> app.model.repository.execute(() -> {
            try {
                app.model.repository.allocate(incomeId, LocalDate.now().toString(), parts);
                List<Debt> cleared = new ArrayList<>();   // full settlement still needs the user's confirmation
                for (Long id : paidDebts) { Debt d = app.model.repository.dao.getDebt(id); if (d != null && d.outstandingMinor == 0 && "ACTIVE".equals(d.status)) cleared.add(d); }
                activity.runOnUiThread(() -> { toast("Saved"); app.model.allocate = null; content = null; app.nav.popBackStack(); for (Debt d : cleared) app.debtsScreen.askPaid(d); });
            } catch (Exception e) { activity.runOnUiThread(() -> toast(e.getMessage() == null ? "Unable to save" : e.getMessage())); }
        }));
    }

    // ---- helpers ----
    private Map<Long, Long> balances() { return WalletMath.balances(app.data.accounts, app.data.income, app.data.transactions, app.data.payments, app.data.transfers); }
    private long freeTotal(String cur) { return CashFlowInputs.free(app.data.accounts, balances(), WalletMath.reserved(app.data.reservations), cur); }
    private List<Account> wallets(String cur) {
        List<Account> list = new ArrayList<>();
        for (Account a : app.data.accounts) if (a.currency.equals(cur) && "ACTIVE".equals(a.status)) list.add(a);
        return list;
    }
    private boolean isActive(long id) { for (Account a : app.data.accounts) if (a.id == id && "ACTIVE".equals(a.status)) return true; return false; }
    /** The active, liquid wallet with the most free money (Cash's id when there are none yet: 0 lets the repository pick). */
    private long bestWallet(String cur) {
        Map<Long, Long> b = balances(), r = WalletMath.reserved(app.data.reservations);
        long best = 0, most = Long.MIN_VALUE;
        for (Account a : wallets(cur)) {
            long free = a.liquid ? WalletMath.free(b.getOrDefault(a.id, a.openingBalanceMinor), r.getOrDefault(a.id, 0L)) : -1;
            if (free > most) { most = free; best = a.id; }
        }
        return best;
    }
    private String walletName(Long id) { if (id != null) for (Account a : app.data.accounts) if (a.id == id) return a.name; return "Cash"; }
    private static Long parse(String text, String currency) {
        try {
            if (text == null || text.trim().isEmpty()) return null;
            return new java.math.BigDecimal(text.trim().replace(",", "")).movePointRight(com.example.financebuddy.domain.FinanceMath.precision(currency)).longValueExact();
        } catch (ArithmeticException | NumberFormatException e) { return -1L; }
    }
    private static TextWatcher watcher(java.util.function.Consumer<String> change) {
        return new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable e) { change.accept(e.toString()); }
        };
    }
}
