package com.example.financebuddy.platform;

/**
 * When the app lock asks again. Plain Java with the clock passed in, so the rules can be unit-tested.
 * One instance per process (held by AppSecurity): a new process always starts locked.
 */
public final class LockSession {
    private final long graceMs;
    private boolean unlocked;
    private long backgroundedAt;

    public LockSession(long graceMs) { this.graceMs = graceMs; }

    /** True when the user must authenticate before content is shown. Clears the background timer. */
    public boolean needsAuthentication(boolean enabled, long now) {
        if (!enabled) return false;
        if (unlocked && backgroundedAt > 0 && now - backgroundedAt > graceMs) unlocked = false;
        backgroundedAt = 0;
        return !unlocked;
    }
    /** The app left the screen. Rotation (a configuration change) is not leaving. */
    public void backgrounded(boolean changingConfigurations, long now) {
        if (!changingConfigurations && unlocked) backgroundedAt = now;
    }
    public void authenticated(boolean success) { unlocked = success; backgroundedAt = 0; }
    /** The lock was switched on or off: start over. */
    public void reset() { unlocked = false; backgroundedAt = 0; }
}
