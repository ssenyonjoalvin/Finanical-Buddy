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
import com.example.financebuddy.R;
import com.example.financebuddy.data.ReportExporter;
import com.example.financebuddy.ui.common.MaterialForm;
import com.example.financebuddy.ui.common.Ui;

/** The More tab: toolkit links, theme, reminders, app lock, backup and the report export. */
public final class MoreScreen extends AppScreen {
    public MoreScreen(Shell app) { super(app); }

    /** UI refresh: a grouped settings list (icon · label · value or switch · ›). */
    public void more(){
        TextView title=new TextView(activity);title.setText("Settings");title.setTextSize(24);title.setTypeface(null,android.graphics.Typeface.BOLD);androidx.core.view.ViewCompat.setAccessibilityHeading(title,true);app.content.addView(title);
        LinearLayout money=group("Money");
        row(money,R.drawable.ic_k_calendar,"Bills & reminders",null,()->activity.open(R.id.nav_schedules));
        row(money,R.drawable.ic_k_tag,"Categories",null,()->activity.open(R.id.nav_categories));
        row(money,R.drawable.ic_k_import,"Import statement",null,()->activity.openImport());
        LinearLayout planning=group("Planning");
        row(planning,R.drawable.ic_k_plan,"Plan tools","Budgets · What-if",()->activity.open(R.id.nav_plan));
        LinearLayout reports=group("Reports");
        row(reports,R.drawable.ic_k_doc,"Export report","CSV · PDF",()->app.kit.sheet("Export "+com.example.financebuddy.ui.common.Dates.range(rangeStart(),rangeEnd())+" · "+app.currency,new String[]{"Export financial report · CSV","Export financial report · PDF"},new Runnable[]{()->export(false),()->export(true)}));
        LinearLayout appGroup=group("App");
        int mode=activity.getPreferences(MODE_PRIVATE).getInt("theme",AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        row(appGroup,R.drawable.ic_k_moon,"Theme",mode==AppCompatDelegate.MODE_NIGHT_NO?"Light":mode==AppCompatDelegate.MODE_NIGHT_YES?"Dark":"System",()->app.kit.sheet("Theme",new String[]{"Use system theme","Light theme","Dark theme"},new Runnable[]{()->setThemeMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM),()->setThemeMode(AppCompatDelegate.MODE_NIGHT_NO),()->setThemeMode(AppCompatDelegate.MODE_NIGHT_YES)}));
        com.google.android.material.materialswitch.MaterialSwitch reminders=switchRow(appGroup,R.drawable.ic_k_bell,"Daily financial reminder",ReminderWorker.isEnabled(activity));
        reminders.setOnCheckedChangeListener((button,enabled)->{if(enabled&&android.os.Build.VERSION.SDK_INT>=33&&activity.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)activity.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},819);ReminderWorker.setEnabled(activity,enabled);});
        com.google.android.material.materialswitch.MaterialSwitch lock=switchRow(appGroup,R.drawable.ic_k_lock,"Require device authentication",AppSecurity.isEnabled(activity));
        lock.setOnCheckedChangeListener((button,enabled)->{try{app.lock.setEnabled(enabled);}catch(IllegalArgumentException error){button.setChecked(false);toast(error.getMessage());}});
        LinearLayout data=group("Your data");
        row(data,R.drawable.ic_k_backup,"Backup & restore",null,()->app.kit.sheet("Backup & restore",new String[]{"Save local backup - JSON","Restore from backup"},new Runnable[]{
            ()->{app.backupExport=true;Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("application/json");intent.putExtra(Intent.EXTRA_TITLE,"FinanceBuddy-backup-"+LocalDate.now()+".json");activity.startActivityForResult(intent,702);},
            ()->confirm("Replace all local financial records?","Choose a FinanceBuddy JSON backup. Restoring replaces budgets, transactions, goals and debts. Save a backup of your current records first if needed.",()->{Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("application/json");activity.startActivityForResult(intent,703);})}));
        TextView foot=text(app.content,"Private · stays on this phone · works offline",12,false,muted());foot.setGravity(android.view.Gravity.CENTER);foot.setPadding(0,dp(16),0,0);
    }
    /** Kept for the render switch; everything is in more() now. */
    public void securityAndBackup(){}
    private LinearLayout group(String name){
        TextView g=text(app.content,name.toUpperCase(Locale.ROOT),12,true,muted());g.setPadding(dp(4),dp(18),0,dp(2));g.setLetterSpacing(0.05f);
        LinearLayout box=card();box.setPadding(dp(14),dp(2),dp(14),dp(2));((LinearLayout.LayoutParams)((View)box.getParent()).getLayoutParams()).topMargin=dp(6);return box;
    }
    private LinearLayout line(LinearLayout parent,int icon,String label){
        LinearLayout r=new LinearLayout(activity);r.setGravity(android.view.Gravity.CENTER_VERTICAL);r.setMinimumHeight(dp(56));
        ImageView i=app.kit.tile(new com.example.financebuddy.ui.common.Kit.Icon(icon,GREEN),36);r.addView(i,new LinearLayout.LayoutParams(dp(36),dp(36)));
        TextView t=new TextView(activity);t.setText(label);t.setTextSize(16);t.setPadding(dp(12),0,dp(8),0);r.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        parent.addView(r,new LinearLayout.LayoutParams(-1,-2));return r;
    }
    private void row(LinearLayout parent,int icon,String label,String value,Runnable action){
        LinearLayout r=line(parent,icon,label);
        if(value!=null){TextView v=new TextView(activity);v.setText(value);v.setTextSize(14);v.setTextColor(value.equals("New")?app.homeWidgets.color(R.color.fb_on_tint):muted());if(value.equals("New"))v.setTypeface(null,android.graphics.Typeface.BOLD);r.addView(v);}
        ImageView chev=new ImageView(activity);chev.setImageResource(R.drawable.ic_k_chevron);chev.setImageTintList(android.content.res.ColorStateList.valueOf(muted()));chev.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        r.addView(chev,new LinearLayout.LayoutParams(dp(20),dp(20)));
        r.setClickable(true);r.setFocusable(true);r.setContentDescription(label+(value==null?"":", "+value));
        android.util.TypedValue ripple=new android.util.TypedValue();activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackground,ripple,true);r.setForeground(androidx.core.content.ContextCompat.getDrawable(activity,ripple.resourceId));
        r.setOnClickListener(v->action.run());
    }
    private com.google.android.material.materialswitch.MaterialSwitch switchRow(LinearLayout parent,int icon,String label){return switchRow(parent,icon,label,false);}
    private com.google.android.material.materialswitch.MaterialSwitch switchRow(LinearLayout parent,int icon,String label,boolean on){
        LinearLayout r=line(parent,icon,label);
        com.google.android.material.materialswitch.MaterialSwitch sw=new com.google.android.material.materialswitch.MaterialSwitch(activity);sw.setChecked(on);sw.setContentDescription(label);sw.setMinHeight(dp(48));sw.setMinWidth(dp(48));r.addView(sw);
        r.setOnClickListener(v->sw.toggle());
        return sw;
    }
    void setThemeMode(int mode){activity.getPreferences(MODE_PRIVATE).edit().putInt("theme",mode).apply();AppCompatDelegate.setDefaultNightMode(mode);}
    void export(boolean pdf){ReportExporter.Request request=new ReportExporter.Request(app.currency,rangeStart(),rangeEnd(),pdf);app.model.pendingReport=request;app.model.pendingText=null;Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType(request.mimeType());intent.putExtra(Intent.EXTRA_TITLE,request.fileName());activity.startActivityForResult(intent,701);}
}
