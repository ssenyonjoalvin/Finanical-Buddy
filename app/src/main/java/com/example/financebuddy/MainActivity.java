package com.example.financebuddy;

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
import com.example.financebuddy.ui.main.Shell;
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

/** Offline-first screens backed by observable Room data; no financial network access. */
public class MainActivity extends AppCompatActivity {
    private final Shell app = new Shell(this);

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        AppCompatDelegate.setDefaultNightMode(getPreferences(MODE_PRIVATE).getInt("theme",AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM));
        if((getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES){app.GREEN=0xff74ddb0;app.RED=0xffffb4ab;app.ORANGE=0xffffc17d;}
        app.createScreens();
        app.binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(app.binding.getRoot());
        AppSecurity.applyWindowProtection(this);
        app.currency = getPreferences(MODE_PRIVATE).getString("currency", "UGX");
        if(saved!=null){app.screen=saved.getInt("screen",0);app.currency=saved.getString("currency",app.currency);app.period=saved.getString("period","This month");app.query=saved.getString("query","");app.customStart=LocalDate.parse(saved.getString("customStart",app.customStart.toString()));app.customEnd=LocalDate.parse(saved.getString("customEnd",app.customEnd.toString()));}
        String[] labels = {"Overview", "Budgets", "Activity", "Goals", "More"};
        int[] icons = {android.R.drawable.ic_menu_view, android.R.drawable.ic_menu_agenda,
                android.R.drawable.ic_menu_sort_by_size, android.R.drawable.ic_menu_compass, android.R.drawable.ic_menu_manage};
        for (int i=0;i<labels.length;i++) app.binding.navigation.getMenu().add(0, i+1, i, labels[i]).setIcon(icons[i]);
        app.binding.navigation.setLabelVisibilityMode(1);
        app.binding.navigation.setSelectedItemId(Math.min(5,app.screen+1));
        app.binding.navigation.setOnItemSelectedListener(item -> { app.screen = item.getItemId()-1; app.query=""; render(); return true; });
        app.binding.addButton.setOnClickListener(v -> { if(app.screen==7&&app.scenarioScreen!=null)app.scenarioScreen.createPlan();else app.activityScreen.quickAdd(); });
        app.model = new ViewModelProvider(this).get(FinanceViewModel.class);
        app.scenarioModel = new ViewModelProvider(this).get(ScenarioViewModel.class);
        app.scenarioScreen = new ScenarioScreen(this, app.binding.content, app.scenarioModel, app.currency);
        app.scenarioModel.changes.observe(this, ignored -> { if (app.screen == 7) app.scenarioScreen.refresh(); });
        app.scenarioModel.message.observe(this, message -> { if (message != null) { app.common.toast(message); app.scenarioModel.message.setValue(null); } });
        app.model.state.observe(this, state -> { app.data = state; render(); });
        ScheduledFinanceWorker.ensureScheduled(this);
        ScheduledFinanceWorker.runNow(this);
    }
    @Override protected void onResume(){super.onResume();if(app.authenticationPending)return;if(AppSecurity.needsAuthentication(this)){app.binding.getRoot().setVisibility(View.INVISIBLE);app.authenticationPending=true;AppSecurity.authenticate(this);}else app.binding.getRoot().setVisibility(View.VISIBLE);}
    @Override protected void onStop(){super.onStop();if(!app.authenticationPending)AppSecurity.onBackgrounded(this);}
    @Override protected void onSaveInstanceState(Bundle saved){super.onSaveInstanceState(saved);saved.putInt("screen",app.screen);saved.putString("currency",app.currency);saved.putString("period",app.period);saved.putString("query",app.query);saved.putString("customStart",app.customStart.toString());saved.putString("customEnd",app.customEnd.toString());}

    public void render() {
        app.binding.content.removeAllViews();
        try{switch (app.screen) { case 1: app.budgetsScreen.budgets(); break; case 2: app.activityScreen.transactions(); break; case 3: app.goalsScreen.goals(); break;
            case 4: app.moreScreen.more(); app.common.button(app.binding.content,"Scenario Planner",()->{app.screen=7;render();}); app.moreScreen.securityAndBackup(); break; case 5: app.debtsScreen.debts(); break; case 6: app.schedulesScreen.schedules(); break; case 7: if(app.scenarioScreen!=null)app.scenarioScreen.render(); break; case 8: app.walletsScreen.wallets(); break; default: app.overviewScreen.dashboard(); }
        }catch(ArithmeticException e){app.common.text(app.binding.content,"These amounts exceed the supported calculation range. Review your records in Activity and correct the affected amounts.",16,true,app.RED);}
    }
    /** Read-only access for the Scenario Planner's cash-flow check (wallet balances, debts, goals). */
    public FinanceViewModel.State financeData(){return app.data;}
    /** Saves text through Android's document picker (used by the Scenario Planner's comparison export). */
    public void exportCsv(String fileName,String contents){app.model.pendingExport=contents;app.model.pendingExportPdf=false;Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("text/csv");intent.putExtra(Intent.EXTRA_TITLE,fileName);startActivityForResult(intent,701);}
    @Override protected void onActivityResult(int request,int result,Intent intent){
        super.onActivityResult(request,result,intent);
        if(request==818){app.authenticationPending=false;AppSecurity.onAuthenticated(result==Activity.RESULT_OK);if(result==Activity.RESULT_OK)app.binding.getRoot().setVisibility(View.VISIBLE);else finish();return;}
        if(result!=Activity.RESULT_OK||intent==null||intent.getData()==null)return;
        android.net.Uri uri=intent.getData();
        if(request==703){app.model.repository.execute(()->{try(java.io.InputStream input=getContentResolver().openInputStream(uri)){if(input==null)throw new IllegalStateException("Unable to open backup");java.io.ByteArrayOutputStream buffer=new java.io.ByteArrayOutputStream();byte[] bytes=new byte[8192];int count;while((count=input.read(bytes))!=-1){if(buffer.size()+count>20*1024*1024)throw new IllegalArgumentException("Backup is too large (maximum 20 MB)");buffer.write(bytes,0,count);}app.model.repository.restoreBackup(new String(buffer.toByteArray(),StandardCharsets.UTF_8));int mismatches=app.model.repository.countBalanceMismatches();runOnUiThread(()->app.common.toast(mismatches==0?"Backup restored":"Backup restored. "+mismatches+" goal or debt balance(s) do not match their payment history; review Goals and Debts."));}catch(Exception e){runOnUiThread(()->app.common.toast("Restore failed: "+e.getMessage()));}});return;}
        if(request!=701&&request!=702)return;
        String contents=app.model.pendingExport;boolean pdf=app.model.pendingExportPdf;app.model.pendingExport=null;if(request==701&&contents==null){app.common.toast("Export was interrupted. Please export again.");return;}
        app.model.repository.execute(()->{try(OutputStream stream=getContentResolver().openOutputStream(uri)){if(stream==null)throw new IllegalStateException("Unable to open export location");if(request==702)stream.write(app.model.repository.exportBackup().getBytes(StandardCharsets.UTF_8));else if(pdf)writePdf(stream,contents);else stream.write(contents.getBytes(StandardCharsets.UTF_8));runOnUiThread(()->app.common.toast(request==702?"Backup saved":"Report exported"));}catch(Exception e){runOnUiThread(()->app.common.toast("Export failed: "+e.getMessage()));}});
    }
    void writePdf(OutputStream stream,String contents)throws Exception{PdfDocument document=new PdfDocument();Paint paint=new Paint();paint.setTextSize(10);int page=1,y=45;PdfDocument.Page current=document.startPage(new PdfDocument.PageInfo.Builder(595,842,page).create());for(String line:contents.split("\n")){while(!line.isEmpty()){int end=Math.min(92,line.length());String part=line.substring(0,end).replace("\",\"","  |  ").replace("\"","");line=line.substring(end);if(y>800){document.finishPage(current);current=document.startPage(new PdfDocument.PageInfo.Builder(595,842,++page).create());y=45;}current.getCanvas().drawText(part,32,y,paint);y+=16;}}document.finishPage(current);document.writeTo(stream);document.close();}

}
