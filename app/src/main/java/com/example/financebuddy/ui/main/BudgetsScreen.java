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
import com.example.financebuddy.data.Categories;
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

    /** UI refresh: "Your budgets", a pill per budget when there are several, then the chosen budget in full. */
    public void budgets(){
        LinearLayout top=new LinearLayout(activity);top.setGravity(android.view.Gravity.CENTER_VERTICAL);app.content.addView(top);
        TextView title=new TextView(activity);title.setText("Your budgets");title.setTextSize(24);title.setTypeface(null,android.graphics.Typeface.BOLD);androidx.core.view.ViewCompat.setAccessibilityHeading(title,true);
        top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        com.google.android.material.button.MaterialButton add=app.ui.outlinedButton(top,"+ New",()->budgetForm(null));add.setContentDescription("Create budget");
        if(app.data.budgets.isEmpty()){empty("A fresh start","Create a plan with your own categories and amounts.","Create budget",()->budgetForm(null));return;}
        List<Budget> list=app.data.budgets;Budget chosen=list.get(0);
        for(Budget b:list)if(app.selectedBudget!=null&&b.id==app.selectedBudget)chosen=b;
        if(list.size()>1){String[] names=new String[list.size()];int at=0;for(int i=0;i<list.size();i++){names[i]=list.get(i).name+(list.get(i).status.equals("ARCHIVED")?" (archived)":"");if(list.get(i).id==chosen.id)at=i;}
            app.kit.pills(app.content,names,at,i->{app.selectedBudget=list.get(i).id;app.host.render();});}
        budgetCard(chosen,true);
    }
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
        long expenses=frozen!=null?frozen.optLong("spent"):budgetExpenses(b),in=budgetIncome(b),reserved=add(b.savingsAllocationMinor,b.debtAllocationMinor);
        long left=subtract(subtract(b.incomeMinor,expenses),reserved);
        if(!actions){   // Home: a compact card
            LinearLayout box=card();box.setTag(b.currency);
            LinearLayout head=new LinearLayout(activity);box.addView(head);
            TextView n=new TextView(activity);n.setText(b.name);n.setTextSize(16);n.setTypeface(null,android.graphics.Typeface.BOLD);head.addView(n,new LinearLayout.LayoutParams(0,-2,1));
            TextView l=new TextView(activity);l.setText(money(left,b.currency)+" left");l.setTextSize(14);l.setTextColor(left<0?ORANGE:GREEN);l.setTypeface(null,android.graphics.Typeface.BOLD);head.addView(l);
            if(p!=null)text(box,periodLabel(p),12,false,muted());
            progress(box,expenses,b.incomeMinor,b.name+" spending of planned income");
            text(box,money(expenses,b.currency)+" spent of "+money(b.incomeMinor,b.currency),12,false,muted());
            return;
        }
        LinearLayout head=new LinearLayout(activity);head.setGravity(android.view.Gravity.CENTER_VERTICAL);head.setPadding(0,dp(12),0,0);app.content.addView(head);
        LinearLayout names=new LinearLayout(activity);names.setOrientation(LinearLayout.VERTICAL);head.addView(names,new LinearLayout.LayoutParams(0,-2,1));
        TextView n=new TextView(activity);n.setText(b.name);n.setTextSize(20);n.setTypeface(null,android.graphics.Typeface.BOLD);names.addView(n);
        String meta=(b.status.equals("ACTIVE")?"":b.status.charAt(0)+b.status.substring(1).toLowerCase(Locale.ROOT)+" · ")+(raw.repeats?"Repeats "+raw.period.toLowerCase(Locale.ROOT):b.startDate+" to "+com.example.financebuddy.ui.common.Dates.day(b.endDate))+(b.description.isEmpty()?"":" · "+b.description);
        TextView m=new TextView(activity);m.setText(meta);m.setTextSize(12);m.setTextColor(muted());names.addView(m);
        ImageButton more=new ImageButton(activity);more.setImageResource(com.example.financebuddy.R.drawable.ic_k_more);more.setImageTintList(android.content.res.ColorStateList.valueOf(app.homeWidgets.color(com.example.financebuddy.R.color.fb_text)));
        android.graphics.drawable.GradientDrawable mbg=new android.graphics.drawable.GradientDrawable();mbg.setShape(android.graphics.drawable.GradientDrawable.OVAL);mbg.setColor(app.homeWidgets.color(com.example.financebuddy.R.color.fb_surface));more.setBackground(mbg);
        more.setContentDescription("Budget options");more.setOnClickListener(v->budgetSheet(raw,p,row));head.addView(more,new LinearLayout.LayoutParams(dp(48),dp(48)));
        if(raw.repeats)periodBar(app.content,raw,p,row,true);
        LinearLayout hero=app.homeWidgets.gradientCard(app.content);hero.setTag(b.currency);
        TextView cap=new TextView(activity);cap.setText(left<0?"Over the plan by":"Left to spend");cap.setTextSize(14);cap.setTextColor(app.homeWidgets.onCardMuted());hero.addView(cap);
        TextView big=new TextView(activity);big.setTextSize(32);big.setTypeface(null,android.graphics.Typeface.BOLD);big.setTextColor(app.homeWidgets.onCard());hero.addView(big);
        final String cur=b.currency;app.kit.countUp(big,Math.abs(left),v->money(v,cur));
        com.google.android.material.progressindicator.LinearProgressIndicator bar=new com.google.android.material.progressindicator.LinearProgressIndicator(activity);
        bar.setMax(100);bar.setProgress(Math.max(0,Math.min(100,percent(expenses,b.incomeMinor))));bar.setTrackThickness(dp(8));bar.setTrackCornerRadius(dp(4));
        bar.setIndicatorColor(expenses>b.incomeMinor?0xFFFFC86B:0xFF9FE3C6);bar.setTrackColor(0x33FFFFFF);
        com.example.financebuddy.ui.common.A11y.progress(bar,b.name+" spending of planned income",percent(expenses,b.incomeMinor),expenses>b.incomeMinor);
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,dp(10));bp.setMargins(0,dp(10),0,dp(8));hero.addView(bar,bp);
        LinearLayout foot=new LinearLayout(activity);hero.addView(foot);
        TextView sp=new TextView(activity);sp.setText(money(expenses,b.currency)+" spent");sp.setTextSize(14);sp.setTextColor(app.homeWidgets.onCard());foot.addView(sp,new LinearLayout.LayoutParams(0,-2,1));
        TextView of=new TextView(activity);of.setText("of "+money(b.incomeMinor,b.currency));of.setTextSize(14);of.setTextColor(app.homeWidgets.onCardMuted());foot.addView(of);
        TextView extra=new TextView(activity);extra.setText("Income recorded "+money(in,b.currency)+(reserved>0?" · reserved "+money(reserved,b.currency):""));extra.setTextSize(12);extra.setTextColor(app.homeWidgets.onCardMuted());extra.setPadding(0,dp(6),0,0);hero.addView(extra);
        LinearLayout cats=card();cats.setTag(b.currency);
        LinearLayout ch=new LinearLayout(activity);ch.setGravity(android.view.Gravity.CENTER_VERTICAL);cats.addView(ch);
        TextView ct=new TextView(activity);ct.setText("Categories");ct.setTextSize(16);ct.setTypeface(null,android.graphics.Typeface.BOLD);androidx.core.view.ViewCompat.setAccessibilityHeading(ct,true);ch.addView(ct,new LinearLayout.LayoutParams(0,-2,1));
        TextView addCat=new TextView(activity);addCat.setText("+ Add");addCat.setTextSize(14);addCat.setTypeface(null,android.graphics.Typeface.BOLD);addCat.setTextColor(app.homeWidgets.color(com.example.financebuddy.R.color.fb_on_tint));
        addCat.setMinHeight(dp(48));addCat.setGravity(android.view.Gravity.CENTER_VERTICAL);addCat.setPadding(dp(12),0,0,0);addCat.setContentDescription("Add a category");
        addCat.setOnClickListener(v->{if(b.status.equals("ARCHIVED")){toast("Archived budgets are read-only. Restore it to make changes.");return;}categoryForm(raw,null);});ch.addView(addCat);
        int order=0;boolean any=false;
        for(BudgetCategory c:app.data.categories)if(c.budgetId==b.id){any=true;
            long limit=ExpenseChecks.periodLimit(app.data,c,b),spent=frozen!=null&&frozen.optJSONObject("categories")!=null?frozen.optJSONObject("categories").optLong(String.valueOf(c.id)):categorySpent(c,b);
            boolean over=spent>limit;
            LinearLayout r=app.kit.row(cats,app.kit.forName(c.name,false),c.name,money(spent,b.currency)+" of "+money(limit,b.currency)+(c.allocationType.equals("PERCENTAGE")?" ("+BigDecimal.valueOf(c.allocationPercentBasisPoints,2)+"%)":""),
                    over?"Over by "+money(spent-limit,b.currency):money(limit-spent,b.currency)+" left",over?ORANGE:muted(),()->categoryMenu(raw,c));
            com.example.financebuddy.ui.common.A11y.onTap(r,"edit or delete "+c.name);
            progress(cats,spent,limit,c.name+" spent of limit");app.kit.rise(r,order++);
        }
        if(!any)text(cats,"No categories yet.",14,false,muted());
        if(!b.status.equals("ARCHIVED")){List<Category> missing=unlimited(raw);if(missing.size()>1)button(cats,"Add several categories",()->severalCategories(raw,missing));}
    }
    /** Everything else about a budget, in one sheet. */
    private void budgetSheet(Budget raw,com.example.financebuddy.domain.BudgetPeriods.Period p,BudgetPeriod row){
        List<String> labels=new ArrayList<>();List<Runnable> actions=new ArrayList<>();
        if(!raw.status.equals("ARCHIVED")){labels.add("Edit budget");actions.add(()->budgetForm(raw));}
        if(p!=null&&row!=null&&!BudgetPeriod.CLOSED.equals(row.status)&&!raw.status.equals("ARCHIVED")){labels.add("Use the budget's plan again");actions.add(()->confirm("Use the budget's plan?","This period's own income, reserves and limits are removed.",()->write(()->app.model.repository.resetPeriodPlan(raw.id,p.start.toString()))));}
        labels.add("Duplicate as a new plan");actions.add(()->duplicate(raw));
        labels.add("Compare with another budget");actions.add(()->compare(raw));
        labels.add(raw.status.equals("ARCHIVED")?"Restore budget":"Archive budget");actions.add(()->write(()->{Budget changed=detached(raw);changed.status=raw.status.equals("ARCHIVED")?"ACTIVE":"ARCHIVED";changed.updatedAt=System.currentTimeMillis();app.model.repository.saveBudget(changed);}));
        app.kit.sheet(raw.name,labels.toArray(new String[0]),actions.toArray(new Runnable[0]));
    }
    /** The period pill, then what can be done to this period: its own plan, close or reopen, the trend. */
    private void periodBar(LinearLayout box,Budget raw,com.example.financebuddy.domain.BudgetPeriods.Period p,BudgetPeriod row,boolean actions){
        com.example.financebuddy.domain.BudgetPeriods.Period now=com.example.financebuddy.data.BudgetPeriodPlans.periodAt(raw,LocalDate.now());
        String when=now!=null&&now.equals(p)?"current period":p.end.isBefore(LocalDate.now())?"past period":"upcoming period";
        boolean closed=row!=null&&BudgetPeriod.CLOSED.equals(row.status);
        LinearLayout nav=new LinearLayout(activity);nav.setGravity(android.view.Gravity.CENTER_VERTICAL);
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(app.homeWidgets.color(com.example.financebuddy.R.color.fb_surface));bg.setCornerRadius(dp(28));nav.setBackground(bg);
        LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-1,-2);np.setMargins(0,dp(12),0,0);box.addView(nav,np);
        int offset=app.periodOffsets.getOrDefault(raw.id,0);
        ImageButton back=new ImageButton(activity);back.setImageResource(com.example.financebuddy.R.drawable.ic_k_back);back.setBackground(null);back.setContentDescription("Previous period");back.setEnabled(p.index>0);back.setAlpha(p.index>0?1f:0.35f);
        back.setOnClickListener(v->{app.periodOffsets.put(raw.id,offset-1);app.host.render();});nav.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));
        TextView label=new TextView(activity);label.setText(periodLabel(p)+"\n"+when+(closed?" · closed":row!=null?" · own plan":""));label.setGravity(android.view.Gravity.CENTER);label.setTextSize(14);
        label.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);nav.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        ImageButton next=new ImageButton(activity);next.setImageResource(com.example.financebuddy.R.drawable.ic_k_chevron);next.setBackground(null);next.setContentDescription("Next period");next.setEnabled(offset<12);next.setAlpha(offset<12?1f:0.35f);
        next.setOnClickListener(v->{app.periodOffsets.put(raw.id,offset+1);app.host.render();});nav.addView(next,new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout acts=new LinearLayout(activity);acts.setOrientation(LinearLayout.HORIZONTAL);box.addView(acts);
        if(!raw.status.equals("ARCHIVED")){
            if(closed)half(acts,"Reopen period",()->write(()->app.model.repository.reopenPeriod(raw.id,p.start.toString())));
            else{
                half(acts,"Edit this period",()->periodPlanForm(raw,p));
                if(!p.end.isAfter(LocalDate.now()))half(acts,"Close period",()->confirm("Close "+periodLabel(p)+"?","Its plan and what was spent are kept as they are now. Expenses can no longer be added to it unless you reopen it.",()->write(()->app.model.repository.closePeriod(raw.id,p.start.toString()))));
            }
        }
        half(acts,"Trend · last 6 periods",()->trend(raw));
    }
    private void half(LinearLayout row,String label,Runnable action){
        com.google.android.material.button.MaterialButton b=app.ui.outlinedButton(row,label,action);b.setTextSize(14);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(row.getChildCount()>1?dp(8):0,dp(8),0,0);b.setLayoutParams(lp);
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
        if(periods.isEmpty()){text(body,"This budget starts on "+com.example.financebuddy.ui.common.Dates.day(raw.startDate)+".",14,false,0);app.ui.showClosable("Planned vs actual",body);return;}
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
        Form f=new Form();EditText name=f.field("Budget name",old==null?"":old.name,false),description=f.extraField("Description",old==null?"":old.description,false),code=f.extraField("Currency code",old==null?app.currency:old.currency,false);
        Spinner period=f.choice("Period",Arrays.asList("WEEKLY","MONTHLY","QUARTERLY","YEARLY","CUSTOM"),old==null?"MONTHLY":old.period);
        EditText start=f.dateField("Start date",old==null?LocalDate.now().withDayOfMonth(1).toString():old.startDate),end=f.dateField("End date",old==null?LocalDate.now().with(TemporalAdjusters.lastDayOfMonth()).toString():old.endDate);
        EditText income=f.field("Planned income",old==null?"":amount(old.incomeMinor,old.currency),true),savings=f.field("Savings allocation",old==null?"0":amount(old.savingsAllocationMinor,old.currency),true),debt=f.field("Debt allocation",old==null?"0":amount(old.debtAllocationMinor,old.currency),true);
        Spinner status=f.extraChoice("Status",Arrays.asList("ACTIVE","COMPLETED"),old==null?"ACTIVE":old.status);
        CheckBox repeats=new CheckBox(activity);repeats.setText("Repeats every period (the end date then follows the calendar)");repeats.setChecked(old!=null&&old.repeats);f.body.addView(repeats);
        f.show(old==null?"Create budget":"Edit budget",()->{
            String c=currency(code);String n=required(name);LocalDate a=date(start),z=date(end);if(z.isBefore(a))throw new IllegalArgumentException("End date must follow start date");
            if(old!=null&&!c.equals(old.currency))throw new IllegalArgumentException("Create a new budget to use a different currency and preserve history");
            long inc=minor(income,c,true),sav=minor(savings,c,true),deb=minor(debt,c,true);if(add(sav,deb)>inc)throw new IllegalArgumentException("Savings and debt allocations exceed planned income");
            boolean rep=repeats.isChecked();if(rep&&period.getSelectedItem().toString().equals("CUSTOM")&&z.isBefore(a))throw new IllegalArgumentException("End date must follow start date");String last=rep?"9999-12-31":z.toString();
            if(old!=null){for(Income entry:app.data.income)if(Objects.equals(entry.budgetId,old.id)&&(entry.date.compareTo(a.toString())<0||entry.date.compareTo(last)>0))throw new IllegalArgumentException("New dates would exclude recorded income");for(LedgerTransaction entry:app.data.transactions)if(Objects.equals(entry.budgetId,old.id)&&(entry.date.compareTo(a.toString())<0||entry.date.compareTo(last)>0))throw new IllegalArgumentException("New dates would exclude recorded expenses");}Budget b=old==null?new Budget():detached(old);long allocated=add(sav,deb);for(BudgetCategory cat:app.data.categories)if(cat.budgetId==b.id)allocated=add(allocated,cat.allocationType.equals("PERCENTAGE")?percentage(inc,cat.allocationPercentBasisPoints):cat.limitMinor);if(allocated>inc)throw new IllegalArgumentException("Category limits and reserves exceed the new planned income");
            b.name=n;b.description=value(description);b.currency=c;b.period=period.getSelectedItem().toString();b.startDate=a.toString();b.endDate=z.toString();b.incomeMinor=inc;b.savingsAllocationMinor=sav;b.debtAllocationMinor=deb;b.status=status.getSelectedItem().toString();b.repeats=rep;b.updatedAt=System.currentTimeMillis();write(()->{if(old==null)app.model.repository.saveBudget(b);else app.model.repository.saveBudget(b);});
        });
    }
    /** Categories in use that have no limit in this budget yet. */
    private List<Category> unlimited(Budget b){
        List<Category> result=new ArrayList<>();
        for(Category c:app.data.globalCategories)if(Category.ACTIVE.equals(c.status)&&Categories.line(app.data.categories,b.id,c.id,null)==null)result.add(c);
        return result;
    }
    /** Nothing is ticked until the user chooses. The limits start at 0 for the user to allocate. */
    void severalCategories(Budget b,List<Category> from){
        boolean[] chosen=new boolean[from.size()];String[] names=new String[from.size()];for(int i=0;i<names.length;i++)names[i]=from.get(i).name;
        new MaterialAlertDialogBuilder(activity).setTitle("Add categories").setMultiChoiceItems(names,chosen,(d,w,on)->chosen[w]=on)
            .setPositiveButton("Add",(d,w)->{List<BudgetCategory> add=new ArrayList<>();for(int i=0;i<names.length;i++)if(chosen[i]){BudgetCategory c=new BudgetCategory();c.budgetId=b.id;c.globalCategoryId=from.get(i).id;c.name=names[i];add.add(c);}
                if(add.isEmpty())return;write(()->{for(BudgetCategory c:add)app.model.repository.saveCategory(c);});})
            .setNegativeButton("Cancel",null).show();
    }
    void categoryMenu(Budget b,BudgetCategory c){new MaterialAlertDialogBuilder(activity).setTitle(c.name).setItems(new String[]{"Edit limit","Remove from this budget"},(d,w)->{if(b.status.equals("ARCHIVED")){toast("Restore this budget before editing categories.");return;}if(w==0)categoryForm(b,c);else confirm("Remove "+c.name+" from this budget?","Only a limit with no expenses or bills can be removed, so past reports never change. The category stays in your list.",()->write(()->app.model.repository.deleteUnusedCategory(c.id)));}).show();}
    void categoryForm(Budget b,BudgetCategory old){Form f=new Form();CategorySpinner category=old!=null?null:f.add("Category",new CategorySpinner(app,"Choose a category",(Long)null));Spinner type=f.choice("Allocation",Arrays.asList("FIXED","PERCENTAGE"),old==null?"FIXED":old.allocationType);EditText limit=f.field("Amount, or percentage of planned income",old==null?"":old.allocationType.equals("PERCENTAGE")?BigDecimal.valueOf(old.allocationPercentBasisPoints,2).toPlainString():amount(old.limitMinor,b.currency),true);
        f.show(old==null?"Add category":"Limit for "+old.name,()->{Long global=old==null?category.categoryId():old.globalCategoryId;String n=old==null?category.requiredName():old.name;boolean percentage=type.getSelectedItem().toString().equals("PERCENTAGE");int basis=0;long fixed=0;if(percentage){basis=new BigDecimal(required(limit)).movePointRight(2).intValueExact();if(basis<0||basis>10000)throw new IllegalArgumentException("Percentage must be between 0 and 100");}else fixed=minor(limit,b.currency,true);long allocation=percentage?percentage(b.incomeMinor,basis):fixed;long total=add(add(b.savingsAllocationMinor,b.debtAllocationMinor),allocation);for(BudgetCategory c:app.data.categories)if(c.budgetId==b.id&&(old==null||c.id!=old.id)){if(Categories.key(c.name).equals(Categories.key(n)))throw new IllegalArgumentException(n+" already has a limit in this budget");total=add(total,categoryLimit(c,b));}if(total>b.incomeMinor)throw new IllegalArgumentException("Allocations exceed planned income. Reduce another category or increase income first.");BudgetCategory c=old==null?new BudgetCategory():detached(old);c.budgetId=b.id;c.name=n;c.globalCategoryId=global;c.allocationType=type.getSelectedItem().toString();c.limitMinor=fixed;c.allocationPercentBasisPoints=basis;c.updatedAt=System.currentTimeMillis();write(()->{if(old==null)app.model.repository.saveCategory(c);else app.model.repository.saveCategory(c);});});}
    void duplicate(Budget b){Form f=new Form();EditText name=f.field("New budget name",b.name+" copy",false),start=f.dateField("Start date",LocalDate.now().withDayOfMonth(1).toString()),end=f.dateField("End date",LocalDate.now().with(TemporalAdjusters.lastDayOfMonth()).toString());f.show("Duplicate plan",()->{String n=required(name);LocalDate a=date(start),z=date(end);if(z.isBefore(a))throw new IllegalArgumentException("Invalid date range");write(()->app.model.repository.duplicateBudget(b.id,n,a.toString(),z.toString()));});}
    void compare(Budget b){List<Budget> options=new ArrayList<>();for(Budget x:app.data.budgets)if(x.id!=b.id&&x.currency.equals(b.currency))options.add(x);if(options.isEmpty()){toast("Create another budget in "+b.currency+" to compare.");return;}String[] names=new String[options.size()];for(int i=0;i<names.length;i++)names[i]=options.get(i).name;new MaterialAlertDialogBuilder(activity).setTitle("Compare "+b.name+" with").setItems(names,(d,w)->{Budget x=options.get(w);new MaterialAlertDialogBuilder(activity).setTitle("Plan comparison · "+b.currency).setMessage(b.name+"\nPlanned: "+money(b.incomeMinor,b.currency)+"\nActual spending: "+money(budgetExpenses(b),b.currency)+"\n\n"+x.name+"\nPlanned: "+money(x.incomeMinor,x.currency)+"\nActual spending: "+money(budgetExpenses(x),x.currency)+"\n\nActual spending difference: "+money(budgetExpenses(b)-budgetExpenses(x),b.currency)).setPositiveButton("Done",null).show();}).show();}

}
