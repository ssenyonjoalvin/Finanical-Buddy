package com.example.financebuddy;

import android.os.Bundle;
import androidx.test.runner.AndroidJUnitRunner;
import com.example.financebuddy.ui.A11yChecks;

/** Phase 4.6: every UI test runs Espresso's accessibility checks on each action. */
public class FinanceTestRunner extends AndroidJUnitRunner {
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        A11yChecks.enable();
        System.setProperty("financebuddy.reduceMotion", "true");   // UI refresh: no count-ups or fades mid-assertion
    }
}
