package com.example.financebuddy.domain;

import java.util.*;

/**
 * What the checklist says things really cost: per item the least, the average and the most that was paid, next to the plan.
 * Nothing is guessed: free, skipped and unticked days are never a price, so "best" can not become 0 by accident.
 */
public final class SpendingSummary {
    /** Something the plan expects, even if it was never ticked. {@code key} joins it to its entries. */
    public static final class Item {
        final String key, name, category; final long planned;
        public Item(String key, String name, String category, long planned) { this.key = key; this.name = name; this.category = category; this.planned = planned; }
    }
    /** One line of one day's checklist. {@code status} is one of {@link DailyReconciliation#STATUSES}. */
    public static final class Entry {
        final String key, name, category, date, status; final long planned, paid;
        public Entry(String key, String name, String category, String date, String status, long planned, long paid) {
            this.key = key; this.name = name; this.category = category; this.date = date; this.status = status; this.planned = planned; this.paid = paid;
        }
    }
    public static final class Range {
        public final long best, usual, worst;
        Range(long best, long usual, long worst) { this.best = best; this.usual = usual; this.worst = worst; }
    }
    public static final class Line {
        public final String key, name, category; public final long planned;
        /** null until the item was paid for at least once. */
        public final Range range;
        public final int paid, free, skipped;
        Line(Item item, Range range, int paid, int free, int skipped) {
            key = item.key; name = item.name; category = item.category; planned = item.planned;
            this.range = range; this.paid = paid; this.free = free; this.skipped = skipped;
        }
        /** How far the worst day went over the plan; negative when even the worst day was cheaper. */
        long gap() { return range.worst - planned; }
    }
    public static final class Day {
        public final String date; public final long total;
        Day(String date, long total) { this.date = date; this.total = total; }
    }

    /** Biggest gap between worst and planned first; items never paid for come last, in the plan's order. */
    public final List<Line> lines;
    /** Days on which something was paid; null when there are none. */
    public final Day cheapest, dearest;
    /** Over the ticked lines only (paid or free): an unticked or skipped line is not a saving. */
    public final long planned, paid;

    private SpendingSummary(List<Line> lines, Day cheapest, Day dearest, long planned, long paid) {
        this.lines = lines; this.cheapest = cheapest; this.dearest = dearest; this.planned = planned; this.paid = paid;
    }
    public boolean isEmpty() { for (Line l : lines) if (l.paid + l.free + l.skipped > 0) return false; return true; }

    public static SpendingSummary of(List<Item> items, List<Entry> entries) {
        Map<String, Item> known = new LinkedHashMap<>();
        for (Item i : items) known.put(i.key, i);
        Map<String, List<Entry>> byItem = new HashMap<>();
        Map<String, Long> byDay = new TreeMap<>();   // in date order, so the earliest of two equal days is named
        long planned = 0, paid = 0;
        for (Entry e : entries) {
            if (e.status.equals("PENDING")) continue;
            known.putIfAbsent(e.key, new Item(e.key, e.name, e.category, e.planned));   // since removed from the plan
            byItem.computeIfAbsent(e.key, k -> new ArrayList<>()).add(e);
            if (skipped(e)) continue;
            planned = Math.addExact(planned, e.planned); paid = Math.addExact(paid, e.paid);
            if (e.paid > 0) byDay.merge(e.date, e.paid, Math::addExact);
        }
        List<Line> lines = new ArrayList<>();
        for (Item item : known.values()) {
            List<Long> prices = new ArrayList<>(); int free = 0, skipped = 0;
            for (Entry e : byItem.getOrDefault(item.key, Collections.emptyList())) {
                if (skipped(e)) skipped++; else if (e.paid > 0) prices.add(e.paid); else free++;
            }
            lines.add(new Line(item, range(prices), prices.size(), free, skipped));
        }
        lines.sort((a, b) -> a.range == null || b.range == null ? Boolean.compare(a.range == null, b.range == null) : Long.compare(b.gap(), a.gap()));
        Day cheapest = null, dearest = null;
        for (Map.Entry<String, Long> d : byDay.entrySet()) {
            if (cheapest == null || d.getValue() < cheapest.total) cheapest = new Day(d.getKey(), d.getValue());
            if (dearest == null || d.getValue() > dearest.total) dearest = new Day(d.getKey(), d.getValue());
        }
        return new SpendingSummary(lines, cheapest, dearest, planned, paid);
    }
    private static boolean skipped(Entry e) { return e.status.equals("SKIPPED") || e.status.equals("CANCELLED"); }

    /** Best = least paid, worst = most paid, usual = the average (half up). null when nothing was paid. */
    static Range range(List<Long> prices) {
        if (prices.isEmpty()) return null;
        long best = prices.get(0), worst = best, total = 0;   // start from a real price: starting at 0 would make every best 0
        for (long price : prices) {
            best = Math.min(best, price); worst = Math.max(worst, price); total = Math.addExact(total, price);
        }
        return new Range(best, DailyReconciliation.average(total, prices.size()), worst);
    }

    /** The least paid per item key, for items that were paid for. */
    public Map<String, Long> best() {
        Map<String, Long> out = new HashMap<>();
        for (Line l : lines) if (l.range != null) out.put(l.key, l.range.best);
        return out;
    }
}
