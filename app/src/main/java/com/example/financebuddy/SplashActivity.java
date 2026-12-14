package com.example.financebuddy;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/** A brief welcome screen. The photo is bundled, so the app never needs a network connection. */
public class SplashActivity extends AppCompatActivity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable openApp = this::openApp;
    private boolean opened;

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!isTaskRoot()) { finish(); return; }
        setContentView(R.layout.activity_splash);
        View content = findViewById(R.id.splash_content);
        int padding = Math.round(28 * getResources().getDisplayMetrics().density);
        ViewCompat.setOnApplyWindowInsetsListener(content, (view, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(padding + bars.left, padding + bars.top, padding + bars.right, padding + bars.bottom);
            return insets;
        });
        findViewById(R.id.splash_continue).setOnClickListener(view -> openApp());
    }

    @Override protected void onResume() {
        super.onResume();
        if (!isFinishing()) handler.postDelayed(openApp, 2800);
    }

    @Override protected void onPause() {
        handler.removeCallbacks(openApp);
        super.onPause();
    }

    private void openApp() {
        if (opened || isFinishing() || isDestroyed()) return;
        opened = true;
        handler.removeCallbacks(openApp);
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
