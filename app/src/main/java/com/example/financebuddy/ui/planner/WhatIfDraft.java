package com.example.financebuddy.ui.planner;

import com.example.financebuddy.domain.WhatIf;
import java.util.*;

/**
 * S4's unsaved what-if, plain Java. Live editors (an item's realistic amount, removing an item, days per month)
 * keep one entry each and can be undone by typing the base value again; other changes ("+ Add a change")
 * form a list. {@link #deltas()} is what the engine applies and what Save / Apply store.
 */
public final class WhatIfDraft {
    private final WhatIf.Plan base;
    public final List<WhatIf.Delta> listed = new ArrayList<>();
    private final Map<String, Long> realistic = new LinkedHashMap<>();
    private final Set<String> removed = new LinkedHashSet<>();
    private Integer monthlyDays;

    public WhatIfDraft(WhatIf.Plan base) { this.base = base; }

    private WhatIf.Item item(String key) {
        for (WhatIf.Item i : base.items) if (i.key.equals(key)) return i;
        throw new IllegalArgumentException("Expense item no longer exists");
    }

    /** null or the base amount = no change. */
    public void setRealistic(String key, Long amount) {
        if (amount == null || amount == item(key).realistic) realistic.remove(key); else realistic.put(key, amount);
    }
    public Long realistic(String key) { return realistic.get(key); }

    public void setRemoved(String key, boolean remove) { if (remove) removed.add(key); else removed.remove(key); }
    public boolean removed(String key) { return removed.contains(key); }

    /** null or the base value = no change; 0 means every chosen day. */
    public void setMonthlyDays(Integer days) {
        if (days != null && days < 0) throw new IllegalArgumentException("Days per month must not be negative");
        monthlyDays = days == null || days == base.monthlyDays ? null : days;
    }
    public Integer monthlyDays() { return monthlyDays; }

    public boolean isEmpty() { return listed.isEmpty() && realistic.isEmpty() && removed.isEmpty() && monthlyDays == null; }

    /** Live edits first (amounts, days, removals), then the listed changes in the order added. */
    public List<WhatIf.Delta> deltas() {
        List<WhatIf.Delta> out = new ArrayList<>();
        for (Map.Entry<String, Long> e : realistic.entrySet())
            if (!removed.contains(e.getKey())) out.add(WhatIf.Delta.setItemAmount(e.getKey(), "REALISTIC", e.getValue()));
        if (monthlyDays != null) out.add(WhatIf.Delta.changePlanDays(base.weekdays, monthlyDays));
        for (String key : removed) out.add(WhatIf.Delta.removeItem(key));
        out.addAll(listed);
        return out;
    }
}
