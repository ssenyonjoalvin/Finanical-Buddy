package com.example.financebuddy.domain;

import com.example.financebuddy.domain.FinanceMath.DateRange;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

/**
 * What-if engine (stage 3.3, spec §5). A {@link Plan} is an immutable value; {@link #apply} returns a new plan and
 * never changes the base. Changes ({@link Delta}) target items and income lines by their stable key, apply in
 * order (the later one wins), and a change whose target no longer exists is reported and ignored.
 * Pure: no Android, no database, no JSON (the data layer stores {@link Delta#values} as JSON).
 */
public final class WhatIf {
    private WhatIf() {}

    public enum Type { SET_ITEM_AMOUNT, SCALE_ITEMS, ADD_ITEM, REMOVE_ITEM, SET_INCOME, ADD_INCOME, ADD_LOAN, ONE_OFF, CHANGE_SCHEDULE }

    /** An expense line with its stable key. */
    public static final class Item {
        public final String key, name, category, frequency;
        public final int interval;
        public final long best, realistic, worst;
        public Item(String key, String name, String category, String frequency, int interval, long best, long realistic, long worst) {
            if (best < 0 || realistic < 0 || worst < 0) throw new IllegalArgumentException("Estimates must not be negative");
            this.key = key; this.name = name; this.category = category; this.frequency = frequency; this.interval = interval;
            this.best = best; this.realistic = realistic; this.worst = worst;
        }
        public long amount(int c) { return c == 0 ? best : c == 1 ? realistic : worst; }
        Item withAmounts(long b, long r, long w) { return new Item(key, name, category, frequency, interval, b, r, w); }
        Item withSchedule(String f, int i) { return new Item(key, name, category, f, i, best, realistic, worst); }
        @Override public String toString() { return key + "|" + name + "|" + category + "|" + frequency + "|" + interval + "|" + best + "|" + realistic + "|" + worst; }
    }

    public static final class OneOff {
        public final String label; public final LocalDate date; public final long amount, fee;
        public OneOff(String label, LocalDate date, long amount, long fee) {
            if (amount <= 0 || fee < 0) throw new IllegalArgumentException("A purchase must be positive and its fee not negative");
            this.label = label; this.date = date; this.amount = amount; this.fee = fee;
        }
        @Override public String toString() { return label + "|" + date + "|" + amount + "|" + fee; }
    }

    public static final class Loan {
        public final String label; public final AmortisationEngine.Terms terms; public final boolean disburse;
        public final AmortisationEngine.Schedule schedule;
        public Loan(String label, AmortisationEngine.Terms terms, boolean disburse) {
            this.label = label; this.terms = terms; this.disburse = disburse; this.schedule = AmortisationEngine.schedule(terms);
        }
        /** When the borrowed money arrives: one installment period before the first installment. */
        public LocalDate received() { return "WEEKLY".equals(terms.frequency) ? terms.firstDue.minusWeeks(1) : terms.firstDue.minusMonths(1); }
        /** What reaches the wallet: the amount borrowed less any fee taken up front. */
        public long netReceived() { return Math.subtractExact(terms.principal, terms.upfrontFee); }
        @Override public String toString() { return label + "|" + terms.method + "|" + terms.principal + "|" + terms.rateBasisPoints + "|" + terms.count + "|" + disburse; }
    }

    /** A resolved plan. Immutable: every list is unmodifiable and every element is immutable. */
    public static final class Plan {
        public final String currency;
        public final LocalDate start;
        public final int weekdays, monthlyDays;
        public final Set<LocalDate> dates;
        public final List<Item> items;
        public final List<ScenarioEngine.IncomeLine> incomes;
        public final List<OneOff> oneOffs;
        public final List<Loan> loans;
        public Plan(String currency, LocalDate start, int weekdays, int monthlyDays, Collection<LocalDate> dates, List<Item> items,
                    List<ScenarioEngine.IncomeLine> incomes, List<OneOff> oneOffs, List<Loan> loans) {
            this.currency = currency; this.start = start; this.weekdays = weekdays; this.monthlyDays = monthlyDays;
            this.dates = Collections.unmodifiableSet(new TreeSet<>(dates));
            this.items = Collections.unmodifiableList(new ArrayList<>(items));
            this.incomes = Collections.unmodifiableList(new ArrayList<>(incomes));
            this.oneOffs = Collections.unmodifiableList(new ArrayList<>(oneOffs));
            this.loans = Collections.unmodifiableList(new ArrayList<>(loans));
        }
        public ScenarioCalculations.Schedule schedule() {
            ScenarioCalculations.Schedule s = new ScenarioCalculations.Schedule();
            s.start = start; s.weekdays = weekdays; s.monthlyDays = monthlyDays; s.dates = new TreeSet<>(dates); return s;
        }
        /** Canonical text of the whole plan, for deep-equality checks. */
        @Override public String toString() {
            StringBuilder b = new StringBuilder(currency + "|" + start + "|" + weekdays + "|" + monthlyDays + "|" + dates + "\n");
            for (Item i : items) b.append("item ").append(i).append('\n');
            for (ScenarioEngine.IncomeLine l : incomes) b.append("income ").append(l.key).append('|').append(l.name).append('|').append(l.frequency).append('|')
                    .append(l.byMonthDay).append('|').append(l.amount(2)).append('|').append(l.amount(1)).append('|').append(l.amount(0)).append('\n');
            for (OneOff o : oneOffs) b.append("oneoff ").append(o).append('\n');
            for (Loan l : loans) b.append("loan ").append(l).append('\n');
            return b.toString();
        }
    }

    /** One change. {@code target} is an itemKey, incomeKey, "category:NAME" or "item:KEY" (scaling), or empty. */
    public static final class Delta {
        public final Type type;
        public final String target;
        public final Map<String, String> values;
        public Delta(Type type, String target, Map<String, String> values) {
            this.type = type; this.target = target == null ? "" : target;
            this.values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
        }
        String get(String key) {
            String v = values.get(key);
            if (v == null) throw new IllegalArgumentException("Trial plan change " + type + " is missing " + key);
            return v;
        }
        long amount(String key) { return Long.parseLong(get(key)); }
        int number(String key) { return Integer.parseInt(get(key)); }

        public static Delta setItemAmount(String itemKey, String caseOrAll, long amount) { return new Delta(Type.SET_ITEM_AMOUNT, itemKey, map("case", caseOrAll, "amount", amount)); }
        /** Basis points: 8000 = 80 % (reduce by 20 %), 0 = nothing, 10000 = unchanged. */
        public static Delta scaleCategory(String category, int basisPoints) { return new Delta(Type.SCALE_ITEMS, "category:" + category, map("bp", basisPoints)); }
        public static Delta scaleItem(String itemKey, int basisPoints) { return new Delta(Type.SCALE_ITEMS, "item:" + itemKey, map("bp", basisPoints)); }
        public static Delta addItem(String key, String name, String category, String frequency, long best, long realistic, long worst) {
            return new Delta(Type.ADD_ITEM, "", map("key", key, "name", name, "category", category, "frequency", frequency, "interval", 1, "best", best, "realistic", realistic, "worst", worst));
        }
        public static Delta removeItem(String itemKey) { return new Delta(Type.REMOVE_ITEM, itemKey, Collections.emptyMap()); }
        public static Delta setIncome(String incomeKey, long min, long typical, long max) { return new Delta(Type.SET_INCOME, incomeKey, map("min", min, "typical", typical, "max", max)); }
        public static Delta addIncome(String key, String name, String frequency, int byMonthDay, long min, long typical, long max) {
            return new Delta(Type.ADD_INCOME, "", map("key", key, "name", name, "frequency", frequency, "byMonthDay", byMonthDay, "min", min, "typical", typical, "max", max));
        }
        public static Delta addLoan(String label, String method, long principal, int rateBasisPoints, int count, String frequency, LocalDate firstDue, long fee, long upfrontFee, boolean disburse) {
            return new Delta(Type.ADD_LOAN, "", map("label", label, "method", method, "principal", principal, "rate", rateBasisPoints, "count", count,
                    "frequency", frequency, "firstDue", firstDue, "fee", fee, "upfront", upfrontFee, "disburse", disburse));
        }
        public static Delta oneOff(String label, LocalDate date, long amount, long fee) { return new Delta(Type.ONE_OFF, "", map("label", label, "date", date, "amount", amount, "fee", fee)); }
        public static Delta changeItemSchedule(String itemKey, String frequency, int interval) { return new Delta(Type.CHANGE_SCHEDULE, itemKey, map("frequency", frequency, "interval", interval)); }
        /** "Work 4 days instead of 5": the plan's days (Monday = bit 0). */
        public static Delta changePlanDays(int weekdays, int monthlyDays) { return new Delta(Type.CHANGE_SCHEDULE, "", map("weekdays", weekdays, "monthlyDays", monthlyDays)); }

        private static Map<String, String> map(Object... pairs) {
            Map<String, String> m = new LinkedHashMap<>();
            for (int n = 0; n < pairs.length; n += 2) m.put((String) pairs[n], String.valueOf(pairs[n + 1]));
            return m;
        }
    }

    public static final class Result {
        public final Plan plan;
        /** Changes whose target no longer exists ("No longer applies"); ignored. */
        public final List<Delta> notApplied;
        Result(Plan plan, List<Delta> notApplied) { this.plan = plan; this.notApplied = Collections.unmodifiableList(notApplied); }
    }

    public static Result apply(Plan base, List<Delta> deltas) {
        List<Item> items = new ArrayList<>(base.items);
        List<ScenarioEngine.IncomeLine> incomes = new ArrayList<>(base.incomes);
        List<OneOff> oneOffs = new ArrayList<>(base.oneOffs);
        List<Loan> loans = new ArrayList<>(base.loans);
        int weekdays = base.weekdays, monthlyDays = base.monthlyDays;
        List<Delta> notApplied = new ArrayList<>();
        for (Delta d : deltas) {
            switch (d.type) {
                case SET_ITEM_AMOUNT: {
                    int n = indexOfItem(items, d.target);
                    if (n < 0) { notApplied.add(d); break; }
                    Item i = items.get(n); long a = d.amount("amount"); String c = d.get("case");
                    if (a < 0) throw new IllegalArgumentException("Amounts must not be negative");
                    items.set(n, i.withAmounts("BEST".equals(c) || "ALL".equals(c) ? a : i.best, "REALISTIC".equals(c) || "ALL".equals(c) ? a : i.realistic,
                            "WORST".equals(c) || "ALL".equals(c) ? a : i.worst));
                    break;
                }
                case SCALE_ITEMS: {
                    int bp = d.number("bp");
                    if (bp < 0) throw new IllegalArgumentException("A scale must not be negative");
                    boolean any = false;
                    for (int n = 0; n < items.size(); n++) {
                        Item i = items.get(n);
                        boolean hit = d.target.startsWith("category:") ? i.category.equals(d.target.substring(9)) : d.target.equals("item:" + i.key);
                        if (!hit) continue;
                        any = true;
                        items.set(n, i.withAmounts(scale(i.best, bp), scale(i.realistic, bp), scale(i.worst, bp)));
                    }
                    if (!any) notApplied.add(d);
                    break;
                }
                case ADD_ITEM:
                    items.add(new Item(d.get("key"), d.get("name"), d.get("category"), d.get("frequency"), d.number("interval"),
                            d.amount("best"), d.amount("realistic"), d.amount("worst")));
                    break;
                case REMOVE_ITEM: {
                    int n = indexOfItem(items, d.target);
                    if (n < 0) notApplied.add(d); else items.remove(n);
                    break;
                }
                case SET_INCOME: {
                    int n = indexOfIncome(incomes, d.target);
                    if (n < 0) { notApplied.add(d); break; }
                    ScenarioEngine.IncomeLine l = incomes.get(n);
                    incomes.set(n, new ScenarioEngine.IncomeLine(l.key, l.name, l.frequency, l.byMonthDay, d.amount("min"), d.amount("typical"), d.amount("max")));
                    break;
                }
                case ADD_INCOME:
                    incomes.add(new ScenarioEngine.IncomeLine(d.get("key"), d.get("name"), d.get("frequency"), d.number("byMonthDay"),
                            d.amount("min"), d.amount("typical"), d.amount("max")));
                    break;
                case ADD_LOAN:
                    loans.add(new Loan(d.get("label"), new AmortisationEngine.Terms(d.get("method"), d.amount("principal"), d.number("rate"), d.number("count"),
                            d.get("frequency"), LocalDate.parse(d.get("firstDue")), d.amount("fee"), d.amount("upfront")), Boolean.parseBoolean(d.get("disburse"))));
                    break;
                case ONE_OFF:
                    oneOffs.add(new OneOff(d.get("label"), LocalDate.parse(d.get("date")), d.amount("amount"), d.amount("fee")));
                    break;
                case CHANGE_SCHEDULE: {
                    if (d.target.isEmpty()) { weekdays = d.number("weekdays"); monthlyDays = d.number("monthlyDays"); break; }
                    int n = indexOfItem(items, d.target);
                    if (n < 0) notApplied.add(d); else items.set(n, items.get(n).withSchedule(d.get("frequency"), d.number("interval")));
                    break;
                }
            }
        }
        Plan result = new Plan(base.currency, base.start, weekdays, monthlyDays, base.dates, items, incomes, oneOffs, loans);
        ScenarioCalculations.validate(result.schedule());
        return new Result(result, notApplied);
    }

    /** Spending and income of a resolved plan; one-off purchases and loan installments are spending in every case. */
    public static ScenarioEngine.Projection project(Plan plan, DateRange window) {
        List<ScenarioEngine.Item> engineItems = new ArrayList<>();
        for (Item i : plan.items) engineItems.add(new ScenarioEngine.Item(i.name, i.category, i.frequency, i.interval, i.best, i.realistic, i.worst));
        ScenarioEngine.Projection p = ScenarioEngine.project(plan.currency, plan.schedule(), engineItems, plan.incomes, window);
        for (OneOff o : plan.oneOffs)
            if (window.contains(o.date)) ScenarioEngine.addFixed(p, "One-off · " + o.label, Math.addExact(o.amount, o.fee));
        for (Loan l : plan.loans)
            for (AmortisationEngine.Installment i : l.schedule.installments)
                if (window.contains(i.due)) ScenarioEngine.addFixed(p, "Loan · " + l.label, i.total());
        return p;
    }

    private static long scale(long amount, int bp) {
        return BigDecimal.valueOf(amount).multiply(BigDecimal.valueOf(bp)).divide(BigDecimal.valueOf(10_000), 0, RoundingMode.HALF_UP).longValueExact();
    }
    private static int indexOfItem(List<Item> items, String key) {
        for (int n = 0; n < items.size(); n++) if (items.get(n).key.equals(key)) return n;
        return -1;
    }
    private static int indexOfIncome(List<ScenarioEngine.IncomeLine> lines, String key) {
        for (int n = 0; n < lines.size(); n++) if (lines.get(n).key.equals(key)) return n;
        return -1;
    }
}
