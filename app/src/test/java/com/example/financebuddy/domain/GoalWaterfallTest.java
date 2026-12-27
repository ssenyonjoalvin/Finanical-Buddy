package com.example.financebuddy.domain;

import com.example.financebuddy.domain.GoalWaterfall.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class GoalWaterfallTest {
    private static final long LAND = 1, LAPTOP = 2, BIKE = 3, CASH = 10, BANK = 11;
    private static Goal goal(long id, long target, long saved) { return new Goal(id, "UGX", target, saved, true); }
    private static Split save(long goal, long amount, Goal... goals) { return GoalWaterfall.split(Collections.singletonList(new Request(goal, CASH, amount)), Arrays.asList(goals)); }
    private static String show(Split s) {
        StringBuilder b = new StringBuilder();
        for (Part p : s.parts) b.append(p.goalId).append('=').append(p.amount).append(p.extraFrom == null ? "" : " from " + p.extraFrom).append("; ");
        return b.append("left ").append(s.left).toString();
    }

    @Test public void fitsInTheChosenGoal() {
        Split s = save(LAND, 100, goal(LAND, 500, 400), goal(LAPTOP, 500, 0));
        assertEquals("1=100; left 0", show(s)); assertFalse(s.spills());
    }
    @Test public void extraRunsDownTheOrderUntilNothingIsLeft() {
        assertEquals("1=100; 2=300 from 1; 3=600 from 1; left 0", show(save(LAND, 1000, goal(LAND, 500, 400), goal(LAPTOP, 300, 0), goal(BIKE, 900, 0))));
    }
    @Test public void extraGoesToTheHighestPriorityEvenAboveTheChosenGoal() {
        assertEquals("3=100; 1=50 from 3; left 0", show(save(BIKE, 150, goal(LAND, 500, 0), goal(LAPTOP, 500, 0), goal(BIKE, 100, 0))));
    }
    @Test public void skipsClosedFullAndForeignGoals() {
        Split s = save(LAND, 100, goal(LAND, 500, 900), new Goal(LAPTOP, "UGX", 500, 0, false), new Goal(4, "USD", 500, 0, true), goal(5, 100, 100), goal(BIKE, 500, 0));
        assertEquals("3=100 from 1; left 0", show(s));   // Land is over its target already: it takes nothing
    }
    @Test public void aPausedGoalTheUserChoseIsStillFilled() { assertEquals("2=50; left 0", show(save(LAPTOP, 50, new Goal(LAPTOP, "UGX", 500, 0, false)))); }
    @Test public void whatNoGoalNeedsIsLeftOver() {
        Split s = save(LAND, 1000, goal(LAND, 500, 400), goal(LAPTOP, 300, 0));
        assertEquals("1=100; 2=300 from 1; left 600", show(s)); assertTrue(s.spills());
    }
    @Test public void chosenGoalsAreFilledBeforeAnyExtra() {
        Split s = GoalWaterfall.split(Arrays.asList(new Request(LAND, CASH, 300), new Request(LAPTOP, BANK, 100)), Arrays.asList(goal(LAND, 100, 0), goal(LAPTOP, 150, 0), goal(BIKE, 900, 0)));
        assertEquals("1=100; 2=100; 2=50 from 1; 3=150 from 1; left 0", show(s));
        assertEquals(BANK, s.parts.get(1).wallet); assertEquals(CASH, s.parts.get(2).wallet);   // extra stays in the wallet it is in
    }
}
