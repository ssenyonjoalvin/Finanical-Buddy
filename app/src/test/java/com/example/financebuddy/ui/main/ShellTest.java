package com.example.financebuddy.ui.main;

import static org.junit.Assert.*;

import org.junit.Test;

public class ShellTest {
    @Test public void floatingAddIsHiddenWhereItWouldRepeatOrCoverAButton() {
        for (int screen : new int[]{3, 5, 6, 7, 10, 20}) assertFalse("screen " + screen, Shell.showsAddButton(screen));   // Goals, Debts, Bills, Plans, the plan page, Categories
        for (int screen : new int[]{11, 16, 19}) assertFalse("screen " + screen, Shell.showsAddButton(screen));   // new plan, payoff plan, Allocate
        for (int screen : new int[]{0, 2, 9, 18, 21}) assertTrue("screen " + screen, Shell.showsAddButton(screen));   // Home, Activity, Routine, Money, spending log
    }
}
