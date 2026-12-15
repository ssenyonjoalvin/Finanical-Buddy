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
            catch (ArithmeticException e) { state = null; failure = e; }
            OverviewState result = state; RuntimeException error = failure;
            activity.runOnUiThread(() -> draw(request, () -> { if (error != null) throw error; return result; }));
        });
    }
    private void draw(int request, java.util.function.Supplier<OverviewState> state) {
        if (request != generation || app.screen != 0 || app.content == null) return;   // stale, or the user moved on
        app.content.removeAllViews();
        try { dashboard(state.get()); }
        catch (ArithmeticException e) { text(app.content,"These amounts exceed the supported calculation range. Review your records in Activity and correct the affected amounts.",16,true,RED); }
    }

    void dashboard(OverviewState s) {
        heading("Your money, in focus", "A clear view of what comes in, goes out, and moves you forward.");
        filters();
        LinearLayout hero=card();
        text(hero,"AVAILABLE CASH · "+s.currency,12,true,GREEN);
        text(hero,money(s.available,s.currency),34,true,s.available<0?RED:GREEN);
        text(hero,"Recorded income less expenses, savings transfers and debt payments",13,false,muted());
        stat(hero,"Income",s.income,GREEN); stat(hero,"Expenses",s.expenses,RED);
        stat(hero,"Savings transfers",s.savingsFlow,GREEN); stat(hero,"Debt payments",s.debtFlow,muted());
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
        section("Recent activity");
        for(LedgerTransaction t:s.recent) app.activityScreen.expenseCard(t);
        if(s.recent.isEmpty()) text(app.content,"No expenses in this period.",14,false,muted());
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
