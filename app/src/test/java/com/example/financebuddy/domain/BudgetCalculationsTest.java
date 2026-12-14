package com.example.financebuddy.domain;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class BudgetCalculationsTest {
    @Test public void fixedAndPercentageLimitsMatchStoredPrecision() {
        assertEquals(120, BudgetCalculations.categoryLimit(1000,"FIXED",120,0));
        assertEquals(34, BudgetCalculations.categoryLimit(101,"PERCENTAGE",0,3333));
        assertThrows(IllegalArgumentException.class, () -> BudgetCalculations.categoryLimit(100,"PERCENTAGE",0,10001));
        assertThrows(IllegalArgumentException.class, () -> BudgetCalculations.categoryLimit(100,"OTHER",5,0));
    }
    @Test public void plannedReservesAreCountedExactlyOnce() {
        BudgetCalculations.Plan plan = BudgetCalculations.summarizePlan(1000,200,100,Arrays.asList(300L,250L));
        assertEquals(550,plan.categoriesMinor);
        assertEquals(300,plan.reservesMinor);
        assertEquals(850,plan.allocatedMinor);
        assertEquals(150,plan.unallocatedMinor);
        assertFalse(plan.isOverallocated());
        plan.requireWithinIncome();
    }
    @Test public void perCategoryRoundingCanRevealOverAllocation() {
        long rounded = BudgetCalculations.categoryLimit(2,"PERCENTAGE",0,3333);
        BudgetCalculations.Plan plan = BudgetCalculations.summarizePlan(2,0,0,Arrays.asList(rounded,rounded,rounded));
        assertEquals(-1,plan.unallocatedMinor);
        assertThrows(IllegalArgumentException.class,plan::requireWithinIncome);
    }
    @Test public void actualCashUsesRecordedMovementsIncludingWithdrawals() {
        assertEquals(450,BudgetCalculations.actualAvailable(1000,300,200,50));
        assertEquals(850,BudgetCalculations.actualAvailable(1000,300,-200,50));
        assertEquals(-250,BudgetCalculations.actualAvailable(0,0,200,50));
    }
    @Test public void invalidAmountsAndOverflowAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> BudgetCalculations.summarizePlan(100,0,0,Arrays.asList(-1L)));
        assertThrows(ArithmeticException.class, () -> BudgetCalculations.summarizePlan(Long.MAX_VALUE,1,0,Arrays.asList(Long.MAX_VALUE)));
        assertThrows(ArithmeticException.class, () -> BudgetCalculations.actualAvailable(Long.MAX_VALUE,0,-1,0));
        assertThrows(IllegalArgumentException.class, () -> BudgetCalculations.actualAvailable(1,-1,0,0));
        assertEquals(0,BudgetCalculations.summarizePlan(0,0,0,Collections.emptyList()).unallocatedMinor);
    }
}
