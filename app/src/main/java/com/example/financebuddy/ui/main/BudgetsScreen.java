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
    public void budgetCard(Budget b,boolean actions){
        LinearLayout box=card();box.setTag(b.currency);text(box,b.name,20,true,0);text(box,b.status+" · "+b.currency+" · "+b.startDate+" to "+b.endDate,12,false,muted());if(!b.description.isEmpty())text(box,b.description,14,false,muted());
        long expenses=budgetExpenses(b),in=budgetIncome(b),reserved=add(b.savingsAllocationMinor,b.debtAllocationMinor);
        stat(box,"Planned income",b.incomeMinor,GREEN);stat(box,"Recorded income",in,GREEN);stat(box,"Spent",expenses,expenses>b.incomeMinor?RED:0);
        stat(box,"Plan remaining after spending & reserves",subtract(subtract(b.incomeMinor,expenses),reserved),subtract(subtract(b.incomeMinor,expenses),reserved)<0?RED:GREEN);
        progress(box,expenses,b.incomeMinor,b.name+" spending of planned income");text(box,percent(expenses,b.incomeMinor)+"% of planned income spent",12,false,muted());
        if(actions){
            for(BudgetCategory c:app.data.categories)if(c.budgetId==b.id){long limit=categoryLimit(c,b),spent=categorySpent(c,b);TextView label=text(box,c.name+" · "+money(spent,b.currency)+" / "+money(limit,b.currency)+(c.allocationType.equals("PERCENTAGE")?" ("+BigDecimal.valueOf(c.allocationPercentBasisPoints,2)+"%)":""),14,false,spent>limit?RED:0);progress(box,spent,limit,c.name+" spent of limit");label.setOnClickListener(v->categoryMenu(b,c));com.example.financebuddy.ui.common.A11y.onTap(label,"edit or delete "+c.name);}
            if(!b.status.equals("ARCHIVED")){List<String> have=new ArrayList<>();for(BudgetCategory c:app.data.categories)if(c.budgetId==b.id)have.add(c.name);List<String> missing=com.example.financebuddy.ui.planner.Presets.missingStarters(have);if(!missing.isEmpty())button(box,"Add starter categories",()->starterCategories(b,missing));}
            button(box,"Manage categories",()->{if(b.status.equals("ARCHIVED")){toast("Archived budgets are read-only. Restore it to make changes.");return;}categoryForm(b,null);});
            button(box,"Budget options",()->new MaterialAlertDialogBuilder(activity).setTitle(b.name).setItems(new String[]{"Edit budget","Duplicate as a new plan","Compare with another budget",b.status.equals("ARCHIVED")?"Restore budget":"Archive budget"},(d,w)->{switch(w){case 0:budgetForm(b);break;case 1:duplicate(b);break;case 2:compare(b);break;case 3:write(()->{Budget changed=detached(b);changed.status=b.status.equals("ARCHIVED")?"ACTIVE":"ARCHIVED";changed.updatedAt=System.currentTimeMillis();app.model.repository.saveBudget(changed);});break;}}).show());
        }
    }
    public void budgetForm(Budget old){
        if(old!=null&&old.status.equals("ARCHIVED")){toast("Restore this budget before editing.");return;}
        Form f=new Form();EditText name=f.field("Budget name",old==null?"":old.name,false),description=f.field("Description",old==null?"":old.description,false),code=f.field("Currency code",old==null?app.currency:old.currency,false);
        Spinner period=f.choice("Period",Arrays.asList("WEEKLY","MONTHLY","QUARTERLY","YEARLY","CUSTOM"),old==null?"MONTHLY":old.period);
        EditText start=f.field("Start date (YYYY-MM-DD)",old==null?LocalDate.now().withDayOfMonth(1).toString():old.startDate,false),end=f.field("End date (YYYY-MM-DD)",old==null?LocalDate.now().with(TemporalAdjusters.lastDayOfMonth()).toString():old.endDate,false);
        EditText income=f.field("Planned income",old==null?"":amount(old.incomeMinor,old.currency),true),savings=f.field("Savings allocation",old==null?"0":amount(old.savingsAllocationMinor,old.currency),true),debt=f.field("Debt allocation",old==null?"0":amount(old.debtAllocationMinor,old.currency),true);
        Spinner status=f.choice("Status",Arrays.asList("ACTIVE","COMPLETED"),old==null?"ACTIVE":old.status);
        f.show(old==null?"Create budget":"Edit budget",()->{
            String c=currency(code);String n=required(name);LocalDate a=date(start),z=date(end);if(z.isBefore(a))throw new IllegalArgumentException("End date must follow start date");
            if(old!=null&&!c.equals(old.currency))throw new IllegalArgumentException("Create a new budget to use a different currency and preserve history");
            long inc=minor(income,c,true),sav=minor(savings,c,true),deb=minor(debt,c,true);if(add(sav,deb)>inc)throw new IllegalArgumentException("Savings and debt allocations exceed planned income");
            if(old!=null){for(Income entry:app.data.income)if(Objects.equals(entry.budgetId,old.id)&&(entry.date.compareTo(a.toString())<0||entry.date.compareTo(z.toString())>0))throw new IllegalArgumentException("New dates would exclude recorded income");for(LedgerTransaction entry:app.data.transactions)if(Objects.equals(entry.budgetId,old.id)&&(entry.date.compareTo(a.toString())<0||entry.date.compareTo(z.toString())>0))throw new IllegalArgumentException("New dates would exclude recorded expenses");}Budget b=old==null?new Budget():detached(old);long allocated=add(sav,deb);for(BudgetCategory cat:app.data.categories)if(cat.budgetId==b.id)allocated=add(allocated,cat.allocationType.equals("PERCENTAGE")?percentage(inc,cat.allocationPercentBasisPoints):cat.limitMinor);if(allocated>inc)throw new IllegalArgumentException("Category limits and reserves exceed the new planned income");
            b.name=n;b.description=value(description);b.currency=c;b.period=period.getSelectedItem().toString();b.startDate=a.toString();b.endDate=z.toString();b.incomeMinor=inc;b.savingsAllocationMinor=sav;b.debtAllocationMinor=deb;b.status=status.getSelectedItem().toString();b.updatedAt=System.currentTimeMillis();write(()->{if(old==null)app.model.repository.saveBudget(b);else app.model.repository.saveBudget(b);});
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
