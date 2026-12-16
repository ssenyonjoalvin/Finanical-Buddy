package com.example.financebuddy.platform;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.SystemClock;
import android.view.WindowManager;

/**
 * Uses the OS credential screen; the app never stores a PIN.
 *
 * Unlock state is kept per process, not per Activity, so rotation and short trips to the
 * document picker do not ask again. A new process (after the OS kills the app) always starts locked.
 */
public final class AppSecurity {
    /** Time the app may spend in the background (e.g. choosing an export location) before locking again. */
    public static final long GRACE_PERIOD_MS = 60_000;
    /** Request code of the OS credential screen. */
    public static final int REQUEST_UNLOCK = 818;
    private static final LockSession SESSION = new LockSession(GRACE_PERIOD_MS);

    private AppSecurity() { }
    public static boolean isEnabled(Context context) { return context.getSharedPreferences("preferences",0).getBoolean("app_lock",false); }
    public static void setEnabled(Context context, boolean enabled) {
        KeyguardManager manager = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
        if (enabled && !manager.isDeviceSecure()) throw new IllegalArgumentException("Set a device PIN, password or pattern in Android settings first.");
        context.getSharedPreferences("preferences",0).edit().putBoolean("app_lock",enabled).apply();
        SESSION.reset();
    }

    /** Keeps financial screens out of the Recents thumbnail and screenshots while the lock is enabled. */
    public static void applyWindowProtection(Activity activity) {
        boolean secure = isEnabled(activity);
        if (secure) activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if (Build.VERSION.SDK_INT >= 33) activity.setRecentsScreenshotEnabled(!secure);
    }

    /** True when the user must authenticate before content is shown. */
    public static boolean needsAuthentication(Context context) {
        return SESSION.needsAuthentication(isEnabled(context), SystemClock.elapsedRealtime());
    }

    /** Call from onStop. Configuration changes (rotation) are not treated as leaving the app. */
    public static void onBackgrounded(Activity activity) {
        SESSION.backgrounded(activity.isChangingConfigurations(), SystemClock.elapsedRealtime());
    }

    public static void onAuthenticated(boolean success) {
        SESSION.authenticated(success);
    }

    public static void authenticate(Activity activity) {
        KeyguardManager manager = (KeyguardManager) activity.getSystemService(Context.KEYGUARD_SERVICE);
        Intent intent = manager.createConfirmDeviceCredentialIntent("Unlock FinanceBuddy","Confirm your device credential to view financial records");
        if (intent == null) { activity.finish(); return; }
        activity.startActivityForResult(intent, REQUEST_UNLOCK);
    }
}
