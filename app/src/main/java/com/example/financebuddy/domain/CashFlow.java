package com.example.financebuddy.domain;

import com.example.financebuddy.domain.FinanceMath.DateRange;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Daily cash-flow timeline and the affordability check (stage 3.5, spec §8). Pure and in minor units.
 * <p>
 * The timeline starts from the liquid wallet balances on day {@code from} and adds, day by day, the plan's income
 * and spending for one case, its one-offs and loan installments, and any real obligations passed in (installments
 * of real debts, goal contributions). A day's planned spending counts on that day, today included: the check errs
 * on the safe side.
 */
public final class CashFlow {
    private CashFlow() {}

    /** A dated amount outside the plan: an installment of a real debt, a goal contribution. */
    public static final class Event {
        public final LocalDate date; public final String label; public final long amount;
        public Event(LocalDate date, String label, long amount) {
            if (amount < 0) throw new IllegalArgumentException("Obligations must not be negative");
            this.date = date; this.label = label; this.amount = amount;
        }
    }

    public static final class Day {
        public final LocalDate date; public final long in, out, balance;
        Day(LocalDate date, long in, long out, long balance) { this.date = date; this.in = in; this.out = out; this.balance = balance; }
    }

    public static final class Month {
        public final YearMonth month; public final long opening, in, out, closing, lowest; public final LocalDate lowestDate;
        Month(YearMonth month, long opening, long in, long out, long closing, long lowest, LocalDate lowestDate) {
            this.month = month; this.opening = opening; this.in = in; this.out = out; this.closing = closing; this.lowest = lowest; this.lowestDate = lowestDate;
        }
    }

    public static final class Timeline {
        public final long opening;
        public final List<Day> days;
        Timeline(long opening, List<Day> days) { this.opening = opening; this.days = Collections.unmodifiableList(days); }
        public Day lowest() { Day low = days.get(0); for (Day d : days) if (d.balance < low.balance) low = d; return low; }
        /** The first day the balance is below {@code buffer}, or null. */
        public Day firstBelow(long buffer) { for (Day d : days) if (d.balance < buffer) return d; return null; }
        public List<Month> months() {
            List<Month> result = new ArrayList<>();
            long before = opening; int n = 0;
            while (n < days.size()) {
                YearMonth m = YearMonth.from(days.get(n).date);
                long in = 0, out = 0, opening = before; Day low = days.get(n);
                for (; n < days.size() && YearMonth.from(days.get(n).date).equals(m); n++) {
                    Day d = days.get(n); in = Math.addExact(in, d.in); out = Math.addExact(out, d.out);
                    if (d.balance < low.balance) low = d; before = d.balance;
                }
                result.add(new Month(m, opening, in, out, before, low.balance, low.date));
            }
            return result;
        }
    }

    /** Income per day for one case. Matches {@link ScenarioEngine#paymentsIn}: monthly on its pay day, weekly every 7 days from the plan start, daily on planned days. */
    public static Map<LocalDate, Long> income(WhatIf.Plan plan, int caseIndex, DateRange window) {
        Map<LocalDate, Long> result = new HashMap<>();
        List<LocalDate> plannedDays = null;
        for (ScenarioEngine.IncomeLine line : plan.incomes) {
            long amount = line.amount(caseIndex);
            if (amount == 0) continue;
            List<LocalDate> dates = new ArrayList<>();
            switch (line.frequency) {
                case "DAILY":
                    if (plannedDays == null) plannedDays = ScenarioCalculations.occurrences(plan.schedule(), "DAILY", 1, window.start, window.end);
                    dates = plannedDays; break;
                case "WEEKLY": {
                    long k = Math.max(0, Math.floorDiv(ChronoUnit.DAYS.between(plan.start, window.start) + 6, 7));
                    for (LocalDate d = plan.start.plusWeeks(k); !d.isAfter(window.end); d = d.plusWeeks(1)) dates.add(d);
                    break;
                }
                default:
                    YearMonth firstMonth = YearMonth.from(plan.start), from = YearMonth.from(window.start);
                    for (YearMonth m = from.isBefore(firstMonth) ? firstMonth : from; !m.isAfter(YearMonth.from(window.end)); m = m.plusMonths(1)) {
                        LocalDate payday = m.atDay(Math.min(line.byMonthDay, m.lengthOfMonth()));
                        if (window.contains(payday)) dates.add(payday);
                    }
            }
            for (LocalDate d : dates) result.merge(d, amount, Math::addExact);
        }
        return result;
    }

    /** Spending per day for one case: items on their dates, one-offs (with fee), loan installments. */
    public static Map<LocalDate, Long> spending(WhatIf.Plan plan, int caseIndex, DateRange window) {
        Map<LocalDate, Long> result = new HashMap<>();
        ScenarioCalculations.Schedule schedule = plan.schedule();
        for (WhatIf.Item item : plan.items) {
            long amount = item.amount(caseIndex);
            if (amount == 0) continue;
            for (LocalDate d : ScenarioCalculations.occurrences(schedule, item.frequency, item.interval, window.start, window.end))
                result.merge(d, amount, Math::addExact);
        }
        for (WhatIf.OneOff o : plan.oneOffs) if (window.contains(o.date)) result.merge(o.date, Math.addExact(o.amount, o.fee), Math::addExact);
        for (WhatIf.Loan loan : plan.loans)
            for (AmortisationEngine.Installment i : loan.schedule.installments)
                if (window.contains(i.due)) result.merge(i.due, i.total(), Math::addExact);
        return result;
    }

    /** The day-by-day path from {@code opening} on {@code window.start}; loans in the plan bring in their money on the day it is received. */
    public static Timeline timeline(WhatIf.Plan plan, int caseIndex, long opening, DateRange window, List<Event> obligations) {
        Map<LocalDate, Long> in = income(plan, caseIndex, window), out = spending(plan, caseIndex, window);
        for (WhatIf.Loan loan : plan.loans)
            if (loan.disburse && window.contains(loan.received())) in.merge(loan.received(), loan.netReceived(), Math::addExact);
        for (Event e : obligations) if (window.contains(e.date)) out.merge(e.date, e.amount, Math::addExact);
        List<Day> days = new ArrayList<>();
        long balance = opening;
        for (LocalDate d = window.start; !d.isAfter(window.end); d = d.plusDays(1)) {
            long dayIn = in.getOrDefault(d, 0L), dayOut = out.getOrDefault(d, 0L);
            balance = Math.subtractExact(Math.addExact(balance, dayIn), dayOut);
            days.add(new Day(d, dayIn, dayOut, balance));
        }
        return new Timeline(opening, days);
    }

    // ---- Affordability (spec §8) -------------------------------------------------------------------------

    public enum Verdict { YES, YES_BUT, NOT_YET }

    public static final class Check {
        public final Verdict verdict;
        /** The terms, shown so the answer is never a black box: H0 = L − C − G − B − F. */
        public final long liquid, obligations, goals, buffer, fee, headroom, price;
        public final LocalDate date, nextIncome;
        /** YES_BUT: the lowest point of the path after buying, and how far it is below the buffer. */
        public final LocalDate dipDate; public final long dipDepth;
        /** NOT_YET: price − headroom, and the earliest day buying keeps 90 days at or above the buffer (null if not within a year). */
        public final long shortfall; public final LocalDate earliest;
        Check(Verdict verdict, long liquid, long obligations, long goals, long buffer, long fee, long headroom, long price, LocalDate date,
              LocalDate nextIncome, LocalDate dipDate, long dipDepth, long shortfall, LocalDate earliest) {
            this.verdict = verdict; this.liquid = liquid; this.obligations = obligations; this.goals = goals; this.buffer = buffer; this.fee = fee;
            this.headroom = headroom; this.price = price; this.date = date; this.nextIncome = nextIncome; this.dipDate = dipDate; this.dipDepth = dipDepth;
            this.shortfall = shortfall; this.earliest = earliest;
        }
    }

    public static final int HORIZON_DAYS = 90, SEARCH_DAYS = 365;

    /** The next day after {@code from} (at most 90 days ahead) with income that is paid even in the worst case, or null. */
    public static LocalDate nextGuaranteedIncome(WhatIf.Plan plan, LocalDate from) {
        DateRange ahead = new DateRange(from.plusDays(1), from.plusDays(HORIZON_DAYS));
        Map<LocalDate, Long> worst = income(plan, 2, ahead);
        LocalDate first = null;
        for (LocalDate d : worst.keySet()) if (first == null || d.isBefore(first)) first = d;
        return first;
    }

    /**
     * Can I pay {@code price} (+ {@code fee}) on {@code date}? {@code goals} are goal contributions; other
     * {@code obligations} are real debt installments. Obligations are counted from {@code date} to the next
     * guaranteed income (or 90 days when there is none), using the chosen case (WORST by default in the UI).
     */
    public static Check afford(WhatIf.Plan plan, int caseIndex, long liquid, LocalDate date, long price, long fee, long buffer,
                               List<Event> obligations, List<Event> goals) {
        if (price <= 0) throw new IllegalArgumentException("Enter a price above 0");
        if (fee < 0 || buffer < 0) throw new IllegalArgumentException("Fee and buffer must not be negative");
        LocalDate nextIncome = nextGuaranteedIncome(plan, date);
        DateRange untilIncome = new DateRange(date, nextIncome == null ? date.plusDays(HORIZON_DAYS) : nextIncome);
        long c = sum(spending(plan, caseIndex, untilIncome).values());
        for (Event e : obligations) if (untilIncome.contains(e.date)) c = Math.addExact(c, e.amount);
        long g = 0;
        for (Event e : goals) if (untilIncome.contains(e.date)) g = Math.addExact(g, e.amount);
        long headroom = Math.subtractExact(Math.subtractExact(Math.subtractExact(Math.subtractExact(liquid, c), g), buffer), fee);

        List<Event> all = new ArrayList<>(obligations); all.addAll(goals);
        long cost = Math.addExact(price, fee);
        // One path without the purchase, long enough to try every day of the next year with 90 days after it.
        Timeline path = timeline(plan, caseIndex, liquid, new DateRange(date, date.plusDays(SEARCH_DAYS + HORIZON_DAYS)), all);
        if (headroom >= price) {
            Day low = lowestIn(path, 0, HORIZON_DAYS);
            long after = Math.subtractExact(low.balance, cost);
            if (after >= buffer) return new Check(Verdict.YES, liquid, c, g, buffer, fee, headroom, price, date, nextIncome, null, 0, 0, null);
            return new Check(Verdict.YES_BUT, liquid, c, g, buffer, fee, headroom, price, date, nextIncome, low.date, Math.subtractExact(buffer, after), 0, null);
        }
        LocalDate earliest = null;
        for (int start = 1; start <= SEARCH_DAYS && earliest == null; start++)
            if (Math.subtractExact(lowestIn(path, start, start + HORIZON_DAYS).balance, cost) >= buffer) earliest = path.days.get(start).date;
        return new Check(Verdict.NOT_YET, liquid, c, g, buffer, fee, headroom, price, date, nextIncome, null, 0, Math.subtractExact(price, headroom), earliest);
    }

    /** How much to set aside each month from {@code from} so that buying on {@code target} keeps 90 days at or above the buffer. */
    public static long savingPerMonth(WhatIf.Plan plan, int caseIndex, long liquid, LocalDate from, LocalDate target, long cost, long buffer, List<Event> obligations) {
        if (!target.isAfter(from)) throw new IllegalArgumentException("Choose a target date after today");
        Timeline path = timeline(plan, caseIndex, liquid, new DateRange(from, target.plusDays(HORIZON_DAYS)), obligations);
        int start = (int) ChronoUnit.DAYS.between(from, target);
        long missing = Math.subtractExact(Math.addExact(buffer, cost), lowestIn(path, start, start + HORIZON_DAYS).balance);
        if (missing <= 0) return 0;
        int months = Math.max(1, (int) ChronoUnit.MONTHS.between(YearMonth.from(from), YearMonth.from(target)));
        return Math.addExact(missing / months, missing % months == 0 ? 0 : 1);   // rounded up: never too little
    }

    private static Day lowestIn(Timeline t, int from, int to) {
        Day low = t.days.get(from);
        for (int n = from; n <= to && n < t.days.size(); n++) if (t.days.get(n).balance < low.balance) low = t.days.get(n);
        return low;
    }
    private static long sum(Collection<Long> values) { long total = 0; for (long v : values) total = Math.addExact(total, v); return total; }
}
