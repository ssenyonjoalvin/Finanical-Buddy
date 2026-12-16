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

/** The Overview tab: available cash, budget health, spending, insights, upcoming payments, recent activity. */
public final class OverviewScreen extends AppScreen {
    public OverviewScreen(Shell app) { super(app); }

    // ---- 4.1 step 6: numbers come from OverviewCalculator, computed off the main thread
    /** One background thread for Overview calculations, shared by every activity instance. */
    private static final java.util.concurrent.ExecutorService WORKER = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "overview"); t.setDaemon(true); return t; });
    /** Only the newest request may draw ("latest wins"): a burst of data changes ends in one redraw. */
    private volatile int generation;

    /**
     * Draws the Overview. A screen that is still empty (just opened, Back, rotation) is computed at once,
     * so it never flashes blank; later data or filter changes are computed in the background while the
     * current numbers stay on screen.
     */
    public void load() {
        int request = ++generation;
        FinanceViewModel.State data = app.data;   // an immutable snapshot (FinanceViewModel never changes a published State)
        String currency = app.currency; LocalDate start = rangeStart(), end = rangeEnd();
        if (app.content.getChildCount() == 0) { draw(request, () -> OverviewCalculator.compute(data, currency, start, end)); return; }
        WORKER.execute(() -> {
            if (request != generation) return;   // a newer request is already queued
            OverviewState state; RuntimeException failure = null;
            try { state = OverviewCalculator.compute(data, currency, start, end); }
            catch (RuntimeException e) { state = null; failure = e; }   // never let a background error end the app
            OverviewState result = state; RuntimeException error = failure;
            activity.runOnUiThread(() -> draw(request, () -> { if (error != null) throw error; return result; }));
        });
    }
    private void draw(int request, java.util.function.Supplier<OverviewState> state) {
        if (request != generation || app.screen != 0 || app.content == null) return;   // stale, or the user moved on
        app.content.removeAllViews();
        try { dashboard(state.get()); }
        catch (ArithmeticException e) { text(app.content,"These amounts exceed the supported calculation range. Review your records in Activity and correct the affected amounts.",16,true,RED); }
        catch (RuntimeException e) { text(app.content,"The overview could not be calculated: "+e.getMessage()+". Your records are unchanged; try another period or currency.",16,true,RED); }
    }

    /** "Good morning" etc.; the app has no account, so no name. */
    static String greeting() {
        int hour=java.time.LocalTime.now().getHour();
        return hour<12?"Good morning":hour<17?"Good afternoon":"Good evening";
    }

    /** The green card: wallet cash when the currency has wallets, else recorded available cash; the period's change underneath. */
    private void balanceCard(com.example.financebuddy.ui.common.HomeWidgets w, OverviewState s) {
        LinearLayout card=w.gradientCard(app.content);
        text(card,(s.hasWallets?"Cash in your wallets · ":"Available cash · ")+s.currency,13,false,w.onCardMuted());
        text(card,money(s.hasWallets?s.walletCash:s.available,s.currency),32,true,w.onCard());
        String change=(s.available<0?"− ":"+ ")+money(Math.abs(s.available),s.currency)+" this period";
        text(card,s.hasWallets?change+" (income less spending, savings and debt payments)":"Recorded income less expenses, savings transfers and debt payments",12,false,w.onCardMuted());
    }

    /** One number for today, and a tap that shows exactly how it was worked out. */
    private void safeToSpend(OverviewState s) {
        OverviewState.SafeToSpend t=s.safeToSpend;
        LinearLayout box=card();
        text(box,"SAFE TO SPEND TODAY",12,true,GREEN);
        text(box,money(Math.max(0,t.perDay),s.currency),26,true,t.perDay<0?RED:0);
        String month=java.time.LocalDate.now().getMonth().getDisplayName(java.time.format.TextStyle.FULL,java.util.Locale.getDefault());
        if(t.perDay<0) text(box,"Bills still due and money set aside for savings and debt are more than your cash for "+month+". Tap to see why.",13,false,RED);
        else text(box,"For each of the "+t.daysLeft+" days left in "+month+", after bills and money set aside. Tap to see how.",13,false,muted());
        View card=(View)box.getParent();
        card.setContentDescription("Safe to spend today, "+money(Math.max(0,t.perDay),s.currency)+". Double tap for the breakdown.");
        card.setOnClickListener(v->app.ui.info("How \"safe to spend\" is worked out",
                "Cash this month (income less spending, savings and debt payments): "+money(t.available,s.currency)
                +"\n− Bills still due this month: "+money(t.billsStillDue,s.currency)
                +"\n− Still set aside in your budget for savings and debt: "+money(t.reservesLeft,s.currency)
                +"\n= Left for the month: "+money(t.available-t.billsStillDue-t.reservesLeft,s.currency)
                +"\n÷ "+t.daysLeft+" days left, today included = "+money(t.perDay,s.currency)+" a day"
                +"\n\nOnly what you have recorded counts; income you expect later is not included."));
    }

    /** Compact rows, newest first; a row opens the same edit / void menu as in Activity. */
    private void recent(com.example.financebuddy.ui.common.HomeWidgets w, OverviewState s) {
        w.sectionHeader(app.content,"Recent transactions","See all",()->activity.selectTab(com.example.financebuddy.R.id.nav_activity));
        LinearLayout box=card();
        if(s.recent.isEmpty()){text(box,"Nothing recorded in this period yet. Use Expense or Income above.",14,false,muted());return;}
        for(OverviewState.RecentEntry e:s.recent){
            String glyph=e.title.substring(0,1).toUpperCase(java.util.Locale.getDefault());
            w.listRow(box,glyph,e.title,e.category,(e.income?"+ ":"− ")+money(e.amount,s.currency),e.income?GREEN:0,e.when,()->openEntry(e));
        }
    }
    private void openEntry(OverviewState.RecentEntry e){
        if(e.income){for(Income i:app.data.income)if(i.id==e.id){app.activityScreen.incomeOptions(i);return;}}
        else for(LedgerTransaction t:app.data.transactions)if(t.id==e.id){app.activityScreen.expenseOptions(t);return;}
        toast("This entry was changed or removed.");
    }

    /** The top three goals with their progress; a row opens the goal's details. */
    private void goalsStrip(com.example.financebuddy.ui.common.HomeWidgets w, OverviewState s) {
        w.sectionHeader(app.content,"Your goals","See all",()->{app.goalsSegment=0;activity.selectTab(com.example.financebuddy.R.id.nav_goals);});
        LinearLayout box=card();
        if(s.topGoals.isEmpty()){text(box,"Give your savings a purpose: a laptop, school fees, an emergency fund.",14,false,muted());button(box,"+ New savings goal",()->app.goalsScreen.goalForm(null));return;}
        for(SavingsGoal g:s.topGoals){
            String by=g.targetDate.isEmpty()?"":" · by "+g.targetDate;
            w.listRow(box,g.name.isEmpty()?"★":g.name.substring(0,1).toUpperCase(java.util.Locale.getDefault()),g.name,money(g.currentMinor,s.currency)+" of "+money(g.targetMinor,s.currency)+by,
                    percent(g.currentMinor,g.targetMinor)+"%",GREEN,null,()->app.goalsScreen.goalDetails(g));
            progress(box,g.currentMinor,g.targetMinor);
        }
    }

    void dashboard(OverviewState s) {
        com.example.financebuddy.ui.common.HomeWidgets w=app.homeWidgets;
        text(app.content,greeting(),14,false,muted());
        text(app.content,"Your money, in focus",26,true,0);
        filters();
        balanceCard(w,s);
        LinearLayout actions=w.actionRow(app.content);
        w.quickAction(actions,"−","Expense",()->app.activityScreen.expenseForm(null));
        w.quickAction(actions,"+","Income",()->app.activityScreen.incomeForm(null));
        w.quickAction(actions,"✓","Plan day",activity::planDay);
        w.quickAction(actions,"≡","Bills",()->activity.open(com.example.financebuddy.R.id.nav_schedules));
        if(s.safeToSpend!=null) safeToSpend(s);
        recent(w,s);
        goalsStrip(w,s);
        LinearLayout period=card(); text(period,"This period",19,true,0);
        stat(period,"Income",s.income,GREEN); stat(period,"Expenses",s.expenses,RED);
        stat(period,"Savings transfers",s.savingsFlow,GREEN); stat(period,"Debt payments",s.debtFlow,muted());
        LinearLayout balances=card(); text(balances,"Where you stand",19,true,0);
        stat(balances,"Total savings · all time",s.saved,GREEN); stat(balances,"Outstanding debt · all time",s.debt,s.debt>0?ORANGE:GREEN);
        section("Income & expenses");
        LinearLayout chart=card();
        long maximum=Math.max(1,Math.max(s.income,s.expenses));
        bar(chart,"Income",s.income,maximum,GREEN); bar(chart,"Expenses",s.expenses,maximum,RED);
        section("Budget health");
        for(Budget b:s.activeBudgets) app.budgetsScreen.budgetCard(b,false);
        if(s.activeBudgets.isEmpty()) empty("Build your first budget", "Give each part of your income a purpose.","Create budget",()->app.budgetsScreen.budgetForm(null));
        section("Spending by category");
        LinearLayout spending=card();
        for(OverviewState.CategoryTotal c:s.categories) bar(spending,c.name,c.total,Math.max(1,s.expenses),GREEN);
        if(s.uncategorized>0) bar(spending,"Uncategorized",s.uncategorized,Math.max(1,s.expenses),ORANGE);
        if(s.categories.isEmpty()&&s.uncategorized==0) text(spending,"Your spending breakdown appears as you record expenses.",14,false,muted());
        section("Insights");
        LinearLayout insights=card(); boolean found=false;
        for(OverviewState.CategoryAlert a:s.alerts) {text(insights,a.name+": "+percent(a.spent,a.limit)+"% used. "+(a.spent>a.limit?"Review this category and reallocate funds.":"Keep an eye on spending until "+a.budgetEnd+"."),14,false,a.spent>a.limit?RED:ORANGE);found=true;}
        if(s.income>0) {text(insights,"Your savings transfer rate is "+percent(s.savingsFlow,s.income)+"% of recorded income this period.",14,false,GREEN);found=true;}
        if(s.available<0) {text(insights,"Recorded outflows exceed income by "+money(-s.available,s.currency)+". Review upcoming payments before spending more.",14,false,RED);found=true;}
        String change=FinancialAnalytics.spendingChangeInsight(s.expenses,s.priorExpenses,s.currency);if(!change.isEmpty()){text(insights,change+" Compared with "+s.priorStart+" to "+s.priorEnd+".",14,false,muted());found=true;}
        if(app.period.equals("This month")&&(s.income>0||s.expenses>0)){monthEndInsight(insights,s.income,s.expenses,s.savingsFlow,s.debtFlow);found=true;}
        if(!found) text(insights,"Record income and expenses to reveal useful patterns in your own data.",14,false,muted());
        section("Upcoming payments"); upcoming();
    }

    void upcoming(){LinearLayout box=card();List<Debt> outstanding=new ArrayList<>();for(Debt d:app.data.debts)if(d.currency.equals(app.currency)&&d.outstandingMinor>0)outstanding.add(d);outstanding.sort(Comparator.comparing(d->d.deadline));for(int i=0;i<Math.min(3,outstanding.size());i++){Debt d=outstanding.get(i);text(box,d.creditor+" · "+d.deadline+" · "+money(Math.min(d.minimumPaymentMinor,d.outstandingMinor),d.currency),14,false,d.deadline.compareTo(LocalDate.now().toString())<0?RED:0);}if(outstanding.isEmpty())text(box,"No outstanding debt payments in "+app.currency+".",14,false,muted());}

    /** D11: recurring bills count once; only the remaining day-to-day spending is extrapolated, from day 7. */
    void monthEndInsight(LinearLayout insights,long income,long expenses,long savingsFlow,long debtFlow){
        LocalDate today=LocalDate.now(),monthEnd=today.withDayOfMonth(today.lengthOfMonth());
        long scheduledSoFar=0;
        for(LedgerTransaction t:app.data.transactions)if(matches(t.currency,t.date)&&(t.recurring||t.clientReference!=null&&t.clientReference.startsWith("recurring:")))scheduledSoFar=add(scheduledSoFar,t.amountMinor);
        long stillDue=0;
        for(RecurringTransaction r:app.data.recurring){
            if(!r.enabled||!"ACTIVE".equals(r.status)||!"EXPENSE".equals(r.type)||!r.currency.equals(app.currency))continue;
            try{LocalDate next=LocalDate.parse(r.nextDate),anchor=com.example.financebuddy.domain.RecurrenceEngine.anchorOrDefault(r.anchorDate,next);
                LocalDate from=next.isAfter(today)?next:today.plusDays(1);
                stillDue=add(stillDue,Math.multiplyExact(r.amountMinor,com.example.financebuddy.domain.RecurrenceEngine.countBetween(anchor,r.frequency,from,monthEnd)));
            }catch(RuntimeException ignored){}
        }
        long discretionary=Math.max(0,subtract(expenses,scheduledSoFar));
        String bills=scheduledSoFar>0||stillDue>0?" Scheduled bills count once ("+money(add(scheduledSoFar,stillDue),app.currency)+" this month).":"";
        if(today.getDayOfMonth()<FinanceMath.MIN_DAYS_FOR_PACE){
            long known=subtract(subtract(subtract(income,add(expenses,stillDue)),savingsFlow),debtFlow);
            text(insights,"After recorded spending and scheduled bills still due, month-end cash is at most "+money(known,app.currency)+". A spending-pace forecast appears from day "+FinanceMath.MIN_DAYS_FOR_PACE+"."+bills,14,false,known<0?ORANGE:muted());
            return;
        }
        long forecast=subtract(subtract(FinanceMath.projectedMonthEndBalance(income,scheduledSoFar,discretionary,stillDue,today),savingsFlow),debtFlow);
        text(insights,"If your day-to-day spending pace continues, estimated month-end cash is "+money(forecast,app.currency)+"."+bills+" Based on income recorded so far; future income is excluded.",14,false,forecast<0?ORANGE:muted());
    }
}
