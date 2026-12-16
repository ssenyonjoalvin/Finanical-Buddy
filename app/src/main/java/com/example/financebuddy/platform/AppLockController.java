package com.example.financebuddy.platform;

import android.app.Activity;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

/**
 * The app lock for one activity: hides the content and asks for the device credential when the
 * activity comes back after the grace period. Registers itself on the activity's lifecycle, so the
 * activity only forwards the credential screen's result.
 */
public final class AppLockController implements DefaultLifecycleObserver {
    private final AppCompatActivity activity;
    private final View content;
    /** The credential screen is open: do not ask again, and its own stop is not "leaving the app". */
    private boolean pending;

    /** Call after setContentView. */
    public AppLockController(AppCompatActivity activity, View content) {
        this.activity = activity; this.content = content;
        AppSecurity.applyWindowProtection(activity);
        activity.getLifecycle().addObserver(this);
    }

    @Override public void onResume(@NonNull LifecycleOwner owner) {
        if (pending) return;
        if (AppSecurity.needsAuthentication(activity)) ask();
        else content.setVisibility(View.VISIBLE);
    }
    @Override public void onStop(@NonNull LifecycleOwner owner) {
        if (!pending) AppSecurity.onBackgrounded(activity);
    }

    /** The user turned the lock on or off in More. */
    public void setEnabled(boolean enabled) {
        AppSecurity.setEnabled(activity, enabled);   // throws when the device has no PIN, password or pattern
        AppSecurity.applyWindowProtection(activity);
        if (enabled) ask();
    }

    /** Forward from onActivityResult; true when the result was the credential screen's. */
    public boolean onActivityResult(int request, int result) {
        if (request != AppSecurity.REQUEST_UNLOCK) return false;
        pending = false;
        boolean success = result == Activity.RESULT_OK;
        AppSecurity.onAuthenticated(success);
        if (success) content.setVisibility(View.VISIBLE);
        else activity.finish();
        return true;
    }

    private void ask() {
        content.setVisibility(View.INVISIBLE);
        pending = true;
        AppSecurity.authenticate(activity);
    }
}
