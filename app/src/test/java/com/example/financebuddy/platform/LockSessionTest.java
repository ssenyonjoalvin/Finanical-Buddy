package com.example.financebuddy.platform;

import static org.junit.Assert.*;

import org.junit.Test;

public class LockSessionTest {
    private static final long GRACE = 60_000;

    @Test public void lockOffNeverAsks() {
        assertFalse(new LockSession(GRACE).needsAuthentication(false, 1_000));
    }
    @Test public void newProcessStartsLocked() {
        assertTrue(new LockSession(GRACE).needsAuthentication(true, 1_000));
    }
    @Test public void unlockedStaysUnlockedWithinTheGracePeriod() {
        LockSession s = new LockSession(GRACE);
        s.authenticated(true);
        s.backgrounded(false, 10_000);                 // e.g. choosing an export location
        assertFalse(s.needsAuthentication(true, 10_000 + GRACE));
    }
    @Test public void asksAgainAfterTheGracePeriod() {
        LockSession s = new LockSession(GRACE);
        s.authenticated(true);
        s.backgrounded(false, 10_000);
        assertTrue(s.needsAuthentication(true, 10_000 + GRACE + 1));
    }
    @Test public void rotationIsNotLeavingTheApp() {
        LockSession s = new LockSession(GRACE);
        s.authenticated(true);
        s.backgrounded(true, 10_000);
        assertFalse(s.needsAuthentication(true, 10_000 + 10 * GRACE));
    }
    @Test public void returningClearsTheTimer() {
        LockSession s = new LockSession(GRACE);
        s.authenticated(true);
        s.backgrounded(false, 10_000);
        assertFalse(s.needsAuthentication(true, 20_000));   // back quickly
        assertFalse("the earlier trip no longer counts", s.needsAuthentication(true, 10_000 + 5 * GRACE));
    }
    @Test public void failedOrCancelledUnlockStaysLocked() {
        LockSession s = new LockSession(GRACE);
        s.authenticated(false);
        assertTrue(s.needsAuthentication(true, 1_000));
    }
    @Test public void switchingTheLockStartsOver() {
        LockSession s = new LockSession(GRACE);
        s.authenticated(true);
        s.reset();
        assertTrue(s.needsAuthentication(true, 1_000));
    }
}
