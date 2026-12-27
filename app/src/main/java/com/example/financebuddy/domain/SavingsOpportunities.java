package com.example.financebuddy.domain;

import com.example.financebuddy.domain.FinanceMath.DateRange;
import java.util.*;

/**
 * Phase 4.5 (R2.5): savings ideas from the user's own checklist. An item once paid for less than planned shows a price
 * that is really possible; the saving is that cut times how often the item falls in the window ("cut Lunch by 2,000 →
 * 46,000 a month"). Suggestions only: nothing changes until the user applies one through the what-if sheet.
 */
public final class SavingsOpportunities {
    private SavingsOpportunities() {}

    public static final class Idea {
        public final String key, name, category;
        public final long from, to, saving;
        public final int times;
        Idea(String key, String name, String category, long from, long to, int times, long saving) {
            this.key = key; this.name = name; this.category = category; this.from = from; this.to = to; this.times = times; this.saving = saving;
        }
        public long cut() { return from - to; }
    }

    /** {@code best}: the least paid per item key ({@link SpendingSummary#best}). Ideas for {@code window}, largest saving first, at most {@code max}; items that don't fall in it are left out. */
    public static List<Idea> of(WhatIf.Plan plan, Map<String, Long> best, DateRange window, int max) {
        List<Idea> ideas = new ArrayList<>();
        for (WhatIf.Item item : plan.items) {
            if (!best.containsKey(item.key)) continue;
            long cheapest = best.get(item.key), cut = item.realistic - cheapest;
            if (cut <= 0) continue;
            long saving = alone(plan, item.withAmounts(cut, cut, cut), window);   // the cut, every time it falls in the window
            int times = (int) alone(plan, item.withAmounts(1, 1, 1), window);
            if (saving <= 0) continue;
            ideas.add(new Idea(item.key, item.name, item.category, item.realistic, cheapest, times, saving));
        }
        ideas.sort((a, b) -> a.saving != b.saving ? Long.compare(b.saving, a.saving) : a.name.compareToIgnoreCase(b.name));
        return ideas.size() > max ? new ArrayList<>(ideas.subList(0, max)) : ideas;
    }

    private static long alone(WhatIf.Plan plan, WhatIf.Item item, DateRange window) {
        WhatIf.Plan one = new WhatIf.Plan(plan.currency, plan.start, plan.weekdays, plan.monthlyDays, plan.dates, Collections.singletonList(item),
                Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
        return WhatIf.project(one, window).totals[1];
    }

    public static long total(List<Idea> ideas) {
        long sum = 0; for (Idea i : ideas) sum = Math.addExact(sum, i.saving); return sum;
    }
}
