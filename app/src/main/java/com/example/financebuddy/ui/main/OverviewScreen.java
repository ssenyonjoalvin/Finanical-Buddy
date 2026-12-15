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

    public void dashboard() {
        heading("Your money, in focus", "A clear view of what comes in, goes out, and moves you forward.");
        filters();
        long income=0, expenses=0, savingsFlow=0, debtFlow=0, saved=0, debt=0;
        for (Income i:app.data.income) if (matches(i.currency,i.date)) income=add(income,i.amountMinor);
        for (LedgerTransaction t:app.data.transactions) if (matches(t.currency,t.date)) expenses=add(expenses,t.amountMinor);
        for (SavingsContribution c:app.data.contributions) if (matches(c.currency,c.date)) savingsFlow=add(savingsFlow,c.amountMinor);
        for (DebtPayment p:app.data.payments) if (matches(p.currency,p.date)) debtFlow=add(debtFlow,p.amountMinor);
        for (SavingsGoal g:app.data.goals) if(g.currency.equals(app.currency)) saved=add(saved,g.currentMinor);
        for (Debt d:app.data.debts) if(d.currency.equals(app.currency)) debt=add(debt,d.outstandingMinor);
        long available=BudgetCalculations.actualAvailable(income,expenses,savingsFlow,debtFlow);
        LinearLayout hero=card();
        text(hero,"AVAILABLE CASH · "+app.currency,12,true,GREEN);
        text(hero,money(available,app.currency),34,true,available<0?RED:GREEN);
        text(hero,"Recorded income less expenses, savings transfers and debt payments",13,false,muted());
        stat(hero,"Income",income,GREEN); stat(hero,"Expenses",expenses,RED);
        stat(hero,"Savings transfers",savingsFlow,GREEN); stat(hero,"Debt payments",debtFlow,muted());
        LinearLayout balances=card(); text(balances,"Where you stand",19,true,0);
        stat(balances,"Total savings · all time",saved,GREEN); stat(balances,"Outstanding debt · all time",debt,debt>0?ORANGE:GREEN);
        section("Income & expenses");
        LinearLayout chart=card();
        long maximum=Math.max(1,Math.max(income,expenses));
        bar(chart,"Income",income,maximum,GREEN); bar(chart,"Expenses",expenses,maximum,RED);
        section("Budget health");
        boolean hasBudget=false;
        for(Budget b:app.data.budgets) if(b.currency.equals(app.currency)&&b.status.equals("ACTIVE")) { app.budgetsScreen.budgetCard(b,false); hasBudget=true; }
        if(!hasBudget) empty("Build your first budget", "Give each part of your income a purpose.","Create budget",()->app.budgetsScreen.budgetForm(null));
        section("Spending by category");
        LinearLayout spending=card(); boolean any=false;
        for(BudgetCategory c:app.data.categories) {
            long total=0;
            for(LedgerTransaction t:app.data.transactions) if(t.categoryId!=null&&t.categoryId==c.id&&matches(t.currency,t.date)) total=add(total,t.amountMinor);
            if(total>0) { bar(spending,c.name,total,Math.max(1,expenses),GREEN); any=true; }
        }
        long uncategorized=0;
        for(LedgerTransaction t:app.data.transactions) if(t.categoryId==null&&matches(t.currency,t.date)) uncategorized=add(uncategorized,t.amountMinor);
        if(uncategorized>0) {bar(spending,"Uncategorized",uncategorized,Math.max(1,expenses),ORANGE);any=true;}
        if(!any) text(spending,"Your spending breakdown appears as you record expenses.",14,false,muted());
        section("Insights");
        LinearLayout insights=card(); boolean found=false;
        for(Budget b:app.data.budgets) if(b.currency.equals(app.currency)&&b.status.equals("ACTIVE")) for(BudgetCategory c:app.data.categories) if(c.budgetId==b.id) {
            long spent=categorySpent(c,b), limit=categoryLimit(c,b);
            if(limit>0&&spent*1.0/limit>=0.8) {text(insights,c.name+": "+percent(spent,limit)+"% used. "+(spent>limit?"Review this category and reallocate funds.":"Keep an eye on spending until "+b.endDate+"."),14,false,spent>limit?RED:ORANGE);found=true;}
        }
        if(income>0) {text(insights,"Your savings transfer rate is "+percent(savingsFlow,income)+"% of recorded income this period.",14,false,GREEN);found=true;}
        if(available<0) {text(insights,"Recorded outflows exceed income by "+money(-available,app.currency)+". Review upcoming payments before spending more.",14,false,RED);found=true;}
        long days=java.time.temporal.ChronoUnit.DAYS.between(rangeStart(),rangeEnd())+1;String priorStart=rangeStart().minusDays(days).toString(),priorEnd=rangeStart().minusDays(1).toString();long priorExpenses=0;for(LedgerTransaction t:app.data.transactions)if(t.currency.equals(app.currency)&&t.date.compareTo(priorStart)>=0&&t.date.compareTo(priorEnd)<=0)priorExpenses=add(priorExpenses,t.amountMinor);String change=FinancialAnalytics.spendingChangeInsight(expenses,priorExpenses,app.currency);if(!change.isEmpty()){text(insights,change+" Compared with "+priorStart+" to "+priorEnd+".",14,false,muted());found=true;}
        if(app.period.equals("This month")&&(income>0||expenses>0)){monthEndInsight(insights,income,expenses,savingsFlow,debtFlow);found=true;}
        if(!found) text(insights,"Record income and expenses to reveal useful patterns in your own data.",14,false,muted());
        section("Upcoming payments"); upcoming();
        section("Recent activity");
        List<LedgerTransaction> recent=new ArrayList<>();
        for(LedgerTransaction t:app.data.transactions) if(matches(t.currency,t.date)) recent.add(t);
        recent.sort((a,b)->b.date.compareTo(a.date));
        for(int n=0;n<Math.min(4,recent.size());n++) app.activityScreen.expenseCard(recent.get(n));
        if(recent.isEmpty()) text(app.binding.content,"No expenses in this period.",14,false,muted());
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
