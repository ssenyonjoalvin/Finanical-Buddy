package com.example.financebuddy.domain;

import com.example.financebuddy.domain.FinanceMath.DateRange;
import java.time.LocalDate;
import java.util.*;

/**
 * Past expenses added up per day, week or month. One method serves all three: only the rule that turns a date into the
 * start of its group ({@link Size#start}) differs.
 */
public final class SpendingLog {
    private SpendingLog() {}

    public enum Size {
        DAY, WEEK, MONTH;
        /** The day itself, the Monday of its week, or the first of its month. */
        public LocalDate start(LocalDate day) {
            return this == DAY ? day : this == WEEK ? Windows.isoWeek(day).start : day.withDayOfMonth(1);
        }
        LocalDate previous(LocalDate start) { return this == DAY ? start.minusDays(1) : this == WEEK ? start.minusWeeks(1) : start.minusMonths(1); }
        LocalDate end(LocalDate start) { return this == DAY ? start : this == WEEK ? start.plusDays(6) : start.plusMonths(1).minusDays(1); }
    }

    public static final class Expense {
        final LocalDate date; final String category; final long amount;
        public Expense(LocalDate date, String category, long amount) { this.date = date; this.category = category; this.amount = amount; }
    }

    /** One card of the log. */
    public static final class Group {
        public final LocalDate start, end;
        public final long total;
        /** Biggest first. */
        public final Map<String, Long> categories;
        Group(LocalDate start, LocalDate end, long total, Map<String, Long> categories) { this.start = start; this.end = end; this.total = total; this.categories = categories; }
    }

    /**
     * The groups that start inside {@code range}, newest first. Empty ones are included, because "nothing spent" is an answer
     * too, but only from the group of the first expense ever up to today's: before and after that nothing is known.
     */
    public static List<Group> of(List<Expense> expenses, Size size, DateRange range, LocalDate today) {
        Map<LocalDate, Map<String, Long>> sums = new HashMap<>();
        LocalDate first = null;
        for (Expense e : expenses) {
            if (e.date.isAfter(today)) continue;
            if (first == null || e.date.isBefore(first)) first = e.date;
            sums.computeIfAbsent(size.start(e.date), k -> new HashMap<>()).merge(e.category, e.amount, Math::addExact);
        }
        List<Group> groups = new ArrayList<>();
        if (first == null) return groups;
        LocalDate oldest = size.start(first);
        for (LocalDate at = size.start(range.end.isBefore(today) ? range.end : today); !at.isBefore(range.start) && !at.isBefore(oldest); at = size.previous(at)) {
            List<Map.Entry<String, Long>> sorted = new ArrayList<>(sums.getOrDefault(at, Collections.emptyMap()).entrySet());
            sorted.sort((a, b) -> a.getValue().equals(b.getValue()) ? a.getKey().compareToIgnoreCase(b.getKey()) : Long.compare(b.getValue(), a.getValue()));
            Map<String, Long> categories = new LinkedHashMap<>(); long total = 0;
            for (Map.Entry<String, Long> c : sorted) { categories.put(c.getKey(), c.getValue()); total = Math.addExact(total, c.getValue()); }
            groups.add(new Group(at, size.end(at), total, categories));
        }
        return groups;
    }

    public static long total(List<Group> groups) { long sum = 0; for (Group g : groups) sum = Math.addExact(sum, g.total); return sum; }
}
