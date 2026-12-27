package com.example.financebuddy.ui.main;

import static org.junit.Assert.*;

import org.junit.Test;

public class ShellTest {
    @Test public void floatingAddIsHiddenWhereItWouldRepeatOrCoverAButton() {
        for (int screen : new int[]{1, 3, 5, 6, 8, 20}) assertFalse("screen " + screen, Shell.showsAddButton(screen));   // Budgets, Goals, Debts, Bills, Wallets, Categories
        for (int screen : new int[]{11, 14, 16, 19}) assertFalse("screen " + screen, Shell.showsAddButton(screen));   // new plan, proposal, payoff plan, Allocate
        for (int screen : new int[]{0, 2, 7, 9, 10, 18, 21}) assertTrue("screen " + screen, Shell.showsAddButton(screen));   // Home, Activity, What-if, Routine, planner, Money, spending log
    }
}
