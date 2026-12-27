package com.example.financebuddy.domain;

import java.util.*;

/**
 * Money saved for a goal beyond its target runs on to the next open goal in the user's order, like water filling one
 * bucket and spilling into the next. What no goal needs is left over, and is never reserved.
 */
public final class GoalWaterfall {
    private GoalWaterfall() {}

    public static final class Goal {
        final long id, room; final String currency; final boolean open;
        /** @param open whether extra money from other goals may go here (not paused or completed) */
        public Goal(long id, String currency, long targetMinor, long savedMinor, boolean open) {
            this.id = id; this.currency = currency; this.room = Math.max(0, targetMinor - savedMinor); this.open = open;
        }
    }
    /** An amount the user chose for a goal, from one wallet. */
    public static final class Request {
        /** The money is in {@code from} and will be kept in {@code wallet}; the same wallet when it does not move. */
        public final long goalId, from, wallet, amount;
        public Request(long goalId, long wallet, long amount) { this(goalId, wallet, wallet, amount); }
        public Request(long goalId, long from, long wallet, long amount) { this.goalId = goalId; this.from = from; this.wallet = wallet; this.amount = amount; }
    }
    public static final class Part {
        public final long goalId, from, wallet, amount;
        /** The goal this was extra from; null when the user chose this goal. */
        public final Long extraFrom;
        Part(long goalId, long from, long wallet, long amount, Long extraFrom) { this.goalId = goalId; this.from = from; this.wallet = wallet; this.amount = amount; this.extraFrom = extraFrom; }
    }
    public static final class Split {
        public final List<Part> parts = new ArrayList<>();
        /** What no goal needs. */
        public long left;
        /** What the goals take together. */
        public long total() { long sum = 0; for (Part p : parts) sum = Math.addExact(sum, p.amount); return sum; }
        public boolean spills() { for (Part p : parts) if (p.extraFrom != null) return true; return left > 0; }
    }

    /**
     * Every chosen goal is filled first, up to its target; only then do the extras run down {@code goals}, so an extra
     * never takes the room of a goal the user also chose.
     * @param goals all goals, in the user's order
     */
    public static Split split(List<Request> requests, List<Goal> goals) {
        Map<Long, Goal> byId = new HashMap<>(); Map<Long, Long> room = new HashMap<>();
        for (Goal g : goals) { byId.put(g.id, g); room.put(g.id, g.room); }
        Split result = new Split();
        long[] extra = new long[requests.size()];
        for (int i = 0; i < extra.length; i++) {
            Request r = requests.get(i);
            if (!byId.containsKey(r.goalId)) throw new IllegalArgumentException("Goal no longer exists");
            extra[i] = r.amount - pour(r, r.goalId, r.amount, null, room, result);
        }
        for (int i = 0; i < extra.length; i++) {
            Request r = requests.get(i);
            for (Goal g : goals)
                if (g.open && g.id != r.goalId && g.currency.equals(byId.get(r.goalId).currency)) extra[i] -= pour(r, g.id, extra[i], r.goalId, room, result);
            result.left = Math.addExact(result.left, extra[i]);
        }
        return result;
    }
    /** Puts as much as fits into one goal; returns how much that was. */
    private static long pour(Request r, long goalId, long amount, Long extraFrom, Map<Long, Long> room, Split into) {
        long fits = Math.min(amount, room.get(goalId));
        if (fits <= 0) return 0;
        room.put(goalId, room.get(goalId) - fits);
        into.parts.add(new Part(goalId, r.from, r.wallet, fits, extraFrom));
        return fits;
    }
}
