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

/** The Budgets tab: budgets, their categories, duplication and comparison. */
public final class BudgetsScreen extends AppScreen {
    public BudgetsScreen(Shell app) { super(app); }

    public void budgets(){heading("Make room for what matters","Independent plans for every season of your life.");button(app.content,"+ Create budget",()->budgetForm(null));if(app.data.budgets.isEmpty())empty("A fresh start","Create a plan with your own categories and amounts.","Create budget",()->budgetForm(null));for(Budget b:app.data.budgets)budgetCard(b,true);}
    /** 4.6: the period a repeating budget's card shows (the current one, moved by the ‹ › buttons). */
    private com.example.financebuddy.domain.BudgetPeriods.Period shownPeriod(Budget b,boolean actions){
        LocalDate start=LocalDate.parse(b.startDate),end=LocalDate.parse(b.endDate);
        com.example.financebuddy.domain.BudgetPeriods.Period now=com.example.financebuddy.domain.BudgetPeriods.at(b.period,start,end,LocalDate.now());
        int current=now==null?0:now.index,offset=actions?app.periodOffsets.getOrDefault(b.id,0):0;
        return com.example.financebuddy.domain.BudgetPeriods.nth(b.period,start,end,Math.max(0,current+offset));
    }
    private static String periodLabel(com.example.financebuddy.domain.BudgetPeriods.Period p){
        java.time.format.DateTimeFormatter f=java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy",Locale.getDefault());
        return p.start.format(f)+" – "+p.end.format(f);
    }
    /** Frozen spending of a closed period ({"spent":…,"categories":{id:…}}), or null. */
    private static org.json.JSONObject snapshot(BudgetPeriod row){
        if(row==null||!BudgetPeriod.CLOSED.equals(row.status)||row.actualSnapshot.isEmpty())return null;
        try{return new org.json.JSONObject(row.actualSnapshot);}catch(org.json.JSONException e){return null;}
    }
    public void budgetCard(Budget raw,boolean actions){
        final com.example.financebuddy.domain.BudgetPeriods.Period p=raw.repeats?shownPeriod(raw,actions):null;
        final BudgetPeriod row=p==null?null:com.example.financebuddy.data.BudgetPeriodPlans.override(app.data.periods,raw.id,p);
        final Budget b=p==null?raw:com.example.financebuddy.data.BudgetPeriodPlans.effective(raw,p,row);
        org.json.JSONObject frozen=snapshot(row);
        LinearLayout box=card();box.setTag(b.currency);text(box,b.name,20,true,0);
        text(box,b.status+" · "+b.currency+" · "+(raw.repeats?"repeats "+raw.period.toLowerCase(Locale.ROOT)+" from "+raw.startDate:b.startDate+" to "+b.endDate),12,false,muted());if(!b.description.isEmpty())text(box,b.description,14,false,muted());
        if(raw.repeats)periodBar(box,raw,p,row,actions);
        long expenses=frozen!=null?frozen.optLong("spent"):budgetExpenses(b),in=budgetIncome(b),reserved=add(b.savingsAllocationMinor,b.debtAllocationMinor);
        stat(box,"Planned income",b.incomeMinor,GREEN);stat(box,"Recorded income",in,GREEN);stat(box,"Spent",expenses,expenses>b.incomeMinor?RED:0);
        stat(box,"Plan remaining after spending & reserves",subtract(subtract(b.incomeMinor,expenses),reserved),subtract(subtract(b.incomeMinor,expenses),reserved)<0?RED:GREEN);
        progress(box,expenses,b.incomeMinor,b.name+" spending of planned income");text(box,percent(expenses,b.incomeMinor)+"% of planned income spent",12,false,muted());
        if(actions){
            for(BudgetCategory c:app.data.categories)if(c.budgetId==b.id){long limit=ExpenseChecks.periodLimit(app.data,c,b),spent=frozen!=null&&frozen.optJSONObject("categories")!=null?frozen.optJSONObject("categories").optLong(String.valueOf(c.id)):categorySpent(c,b);TextView label=text(box,c.name+" · "+money(spent,b.currency)+" / "+money(limit,b.currency)+(c.allocationType.equals("PERCENTAGE")?" ("+BigDecimal.valueOf(c.allocationPercentBasisPoints,2)+"%)":""),14,false,spent>limit?RED:0);progress(box,spent,limit,c.name+" spent of limit");label.setOnClickListener(v->categoryMenu(raw,c));com.example.financebuddy.ui.common.A11y.onTap(label,"edit or delete "+c.name);}
            if(!b.status.equals("ARCHIVED")){List<String> have=new ArrayList<>();for(BudgetCategory c:app.data.categories)if(c.budgetId==b.id)have.add(c.name);List<String> missing=com.example.financebuddy.ui.planner.Presets.missingStarters(have);if(!missing.isEmpty())button(box,"Add starter categories",()->starterCategories(raw,missing));}
            button(box,"Manage categories",()->{if(b.status.equals("ARCHIVED")){toast("Archived budgets are read-only. Restore it to make changes.");return;}categoryForm(raw,null);});
            final Budget b0=raw;button(box,"Budget options",()->new MaterialAlertDialogBuilder(activity).setTitle(b0.name).setItems(new String[]{"Edit budget","Duplicate as a new plan","Compare with another budget",b0.status.equals("ARCHIVED")?"Restore budget":"Archive budget"},(d,w)->{switch(w){case 0:budgetForm(b0);break;case 1:duplicate(b0);break;case 2:compare(b0);break;case 3:write(()->{Budget changed=detached(b0);changed.status=b0.status.equals("ARCHIVED")?"ACTIVE":"ARCHIVED";changed.updatedAt=System.currentTimeMillis();app.model.repository.saveBudget(changed);});break;}}).show());
        }
    }
    /** ‹ period › with what can be done to it: change its plan, go back to the budget's plan, close, reopen, trend. */
    private void periodBar(LinearLayout box,Budget raw,com.example.financebuddy.domain.BudgetPeriods.Period p,BudgetPeriod row,boolean actions){
        com.example.financebuddy.domain.BudgetPeriods.Period now=com.example.financebuddy.data.BudgetPeriodPlans.periodAt(raw,LocalDate.now());
        String when=now!=null&&now.equals(p)?"current period":p.end.isBefore(LocalDate.now())?"past period":"upcoming period";
        boolean closed=row!=null&&BudgetPeriod.CLOSED.equals(row.status);
        if(!actions){text(box,periodLabel(p)+" · "+when,14,true,0);return;}
        LinearLayout nav=new LinearLayout(activity);nav.setGravity(android.view.Gravity.CENTER_VERTICAL);box.addView(nav);
        int offset=app.periodOffsets.getOrDefault(raw.id,0);
        com.google.android.material.button.MaterialButton back=app.ui.outlinedButton(nav,"‹",()->{app.periodOffsets.put(raw.id,offset-1);app.host.render();});
        back.setContentDescription("Previous period");back.setEnabled(p.index>0);
        TextView label=new TextView(activity);label.setText(periodLabel(p)+"\n"+when+(closed?" · closed":row!=null?" · own plan":""));label.setGravity(android.view.Gravity.CENTER);label.setTextSize(14);
        label.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        nav.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        com.google.android.material.button.MaterialButton next=app.ui.outlinedButton(nav,"›",()->{app.periodOffsets.put(raw.id,offset+1);app.host.render();});
        next.setContentDescription("Next period");next.setEnabled(offset<12);   // plan up to a year ahead
        if(raw.status.equals("ARCHIVED"))return;
        if(closed){text(box,"Closed: this period's plan and spending are kept as they were.",12,false,muted());button(box,"Reopen period",()->write(()->app.model.repository.reopenPeriod(raw.id,p.start.toString())));}
        else{
            button(box,"Change this period's plan",()->periodPlanForm(raw,p));
            if(row!=null)button(box,"Use the budget's plan again",()->confirm("Use the budget's plan?","This period's own income, reserves and limits are removed.",()->write(()->app.model.repository.resetPeriodPlan(raw.id,p.start.toString()))));
            if(!p.end.isAfter(LocalDate.now()))button(box,"Close period",()->confirm("Close "+periodLabel(p)+"?","Its plan and what was spent are kept as they are now. Expenses can no longer be added to it unless you reopen it.",()->write(()->app.model.repository.closePeriod(raw.id,p.start.toString()))));
        }
        button(box,"Planned vs actual · last 6 periods",()->trend(raw));
    }
    /** One period's own plan. A limit equal to what the budget's rule gives is not stored, so it keeps following the budget. */
    private void periodPlanForm(Budget raw,com.example.financebuddy.domain.BudgetPeriods.Period p){
        BudgetPeriod row=com.example.financebuddy.data.BudgetPeriodPlans.override(app.data.periods,raw.id,p);
        Budget e=com.example.financebuddy.data.BudgetPeriodPlans.effective(raw,p,row);
        Form f=new Form();f.note(periodLabel(p)+". Other periods keep the budget's own plan.");
        EditText income=f.field("Planned income",amount(e.incomeMinor,raw.currency),true),savings=f.field("Savings allocation",amount(e.savingsAllocationMinor,raw.currency),true),debt=f.field("Debt allocation",amount(e.debtAllocationMinor,raw.currency),true);
        List<BudgetCategory> cats=new ArrayList<>();Map<Long,EditText> fields=new LinkedHashMap<>();
        for(BudgetCategory c:app.data.categories)if(c.budgetId==raw.id){cats.add(c);fields.put(c.id,f.field(c.name+" limit",amount(ExpenseChecks.periodLimit(app.data,c,e),raw.currency),true));}
        f.show("This period's plan",()->{
            long inc=minor(income,raw.currency,true),sav=minor(savings,raw.currency,true),deb=minor(debt,raw.currency,true);
            Budget changed=com.example.financebuddy.data.BudgetPeriodPlans.effective(raw,p,null);changed.incomeMinor=inc;
            Map<Long,Long> own=new LinkedHashMap<>();
            for(BudgetCategory c:cats){long entered=minor(fields.get(c.id),raw.currency,true);if(entered!=categoryLimit(c,changed))own.put(c.id,entered);}
            write(()->app.model.repository.savePeriodPlan(raw.id,p.start.toString(),inc,sav,deb,own));
        });
    }
    /** Planned spending (category limits) against what was spent, for the last six periods up to the current one. */
    private void trend(Budget raw){
        LinearLayout body=app.ui.column(20,8);
        List<com.example.financebuddy.domain.BudgetPeriods.Period> periods=com.example.financebuddy.domain.BudgetPeriods.lastUpTo(raw.period,LocalDate.parse(raw.startDate),LocalDate.parse(raw.endDate),LocalDate.now(),6);
        if(periods.isEmpty()){text(body,"This budget starts on "+raw.startDate+".",14,false,0);app.ui.showClosable("Planned vs actual",body);return;}
        long[] planned=new long[periods.size()],actual=new long[periods.size()];long max=1;
        for(int i=0;i<periods.size();i++){
            com.example.financebuddy.domain.BudgetPeriods.Period p=periods.get(i);
            BudgetPeriod row=com.example.financebuddy.data.BudgetPeriodPlans.override(app.data.periods,raw.id,p);
            Budget e=com.example.financebuddy.data.BudgetPeriodPlans.effective(raw,p,row);
            for(BudgetCategory c:app.data.categories)if(c.budgetId==raw.id)planned[i]=add(planned[i],ExpenseChecks.periodLimit(app.data,c,e));
            org.json.JSONObject frozen=snapshot(row);actual[i]=frozen!=null?frozen.optLong("spent"):budgetExpenses(e);
            max=Math.max(max,Math.max(planned[i],actual[i]));
        }
        text(body,"Grey: planned spending (category limits) · coloured: spent",12,false,muted());
        for(int i=0;i<periods.size();i++){
            com.example.financebuddy.domain.BudgetPeriods.Period p=periods.get(i);
            LinearLayout row=new LinearLayout(activity);row.setOrientation(LinearLayout.VERTICAL);row.setPadding(0,dp(8),0,dp(4));body.addView(row);
            boolean over=actual[i]>planned[i];
            text(row,periodLabel(p),13,true,0);
            chartBar(row,planned[i],max,muted());chartBar(row,actual[i],max,over?RED:GREEN);
            text(row,"Planned "+money(planned[i],raw.currency)+" · spent "+money(actual[i],raw.currency)+(over?" · over by "+money(actual[i]-planned[i],raw.currency):""),12,false,over?RED:muted());
            row.setFocusable(true);row.setContentDescription(periodLabel(p)+": planned "+money(planned[i],raw.currency)+", spent "+money(actual[i],raw.currency)+(over?", over the plan":""));
            for(int k=0;k<row.getChildCount();k++)row.getChildAt(k).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        app.ui.showClosable("Planned vs actual · "+raw.name,body);
    }
    private void chartBar(LinearLayout parent,long value,long max,int color){
        View bar=new View(activity);android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(color);d.setCornerRadius(dp(4));bar.setBackground(d);
        LinearLayout track=new LinearLayout(activity);parent.addView(track,new LinearLayout.LayoutParams(-1,dp(10)));
        float share=max<=0?0:(float)Math.min(1.0,value*1.0/max);
        track.addView(bar,new LinearLayout.LayoutParams(0,-1,Math.max(0.001f,share)));
        View rest=new View(activity);track.addView(rest,new LinearLayout.LayoutParams(0,-1,Math.max(0.001f,1-share)));
        ((LinearLayout.LayoutParams)track.getLayoutParams()).setMargins(0,dp(2),0,dp(2));
    }
    public void budgetForm(Budget old){
        if(old!=null&&old.status.equals("ARCHIVED")){toast("Restore this budget before editing.");return;}
        Form f=new Form();EditText name=f.field("Budget name",old==null?"":old.name,false),description=f.field("Description",old==null?"":old.description,false),code=f.field("Currency code",old==null?app.currency:old.currency,false);
        Spinner period=f.choice("Period",Arrays.asList("WEEKLY","MONTHLY","QUARTERLY","YEARLY","CUSTOM"),old==null?"MONTHLY":old.period);
        EditText start=f.field("Start date (YYYY-MM-DD)",old==null?LocalDate.now().withDayOfMonth(1).toString():old.startDate,false),end=f.field("End date (YYYY-MM-DD)",old==null?LocalDate.now().with(TemporalAdjusters.lastDayOfMonth()).toString():old.endDate,false);
        EditText income=f.field("Planned income",old==null?"":amount(old.incomeMinor,old.currency),true),savings=f.field("Savings allocation",old==null?"0":amount(old.savingsAllocationMinor,old.currency),true),debt=f.field("Debt allocation",old==null?"0":amount(old.debtAllocationMinor,old.currency),true);
        Spinner status=f.choice("Status",Arrays.asList("ACTIVE","COMPLETED"),old==null?"ACTIVE":old.status);
        CheckBox repeats=new CheckBox(activity);repeats.setText("Repeats every period, following the calendar (the end date then comes from the period)");repeats.setChecked(old!=null&&old.repeats);f.body.addView(repeats);
        f.show(old==null?"Create budget":"Edit budget",()->{
            String c=currency(code);String n=required(name);LocalDate a=date(start),z=date(end);if(z.isBefore(a))throw new IllegalArgumentException("End date must follow start date");
            if(old!=null&&!c.equals(old.currency))throw new IllegalArgumentException("Create a new budget to use a different currency and preserve history");
            long inc=minor(income,c,true),sav=minor(savings,c,true),deb=minor(debt,c,true);if(add(sav,deb)>inc)throw new IllegalArgumentException("Savings and debt allocations exceed planned income");
            boolean rep=repeats.isChecked();if(rep&&period.getSelectedItem().toString().equals("CUSTOM")&&z.isBefore(a))throw new IllegalArgumentException("End date must follow start date");String last=rep?"9999-12-31":z.toString();
            if(old!=null){for(Income entry:app.data.income)if(Objects.equals(entry.budgetId,old.id)&&(entry.date.compareTo(a.toString())<0||entry.date.compareTo(last)>0))throw new IllegalArgumentException("New dates would exclude recorded income");for(LedgerTransaction entry:app.data.transactions)if(Objects.equals(entry.budgetId,old.id)&&(entry.date.compareTo(a.toString())<0||entry.date.compareTo(last)>0))throw new IllegalArgumentException("New dates would exclude recorded expenses");}Budget b=old==null?new Budget():detached(old);long allocated=add(sav,deb);for(BudgetCategory cat:app.data.categories)if(cat.budgetId==b.id)allocated=add(allocated,cat.allocationType.equals("PERCENTAGE")?percentage(inc,cat.allocationPercentBasisPoints):cat.limitMinor);if(allocated>inc)throw new IllegalArgumentException("Category limits and reserves exceed the new planned income");
            b.name=n;b.description=value(description);b.currency=c;b.period=period.getSelectedItem().toString();b.startDate=a.toString();b.endDate=z.toString();b.incomeMinor=inc;b.savingsAllocationMinor=sav;b.debtAllocationMinor=deb;b.status=status.getSelectedItem().toString();b.repeats=rep;b.updatedAt=System.currentTimeMillis();write(()->{if(old==null)app.model.repository.saveBudget(b);else app.model.repository.saveBudget(b);});
        });
    }
    /** 4.5: opt-in starter categories; nothing is ticked until the user chooses. They start at 0 for the user to allocate. */
    void starterCategories(Budget b,List<String> names){
        boolean[] chosen=new boolean[names.size()];
        new MaterialAlertDialogBuilder(activity).setTitle("Add starter categories").setMultiChoiceItems(names.toArray(new String[0]),chosen,(d,w,on)->chosen[w]=on)
            .setPositiveButton("Add",(d,w)->{List<BudgetCategory> add=new ArrayList<>();for(int i=0;i<names.size();i++)if(chosen[i]){BudgetCategory c=new BudgetCategory();c.budgetId=b.id;c.name=names.get(i);c.allocationType="FIXED";c.limitMinor=0;add.add(c);}
                if(add.isEmpty())return;write(()->{for(BudgetCategory c:add)app.model.repository.saveCategory(c);});})
            .setNegativeButton("Cancel",null).show();
    }
    void categoryMenu(Budget b,BudgetCategory c){new MaterialAlertDialogBuilder(activity).setTitle(c.name).setItems(new String[]{"Edit allocation","Delete category"},(d,w)->{if(b.status.equals("ARCHIVED")){toast("Restore this budget before editing categories.");return;}if(w==0)categoryForm(b,c);else confirm("Delete category?","Only categories with no expenses or schedules can be deleted, so past reports never change.",()->write(()->app.model.repository.deleteUnusedCategory(c.id)));}).show();}
    void categoryForm(Budget b,BudgetCategory old){Form f=new Form();EditText name=f.field("Category name",old==null?"":old.name,false);Spinner type=f.choice("Allocation",Arrays.asList("FIXED","PERCENTAGE"),old==null?"FIXED":old.allocationType);EditText limit=f.field("Amount, or percentage of planned income",old==null?"":old.allocationType.equals("PERCENTAGE")?BigDecimal.valueOf(old.allocationPercentBasisPoints,2).toPlainString():amount(old.limitMinor,b.currency),true);
        f.show(old==null?"Add category":"Edit category",()->{String n=required(name);boolean percentage=type.getSelectedItem().toString().equals("PERCENTAGE");int basis=0;long fixed=0;if(percentage){basis=new BigDecimal(required(limit)).movePointRight(2).intValueExact();if(basis<0||basis>10000)throw new IllegalArgumentException("Percentage must be between 0 and 100");}else fixed=minor(limit,b.currency,true);long allocation=percentage?percentage(b.incomeMinor,basis):fixed;long total=add(add(b.savingsAllocationMinor,b.debtAllocationMinor),allocation);for(BudgetCategory c:app.data.categories)if(c.budgetId==b.id&&(old==null||c.id!=old.id)){if(c.name.equalsIgnoreCase(n))throw new IllegalArgumentException("This category already exists");total=add(total,categoryLimit(c,b));}if(total>b.incomeMinor)throw new IllegalArgumentException("Allocations exceed planned income. Reduce another category or increase income first.");BudgetCategory c=old==null?new BudgetCategory():detached(old);c.budgetId=b.id;c.name=n;c.allocationType=type.getSelectedItem().toString();c.limitMinor=fixed;c.allocationPercentBasisPoints=basis;c.updatedAt=System.currentTimeMillis();write(()->{if(old==null)app.model.repository.saveCategory(c);else app.model.repository.saveCategory(c);});});}
    void duplicate(Budget b){Form f=new Form();EditText name=f.field("New budget name",b.name+" copy",false),start=f.field("Start date (YYYY-MM-DD)",LocalDate.now().withDayOfMonth(1).toString(),false),end=f.field("End date (YYYY-MM-DD)",LocalDate.now().with(TemporalAdjusters.lastDayOfMonth()).toString(),false);f.show("Duplicate plan",()->{String n=required(name);LocalDate a=date(start),z=date(end);if(z.isBefore(a))throw new IllegalArgumentException("Invalid date range");write(()->app.model.repository.duplicateBudget(b.id,n,a.toString(),z.toString()));});}
    void compare(Budget b){List<Budget> options=new ArrayList<>();for(Budget x:app.data.budgets)if(x.id!=b.id&&x.currency.equals(b.currency))options.add(x);if(options.isEmpty()){toast("Create another budget in "+b.currency+" to compare.");return;}String[] names=new String[options.size()];for(int i=0;i<names.length;i++)names[i]=options.get(i).name;new MaterialAlertDialogBuilder(activity).setTitle("Compare "+b.name+" with").setItems(names,(d,w)->{Budget x=options.get(w);new MaterialAlertDialogBuilder(activity).setTitle("Plan comparison · "+b.currency).setMessage(b.name+"\nPlanned: "+money(b.incomeMinor,b.currency)+"\nActual spending: "+money(budgetExpenses(b),b.currency)+"\n\n"+x.name+"\nPlanned: "+money(x.incomeMinor,x.currency)+"\nActual spending: "+money(budgetExpenses(x),x.currency)+"\n\nActual spending difference: "+money(budgetExpenses(b)-budgetExpenses(x),b.currency)).setPositiveButton("Done",null).show();}).show();}

}
