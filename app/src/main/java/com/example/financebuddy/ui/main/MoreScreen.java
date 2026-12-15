package com.example.financebuddy.ui.main;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.lifecycle.ViewModelProvider;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.databinding.ActivityMainBinding;
import com.example.financebuddy.ui.FinanceViewModel;
import com.example.financebuddy.ui.ScenarioViewModel;
import com.example.financebuddy.ui.ScenarioScreen;
import com.example.financebuddy.domain.AmortisationEngine;
import com.example.financebuddy.domain.FinanceMath;
import com.example.financebuddy.domain.BudgetCalculations;
import com.example.financebuddy.domain.FinancialAnalytics;
import com.example.financebuddy.platform.AppSecurity;
import com.example.financebuddy.platform.ReminderWorker;
import com.example.financebuddy.platform.ScheduledFinanceWorker;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputLayout;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.data.ReportExporter;
import com.example.financebuddy.ui.common.MaterialForm;
import com.example.financebuddy.ui.common.Ui;

/** The More tab: toolkit links, theme, reminders, app lock, backup and the report export. */
public final class MoreScreen extends AppScreen {
    public MoreScreen(Shell app) { super(app); }

    public void more(){heading("Your financial toolkit","Private by default. Available offline.");LinearLayout box=card();text(box,"Manage your obligations",19,true,0);button(box,"Debts & repayment strategies",()->{app.screen=5;activity.render();});button(box,"Wallets & transfers",()->{app.screen=8;activity.render();});section("Reports & exports");LinearLayout reports=card();text(reports,"Choose a period and currency in Overview or Activity, then export the matching records.",14,false,muted());text(reports,rangeStart()+" — "+rangeEnd()+" · "+app.currency,13,true,0);button(reports,"Export financial report · CSV",()->export(false));button(reports,"Export financial report · PDF",()->export(true));section("Appearance");LinearLayout settings=card();button(settings,"Use system theme",()->setThemeMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM));button(settings,"Light theme",()->setThemeMode(AppCompatDelegate.MODE_NIGHT_NO));button(settings,"Dark theme",()->setThemeMode(AppCompatDelegate.MODE_NIGHT_YES));section("Privacy");LinearLayout privacy=card();text(privacy,"Your records stay in this app's private local database. Exports go only to a location you choose. No account or internet connection is required.",14,false,muted());text(privacy,"Protect your device with a screen lock. Keep exported financial files in a trusted location.",14,false,muted());}
    void setThemeMode(int mode){activity.getPreferences(MODE_PRIVATE).edit().putInt("theme",mode).apply();AppCompatDelegate.setDefaultNightMode(mode);}
    public void securityAndBackup(){
        section("Recurring activity");LinearLayout recurring=card();text(recurring,"Schedule regular income and expenses, and create reminders for bills, budget reviews and savings.",14,false,muted());button(recurring,"Manage schedules & reminders",()->{app.screen=6;activity.render();});
        section("Reminders & security");
        LinearLayout options=card();
        Switch reminders=new Switch(activity);reminders.setText("Daily financial reminder");reminders.setChecked(ReminderWorker.isEnabled(activity));reminders.setMinHeight(dp(48));options.addView(reminders);
        reminders.setOnCheckedChangeListener((button,enabled)->{if(enabled&&android.os.Build.VERSION.SDK_INT>=33&&activity.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)activity.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},819);ReminderWorker.setEnabled(activity,enabled);});
        Switch lock=new Switch(activity);lock.setText("Require device authentication");lock.setChecked(AppSecurity.isEnabled(activity));lock.setMinHeight(dp(48));options.addView(lock);lock.setOnCheckedChangeListener((button,enabled)->{try{AppSecurity.setEnabled(activity,enabled);AppSecurity.applyWindowProtection(activity);if(enabled){app.authenticationPending=true;AppSecurity.authenticate(activity);}}catch(IllegalArgumentException error){button.setChecked(false);toast(error.getMessage());}});
        section("Backup & restore");LinearLayout backup=card();text(backup,"Backups contain all your financial records. Store them privately. Restoring replaces the records currently on this device.",14,false,muted());
        button(backup,"Save local backup - JSON",()->{app.backupExport=true;Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("application/json");intent.putExtra(Intent.EXTRA_TITLE,"FinanceBuddy-backup-"+LocalDate.now()+".json");activity.startActivityForResult(intent,702);});
        button(backup,"Restore from backup",()->confirm("Replace all local financial records?","Choose a FinanceBuddy JSON backup. Restoring replaces budgets, transactions, goals and debts. Export a backup of your current records first if needed.",()->{Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("application/json");activity.startActivityForResult(intent,703);}));
    }
    void export(boolean pdf){ReportExporter.Request request=new ReportExporter.Request(app.currency,rangeStart(),rangeEnd(),pdf);app.model.pendingReport=request;app.model.pendingText=null;Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType(request.mimeType());intent.putExtra(Intent.EXTRA_TITLE,request.fileName());activity.startActivityForResult(intent,701);}
}
