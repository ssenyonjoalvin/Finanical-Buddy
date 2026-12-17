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
        card.setContentDescription("Safe to spend today, "+money(Math.max(0,t.perDay),s.currency));com.example.financebuddy.ui.common.A11y.onTap(card,"see how it is worked out");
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
            w.listRow(box,initial(e.title),e.title,e.category,(e.income?"+ ":"− ")+money(e.amount,s.currency),e.income?GREEN:0,e.when,()->openEntry(e));
        }
    }
    /** First letter or digit, upper case; "•" when there is none (e.g. a name of only spaces or emoji). */
    static String initial(String name){
        for(int i=0;i<name.length();){int c=name.codePointAt(i);if(Character.isLetterOrDigit(c))return new String(Character.toChars(Character.toUpperCase(c)));i+=Character.charCount(c);}
        return "•";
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
            w.listRow(box,initial(g.name),g.name,money(g.currentMinor,s.currency)+" of "+money(g.targetMinor,s.currency)+by,
                    percent(g.currentMinor,g.targetMinor)+"%",GREEN,null,()->app.goalsScreen.goalDetails(g));
            progress(box,g.currentMinor,g.targetMinor,g.name+" saved");
        }
    }

    private static final String[] CHART_NAMES={"Week","Month","Year"};
    /** Spending per week, month or year (expenses only, all dates, this currency); the current one is tagged. */
    private void spendingChart(com.example.financebuddy.ui.common.HomeWidgets w, OverviewState s) {
        section("Spending over time");
        w.segmented(app.content,CHART_NAMES,app.homeChart,i->{app.homeChart=i;activity.render();});
        OverviewState.Chart c=s.charts.get(app.homeChart);
        LinearLayout box=card();
        String unit=app.homeChart==0?"this week":app.homeChart==1?"this month":"this year";
        text(box,money(c.current(),s.currency)+" "+unit,19,true,0);
        if(c.changePercent!=null) text(box,(c.changePercent>0?"▲ "+c.changePercent+"% more":c.changePercent<0?"▼ "+(-c.changePercent)+"% less":"The same")+" than the "+(app.homeChart==0?"week":app.homeChart==1?"month":"year")+" before",13,false,c.changePercent>0?RED:GREEN);
        List<com.example.financebuddy.ui.common.BarChartView.Bar> bars=new ArrayList<>();
        StringBuilder spoken=new StringBuilder("Spending by "+CHART_NAMES[app.homeChart].toLowerCase(java.util.Locale.ROOT)+": ");
        for(int i=0;i<c.totals.size();i++){
            bars.add(new com.example.financebuddy.ui.common.BarChartView.Bar(c.labels.get(i),c.totals.get(i),com.example.financebuddy.ui.common.Money.bare(c.totals.get(i),s.currency)));
            spoken.append(c.labels.get(i)).append(' ').append(money(c.totals.get(i),s.currency)).append(i<c.totals.size()-1?", ":".");
        }
        com.example.financebuddy.ui.common.BarChartView chart=new com.example.financebuddy.ui.common.BarChartView(activity,w.color(com.example.financebuddy.R.color.fb_card_end),w.color(com.example.financebuddy.R.color.fb_track),muted(),w.onCard());
        chart.setBars(bars,bars.size()-1,spoken.toString());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,dp(180)); lp.topMargin=dp(8);
        box.addView(chart,lp);
    }

    /** Donut of the period's spending with the five biggest categories and their share; the rest is "Other". */
    private void topCategories(com.example.financebuddy.ui.common.HomeWidgets w, OverviewState s) {
        section("Where your money went");
        LinearLayout box=card();
        if(s.topCategories.isEmpty()){text(box,"Your spending breakdown appears as you record expenses.",14,false,muted());return;}
        int[] palette=w.series(); int n=s.topCategories.size()+(s.othersTotal>0?1:0);
        long[] values=new long[n]; int[] colors=new int[n];
        StringBuilder spoken=new StringBuilder("Spending by category: ");
        for(int i=0;i<s.topCategories.size();i++){OverviewState.TopCategory c=s.topCategories.get(i);values[i]=c.total;colors[i]=palette[i%palette.length];spoken.append(c.name).append(' ').append(c.percent).append("%, ");}
        if(s.othersTotal>0){values[n-1]=s.othersTotal;colors[n-1]=w.color(com.example.financebuddy.R.color.fb_track);spoken.append("other ").append(s.othersPercent).append("%, ");}
        spoken.append("total ").append(money(s.expenses,s.currency)).append('.');
        com.example.financebuddy.ui.common.DonutView donut=new com.example.financebuddy.ui.common.DonutView(activity,w.color(com.example.financebuddy.R.color.fb_track),
                com.google.android.material.color.MaterialColors.getColor(box,com.google.android.material.R.attr.colorOnSurface),muted());
        donut.setShares(values,colors,com.example.financebuddy.ui.common.Money.bare(s.expenses,s.currency),"spent · "+s.currency,spoken.toString());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(180),dp(180)); lp.gravity=android.view.Gravity.CENTER_HORIZONTAL; lp.bottomMargin=dp(8);
        box.addView(donut,lp);
        for(int i=0;i<s.topCategories.size();i++){OverviewState.TopCategory c=s.topCategories.get(i);legend(box,colors[i],c.name,c.total,c.percent,s.currency);}
        if(s.othersTotal>0) legend(box,colors[n-1],"Other",s.othersTotal,s.othersPercent,s.currency);
    }
    private void legend(LinearLayout box,int color,String name,long total,int percent,String currency){
        LinearLayout row=new LinearLayout(activity); row.setGravity(android.view.Gravity.CENTER_VERTICAL); row.setPadding(0,dp(6),0,dp(6));
        View dot=new View(activity); android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable(); d.setShape(android.graphics.drawable.GradientDrawable.OVAL); d.setColor(color); dot.setBackground(d);
        LinearLayout.LayoutParams dl=new LinearLayout.LayoutParams(dp(12),dp(12)); dl.rightMargin=dp(10); row.addView(dot,dl);
        android.widget.TextView label=text(row,name,14,false,0); label.setLayoutParams(new LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.WRAP_CONTENT,1));
        text(row,percent+"%",13,false,muted()).setPadding(dp(8),0,dp(12),0);
        text(row,money(total,currency),14,true,0);
        box.addView(row);
    }

    /** The one most urgent message, drawn first and in bold: overspent category, then outflows above income, then a nearly used category. */
    private OverviewState.CategoryAlert headlined; private boolean headlinedOverspend;
    private boolean headline(LinearLayout box, OverviewState s){
        String message=null; int color=0; headlined=null; headlinedOverspend=false;
        for(OverviewState.CategoryAlert a:s.alerts) if(a.spent>a.limit){message="⚠ "+a.name+" is over its limit by "+money(a.spent-a.limit,s.currency)+".";color=RED;headlined=a;break;}
        if(message==null&&s.available<0){message="⚠ You have spent "+money(-s.available,s.currency)+" more than you earned this period.";color=RED;headlinedOverspend=true;}
        if(message==null) for(OverviewState.CategoryAlert a:s.alerts){message=a.name+" has used "+percent(a.spent,a.limit)+"% of its limit.";color=ORANGE;headlined=a;break;}
        if(message==null) return false;
        text(box,message,16,true,color);
        return true;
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
        spendingChart(w,s);
        section("Budget health");
        for(Budget b:s.activeBudgets) app.budgetsScreen.budgetCard(b,false);
        if(s.activeBudgets.isEmpty()) empty("Build your first budget", "Give each part of your income a purpose.","Create budget",()->app.budgetsScreen.budgetForm(null));
        topCategories(w,s);
        section("Insights");
        LinearLayout insights=card(); boolean found=headline(insights,s);
        for(OverviewState.CategoryAlert a:s.alerts) {if(a==headlined)continue;text(insights,a.name+": "+percent(a.spent,a.limit)+"% used. "+(a.spent>a.limit?"Review this category and reallocate funds.":"Keep an eye on spending until "+a.budgetEnd+"."),14,false,a.spent>a.limit?RED:ORANGE);found=true;}
        if(s.income>0) {text(insights,"Your savings transfer rate is "+percent(s.savingsFlow,s.income)+"% of recorded income this period.",14,false,GREEN);found=true;}
        if(s.available<0&&!headlinedOverspend) {text(insights,"Recorded outflows exceed income by "+money(-s.available,s.currency)+". Review upcoming payments before spending more.",14,false,RED);found=true;}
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
