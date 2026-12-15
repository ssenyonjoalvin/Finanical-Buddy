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
    void export(boolean pdf){app.model.pendingExport=report();app.model.pendingExportPdf=pdf;Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType(pdf?"application/pdf":"text/csv");intent.putExtra(Intent.EXTRA_TITLE,"FinanceBuddy-"+app.currency+"-"+rangeStart()+ (pdf?".pdf":".csv"));activity.startActivityForResult(intent,701);}
    String report(){StringBuilder out=new StringBuilder("FinanceBuddy financial report\n");csv(out,"Period",rangeStart()+" to "+rangeEnd(),"Currency",app.currency);csv(out,"Type","Date","Description","Amount","Currency","Budget / goal","Category","Payment method");long income=0,expenses=0,savings=0,payments=0;for(Income i:app.data.income)if(matches(i.currency,i.date)){csv(out,"INCOME",i.date,i.source,amount(i.amountMinor,i.currency),i.currency,budgetName(i.budgetId));income=add(income,i.amountMinor);}for(LedgerTransaction t:app.data.transactions)if(matches(t.currency,t.date)){csv(out,"EXPENSE",t.date,t.description,amount(t.amountMinor,t.currency),t.currency,budgetName(t.budgetId),categoryName(t.categoryId),t.paymentMethod);expenses=add(expenses,t.amountMinor);}for(SavingsContribution c:app.data.contributions)if(matches(c.currency,c.date)){csv(out,"SAVINGS_TRANSFER",c.date,c.notes,amount(c.amountMinor,c.currency),c.currency,goalName(c.goalId));savings=add(savings,c.amountMinor);}for(DebtPayment p:app.data.payments)if(matches(p.currency,p.date)){csv(out,"DEBT_PAYMENT",p.date,p.notes,amount(p.amountMinor,p.currency),p.currency,debtName(p.debtId));payments=add(payments,p.amountMinor);}csv(out,"SUMMARY","Income",amount(income,app.currency));csv(out,"SUMMARY","Expenses",amount(expenses,app.currency));csv(out,"SUMMARY","Net savings transfers",amount(savings,app.currency));csv(out,"SUMMARY","Debt payments",amount(payments,app.currency));csv(out,"SUMMARY","Available cash",amount(subtract(subtract(subtract(income,expenses),savings),payments),app.currency));csv(out,"BUDGET VS ACTUAL (full budget period)","Planned income","Actual income","Actual expenses","Savings reserve","Debt reserve");for(Budget b:app.data.budgets)if(b.currency.equals(app.currency))csv(out,b.name,amount(b.incomeMinor,app.currency),amount(budgetIncome(b),app.currency),amount(budgetExpenses(b),app.currency),amount(b.savingsAllocationMinor,app.currency),amount(b.debtAllocationMinor,app.currency));csv(out,"SAVINGS GOALS (current balances)","Target","Saved","Target date");for(SavingsGoal g:app.data.goals)if(g.currency.equals(app.currency))csv(out,g.name,amount(g.targetMinor,app.currency),amount(g.currentMinor,app.currency),g.targetDate);csv(out,"DEBTS (current balances)","Original","Outstanding","Deadline");for(Debt d:app.data.debts)if(d.currency.equals(app.currency))csv(out,d.creditor,amount(d.originalMinor,app.currency),amount(d.outstandingMinor,app.currency),d.deadline);return out.toString();}
    void csv(StringBuilder out,String... values){com.example.financebuddy.domain.Csv.row(out,values);}
}
