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
import androidx.annotation.NonNull;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.NavigationUI;
import com.example.financebuddy.data.ReportExporter;
import com.example.financebuddy.platform.PdfReport;
import com.example.financebuddy.domain.AmortisationEngine;
import com.example.financebuddy.domain.FinanceMath;
import com.example.financebuddy.domain.BudgetCalculations;
import com.example.financebuddy.domain.FinancialAnalytics;
import com.example.financebuddy.platform.AppLockController;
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
        androidx.fragment.app.Fragment picker = getSupportFragmentManager().findFragmentByTag(com.example.financebuddy.ui.common.Fields.DATE_PICKER);
        if (picker != null) getSupportFragmentManager().beginTransaction().remove(picker).commitNow();   // rotated while choosing: its field is gone
        // The view models outlive rotation: take their current data now, so a re-created form dialog
        // (FormDialog) finds its record before the first LiveData delivery.
        app.model = new ViewModelProvider(this).get(FinanceViewModel.class);
        app.scenarioModel = new ViewModelProvider(this).get(ScenarioViewModel.class);
        if (app.model.state.getValue() != null) app.data = app.model.state.getValue();
        app.currency = getPreferences(MODE_PRIVATE).getString("currency", "UGX");
        if(saved!=null){app.currency=saved.getString("currency",app.currency);app.period=saved.getString("period","This month");app.query=saved.getString("query","");app.customStart=LocalDate.parse(saved.getString("customStart",app.customStart.toString()));app.customEnd=LocalDate.parse(saved.getString("customEnd",app.customEnd.toString()));app.planSegment=saved.getInt("planSegment",0);app.homeChart=saved.getInt("homeChart",1);app.homeDetails=saved.getBoolean("homeDetails");app.goalsReorder=saved.getBoolean("goalsReorder");app.goalsSegment=saved.getInt("goalsSegment",0);app.scenarioId=saved.getLong("scenarioId",0);app.payoffStrategy=saved.getInt("payoffStrategy",0);app.payoffExtra=saved.getString("payoffExtra","");}
        app.scenarioScreen = new ScenarioScreen(this, null, app.scenarioModel, app.currency);   // its column is set when the planner is shown
        if (saved != null && saved.getString("spendingLog") != null) app.spendingLogScreen.restore(saved.getString("spendingLog"));
        if (saved != null) app.scenarioScreen.pageWindow = saved.getInt("scenarioWindow", 2);
        app.newScenario = new com.example.financebuddy.ui.planner.NewScenarioScreen(this, app.scenarioModel, () -> app.data.transactions, () -> app.common.currencies(), app.currency,
                id -> { app.nav.popBackStack(); openScenario(id); });
        if (saved != null && saved.getString("scenarioDraft") != null) app.newScenario.draft = com.example.financebuddy.ui.planner.NewScenarioScreen.Draft.fromJson(saved.getString("scenarioDraft"), app.currency);
        app.binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(app.binding.getRoot());
        app.lock = new AppLockController(this, app.binding.getRoot());
        // Navigation: one destination per screen; the bottom bar follows the current destination.
        app.nav = ((NavHostFragment) getSupportFragmentManager().findFragmentById(R.id.nav_host)).getNavController();
        NavigationUI.setupWithNavController(app.binding.navigation, app.nav);
        // A tab can come back on a sub-page (Debts › Payoff plan). NavigationUI's own listener then leaves the old tab lit; always light the tapped one.
        app.binding.navigation.setOnItemSelectedListener(item -> { NavigationUI.onNavDestinationSelected(item, app.nav); return true; });
        // Tapping the current tab again (e.g. More while on Debts) goes back to that tab's own screen.
        app.binding.navigation.setOnItemReselectedListener(item -> app.nav.popBackStack(item.getItemId(), false));
        app.nav.addOnDestinationChangedListener(new NavController.OnDestinationChangedListener() {
            private int last;   // 0: the first call, which only restores the current destination
            @Override public void onDestinationChanged(@NonNull NavController controller, @NonNull NavDestination destination, Bundle arguments) {
                if (last != 0 && last != destination.getId()) app.query = "";   // the Activity search is per visit
                last = destination.getId();
            }
        });
        app.binding.addButton.setOnClickListener(v -> { if(app.screen==7&&app.scenarioScreen!=null)app.scenarioScreen.createPlan();else if(app.screen==10)app.scenarioScreen.addItem();else if(Shell.addsExpense(app.screen))com.example.financebuddy.ui.main.QuickExpenseSheet.open(this);else app.activityScreen.quickAdd(); });
        app.scenarioModel.changes.observe(this, ignored -> { if (app.content == null) return; if (app.screen == 0 || app.screen == 9 || app.screen == 21) scheduleRender(); else if (app.screen == 7) app.scenarioScreen.refresh(); else if (app.screen == 10 || app.screen >= 12) render(); });
        app.scenarioModel.message.observe(this, message -> { if (message != null) { app.common.toast(message); app.scenarioModel.message.setValue(null); } });
        app.model.state.observe(this, state -> { app.data = state; scheduleRender(); });
        ScheduledFinanceWorker.ensureScheduled(this);
        ScheduledFinanceWorker.runNow(this);
    }
    @Override protected void onSaveInstanceState(Bundle saved){super.onSaveInstanceState(saved);saved.putString("spendingLog",app.spendingLogScreen.save());saved.putString("currency",app.currency);saved.putString("period",app.period);saved.putString("query",app.query);saved.putString("customStart",app.customStart.toString());saved.putString("customEnd",app.customEnd.toString());saved.putInt("planSegment",app.planSegment);saved.putInt("homeChart",app.homeChart);saved.putBoolean("homeDetails",app.homeDetails);saved.putBoolean("goalsReorder",app.goalsReorder);saved.putInt("goalsSegment",app.goalsSegment);saved.putLong("scenarioId",app.scenarioId);saved.putInt("payoffStrategy",app.payoffStrategy);saved.putString("payoffExtra",app.payoffExtra);saved.putInt("scenarioWindow",app.scenarioScreen.pageWindow);saved.putString("scenarioDraft",app.newScenario.draft.toJson());}

    /** The state shared with the screens and FormDialog. */
    public Shell shell() { return app; }
    /** Switches the bottom bar to a top-level tab, as if the user tapped it. */
    public void selectTab(int destination) { app.binding.navigation.setSelectedItemId(destination); }
    /** S3: one scenario on its own screen. */
    public void openScenario(long id) { app.scenarioId = id; open(R.id.nav_scenario); }
    /** S5: compare plans side by side. */
    public void openCompare() { open(R.id.nav_compare); }
    /** S6: saved versions of one plan. */
    public void openHistory(long id) { app.scenarioId = id; open(R.id.nav_history); }
    /** S7: propose a budget from a plan. */
    public void openProposal(long id) { app.scenarioId = id; open(R.id.nav_propose); }
    /** After S7 creates a budget: back to the plan's page, saying where the budget is. */
    public void budgetCreated(String plan) { app.nav.popBackStack(); app.common.toast("Budget created from " + plan + ". Find it under Plan › Budgets."); }
    /** 4.5: the debt payoff plan, month by month. */
    public void openPayoff() { open(R.id.nav_payoff); }
    /** Phase 5: the statement import page. */
    public void openImport() { open(R.id.nav_import); }
    /** A statement file's text was read (the file picker, or a test): show its columns and lines. */
    public void loadStatement(String name, String text) { app.statementImport.loaded(name, text); }
    /** S2: a new, empty scenario form. */
    public void newScenario() { app.newScenario.reset(app.currency); open(R.id.nav_scenario_new); }
    /** Opens a screen; Back returns to the one before. */
    public void open(int destination) { app.nav.navigate(destination); }
    /** Called by a ScreenFragment as it becomes visible. */
    public void show(int screen, LinearLayout content) { app.screen = screen; app.content = content; render(); }
    /** Called by a ScreenFragment whose views are going away. */
    public void hide(LinearLayout content) { if (app.content == content) app.content = null; }

    private final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable renderNow = this::render;
    /** Many tables report changes one after another (16 at startup): draw once after the burst. */
    private void scheduleRender() { main.removeCallbacks(renderNow); main.post(renderNow); }

    /** The day the screens were drawn for. */
    private java.time.LocalDate day = java.time.LocalDate.now();
    /** Ticks once a minute while the app is on screen, so an app left open past midnight moves on by itself. */
    private final android.content.BroadcastReceiver clock = new android.content.BroadcastReceiver() {
        @Override public void onReceive(android.content.Context context, android.content.Intent intent) { checkDay(java.time.LocalDate.now()); }
    };
    @Override protected void onStart() {
        super.onStart();
        android.content.IntentFilter times = new android.content.IntentFilter(android.content.Intent.ACTION_TIME_TICK);
        times.addAction(android.content.Intent.ACTION_TIME_CHANGED); times.addAction(android.content.Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(clock, times);   // only the system can send these
        checkDay(java.time.LocalDate.now());   // reopened from the background on another day
    }
    @Override protected void onStop() { unregisterReceiver(clock); super.onStop(); }
    /** A new day has its own checklist, nothing ticked. Only the screens that show "today" are redrawn, so no half-typed form is lost. */
    public void checkDay(java.time.LocalDate today) {
        if (today.equals(day)) return;
        day = today;
        app.dayChecklist.newDay();
        if (app.content != null && (app.screen == 0 || app.screen == 9 || app.screen == 21)) scheduleRender();
    }
    @Override protected void onDestroy() { main.removeCallbacks(renderNow); super.onDestroy(); }

    /**
     * Plan tools (from Settings): Budgets | What-if, optional planning aids. app.screen becomes 1 or 7 so the + button
     * acts on the half that is showing. The planner draws into its own column, because it clears it on every redraw.
     */
    private void planTools(LinearLayout content) {
        if (app.planSegment > 1) app.planSegment = 0;   // the old Daily half is now the Routine tab
        app.screen = app.planSegment == 0 ? 1 : 7;
        app.homeWidgets.segmented(content, new String[]{"Budgets", "What-if"}, app.planSegment, i -> { app.planSegment = i; render(); app.syncAddButton(); });   // Budgets has no +, What-if does
        if (app.planSegment == 0) { app.budgetsScreen.budgets(); return; }
        LinearLayout planner = new LinearLayout(this); planner.setOrientation(LinearLayout.VERTICAL);
        content.addView(planner);
        app.scenarioScreen.setRoot(planner); app.scenarioScreen.render();
    }
    /** P1.2: decide what money is for; incomeId = the income just recorded, or null for money already free. */
    public void openAllocate(Long incomeId) { app.allocateScreen.start(incomeId); open(R.id.nav_allocate); }
    /** Home's gear: Settings. */
    public void openSettings() { open(R.id.nav_more); }

    /** Draws the visible screen again (after a data change or a filter change). */
    public void render() {
        LinearLayout content = app.content;
        if (content == null) return;   // between screens; the next ScreenFragment draws itself
        if (app.screen == 0) { app.overviewScreen.load(); return; }   // computed off the main thread; keeps the old numbers until then
        if (app.screen == 11) { app.newScenario.show(content); return; }
        if (app.screen == 19) { app.allocateScreen.show(content); return; }   // likewise: amounts being typed survive data changes   // a form: never cleared by data changes while typing
        if (app.screen == 14) { app.scenarioScreen.proposePage(content, app.scenarioId); return; }   // likewise; only its preview redraws
        content.removeAllViews();
        try{switch (app.screen) { case 1: planTools(content); break; case 2: app.activityScreen.transactions(); break; case 3: app.goalsScreen.goals(); break; case 18: app.moneyScreen.money(); break;
            case 4: app.moreScreen.more(); app.moreScreen.securityAndBackup(); break; case 5: app.debtsScreen.debts(); break; case 6: app.schedulesScreen.schedules(); break; case 7: planTools(content); break; case 9: app.dayChecklist.routine(); break; case 10: app.scenarioScreen.page(content, app.scenarioId); break; case 11: app.newScenario.show(content); break; case 12: app.scenarioScreen.comparePage(content); break; case 13: app.scenarioScreen.historyPage(content, app.scenarioId); break; case 16: app.payoff.page(content); break; case 17: app.statementImport.page(content); break; case 8: app.walletsScreen.wallets(); break; case 20: app.categoriesScreen.categories(); break; case 21: app.spendingLogScreen.log(); break; default: app.overviewScreen.load(); }
        }catch(ArithmeticException e){app.common.text(content,"These amounts exceed the supported calculation range. Review your records in Activity and correct the affected amounts.",16,true,app.RED);}
    }
    /** Read-only access for the Scenario Planner's cash-flow check (wallet balances, debts, goals). */
    public FinanceViewModel.State financeData(){return app.data;}
    /** Saves text through Android's document picker (used by the Scenario Planner's comparison export). */
    public void exportCsv(String fileName,String contents){app.model.pendingText=contents;app.model.pendingReport=null;Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("text/csv");intent.putExtra(Intent.EXTRA_TITLE,fileName);startActivityForResult(intent,701);}
    /** Reads a chosen statement off the main thread (at most 5 MB, UTF-8), then hands it to the import page. */
    private void readStatement(android.net.Uri uri){
        String name="statement.csv";
        try(android.database.Cursor c=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst()&&!c.isNull(0))name=c.getString(0);}catch(RuntimeException ignored){}
        final String fileName=name;
        app.model.repository.execute(()->{try(java.io.InputStream input=getContentResolver().openInputStream(uri)){if(input==null)throw new IllegalStateException("Unable to open the file");java.io.ByteArrayOutputStream buffer=new java.io.ByteArrayOutputStream();byte[] bytes=new byte[8192];int count;while((count=input.read(bytes))!=-1){if(buffer.size()+count>5*1024*1024)throw new IllegalArgumentException("The file is too large (maximum 5 MB)");buffer.write(bytes,0,count);}String text=new String(buffer.toByteArray(),StandardCharsets.UTF_8);runOnUiThread(()->loadStatement(fileName,text));}catch(Exception e){runOnUiThread(()->app.common.toast("The file couldn't be read: "+e.getMessage()));}});
    }
    @Override protected void onActivityResult(int request,int result,Intent intent){
        super.onActivityResult(request,result,intent);
        if(app.lock.onActivityResult(request,result))return;
        if(result!=Activity.RESULT_OK||intent==null||intent.getData()==null)return;
        android.net.Uri uri=intent.getData();
        if(request==703){app.model.repository.execute(()->{try(java.io.InputStream input=getContentResolver().openInputStream(uri)){if(input==null)throw new IllegalStateException("Unable to open backup");java.io.ByteArrayOutputStream buffer=new java.io.ByteArrayOutputStream();byte[] bytes=new byte[8192];int count;while((count=input.read(bytes))!=-1){if(buffer.size()+count>20*1024*1024)throw new IllegalArgumentException("Backup is too large (maximum 20 MB)");buffer.write(bytes,0,count);}app.model.repository.restoreBackup(new String(buffer.toByteArray(),StandardCharsets.UTF_8));int mismatches=app.model.repository.countBalanceMismatches();runOnUiThread(()->app.common.toast(mismatches==0?"Backup restored":"Backup restored. "+mismatches+" goal or debt balance(s) do not match their payment history; review Goals and Debts."));}catch(Exception e){runOnUiThread(()->app.common.toast("Restore failed: "+e.getMessage()));}});return;}
        if(request==com.example.financebuddy.ui.main.StatementImportScreen.PICK_FILE){readStatement(uri);return;}
        if(request!=701&&request!=702)return;
        ReportExporter.Request report=app.model.pendingReport;boolean pdf=report!=null&&report.pdf;String contents=report!=null?ReportExporter.csv(app.data,report):app.model.pendingText;app.model.pendingReport=null;app.model.pendingText=null;if(request==701&&contents==null){app.common.toast("Export was interrupted. Please export again.");return;}
        app.model.repository.execute(()->{try(OutputStream stream=getContentResolver().openOutputStream(uri)){if(stream==null)throw new IllegalStateException("Unable to open export location");if(request==702)stream.write(app.model.repository.exportBackup().getBytes(StandardCharsets.UTF_8));else if(pdf)PdfReport.write(stream,contents);else stream.write(contents.getBytes(StandardCharsets.UTF_8));runOnUiThread(()->app.common.toast(request==702?"Backup saved":"Report exported"));}catch(Exception e){runOnUiThread(()->app.common.toast("Export failed: "+e.getMessage()));}});
    }

}
