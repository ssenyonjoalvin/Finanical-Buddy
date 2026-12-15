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
import com.example.financebuddy.ui.common.MaterialForm;
import com.example.financebuddy.ui.common.Ui;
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
    private final Ui ui = new Ui(this);
    private ActivityMainBinding binding;
    private FinanceViewModel model;
    private ScenarioViewModel scenarioModel;
    private ScenarioScreen scenarioScreen;
    private FinanceViewModel.State data = new FinanceViewModel.State();
    private int screen = 0;
    private String currency = "UGX", period = "This month", query = "";
    private LocalDate customStart = LocalDate.now().withDayOfMonth(1), customEnd = LocalDate.now();
    private boolean backupExport;
    private boolean authenticationPending;
    private int GREEN = 0xff167354, RED = 0xffbb3535, ORANGE = 0xff9a5b10;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        AppCompatDelegate.setDefaultNightMode(getPreferences(MODE_PRIVATE).getInt("theme",AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM));
        if((getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES){GREEN=0xff74ddb0;RED=0xffffb4ab;ORANGE=0xffffc17d;}
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        AppSecurity.applyWindowProtection(this);
        currency = getPreferences(MODE_PRIVATE).getString("currency", "UGX");
        if(saved!=null){screen=saved.getInt("screen",0);currency=saved.getString("currency",currency);period=saved.getString("period","This month");query=saved.getString("query","");customStart=LocalDate.parse(saved.getString("customStart",customStart.toString()));customEnd=LocalDate.parse(saved.getString("customEnd",customEnd.toString()));}
        String[] labels = {"Overview", "Budgets", "Activity", "Goals", "More"};
        int[] icons = {android.R.drawable.ic_menu_view, android.R.drawable.ic_menu_agenda,
                android.R.drawable.ic_menu_sort_by_size, android.R.drawable.ic_menu_compass, android.R.drawable.ic_menu_manage};
        for (int i=0;i<labels.length;i++) binding.navigation.getMenu().add(0, i+1, i, labels[i]).setIcon(icons[i]);
        binding.navigation.setLabelVisibilityMode(1);
        binding.navigation.setSelectedItemId(Math.min(5,screen+1));
        binding.navigation.setOnItemSelectedListener(item -> { screen = item.getItemId()-1; query=""; render(); return true; });
        binding.addButton.setOnClickListener(v -> { if(screen==7&&scenarioScreen!=null)scenarioScreen.createPlan();else quickAdd(); });
        model = new ViewModelProvider(this).get(FinanceViewModel.class);
        scenarioModel = new ViewModelProvider(this).get(ScenarioViewModel.class);
        scenarioScreen = new ScenarioScreen(this, binding.content, scenarioModel, currency);
        scenarioModel.changes.observe(this, ignored -> { if (screen == 7) scenarioScreen.refresh(); });
        scenarioModel.message.observe(this, message -> { if (message != null) { toast(message); scenarioModel.message.setValue(null); } });
        model.state.observe(this, state -> { data = state; render(); });
        ScheduledFinanceWorker.ensureScheduled(this);
        ScheduledFinanceWorker.runNow(this);
    }
    @Override protected void onResume(){super.onResume();if(authenticationPending)return;if(AppSecurity.needsAuthentication(this)){binding.getRoot().setVisibility(View.INVISIBLE);authenticationPending=true;AppSecurity.authenticate(this);}else binding.getRoot().setVisibility(View.VISIBLE);}
    @Override protected void onStop(){super.onStop();if(!authenticationPending)AppSecurity.onBackgrounded(this);}
    @Override protected void onSaveInstanceState(Bundle saved){super.onSaveInstanceState(saved);saved.putInt("screen",screen);saved.putString("currency",currency);saved.putString("period",period);saved.putString("query",query);saved.putString("customStart",customStart.toString());saved.putString("customEnd",customEnd.toString());}

    private void render() {
        binding.content.removeAllViews();
        try{switch (screen) { case 1: budgets(); break; case 2: transactions(); break; case 3: goals(); break;
            case 4: more(); button(binding.content,"Scenario Planner",()->{screen=7;render();}); securityAndBackup(); break; case 5: debts(); break; case 6: schedules(); break; case 7: if(scenarioScreen!=null)scenarioScreen.render(); break; case 8: wallets(); break; default: dashboard(); }
        }catch(ArithmeticException e){text(binding.content,"These amounts exceed the supported calculation range. Review your records in Activity and correct the affected amounts.",16,true,RED);}
    }
    private void dashboard() {
        heading("Your money, in focus", "A clear view of what comes in, goes out, and moves you forward.");
        filters();
        long income=0, expenses=0, savingsFlow=0, debtFlow=0, saved=0, debt=0;
        for (Income i:data.income) if (matches(i.currency,i.date)) income=add(income,i.amountMinor);
        for (LedgerTransaction t:data.transactions) if (matches(t.currency,t.date)) expenses=add(expenses,t.amountMinor);
        for (SavingsContribution c:data.contributions) if (matches(c.currency,c.date)) savingsFlow=add(savingsFlow,c.amountMinor);
        for (DebtPayment p:data.payments) if (matches(p.currency,p.date)) debtFlow=add(debtFlow,p.amountMinor);
        for (SavingsGoal g:data.goals) if(g.currency.equals(currency)) saved=add(saved,g.currentMinor);
        for (Debt d:data.debts) if(d.currency.equals(currency)) debt=add(debt,d.outstandingMinor);
        long available=BudgetCalculations.actualAvailable(income,expenses,savingsFlow,debtFlow);
        LinearLayout hero=card();
        text(hero,"AVAILABLE CASH · "+currency,12,true,GREEN);
        text(hero,money(available,currency),34,true,available<0?RED:GREEN);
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
        for(Budget b:data.budgets) if(b.currency.equals(currency)&&b.status.equals("ACTIVE")) { budgetCard(b,false); hasBudget=true; }
        if(!hasBudget) empty("Build your first budget", "Give each part of your income a purpose.","Create budget",()->budgetForm(null));
        section("Spending by category");
        LinearLayout spending=card(); boolean any=false;
        for(BudgetCategory c:data.categories) {
            long total=0;
            for(LedgerTransaction t:data.transactions) if(t.categoryId!=null&&t.categoryId==c.id&&matches(t.currency,t.date)) total=add(total,t.amountMinor);
            if(total>0) { bar(spending,c.name,total,Math.max(1,expenses),GREEN); any=true; }
        }
        long uncategorized=0;
        for(LedgerTransaction t:data.transactions) if(t.categoryId==null&&matches(t.currency,t.date)) uncategorized=add(uncategorized,t.amountMinor);
        if(uncategorized>0) {bar(spending,"Uncategorized",uncategorized,Math.max(1,expenses),ORANGE);any=true;}
        if(!any) text(spending,"Your spending breakdown appears as you record expenses.",14,false,muted());
        section("Insights");
        LinearLayout insights=card(); boolean found=false;
        for(Budget b:data.budgets) if(b.currency.equals(currency)&&b.status.equals("ACTIVE")) for(BudgetCategory c:data.categories) if(c.budgetId==b.id) {
            long spent=categorySpent(c,b), limit=categoryLimit(c,b);
            if(limit>0&&spent*1.0/limit>=0.8) {text(insights,c.name+": "+percent(spent,limit)+"% used. "+(spent>limit?"Review this category and reallocate funds.":"Keep an eye on spending until "+b.endDate+"."),14,false,spent>limit?RED:ORANGE);found=true;}
        }
        if(income>0) {text(insights,"Your savings transfer rate is "+percent(savingsFlow,income)+"% of recorded income this period.",14,false,GREEN);found=true;}
        if(available<0) {text(insights,"Recorded outflows exceed income by "+money(-available,currency)+". Review upcoming payments before spending more.",14,false,RED);found=true;}
        long days=java.time.temporal.ChronoUnit.DAYS.between(rangeStart(),rangeEnd())+1;String priorStart=rangeStart().minusDays(days).toString(),priorEnd=rangeStart().minusDays(1).toString();long priorExpenses=0;for(LedgerTransaction t:data.transactions)if(t.currency.equals(currency)&&t.date.compareTo(priorStart)>=0&&t.date.compareTo(priorEnd)<=0)priorExpenses=add(priorExpenses,t.amountMinor);String change=FinancialAnalytics.spendingChangeInsight(expenses,priorExpenses,currency);if(!change.isEmpty()){text(insights,change+" Compared with "+priorStart+" to "+priorEnd+".",14,false,muted());found=true;}
        if(period.equals("This month")&&(income>0||expenses>0)){monthEndInsight(insights,income,expenses,savingsFlow,debtFlow);found=true;}
        if(!found) text(insights,"Record income and expenses to reveal useful patterns in your own data.",14,false,muted());
        section("Upcoming payments"); upcoming();
        section("Recent activity");
        List<LedgerTransaction> recent=new ArrayList<>();
        for(LedgerTransaction t:data.transactions) if(matches(t.currency,t.date)) recent.add(t);
        recent.sort((a,b)->b.date.compareTo(a.date));
        for(int n=0;n<Math.min(4,recent.size());n++) expenseCard(recent.get(n));
        if(recent.isEmpty()) text(binding.content,"No expenses in this period.",14,false,muted());
    }

    private void filters() {
        LinearLayout row=new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); binding.content.addView(row);
        Spinner p=spinner(row,Arrays.asList("This week","This month","Last month","Last three months","Custom range"),period);
        Spinner c=spinner(row,currencies(),currency);
        p.setOnItemSelectedListener(new SimpleSelected(){public void selected(int pos){String next=p.getSelectedItem().toString();if(!next.equals(period)){period=next;if(next.equals("Custom range"))dateRange();else render();}}});
        c.setOnItemSelectedListener(new SimpleSelected(){public void selected(int pos){String next=c.getSelectedItem().toString();if(!next.equals(currency)){currency=next;getPreferences(MODE_PRIVATE).edit().putString("currency",currency).apply();render();}}});
        text(binding.content,rangeStart()+" — "+rangeEnd()+" · "+currency,12,false,muted());
    }
    private List<String> currencies(){Set<String> codes=new TreeSet<>();codes.add(currency);codes.add("UGX");codes.add("USD");codes.add("KES");codes.add("EUR");codes.add("GBP");for(Budget b:data.budgets)codes.add(b.currency);for(Income i:data.income)codes.add(i.currency);for(LedgerTransaction t:data.transactions)codes.add(t.currency);for(Debt d:data.debts)codes.add(d.currency);for(SavingsGoal g:data.goals)codes.add(g.currency);return new ArrayList<>(codes);}
    private void dateRange(){Form f=new Form();EditText start=f.field("Start date (YYYY-MM-DD)",customStart.toString(),false),end=f.field("End date (YYYY-MM-DD)",customEnd.toString(),false);f.show("Select dates",()->{LocalDate a=date(start),b=date(end);if(b.isBefore(a))throw new IllegalArgumentException("End date must follow start date");customStart=a;customEnd=b;render();});}
    private LocalDate rangeStart(){LocalDate now=LocalDate.now();switch(period){case "This week":return now.minusDays(now.getDayOfWeek().getValue()-1);case "Last month":return now.minusMonths(1).withDayOfMonth(1);case "Last three months":return now.minusMonths(2).withDayOfMonth(1);case "Custom range":return customStart;default:return now.withDayOfMonth(1);}}
    private LocalDate rangeEnd(){LocalDate now=LocalDate.now();if(period.equals("Last month"))return now.minusMonths(1).with(TemporalAdjusters.lastDayOfMonth());if(period.equals("Custom range"))return customEnd;return now;}
    private boolean matches(String c,String date){return currency.equals(c)&&date.compareTo(rangeStart().toString())>=0&&date.compareTo(rangeEnd().toString())<=0;}

    private void budgets(){heading("Make room for what matters","Independent plans for every season of your life.");button(binding.content,"+ Create budget",()->budgetForm(null));if(data.budgets.isEmpty())empty("A fresh start","Create a plan with your own categories and amounts.","Create budget",()->budgetForm(null));for(Budget b:data.budgets)budgetCard(b,true);}
    private void budgetCard(Budget b,boolean actions){
        LinearLayout box=card();box.setTag(b.currency);text(box,b.name,20,true,0);text(box,b.status+" · "+b.currency+" · "+b.startDate+" to "+b.endDate,12,false,muted());if(!b.description.isEmpty())text(box,b.description,14,false,muted());
        long expenses=budgetExpenses(b),in=budgetIncome(b),reserved=add(b.savingsAllocationMinor,b.debtAllocationMinor);
        stat(box,"Planned income",b.incomeMinor,GREEN);stat(box,"Recorded income",in,GREEN);stat(box,"Spent",expenses,expenses>b.incomeMinor?RED:0);
        stat(box,"Plan remaining after spending & reserves",subtract(subtract(b.incomeMinor,expenses),reserved),subtract(subtract(b.incomeMinor,expenses),reserved)<0?RED:GREEN);
        progress(box,expenses,b.incomeMinor);text(box,percent(expenses,b.incomeMinor)+"% of planned income spent",12,false,muted());
        if(actions){
            for(BudgetCategory c:data.categories)if(c.budgetId==b.id){long limit=categoryLimit(c,b),spent=categorySpent(c,b);TextView label=text(box,c.name+" · "+money(spent,b.currency)+" / "+money(limit,b.currency)+(c.allocationType.equals("PERCENTAGE")?" ("+BigDecimal.valueOf(c.allocationPercentBasisPoints,2)+"%)":""),14,false,spent>limit?RED:0);progress(box,spent,limit);label.setOnClickListener(v->categoryMenu(b,c));label.setContentDescription(c.name+". Tap to edit category");}
            button(box,"Manage categories",()->{if(b.status.equals("ARCHIVED")){toast("Archived budgets are read-only. Restore it to make changes.");return;}categoryForm(b,null);});
            button(box,"Budget options",()->new MaterialAlertDialogBuilder(this).setTitle(b.name).setItems(new String[]{"Edit budget","Duplicate as a new plan","Compare with another budget",b.status.equals("ARCHIVED")?"Restore budget":"Archive budget"},(d,w)->{switch(w){case 0:budgetForm(b);break;case 1:duplicate(b);break;case 2:compare(b);break;case 3:write(()->{Budget changed=detached(b);changed.status=b.status.equals("ARCHIVED")?"ACTIVE":"ARCHIVED";changed.updatedAt=System.currentTimeMillis();model.repository.saveBudget(changed);});break;}}).show());
        }
    }
    private void budgetForm(Budget old){
        if(old!=null&&old.status.equals("ARCHIVED")){toast("Restore this budget before editing.");return;}
        Form f=new Form();EditText name=f.field("Budget name",old==null?"":old.name,false),description=f.field("Description",old==null?"":old.description,false),code=f.field("Currency code",old==null?currency:old.currency,false);
        Spinner period=f.choice("Period",Arrays.asList("WEEKLY","MONTHLY","QUARTERLY","YEARLY","CUSTOM"),old==null?"MONTHLY":old.period);
        EditText start=f.field("Start date (YYYY-MM-DD)",old==null?LocalDate.now().withDayOfMonth(1).toString():old.startDate,false),end=f.field("End date (YYYY-MM-DD)",old==null?LocalDate.now().with(TemporalAdjusters.lastDayOfMonth()).toString():old.endDate,false);
        EditText income=f.field("Planned income",old==null?"":amount(old.incomeMinor,old.currency),true),savings=f.field("Savings allocation",old==null?"0":amount(old.savingsAllocationMinor,old.currency),true),debt=f.field("Debt allocation",old==null?"0":amount(old.debtAllocationMinor,old.currency),true);
        Spinner status=f.choice("Status",Arrays.asList("ACTIVE","COMPLETED"),old==null?"ACTIVE":old.status);
        f.show(old==null?"Create budget":"Edit budget",()->{
            String c=currency(code);String n=required(name);LocalDate a=date(start),z=date(end);if(z.isBefore(a))throw new IllegalArgumentException("End date must follow start date");
            if(old!=null&&!c.equals(old.currency))throw new IllegalArgumentException("Create a new budget to use a different currency and preserve history");
            long inc=minor(income,c,true),sav=minor(savings,c,true),deb=minor(debt,c,true);if(add(sav,deb)>inc)throw new IllegalArgumentException("Savings and debt allocations exceed planned income");
            if(old!=null){for(Income entry:data.income)if(Objects.equals(entry.budgetId,old.id)&&(entry.date.compareTo(a.toString())<0||entry.date.compareTo(z.toString())>0))throw new IllegalArgumentException("New dates would exclude recorded income");for(LedgerTransaction entry:data.transactions)if(Objects.equals(entry.budgetId,old.id)&&(entry.date.compareTo(a.toString())<0||entry.date.compareTo(z.toString())>0))throw new IllegalArgumentException("New dates would exclude recorded expenses");}Budget b=old==null?new Budget():detached(old);long allocated=add(sav,deb);for(BudgetCategory cat:data.categories)if(cat.budgetId==b.id)allocated=add(allocated,cat.allocationType.equals("PERCENTAGE")?percentage(inc,cat.allocationPercentBasisPoints):cat.limitMinor);if(allocated>inc)throw new IllegalArgumentException("Category limits and reserves exceed the new planned income");
            b.name=n;b.description=value(description);b.currency=c;b.period=period.getSelectedItem().toString();b.startDate=a.toString();b.endDate=z.toString();b.incomeMinor=inc;b.savingsAllocationMinor=sav;b.debtAllocationMinor=deb;b.status=status.getSelectedItem().toString();b.updatedAt=System.currentTimeMillis();write(()->{if(old==null)model.repository.saveBudget(b);else model.repository.saveBudget(b);});
        });
    }
    private void categoryMenu(Budget b,BudgetCategory c){new MaterialAlertDialogBuilder(this).setTitle(c.name).setItems(new String[]{"Edit allocation","Delete category"},(d,w)->{if(b.status.equals("ARCHIVED")){toast("Restore this budget before editing categories.");return;}if(w==0)categoryForm(b,c);else confirm("Delete category?","Only categories with no expenses or schedules can be deleted, so past reports never change.",()->write(()->model.repository.deleteUnusedCategory(c.id)));}).show();}
    private void categoryForm(Budget b,BudgetCategory old){Form f=new Form();EditText name=f.field("Category name",old==null?"":old.name,false);Spinner type=f.choice("Allocation",Arrays.asList("FIXED","PERCENTAGE"),old==null?"FIXED":old.allocationType);EditText limit=f.field("Amount, or percentage of planned income",old==null?"":old.allocationType.equals("PERCENTAGE")?BigDecimal.valueOf(old.allocationPercentBasisPoints,2).toPlainString():amount(old.limitMinor,b.currency),true);
        f.show(old==null?"Add category":"Edit category",()->{String n=required(name);boolean percentage=type.getSelectedItem().toString().equals("PERCENTAGE");int basis=0;long fixed=0;if(percentage){basis=new BigDecimal(required(limit)).movePointRight(2).intValueExact();if(basis<0||basis>10000)throw new IllegalArgumentException("Percentage must be between 0 and 100");}else fixed=minor(limit,b.currency,true);long allocation=percentage?percentage(b.incomeMinor,basis):fixed;long total=add(add(b.savingsAllocationMinor,b.debtAllocationMinor),allocation);for(BudgetCategory c:data.categories)if(c.budgetId==b.id&&(old==null||c.id!=old.id)){if(c.name.equalsIgnoreCase(n))throw new IllegalArgumentException("This category already exists");total=add(total,categoryLimit(c,b));}if(total>b.incomeMinor)throw new IllegalArgumentException("Allocations exceed planned income. Reduce another category or increase income first.");BudgetCategory c=old==null?new BudgetCategory():detached(old);c.budgetId=b.id;c.name=n;c.allocationType=type.getSelectedItem().toString();c.limitMinor=fixed;c.allocationPercentBasisPoints=basis;c.updatedAt=System.currentTimeMillis();write(()->{if(old==null)model.repository.saveCategory(c);else model.repository.saveCategory(c);});});}
    private void duplicate(Budget b){Form f=new Form();EditText name=f.field("New budget name",b.name+" copy",false),start=f.field("Start date (YYYY-MM-DD)",LocalDate.now().withDayOfMonth(1).toString(),false),end=f.field("End date (YYYY-MM-DD)",LocalDate.now().with(TemporalAdjusters.lastDayOfMonth()).toString(),false);f.show("Duplicate plan",()->{String n=required(name);LocalDate a=date(start),z=date(end);if(z.isBefore(a))throw new IllegalArgumentException("Invalid date range");write(()->model.repository.duplicateBudget(b.id,n,a.toString(),z.toString()));});}
    private void compare(Budget b){List<Budget> options=new ArrayList<>();for(Budget x:data.budgets)if(x.id!=b.id&&x.currency.equals(b.currency))options.add(x);if(options.isEmpty()){toast("Create another budget in "+b.currency+" to compare.");return;}String[] names=new String[options.size()];for(int i=0;i<names.length;i++)names[i]=options.get(i).name;new MaterialAlertDialogBuilder(this).setTitle("Compare "+b.name+" with").setItems(names,(d,w)->{Budget x=options.get(w);new MaterialAlertDialogBuilder(this).setTitle("Plan comparison · "+b.currency).setMessage(b.name+"\nPlanned: "+money(b.incomeMinor,b.currency)+"\nActual spending: "+money(budgetExpenses(b),b.currency)+"\n\n"+x.name+"\nPlanned: "+money(x.incomeMinor,x.currency)+"\nActual spending: "+money(budgetExpenses(x),x.currency)+"\n\nActual spending difference: "+money(budgetExpenses(b)-budgetExpenses(x),b.currency)).setPositiveButton("Done",null).show();}).show();}

    private void transactions(){heading("Everyday activity","Small entries. A clearer financial picture.");filters();LinearLayout actions=new LinearLayout(this);binding.content.addView(actions);button(actions,"+ Expense",()->expenseForm(null));button(actions,"+ Income",()->incomeForm(null));button(binding.content,"Allocate income across budgets",this::splitIncomeForm);int voided=data.voidedTransactions.size()+data.voidedIncome.size();if(voided>0)button(binding.content,"Voided entries ("+voided+") · history only",this::voidedEntries);
        EditText search=new EditText(this);search.setSingleLine();search.setHint("Search descriptions, sources or categories");search.setText(query);binding.content.addView(search);LinearLayout list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);binding.content.addView(list);fillTransactions(list);search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int st,int before,int count){query=s.toString();fillTransactions(list);}public void afterTextChanged(Editable e){}});
    }
    private void fillTransactions(LinearLayout list){list.removeAllViews();List<ActivityRow> rows=new ArrayList<>();for(Income i:data.income)if(matches(i.currency,i.date)&&(i.source+" "+i.notes).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))rows.add(new ActivityRow(i.date,()->incomeCard(list,i)));for(LedgerTransaction t:data.transactions)if(matches(t.currency,t.date)&&(t.description+" "+t.notes+" "+categoryName(t.categoryId)).toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))rows.add(new ActivityRow(t.date,()->expenseCard(list,t)));rows.sort((a,b)->b.date.compareTo(a.date));for(ActivityRow row:rows)row.show.run();if(rows.isEmpty())text(list,"No matching activity. Add income or an expense to get started.",15,false,muted());}
    private static class ActivityRow{String date;Runnable show;ActivityRow(String d,Runnable r){date=d;show=r;}}
    private void expenseCard(LedgerTransaction t){expenseCard(binding.content,t);}
    private void expenseCard(LinearLayout parent,LedgerTransaction t){LinearLayout box=card(parent);text(box,t.description.isEmpty()?categoryName(t.categoryId):t.description,16,true,0);text(box,"− "+money(t.amountMinor,t.currency),20,true,RED);text(box,t.date+" · "+t.paymentMethod+" · "+categoryName(t.categoryId)+" · "+budgetName(t.budgetId),12,false,muted());if(!t.notes.isEmpty())text(box,t.notes,13,false,muted());box.setOnClickListener(v->new MaterialAlertDialogBuilder(this).setTitle("Expense options").setItems(new String[]{"Edit expense","Void expense"},(d,w)->{if(w==0)expenseForm(t);else voidForm("expense",reason->model.repository.voidTransaction(t.id,reason));}).show());}
    private void incomeCard(LinearLayout parent,Income i){LinearLayout box=card(parent);text(box,i.source,16,true,0);text(box,"+ "+money(i.amountMinor,i.currency),20,true,GREEN);text(box,i.date+" · "+i.frequency+" · "+budgetName(i.budgetId),12,false,muted());box.setOnClickListener(v->new MaterialAlertDialogBuilder(this).setTitle("Income options").setItems(new String[]{"Edit income","Void income"},(d,w)->{if(w==0)incomeForm(i);else voidForm("income",reason->model.repository.voidIncome(i.id,reason));}).show());}
    private void expenseForm(LedgerTransaction old){Form f=new Form();EditText amount=f.field("Amount",old==null?"":amount(old.amountMinor,old.currency),true),code=f.field("Currency code",old==null?currency:old.currency,false),description=f.field("Description",old==null?"":old.description,false),date=f.field("Transaction date (YYYY-MM-DD)",old==null?LocalDate.now().toString():old.date,false);List<Budget> budgets=editableBudgets(old==null?null:old.budgetId);Spinner budget=f.choice("Budget",budgetNames(budgets),selectedBudget(old==null?null:old.budgetId,budgets));List<BudgetCategory> categories=new ArrayList<>();Spinner category=f.choice("Category",Collections.singletonList("Uncategorized"),"Uncategorized");Runnable updateCategories=()->{categories.clear();Budget chosen=budget.getSelectedItemPosition()==0?null:budgets.get(budget.getSelectedItemPosition()-1);List<String> labels=new ArrayList<>();labels.add("Uncategorized");for(BudgetCategory c:data.categories)if(chosen!=null&&c.budgetId==chosen.id){categories.add(c);labels.add(c.name);}category.setAdapter(adapter(labels));if(old!=null&&old.categoryId!=null)for(int j=0;j<categories.size();j++)if(categories.get(j).id==old.categoryId)category.setSelection(j+1);};budget.setOnItemSelectedListener(new SimpleSelected(){public void selected(int p){updateCategories.run();}});updateCategories.run();Spinner method=f.choice("Payment method",Arrays.asList("Cash","Mobile Money","Bank transfer","Debit card","Other"),old==null?"Cash":old.paymentMethod);List<Account> expenseWallets=walletChoices(old==null?null:old.accountId);Spinner wallet=f.choice("Wallet (a chosen wallet sets the payment method)",walletLabels(expenseWallets,"Match payment method"),walletLabel(old==null?null:old.accountId,expenseWallets,"Match payment method"));EditText notes=f.field("Notes",old==null?"":old.notes,false);CheckBox recurring=new CheckBox(this);recurring.setText("Mark as recurring expense (manual entry)");recurring.setChecked(old!=null&&old.recurring);f.body.addView(recurring);
        f.show(old==null?"Record expense":"Edit expense",()->{String c=currency(code),desc=required(description),day=actualDate(date).toString();long value=minor(amount,c,false);Budget chosen=budget.getSelectedItemPosition()==0?null:budgets.get(budget.getSelectedItemPosition()-1);BudgetCategory selected=category.getSelectedItemPosition()==0?null:categories.get(category.getSelectedItemPosition()-1);if(chosen!=null){if(chosen.status.equals("ARCHIVED"))throw new IllegalArgumentException("Archived budgets are read-only");if(!chosen.currency.equals(c))throw new IllegalArgumentException("Expense and budget currencies must match");if(day.compareTo(chosen.startDate)<0||day.compareTo(chosen.endDate)>0)throw new IllegalArgumentException("Transaction date must fall within the budget period");}LedgerTransaction t=old==null?new LedgerTransaction():detached(old);long previous=old==null?0:old.amountMinor;Runnable save=()->{t.amountMinor=value;t.currency=c;t.description=desc;t.date=day;t.budgetId=chosen==null?null:chosen.id;t.categoryId=selected==null?null:selected.id;t.paymentMethod=method.getSelectedItem().toString();t.accountId=chosenWallet(wallet,expenseWallets);t.notes=MainActivity.this.value(notes);t.recurring=recurring.isChecked();t.updatedAt=System.currentTimeMillis();write(()->{model.repository.saveTransaction(t);});};boolean warn=chosen!=null&&(budgetExpenses(chosen)-(old!=null&&Objects.equals(old.budgetId,chosen.id)?previous:0)+value+chosen.savingsAllocationMinor+chosen.debtAllocationMinor>chosen.incomeMinor);if(selected!=null&&categorySpent(selected,chosen)-(old!=null&&Objects.equals(old.categoryId,selected.id)?previous:0)+value>categoryLimit(selected,chosen))warn=true;if(value>cashBeforeExpense(c,day,old))warn=true;if(warn)confirm("This expense exceeds your plan or recorded funds","You can still record a genuine expense. Review your income and consider reallocating your budget afterwards.",save);else save.run();});
    }
    private void incomeForm(Income old){Form f=new Form();EditText amount=f.field("Amount",old==null?"":amount(old.amountMinor,old.currency),true),code=f.field("Currency code",old==null?currency:old.currency,false),source=f.field("Income source",old==null?"":old.source,false),date=f.field("Date received (YYYY-MM-DD)",old==null?LocalDate.now().toString():old.date,false);List<Budget> budgets=editableBudgets(old==null?null:old.budgetId);Spinner budget=f.choice("Allocate to budget (optional)",budgetNames(budgets),selectedBudget(old==null?null:old.budgetId,budgets));Spinner frequency=f.choice("Frequency",Arrays.asList("ONCE","DAILY","WEEKLY","MONTHLY","YEARLY"),old==null?"ONCE":old.frequency);f.note("Frequency describes this income. Future payments are recorded when received.");List<Account> incomeWallets=walletChoices(old==null?null:old.accountId);Spinner wallet=f.choice("Received into",walletLabels(incomeWallets,"Cash (automatic)"),walletLabel(old==null?null:old.accountId,incomeWallets,"Cash (automatic)"));EditText notes=f.field("Notes",old==null?"":old.notes,false);f.show(old==null?"Record income":"Edit income",()->{String c=currency(code),s=required(source),day=actualDate(date).toString();long value=minor(amount,c,false);Budget b=budget.getSelectedItemPosition()==0?null:budgets.get(budget.getSelectedItemPosition()-1);if(b!=null&&(!b.currency.equals(c)||b.status.equals("ARCHIVED")))throw new IllegalArgumentException("Choose an active budget in the same currency");if(b!=null&&(day.compareTo(b.startDate)<0||day.compareTo(b.endDate)>0))throw new IllegalArgumentException("Income date must fall within the budget period");Income i=old==null?new Income():detached(old);i.amountMinor=value;i.currency=c;i.source=s;i.date=day;i.budgetId=b==null?null:b.id;i.frequency=frequency.getSelectedItem().toString();i.notes=value(notes);i.accountId=chosenWallet(wallet,incomeWallets);i.updatedAt=System.currentTimeMillis();write(()->{model.repository.saveIncome(i);});});}
    private void splitIncomeForm(){
        Form f=new Form();String code=currency;f.note("Allocate one received income across active "+code+" budgets. Only the allocated parts are recorded, so the total is counted once.");EditText source=f.field("Income source","",false),total=f.field("Total received ("+code+")","",true),day=f.field("Date received (YYYY-MM-DD)",LocalDate.now().toString(),false);
        List<Budget> budgets=new ArrayList<>();List<EditText> allocations=new ArrayList<>();for(Budget b:data.budgets)if(b.status.equals("ACTIVE")&&b.currency.equals(code)){budgets.add(b);allocations.add(f.field("Allocate to "+b.name,"0",true));}EditText unallocated=f.field("Keep outside budgets","0",true),notes=f.field("Notes","",false);
        f.show("Allocate income across budgets",()->{String name=required(source),date=actualDate(day).toString();long received=minor(total,code,false),sum=0;List<Income> parts=new ArrayList<>();for(int i=0;i<budgets.size();i++){long amount=minor(allocations.get(i),code,true);if(amount==0)continue;Budget b=budgets.get(i);if(!within(date,b))throw new IllegalArgumentException("Date must be within "+b.name+" to allocate income there");Income entry=new Income();entry.source=name;entry.currency=code;entry.amountMinor=amount;entry.date=date;entry.budgetId=b.id;entry.notes=value(notes);parts.add(entry);sum=add(sum,amount);}long remaining=minor(unallocated,code,true);if(remaining>0){Income entry=new Income();entry.source=name;entry.currency=code;entry.amountMinor=remaining;entry.date=date;entry.notes=value(notes);parts.add(entry);sum=add(sum,remaining);}if(sum!=received)throw new IllegalArgumentException("Allocations must total "+money(received,code)+". Current total: "+money(sum,code));write(()->model.repository.saveIncomeAllocations(parts));});
    }

    private void goals(){heading("Save with a purpose","Turn future plans into steady progress.");button(binding.content,"+ New savings goal",()->goalForm(null));if(data.goals.isEmpty())empty("Your next milestone","Start with an emergency fund, education, or a goal of your own.","Create goal",()->goalForm(null));for(SavingsGoal g:data.goals){LinearLayout box=card();text(box,g.name,20,true,0);text(box,money(g.currentMinor,g.currency)+" of "+money(g.targetMinor,g.currency),20,true,GREEN);progress(box,g.currentMinor,g.targetMinor);text(box,percent(g.currentMinor,g.targetMinor)+"% saved · Target "+g.targetDate,13,false,muted());text(box,"Monthly plan: "+money(g.monthlyContributionMinor,g.currency),13,false,muted());long remaining=Math.max(0,g.targetMinor-g.currentMinor);if(remaining==0)text(box,"Goal reached. Well done!",14,true,GREEN);else if(g.monthlyContributionMinor>0){long months=ceil(remaining,g.monthlyContributionMinor);text(box,"At your planned rate: "+LocalDate.now().plusMonths(Math.min(months,120000)).toString(),13,false,GREEN);}else text(box,"Set a monthly contribution to estimate completion.",13,false,muted());button(box,"Contribute or withdraw",()->contributionForm(g));button(box,"Goal details & history",()->goalDetails(g));}}
    private void goalForm(SavingsGoal old){Form f=new Form();EditText name=f.field("Goal name",old==null?"":old.name,false),code=f.field("Currency code",old==null?currency:old.currency,false),target=f.field("Target amount",old==null?"":amount(old.targetMinor,old.currency),true),date=f.field("Target date (YYYY-MM-DD)",old==null?LocalDate.now().plusMonths(6).toString():old.targetDate,false),monthly=f.field("Planned monthly contribution",old==null?"0":amount(old.monthlyContributionMinor,old.currency),true),priority=f.field("Priority (1 is highest)",old==null?"1":String.valueOf(old.priority),true);f.show(old==null?"New savings goal":"Edit savings goal",()->{String c=currency(code),n=required(name),day=date(date).toString();long t=minor(target,c,false),m=minor(monthly,c,true);int p=Integer.parseInt(required(priority));if(p<1)throw new IllegalArgumentException("Priority must be at least 1");if(old!=null&&!c.equals(old.currency))throw new IllegalArgumentException("Create a new goal to change currency");SavingsGoal g=old==null?new SavingsGoal():detached(old);g.name=n;g.currency=c;g.targetMinor=t;g.targetDate=day;g.monthlyContributionMinor=m;g.priority=p;g.updatedAt=System.currentTimeMillis();write(()->{if(old==null)model.repository.createGoal(g);else model.repository.updateGoalDetails(g);});});}
    private void contributionForm(SavingsGoal g){Form f=new Form();Spinner type=f.choice("Action",Arrays.asList("Contribution","Withdrawal"),"Contribution");EditText amount=f.field("Amount ("+g.currency+")","",true),date=f.field("Date (YYYY-MM-DD)",LocalDate.now().toString(),false),notes=f.field("Notes","",false);f.show("Move savings · "+g.name,()->{long a=minor(amount,g.currency,false);if(type.getSelectedItemPosition()==1)a=-a;if(a<0&&-a>g.currentMinor)throw new IllegalArgumentException("Withdrawal exceeds saved funds");String day=actualDate(date).toString(),note=value(notes);long signed=a;write(()->model.repository.recordSavingsContribution(g.id,signed,day,note));});}
    private void goalDetails(SavingsGoal g){StringBuilder history=new StringBuilder("Savings history\n");for(SavingsContribution c:data.contributions)if(c.goalId==g.id)history.append(c.date).append("  ").append(money(c.amountMinor,c.currency)).append("\n");new MaterialAlertDialogBuilder(this).setTitle(g.name).setMessage(history.toString()).setPositiveButton("Edit goal",(d,w)->goalForm(g)).setNegativeButton("Close",null).show();}

    private void debts(){heading("A path to debt freedom","Record every repayment and keep your next payment in view.");button(binding.content,"+ Add debt",()->debtForm(null));filters();Spinner strategy=spinner(binding.content,Arrays.asList("Custom priority","Snowball · smallest balance","Avalanche · highest interest"),"Custom priority");LinearLayout list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);binding.content.addView(list);Runnable fill=()->{list.removeAllViews();List<Debt> debts=new ArrayList<>();for(Debt debt:data.debts)if(debt.currency.equals(currency))debts.add(debt);int s=strategy.getSelectedItemPosition();debts.sort(s==1?Comparator.comparingLong(d->d.outstandingMinor):s==2?(a,b)->Integer.compare(b.interestRateBasisPoints,a.interestRateBasisPoints):Comparator.comparingInt(d->d.priority));for(Debt d:debts)debtCard(list,d);if(debts.isEmpty())text(list,"No debts recorded. Add only the obligations you want to track.",15,false,muted());};strategy.setOnItemSelectedListener(new SimpleSelected(){public void selected(int p){fill.run();}});fill.run();}
    private void debtCard(LinearLayout parent,Debt d){LinearLayout box=card(parent);boolean overdue=d.outstandingMinor>0&&d.deadline.compareTo(LocalDate.now().toString())<0;text(box,d.creditor,20,true,0);text(box,money(d.outstandingMinor,d.currency)+" remaining",22,true,overdue?RED:ORANGE);progress(box,Math.max(0,d.originalMinor-d.outstandingMinor),d.originalMinor);text(box,(overdue?"OVERDUE · ":"")+"Due "+d.deadline+" · "+d.frequency,13,false,overdue?RED:muted());text(box,"Minimum "+money(d.minimumPaymentMinor,d.currency)+" · "+BigDecimal.valueOf(d.interestRateBasisPoints,2)+"% annual interest",13,false,muted());if(d.outstandingMinor==0)text(box,"Paid in full",14,true,GREEN);else if(d.minimumPaymentMinor>0&&d.interestRateBasisPoints==0){long count=ceil(d.outstandingMinor,d.minimumPaymentMinor);LocalDate finish=d.frequency.equals("WEEKLY")?LocalDate.now().plusWeeks(Math.min(count,500000)):d.frequency.equals("DAILY")?LocalDate.now().plusDays(Math.min(count,3000000)):LocalDate.now().plusMonths(Math.min(count,120000));text(box,"At minimum payments, estimated payoff "+finish,13,false,muted());}if(d.outstandingMinor>0&&d.minimumPaymentMinor>0&&d.interestRateBasisPoints>0&&d.frequency.equals("MONTHLY")){java.util.OptionalInt estimate=FinanceMath.debtFreeMonths(d.outstandingMinor,d.minimumPaymentMinor,BigDecimal.valueOf(d.interestRateBasisPoints,2));if(estimate.isPresent())text(box,"Illustrative payoff with monthly interest: "+LocalDate.now().plusMonths(estimate.getAsInt()),13,false,muted());else text(box,"At this rate, the minimum payment may not clear the debt within 100 years. Review your repayment plan.",13,false,ORANGE);}DebtTerms terms=termsFor(d.id);if(terms!=null){text(box,loanLabel(terms)+" · true cost "+trueCost(d,terms)+"% a year",13,false,muted());DebtInstallment next=nextInstallment(d.id);if(next!=null&&d.outstandingMinor>0)text(box,"Next installment "+next.dueDate+" · "+money(next.principalMinor+next.interestMinor,d.currency)+" (interest "+money(next.interestMinor,d.currency)+")",13,true,next.dueDate.compareTo(LocalDate.now().toString())<0?RED:0);}
        if(d.outstandingMinor>0)button(box,"Record repayment",()->repaymentForm(d));button(box,terms==null?"Add loan terms (rate, installments)":"Loan terms & schedule",()->{if(terms==null)loanTermsForm(d,null);else loanSchedule(d,terms);});button(box,"Details & repayment history",()->debtDetails(d));}
    private void debtForm(Debt old){Form f=new Form();EditText creditor=f.field("Creditor name",old==null?"":old.creditor,false),code=f.field("Currency code",old==null?currency:old.currency,false),amount=f.field("Original amount",old==null?"":amount(old.originalMinor,old.currency),true),interest=f.field("Annual interest % (0 for interest-free)",old==null?"0":BigDecimal.valueOf(old.interestRateBasisPoints,2).toPlainString(),true),minimum=f.field("Minimum payment",old==null?"0":amount(old.minimumPaymentMinor,old.currency),true),deadline=f.field("Repayment deadline (YYYY-MM-DD)",old==null?LocalDate.now().plusMonths(6).toString():old.deadline,false),priority=f.field("Priority (1 is highest)",old==null?"1":String.valueOf(old.priority),true);Spinner frequency=f.choice("Payment frequency",Arrays.asList("DAILY","WEEKLY","MONTHLY"),old==null?"MONTHLY":old.frequency);f.note("Interest rate is tracked for repayment ordering. Interest is not automatically charged.");f.show(old==null?"Register debt":"Edit debt",()->{String c=currency(code),n=required(creditor),day=date(deadline).toString();long original=minor(amount,c,false),min=minor(minimum,c,true);int rate=new BigDecimal(required(interest)).movePointRight(2).intValueExact(),p=Integer.parseInt(required(priority));if(rate<0||rate>100000||p<1)throw new IllegalArgumentException("Check interest rate and priority");if(old!=null&&(!c.equals(old.currency)||original!=old.originalMinor))throw new IllegalArgumentException("Original debt and currency cannot change after registration");Debt d=old==null?new Debt():detached(old);d.creditor=n;d.currency=c;d.originalMinor=original;if(old==null)d.outstandingMinor=original;d.interestRateBasisPoints=rate;d.minimumPaymentMinor=min;d.deadline=day;d.priority=p;d.frequency=frequency.getSelectedItem().toString();d.updatedAt=System.currentTimeMillis();write(()->{if(old==null)model.repository.createDebt(d);else model.repository.updateDebtDetails(d);});});}
    // ---- Loan terms (stage 3.2) ------------------------------------------------------------------
    private static final String[] LOAN_METHODS={DebtTerms.REDUCING,DebtTerms.FLAT,DebtTerms.FIXED_FEE};
    private static final List<String> LOAN_LABELS=Arrays.asList("Reducing balance (bank)","Flat rate (SACCO, microfinance)","Fixed fee (mobile money loan)");
    private DebtTerms termsFor(long debtId){for(DebtTerms t:data.debtTerms)if(t.debtId==debtId)return t;return null;}
    /** The first installment not yet covered by recorded repayments (in schedule order). */
    private DebtInstallment nextInstallment(long debtId){long paid=0;for(DebtPayment p:data.payments)if(p.debtId==debtId)paid=add(paid,p.amountMinor);long due=0;for(DebtInstallment i:data.installments)if(i.debtId==debtId){due=add(due,i.principalMinor+i.interestMinor);if(due>paid)return i;}return null;}
    private String loanLabel(DebtTerms t){String type=LOAN_LABELS.get(Arrays.asList(LOAN_METHODS).indexOf(t.method));String rate=DebtTerms.FIXED_FEE.equals(t.method)?"":" · "+BigDecimal.valueOf(t.rateBasisPoints,2).stripTrailingZeros().toPlainString()+(DebtTerms.FLAT.equals(t.method)?"% per installment":"% a year");return type+rate+" · "+t.termCount+" "+t.frequency.toLowerCase(Locale.ROOT)+" installment"+(t.termCount==1?"":"s");}
    private AmortisationEngine.Schedule scheduleFor(Debt d,DebtTerms t){return AmortisationEngine.schedule(new AmortisationEngine.Terms(t.method,d.originalMinor,t.rateBasisPoints,t.termCount,t.frequency,LocalDate.parse(t.firstDueDate),t.financeFeeMinor,t.upfrontFeeMinor));}
    private String trueCost(Debt d,DebtTerms t){try{return scheduleFor(d,t).aprPercent.toPlainString();}catch(RuntimeException e){return "?";}}
    private void loanTermsForm(Debt d,DebtTerms old){Form f=new Form();f.note("Loan amount: "+money(d.originalMinor,d.currency)+" (the original amount of this debt)");
        Spinner method=f.choice("Loan type",LOAN_LABELS,LOAN_LABELS.get(old==null?0:Arrays.asList(LOAN_METHODS).indexOf(old.method)));
        EditText rate=f.field("Interest rate % (a year for reducing balance; per installment for flat rate)",old==null?"":BigDecimal.valueOf(old.rateBasisPoints,2).stripTrailingZeros().toPlainString(),true);
        EditText count=f.field("Number of installments",old==null?"12":String.valueOf(old.termCount),true);
        Spinner frequency=f.choice("Installments are",Arrays.asList("MONTHLY","WEEKLY"),old==null?"MONTHLY":old.frequency);
        EditText first=f.field("First installment due (YYYY-MM-DD)",old==null?LocalDate.now().plusMonths(1).toString():old.firstDueDate,false);
        EditText fee=f.field("Fixed-fee loans: the fee",old==null?"":amount(old.financeFeeMinor,d.currency),true);
        EditText upfront=f.field("Fees taken at the start (processing, insurance) · optional",old==null?"":amount(old.upfrontFeeMinor,d.currency),true);
        f.note("Example: \"3% per month flat\" is Flat rate with 3. A mobile money loan of 100,000 repaid as 110,000 is Fixed fee with fee 10,000.");
        f.show(old==null?"Add loan terms":"Edit loan terms",()->{DebtTerms t=new DebtTerms();t.debtId=d.id;t.method=LOAN_METHODS[method.getSelectedItemPosition()];
            t.rateBasisPoints=value(rate).isEmpty()?0:new BigDecimal(value(rate)).movePointRight(2).intValueExact();
            t.termCount=DebtTerms.FIXED_FEE.equals(t.method)?1:Integer.parseInt(value(count));t.frequency=frequency.getSelectedItem().toString();
            t.firstDueDate=LocalDate.parse(value(first)).toString();t.financeFeeMinor=value(fee).isEmpty()?0:minor(fee,d.currency,true);t.upfrontFeeMinor=value(upfront).isEmpty()?0:minor(upfront,d.currency,true);
            if(DebtTerms.FIXED_FEE.equals(t.method))t.rateBasisPoints=0;else t.financeFeeMinor=0;
            AmortisationEngine.Schedule preview=scheduleFor(d,t);
            confirm("Save these loan terms?",loanLabel(t)+"\nFirst installment "+money(preview.installments.get(0).total(),d.currency)+"\nTotal interest and fees "+money(add(preview.totalInterest,t.upfrontFeeMinor),d.currency)+"\nTotal repaid "+money(preview.totalRepaid,d.currency)+"\nTrue cost "+preview.aprPercent.toPlainString()+"% a year\n\nThe installment schedule is saved with the debt. Repayments then cover interest first.",
                ()->write(()->model.repository.saveDebtTerms(t)));});}
    private void loanSchedule(Debt d,DebtTerms t){StringBuilder text=new StringBuilder(loanLabel(t)+"\nTrue cost "+trueCost(d,t)+"% a year\n\n");long interest=0;
        for(DebtInstallment i:data.installments)if(i.debtId==d.id){interest=add(interest,i.interestMinor);text.append(i.number).append(". ").append(i.dueDate).append("  ").append(money(i.principalMinor+i.interestMinor,d.currency)).append("\n    balance ").append(money(i.principalMinor,d.currency)).append(" · interest ").append(money(i.interestMinor,d.currency)).append(" · left ").append(money(i.balanceAfterMinor,d.currency)).append("\n");}
        text.append("\nTotal interest ").append(money(interest,d.currency));if(t.upfrontFeeMinor>0)text.append(" + fees at start ").append(money(t.upfrontFeeMinor,d.currency));
        new MaterialAlertDialogBuilder(this).setTitle(d.creditor+" · schedule").setMessage(text.toString()).setPositiveButton("Close",null).setNeutralButton("Edit terms",(x,w)->loanTermsForm(d,t)).show();}
    private void repaymentForm(Debt d){Form f=new Form();EditText amount=f.field("Amount ("+d.currency+")","",true),date=f.field("Payment date (YYYY-MM-DD)",LocalDate.now().toString(),false),notes=f.field("Notes","",false);f.note("Remaining balance: "+money(d.outstandingMinor,d.currency));DebtInstallment next=nextInstallment(d.id);if(next!=null){amount.setText(amount(next.principalMinor+next.interestMinor,d.currency));f.note("Payments cover interest first, then the balance. Paying only the interest is accepted; the balance stays the same.");}f.show("Repay "+d.creditor,()->{long a=minor(amount,d.currency,false);String day=actualDate(date).toString(),note=value(notes);write(()->model.repository.recordDebtPayment(d.id,a,day,note));});}
    private void debtDetails(Debt debt){StringBuilder history=new StringBuilder("Original: "+money(debt.originalMinor,debt.currency)+"\nRepayment history\n");long interestPaid=0;for(DebtPayment p:data.payments)if(p.debtId==debt.id){interestPaid=add(interestPaid,p.interestMinor);history.append(p.date).append("  ").append(money(p.amountMinor,p.currency));if(p.interestMinor>0)history.append(" (interest ").append(money(p.interestMinor,p.currency)).append(", balance ").append(money(p.principalMinor,p.currency)).append(")");history.append("\n");}if(interestPaid>0)history.append("\nInterest paid so far: ").append(money(interestPaid,debt.currency)).append(" (a cost, not a reduction of the balance)");new MaterialAlertDialogBuilder(this).setTitle(debt.creditor).setMessage(history.toString()).setPositiveButton("Edit details",(d,w)->debtForm(debt)).setNegativeButton("Close",null).show();}
    private void upcoming(){LinearLayout box=card();List<Debt> outstanding=new ArrayList<>();for(Debt d:data.debts)if(d.currency.equals(currency)&&d.outstandingMinor>0)outstanding.add(d);outstanding.sort(Comparator.comparing(d->d.deadline));for(int i=0;i<Math.min(3,outstanding.size());i++){Debt d=outstanding.get(i);text(box,d.creditor+" · "+d.deadline+" · "+money(Math.min(d.minimumPaymentMinor,d.outstandingMinor),d.currency),14,false,d.deadline.compareTo(LocalDate.now().toString())<0?RED:0);}if(outstanding.isEmpty())text(box,"No outstanding debt payments in "+currency+".",14,false,muted());}

    private void more(){heading("Your financial toolkit","Private by default. Available offline.");LinearLayout box=card();text(box,"Manage your obligations",19,true,0);button(box,"Debts & repayment strategies",()->{screen=5;render();});button(box,"Wallets & transfers",()->{screen=8;render();});section("Reports & exports");LinearLayout reports=card();text(reports,"Choose a period and currency in Overview or Activity, then export the matching records.",14,false,muted());text(reports,rangeStart()+" — "+rangeEnd()+" · "+currency,13,true,0);button(reports,"Export financial report · CSV",()->export(false));button(reports,"Export financial report · PDF",()->export(true));section("Appearance");LinearLayout settings=card();button(settings,"Use system theme",()->setThemeMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM));button(settings,"Light theme",()->setThemeMode(AppCompatDelegate.MODE_NIGHT_NO));button(settings,"Dark theme",()->setThemeMode(AppCompatDelegate.MODE_NIGHT_YES));section("Privacy");LinearLayout privacy=card();text(privacy,"Your records stay in this app's private local database. Exports go only to a location you choose. No account or internet connection is required.",14,false,muted());text(privacy,"Protect your device with a screen lock. Keep exported financial files in a trusted location.",14,false,muted());}
    private void setThemeMode(int mode){getPreferences(MODE_PRIVATE).edit().putInt("theme",mode).apply();AppCompatDelegate.setDefaultNightMode(mode);}
    private void securityAndBackup(){
        section("Recurring activity");LinearLayout recurring=card();text(recurring,"Schedule regular income and expenses, and create reminders for bills, budget reviews and savings.",14,false,muted());button(recurring,"Manage schedules & reminders",()->{screen=6;render();});
        section("Reminders & security");
        LinearLayout options=card();
        Switch reminders=new Switch(this);reminders.setText("Daily financial reminder");reminders.setChecked(ReminderWorker.isEnabled(this));reminders.setMinHeight(dp(48));options.addView(reminders);
        reminders.setOnCheckedChangeListener((button,enabled)->{if(enabled&&android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},819);ReminderWorker.setEnabled(this,enabled);});
        Switch lock=new Switch(this);lock.setText("Require device authentication");lock.setChecked(AppSecurity.isEnabled(this));lock.setMinHeight(dp(48));options.addView(lock);lock.setOnCheckedChangeListener((button,enabled)->{try{AppSecurity.setEnabled(this,enabled);AppSecurity.applyWindowProtection(this);if(enabled){authenticationPending=true;AppSecurity.authenticate(this);}}catch(IllegalArgumentException error){button.setChecked(false);toast(error.getMessage());}});
        section("Backup & restore");LinearLayout backup=card();text(backup,"Backups contain all your financial records. Store them privately. Restoring replaces the records currently on this device.",14,false,muted());
        button(backup,"Save local backup - JSON",()->{backupExport=true;Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("application/json");intent.putExtra(Intent.EXTRA_TITLE,"FinanceBuddy-backup-"+LocalDate.now()+".json");startActivityForResult(intent,702);});
        button(backup,"Restore from backup",()->confirm("Replace all local financial records?","Choose a FinanceBuddy JSON backup. Restoring replaces budgets, transactions, goals and debts. Export a backup of your current records first if needed.",()->{Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("application/json");startActivityForResult(intent,703);}));
    }
    private void schedules(){
        heading("A little planning ahead","Regular transactions and reminders, managed on your device.");
        button(binding.content,"+ Recurring transaction",()->recurringForm(null));
        section("Scheduled transactions");
        for(RecurringTransaction r:data.recurring){LinearLayout box=card();text(box,r.name,18,true,0);text(box,r.type+" · "+money(r.amountMinor,r.currency),16,true,r.type.equals("INCOME")?GREEN:RED);text(box,r.frequency+" · Next "+r.nextDate+" · "+(r.enabled?"Enabled":"Paused"),13,false,muted());if(com.example.financebuddy.data.FinanceRepository.NEEDS_ATTENTION.equals(r.status))text(box,"Needs attention: this schedule stopped recording because its budget ended or changed. Edit it to choose another budget or none.",14,true,ORANGE);if(com.example.financebuddy.data.FinanceRepository.CATCH_UP.equals(r.status))catchUpCard(box,r);text(box,budgetName(r.budgetId),13,false,muted());button(box,"Edit schedule",()->recurringForm(r));button(box,r.enabled?"Pause":"Enable",()->writeSchedule(()->{RecurringTransaction copy=detached(r);copy.enabled=!r.enabled;if(copy.enabled)copy.status="ACTIVE";copy.updatedAt=System.currentTimeMillis();model.repository.saveRecurring(copy);}));button(box,"Delete schedule",()->confirm("Delete schedule?","Previously recorded transactions stay in your history.",()->write(()->model.repository.deleteRecurring(r))));}
        if(data.recurring.isEmpty())text(binding.content,"No recurring transactions yet.",14,false,muted());
        section("Your reminders");button(binding.content,"+ Create reminder",()->reminderForm(null));
        for(FinancialReminder r:data.reminders){LinearLayout box=card();text(box,r.title,18,true,0);text(box,r.type+" · "+r.dueDate+" · "+r.frequency+" · "+(r.enabled?"Enabled":"Paused"),13,false,muted());button(box,"Edit reminder",()->reminderForm(r));button(box,r.enabled?"Pause":"Enable",()->writeSchedule(()->{FinancialReminder copy=detached(r);copy.enabled=!r.enabled;copy.updatedAt=System.currentTimeMillis();model.repository.saveReminder(copy);}));button(box,"Delete reminder",()->confirm("Delete reminder?","You can create another reminder at any time.",()->write(()->model.repository.deleteReminder(r))));}
    }
    /** Missed entries older than FinanceRepository.CATCH_UP_DAYS are shown for review, never posted silently. */
    /** D11: recurring bills count once; only the remaining day-to-day spending is extrapolated, from day 7. */
    private void monthEndInsight(LinearLayout insights,long income,long expenses,long savingsFlow,long debtFlow){
        LocalDate today=LocalDate.now(),monthEnd=today.withDayOfMonth(today.lengthOfMonth());
        long scheduledSoFar=0;
        for(LedgerTransaction t:data.transactions)if(matches(t.currency,t.date)&&(t.recurring||t.clientReference!=null&&t.clientReference.startsWith("recurring:")))scheduledSoFar=add(scheduledSoFar,t.amountMinor);
        long stillDue=0;
        for(RecurringTransaction r:data.recurring){
            if(!r.enabled||!"ACTIVE".equals(r.status)||!"EXPENSE".equals(r.type)||!r.currency.equals(currency))continue;
            try{LocalDate next=LocalDate.parse(r.nextDate),anchor=com.example.financebuddy.domain.RecurrenceEngine.anchorOrDefault(r.anchorDate,next);
                LocalDate from=next.isAfter(today)?next:today.plusDays(1);
                stillDue=add(stillDue,Math.multiplyExact(r.amountMinor,com.example.financebuddy.domain.RecurrenceEngine.countBetween(anchor,r.frequency,from,monthEnd)));
            }catch(RuntimeException ignored){}
        }
        long discretionary=Math.max(0,subtract(expenses,scheduledSoFar));
        String bills=scheduledSoFar>0||stillDue>0?" Scheduled bills count once ("+money(add(scheduledSoFar,stillDue),currency)+" this month).":"";
        if(today.getDayOfMonth()<FinanceMath.MIN_DAYS_FOR_PACE){
            long known=subtract(subtract(subtract(income,add(expenses,stillDue)),savingsFlow),debtFlow);
            text(insights,"After recorded spending and scheduled bills still due, month-end cash is at most "+money(known,currency)+". A spending-pace forecast appears from day "+FinanceMath.MIN_DAYS_FOR_PACE+"."+bills,14,false,known<0?ORANGE:muted());
            return;
        }
        long forecast=subtract(subtract(FinanceMath.projectedMonthEndBalance(income,scheduledSoFar,discretionary,stillDue,today),savingsFlow),debtFlow);
        text(insights,"If your day-to-day spending pace continues, estimated month-end cash is "+money(forecast,currency)+"."+bills+" Based on income recorded so far; future income is excluded.",14,false,forecast<0?ORANGE:muted());
    }
    private void catchUpCard(LinearLayout box,RecurringTransaction r){
        LocalDate today=LocalDate.now(),from=LocalDate.parse(r.nextDate);
        LocalDate anchor=com.example.financebuddy.domain.RecurrenceEngine.anchorOrDefault(r.anchorDate,from);
        long count=com.example.financebuddy.domain.RecurrenceEngine.countBetween(anchor,r.frequency,from,today);
        String total;try{total=money(Math.multiplyExact(r.amountMinor,count),r.currency);}catch(ArithmeticException e){total="an amount too large to display";}
        String summary=count+" missed "+(r.type.equals("INCOME")?"income":"expense")+" entr"+(count==1?"y":"ies")+" from "+r.nextDate+" to today, totalling "+total+".";
        text(box,"Missed entries: "+summary+" They were not recorded automatically because the app was closed for a long time or an older backup was restored.",14,true,ORANGE);
        button(box,"Record missed entries",()->confirm("Record "+count+" entr"+(count==1?"y":"ies")+"?",summary+" Only confirm if these really happened.",()->writeSchedule(()->model.repository.postMissedEntries(r.id,LocalDate.now()))));
        button(box,"Skip to today",()->confirm("Skip missed entries?","Nothing is recorded for the missed dates. The schedule continues from today.",()->writeSchedule(()->model.repository.skipMissedEntries(r.id,LocalDate.now()))));
    }
    private void recurringForm(RecurringTransaction old){
        Form f=new Form();EditText name=f.field("Name",old==null?"":old.name,false);Spinner type=f.choice("Transaction type",Arrays.asList("INCOME","EXPENSE"),old==null?"EXPENSE":old.type);EditText amount=f.field("Amount",old==null?"":amount(old.amountMinor,old.currency),true),code=f.field("Currency code",old==null?currency:old.currency,false);Spinner frequency=f.choice("Frequency",Arrays.asList("DAILY","WEEKLY","MONTHLY","YEARLY"),old==null?"MONTHLY":old.frequency);EditText next=f.field("Next transaction date (YYYY-MM-DD)",old==null?LocalDate.now().toString():old.nextDate,false);List<Budget> budgets=editableBudgets(old==null?null:old.budgetId);Spinner budget=f.choice("Budget (optional)",budgetNames(budgets),selectedBudget(old==null?null:old.budgetId,budgets));List<BudgetCategory> categories=new ArrayList<>();Spinner category=f.choice("Expense category",Collections.singletonList("Uncategorized"),"Uncategorized");budget.setOnItemSelectedListener(new SimpleSelected(){public void selected(int pos){categories.clear();List<String> labels=new ArrayList<>();labels.add("Uncategorized");Budget b=pos==0?null:budgets.get(pos-1);for(BudgetCategory c:data.categories)if(b!=null&&c.budgetId==b.id){categories.add(c);labels.add(c.name);}category.setAdapter(adapter(labels));if(old!=null&&old.categoryId!=null)for(int j=0;j<categories.size();j++)if(categories.get(j).id==old.categoryId)category.setSelection(j+1);}});
        f.note("Enabled schedules automatically record due transactions, even offline. Review the amount and next date carefully. Linked budgets must include each transaction date. Android may delay background work to save battery.");
        f.show(old==null?"Create recurring transaction":"Edit recurring transaction",()->{String n=required(name),c=currency(code),day=date(next).toString();long a=minor(amount,c,false);Budget b=budget.getSelectedItemPosition()==0?null:budgets.get(budget.getSelectedItemPosition()-1);if(b!=null&&(!b.currency.equals(c)||!b.status.equals("ACTIVE")))throw new IllegalArgumentException("Choose an active budget in the same currency");if(b!=null&&(day.compareTo(b.startDate)<0||day.compareTo(b.endDate)>0))throw new IllegalArgumentException("Next date must fall inside the selected budget period");RecurringTransaction r=old==null?new RecurringTransaction():detached(old);r.name=n;r.type=type.getSelectedItem().toString();r.amountMinor=a;r.currency=c;r.frequency=frequency.getSelectedItem().toString();if(old==null||!day.equals(old.nextDate)||!r.frequency.equals(old.frequency))r.anchorDate=day;r.nextDate=day;if(com.example.financebuddy.data.FinanceRepository.NEEDS_ATTENTION.equals(r.status)||com.example.financebuddy.data.FinanceRepository.CATCH_UP.equals(r.status)){r.status="ACTIVE";r.enabled=true;}r.budgetId=b==null?null:b.id;r.categoryId=r.type.equals("EXPENSE")&&category.getSelectedItemPosition()>0?categories.get(category.getSelectedItemPosition()-1).id:null;r.updatedAt=System.currentTimeMillis();writeSchedule(()->{if(old==null)model.repository.saveRecurring(r);else model.repository.saveRecurring(r);});});
    }
    private void reminderForm(FinancialReminder old){Form f=new Form();EditText title=f.field("Reminder title",old==null?"":old.title,false);Spinner type=f.choice("Reminder type",Arrays.asList("BILL","SPENDING_SUMMARY","BUDGET_REVIEW","SAVINGS"),old==null?"BILL":old.type),frequency=f.choice("Frequency",Arrays.asList("ONCE","DAILY","WEEKLY","MONTHLY"),old==null?"ONCE":old.frequency);EditText due=f.field("Next date (YYYY-MM-DD)",old==null?LocalDate.now().toString():old.dueDate,false);f.note("Each enabled reminder can notify you independently. Allow notifications when prompted. Android may delay background work to save battery.");f.show(old==null?"Create reminder":"Edit reminder",()->{String n=required(title),day=date(due).toString();FinancialReminder r=old==null?new FinancialReminder():detached(old);r.title=n;r.type=type.getSelectedItem().toString();r.frequency=frequency.getSelectedItem().toString();if(old==null||!day.equals(old.dueDate)||!r.frequency.equals(old.frequency))r.anchorDate=day;r.dueDate=day;r.updatedAt=System.currentTimeMillis();requestNotifications();writeSchedule(()->{if(old==null)model.repository.saveReminder(r);else model.repository.saveReminder(r);});});}
    private void export(boolean pdf){model.pendingExport=report();model.pendingExportPdf=pdf;Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType(pdf?"application/pdf":"text/csv");intent.putExtra(Intent.EXTRA_TITLE,"FinanceBuddy-"+currency+"-"+rangeStart()+ (pdf?".pdf":".csv"));startActivityForResult(intent,701);}
    private String report(){StringBuilder out=new StringBuilder("FinanceBuddy financial report\n");csv(out,"Period",rangeStart()+" to "+rangeEnd(),"Currency",currency);csv(out,"Type","Date","Description","Amount","Currency","Budget / goal","Category","Payment method");long income=0,expenses=0,savings=0,payments=0;for(Income i:data.income)if(matches(i.currency,i.date)){csv(out,"INCOME",i.date,i.source,amount(i.amountMinor,i.currency),i.currency,budgetName(i.budgetId));income=add(income,i.amountMinor);}for(LedgerTransaction t:data.transactions)if(matches(t.currency,t.date)){csv(out,"EXPENSE",t.date,t.description,amount(t.amountMinor,t.currency),t.currency,budgetName(t.budgetId),categoryName(t.categoryId),t.paymentMethod);expenses=add(expenses,t.amountMinor);}for(SavingsContribution c:data.contributions)if(matches(c.currency,c.date)){csv(out,"SAVINGS_TRANSFER",c.date,c.notes,amount(c.amountMinor,c.currency),c.currency,goalName(c.goalId));savings=add(savings,c.amountMinor);}for(DebtPayment p:data.payments)if(matches(p.currency,p.date)){csv(out,"DEBT_PAYMENT",p.date,p.notes,amount(p.amountMinor,p.currency),p.currency,debtName(p.debtId));payments=add(payments,p.amountMinor);}csv(out,"SUMMARY","Income",amount(income,currency));csv(out,"SUMMARY","Expenses",amount(expenses,currency));csv(out,"SUMMARY","Net savings transfers",amount(savings,currency));csv(out,"SUMMARY","Debt payments",amount(payments,currency));csv(out,"SUMMARY","Available cash",amount(subtract(subtract(subtract(income,expenses),savings),payments),currency));csv(out,"BUDGET VS ACTUAL (full budget period)","Planned income","Actual income","Actual expenses","Savings reserve","Debt reserve");for(Budget b:data.budgets)if(b.currency.equals(currency))csv(out,b.name,amount(b.incomeMinor,currency),amount(budgetIncome(b),currency),amount(budgetExpenses(b),currency),amount(b.savingsAllocationMinor,currency),amount(b.debtAllocationMinor,currency));csv(out,"SAVINGS GOALS (current balances)","Target","Saved","Target date");for(SavingsGoal g:data.goals)if(g.currency.equals(currency))csv(out,g.name,amount(g.targetMinor,currency),amount(g.currentMinor,currency),g.targetDate);csv(out,"DEBTS (current balances)","Original","Outstanding","Deadline");for(Debt d:data.debts)if(d.currency.equals(currency))csv(out,d.creditor,amount(d.originalMinor,currency),amount(d.outstandingMinor,currency),d.deadline);return out.toString();}
    /** Read-only access for the Scenario Planner's cash-flow check (wallet balances, debts, goals). */
    public FinanceViewModel.State financeData(){return data;}
    private void csv(StringBuilder out,String... values){com.example.financebuddy.domain.Csv.row(out,values);}
    /** Saves text through Android's document picker (used by the Scenario Planner's comparison export). */
    public void exportCsv(String fileName,String contents){model.pendingExport=contents;model.pendingExportPdf=false;Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("text/csv");intent.putExtra(Intent.EXTRA_TITLE,fileName);startActivityForResult(intent,701);}
    @Override protected void onActivityResult(int request,int result,Intent intent){
        super.onActivityResult(request,result,intent);
        if(request==818){authenticationPending=false;AppSecurity.onAuthenticated(result==Activity.RESULT_OK);if(result==Activity.RESULT_OK)binding.getRoot().setVisibility(View.VISIBLE);else finish();return;}
        if(result!=Activity.RESULT_OK||intent==null||intent.getData()==null)return;
        android.net.Uri uri=intent.getData();
        if(request==703){model.repository.execute(()->{try(java.io.InputStream input=getContentResolver().openInputStream(uri)){if(input==null)throw new IllegalStateException("Unable to open backup");java.io.ByteArrayOutputStream buffer=new java.io.ByteArrayOutputStream();byte[] bytes=new byte[8192];int count;while((count=input.read(bytes))!=-1){if(buffer.size()+count>20*1024*1024)throw new IllegalArgumentException("Backup is too large (maximum 20 MB)");buffer.write(bytes,0,count);}model.repository.restoreBackup(new String(buffer.toByteArray(),StandardCharsets.UTF_8));int mismatches=model.repository.countBalanceMismatches();runOnUiThread(()->toast(mismatches==0?"Backup restored":"Backup restored. "+mismatches+" goal or debt balance(s) do not match their payment history; review Goals and Debts."));}catch(Exception e){runOnUiThread(()->toast("Restore failed: "+e.getMessage()));}});return;}
        if(request!=701&&request!=702)return;
        String contents=model.pendingExport;boolean pdf=model.pendingExportPdf;model.pendingExport=null;if(request==701&&contents==null){toast("Export was interrupted. Please export again.");return;}
        model.repository.execute(()->{try(OutputStream stream=getContentResolver().openOutputStream(uri)){if(stream==null)throw new IllegalStateException("Unable to open export location");if(request==702)stream.write(model.repository.exportBackup().getBytes(StandardCharsets.UTF_8));else if(pdf)writePdf(stream,contents);else stream.write(contents.getBytes(StandardCharsets.UTF_8));runOnUiThread(()->toast(request==702?"Backup saved":"Report exported"));}catch(Exception e){runOnUiThread(()->toast("Export failed: "+e.getMessage()));}});
    }
    private void writePdf(OutputStream stream,String contents)throws Exception{PdfDocument document=new PdfDocument();Paint paint=new Paint();paint.setTextSize(10);int page=1,y=45;PdfDocument.Page current=document.startPage(new PdfDocument.PageInfo.Builder(595,842,page).create());for(String line:contents.split("\n")){while(!line.isEmpty()){int end=Math.min(92,line.length());String part=line.substring(0,end).replace("\",\"","  |  ").replace("\"","");line=line.substring(end);if(y>800){document.finishPage(current);current=document.startPage(new PdfDocument.PageInfo.Builder(595,842,++page).create());y=45;}current.getCanvas().drawText(part,32,y,paint);y+=16;}}document.finishPage(current);document.writeTo(stream);document.close();}

    private void quickAdd(){if(screen==1){budgetForm(null);return;}if(screen==3){goalForm(null);return;}if(screen==5){debtForm(null);return;}new MaterialAlertDialogBuilder(this).setTitle("Add to your finances").setItems(new String[]{"Expense","Income","Budget","Savings goal","Debt"},(d,w)->{switch(w){case 0:expenseForm(null);break;case 1:incomeForm(null);break;case 2:budgetForm(null);break;case 3:goalForm(null);break;case 4:debtForm(null);}}).show();}
    private long budgetExpenses(Budget b){long sum=0;for(LedgerTransaction t:data.transactions)if(Objects.equals(t.budgetId,b.id)&&t.currency.equals(b.currency)&&within(t.date,b))sum=add(sum,t.amountMinor);return sum;}
    private long budgetIncome(Budget b){long sum=0;for(Income i:data.income)if(Objects.equals(i.budgetId,b.id)&&i.currency.equals(b.currency)&&within(i.date,b))sum=add(sum,i.amountMinor);return sum;}
    private long categorySpent(BudgetCategory c,Budget b){long sum=0;for(LedgerTransaction t:data.transactions)if(Objects.equals(t.categoryId,c.id)&&t.currency.equals(b.currency)&&within(t.date,b))sum=add(sum,t.amountMinor);return sum;}
    private boolean within(String date,Budget b){return date.compareTo(b.startDate)>=0&&date.compareTo(b.endDate)<=0;}
    private long categoryLimit(BudgetCategory c,Budget b){return BudgetCalculations.categoryLimit(b.incomeMinor,c.allocationType,c.limitMinor,c.allocationPercentBasisPoints);}
    private long cashBeforeExpense(String code,String day,LedgerTransaction excluded){long income=0,expenses=0,savings=0,debtPayments=0;for(Income i:data.income)if(i.currency.equals(code)&&i.date.compareTo(day)<=0)income=add(income,i.amountMinor);for(LedgerTransaction t:data.transactions)if(t.currency.equals(code)&&t.date.compareTo(day)<=0&&(excluded==null||t.id!=excluded.id))expenses=add(expenses,t.amountMinor);for(SavingsContribution c:data.contributions)if(c.currency.equals(code)&&c.date.compareTo(day)<=0)savings=add(savings,c.amountMinor);for(DebtPayment p:data.payments)if(p.currency.equals(code)&&p.date.compareTo(day)<=0)debtPayments=add(debtPayments,p.amountMinor);return BudgetCalculations.actualAvailable(income,expenses,savings,debtPayments);}
    private long percentage(long base,int basis){return FinanceMath.allocatePercent(base,BigDecimal.valueOf(basis,2));}
    private long add(long a,long b){return Math.addExact(a,b);}
    private long subtract(long a,long b){return Math.subtractExact(a,b);}
    private <T> T detached(T source){try{@SuppressWarnings("unchecked") T copy=(T)source.getClass().getDeclaredConstructor().newInstance();for(java.lang.reflect.Field field:source.getClass().getFields())field.set(copy,field.get(source));return copy;}catch(Exception e){throw new IllegalStateException("Unable to edit record",e);}}
    private int percent(long a,long b){return b<=0?0:BigDecimal.valueOf(a).multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(b),0,RoundingMode.HALF_UP).min(BigDecimal.valueOf(Integer.MAX_VALUE)).max(BigDecimal.valueOf(Integer.MIN_VALUE)).intValue();}
    private long ceil(long value,long divisor){return value/divisor+(value%divisor==0?0:1);}
    private String budgetName(Long id){if(id!=null)for(Budget b:data.budgets)if(b.id==id)return b.name;return "No budget";}
    private String categoryName(Long id){if(id!=null)for(BudgetCategory c:data.categories)if(c.id==id)return c.name;return "Uncategorized";}
    private String goalName(long id){for(SavingsGoal g:data.goals)if(g.id==id)return g.name;return "Savings";}
    private String debtName(long id){for(Debt d:data.debts)if(d.id==id)return d.creditor;return "Debt";}
    private List<Budget> editableBudgets(Long old){List<Budget> result=new ArrayList<>();for(Budget b:data.budgets)if(!b.status.equals("ARCHIVED")||Objects.equals(old,b.id))result.add(b);return result;}
    private List<String> budgetNames(List<Budget> budgets){List<String> result=new ArrayList<>();result.add("No budget");for(Budget b:budgets)result.add(b.name+" · "+b.currency);return result;}
    private String selectedBudget(Long id,List<Budget> budgets){if(id!=null)for(Budget b:budgets)if(b.id==id)return b.name+" · "+b.currency;return "No budget";}
    private String value(EditText field){return field.getText().toString().trim();}
    private String required(EditText field){String s=value(field);if(s.isEmpty())throw new IllegalArgumentException("Please complete all required fields");return s;}
    private LocalDate date(EditText field){try{return LocalDate.parse(required(field));}catch(Exception e){throw new IllegalArgumentException("Use a valid date in YYYY-MM-DD format");}}
    private LocalDate actualDate(EditText field){LocalDate date=date(field);if(date.isAfter(LocalDate.now()))throw new IllegalArgumentException("Recorded financial activity cannot be future-dated. Use a recurring schedule for future activity.");return date;}
    private String currency(EditText field){String c=required(field).toUpperCase(Locale.ROOT);try{Currency value=Currency.getInstance(c);if(value.getDefaultFractionDigits()<0)throw new IllegalArgumentException();return c;}catch(Exception e){throw new IllegalArgumentException("Enter a valid currency code, such as UGX, USD or KES");}}
    private long minor(EditText field,String c,boolean zero){try{long amount=FinanceMath.parseMoney(required(field),c);if(amount<0||(!zero&&amount==0))throw new IllegalArgumentException();return amount;}catch(Exception e){throw new IllegalArgumentException("Enter a "+(zero?"non-negative":"positive")+" amount using "+Currency.getInstance(c).getDefaultFractionDigits()+" decimal places for "+c);}}
    private String amount(long minor,String c){return BigDecimal.valueOf(minor,Currency.getInstance(c).getDefaultFractionDigits()).toPlainString();}
    private String money(long minor,String c){java.text.NumberFormat format=java.text.NumberFormat.getNumberInstance();int digits=Currency.getInstance(c).getDefaultFractionDigits();format.setMinimumFractionDigits(digits);format.setMaximumFractionDigits(digits);return c+" "+format.format(BigDecimal.valueOf(minor,digits));}
    private void write(Runnable operation){model.repository.execute(()->{try{operation.run();runOnUiThread(()->toast("Saved"));}catch(Exception e){runOnUiThread(()->toast(e.getMessage()==null?"Unable to save this record":e.getMessage()));}});}
    private void writeSchedule(Runnable operation){write(()->{operation.run();ScheduledFinanceWorker.ensureScheduled(this);ScheduledFinanceWorker.runNow(this);});}
    private void requestNotifications(){if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},819);}
    private void toast(String message){Snackbar.make(binding.getRoot(),message,Snackbar.LENGTH_LONG).show();}

    // ---- Wallets (v5) -----------------------------------------------------------------------------
    private static final String[] WALLET_TYPES={Account.CASH,Account.MOBILE_MONEY,Account.BANK,Account.SACCO,Account.OTHER};
    private static final List<String> WALLET_TYPE_LABELS=Arrays.asList("Cash","Mobile money","Bank","SACCO","Other");
    private static String walletType(String type){int n=Arrays.asList(WALLET_TYPES).indexOf(type);return n<0?"Other":WALLET_TYPE_LABELS.get(n);}
    /** Active wallets, plus the record's current wallet even if archived (so editing never silently moves it). */
    private List<Account> walletChoices(Long current){List<Account> r=new ArrayList<>();for(Account a:data.accounts)if("ACTIVE".equals(a.status)||(current!=null&&a.id==current))r.add(a);return r;}
    private List<String> walletLabels(List<Account> wallets,String automatic){List<String> l=new ArrayList<>();if(automatic!=null)l.add(automatic);for(Account a:wallets)l.add(a.name+" · "+a.currency);return l;}
    private String walletLabel(Long id,List<Account> wallets,String automatic){if(id!=null)for(Account a:wallets)if(a.id==id)return a.name+" · "+a.currency;return automatic;}
    private Long chosenWallet(Spinner s,List<Account> wallets){int p=s.getSelectedItemPosition();return p<=0?null:wallets.get(p-1).id;}
    private String walletName(long id){for(Account a:data.accounts)if(a.id==id)return a.name;return "Wallet";}
    private void wallets(){
        heading("Wallets","Cash, mobile money and bank: balances from your own records.");
        LinearLayout actions=new LinearLayout(this);binding.content.addView(actions);button(actions,"+ Wallet",()->walletForm(null));button(actions,"Move money",this::transferForm);
        button(binding.content,"Mobile money fees ("+data.feeBands.size()+" bands)",this::feeBands);
        Map<Long,Long> balances=com.example.financebuddy.data.WalletMath.balances(data.accounts,data.income,data.transactions,data.payments,data.contributions,data.transfers);
        if(data.accounts.isEmpty())text(binding.content,"Wallets are created automatically when you record money (Cash, Mobile Money or Bank, by payment method). Add one yourself to set its opening balance.",14,false,muted());
        String group="";
        for(Account a:data.accounts){
            if(!a.currency.equals(group)){group=a.currency;long total=0;for(Account x:data.accounts)if(x.currency.equals(group)&&x.liquid&&"ACTIVE".equals(x.status))total=add(total,balances.get(x.id));section(group+" · available "+money(total,group));}
            LinearLayout box=card();boolean archived="ARCHIVED".equals(a.status);long balance=balances.get(a.id);
            text(box,a.name+(archived?" · archived":""),17,true,0);
            text(box,walletType(a.type)+(a.provider.isEmpty()?"":" · "+a.provider)+(a.liquid?"":" · not counted as available"),12,false,muted());
            text(box,money(balance,a.currency),22,true,archived?muted():balance<0?RED:GREEN);
            if(balance<0)text(box,"Below zero: an entry may be on the wrong wallet, or the opening balance is missing.",12,false,ORANGE);
            box.setOnClickListener(v->walletMenu(a));
        }
        section("Transfers");
        if(data.transfers.isEmpty())text(binding.content,"Moving money between your wallets (for example cashing out mobile money at an agent) is neither income nor spending. Only its fee is an expense.",14,false,muted());
        int shown=0;for(Transfer t:data.transfers){if(shown++==20)break;boolean isVoid="VOID".equals(t.status);LinearLayout box=card();
            text(box,walletName(t.fromAccountId)+" → "+walletName(t.toAccountId)+(isVoid?" · void":""),15,true,0);
            text(box,money(t.amountMinor,t.currency)+(t.feeMinor>0?" · fee "+money(t.feeMinor,t.currency):""),17,true,isVoid?muted():0);
            text(box,t.date+(t.notes.isEmpty()?"":" · "+t.notes)+(isVoid?" · "+t.voidReason:""),12,false,muted());
            if(!isVoid)box.setOnClickListener(v->voidForm("transfer and its fee",reason->model.repository.voidTransfer(t.id,reason)));}
    }
    private void walletMenu(Account a){boolean archived="ARCHIVED".equals(a.status);new MaterialAlertDialogBuilder(this).setTitle(a.name).setItems(new String[]{"Edit wallet",archived?"Restore wallet":"Archive or delete wallet"},(d,w)->{if(w==0)walletForm(a);else if(archived)write(()->model.repository.restoreAccount(a.id));else confirm("Archive "+a.name+"?","A wallet with records is archived: its history stays and it takes no new entries. A wallet that was never used is deleted.",()->write(()->model.repository.archiveOrDeleteAccount(a.id)));}).show();}
    private void walletForm(Account old){Form f=new Form();
        EditText name=f.field("Name, e.g. MTN MoMo",old==null?"":old.name,false),code=f.field("Currency code",old==null?currency:old.currency,false);if(old!=null)code.setEnabled(false);
        Spinner type=f.choice("Type",WALLET_TYPE_LABELS,walletType(old==null?Account.CASH:old.type));
        EditText provider=f.field("Provider, e.g. MTN or Airtel (used to find your fee bands)",old==null?"":old.provider,false);
        EditText opening=f.field("Opening balance: money already in it",old==null?"0":amount(old.openingBalanceMinor,old.currency),true),date=f.field("Opening date (YYYY-MM-DD)",old==null?LocalDate.now().toString():old.openingDate,false);
        CheckBox liquid=new CheckBox(this);liquid.setText("Counts as available cash");liquid.setChecked(old==null||old.liquid);f.body.addView(liquid);
        f.note("Balance = opening balance + income − expenses − debt and savings payments ± transfers.");
        f.show(old==null?"Add wallet":"Edit wallet",()->{Account a=old==null?new Account():detached(old);String c=currency(code);a.name=required(name);a.currency=c;a.type=WALLET_TYPES[type.getSelectedItemPosition()];a.provider=value(provider);a.openingBalanceMinor=minor(opening,c,true);a.openingDate=LocalDate.parse(value(date)).toString();a.liquid=liquid.isChecked();write(()->model.repository.saveAccount(a));});}
    private void transferForm(){
        List<Account> active=walletChoices(null);
        if(active.size()<2){new MaterialAlertDialogBuilder(this).setTitle("Move money").setMessage("Add at least two wallets in the same currency first.").setPositiveButton("OK",null).show();return;}
        List<String> labels=walletLabels(active,null);Form f=new Form();
        Spinner from=f.choice("From",labels,labels.get(0)),to=f.choice("To",labels,labels.get(1));
        EditText value=f.field("Amount","",true),fee=f.field("Fee (empty or 0 if none)","",true),date=f.field("Date (YYYY-MM-DD)",LocalDate.now().toString(),false),notes=f.field("Notes","",false);
        TextView hint=text(f.body,"",12,false,muted());String[] filled={""};
        Runnable suggest=()->{try{Account a=active.get(from.getSelectedItemPosition()),b=active.get(to.getSelectedItemPosition());
            if(!Account.MOBILE_MONEY.equals(a.type)){hint.setText("");return;}
            String operation=Account.CASH.equals(b.type)?MobileMoneyFeeBand.WITHDRAW:MobileMoneyFeeBand.SEND,who=a.provider.isEmpty()?a.name:a.provider;
            Optional<Long> found=com.example.financebuddy.data.WalletMath.suggestFee(data.feeBands,who,operation,a.currency,minor(value,a.currency,false),LocalDate.parse(value(date)));
            if(found.isPresent()){String shown=amount(found.get(),a.currency);if(value(fee).isEmpty()||value(fee).equals(filled[0])){fee.setText(shown);filled[0]=shown;}hint.setText("Fee filled from your "+who+" "+operation.toLowerCase(Locale.ROOT)+" band. Change it if your receipt differs.");}
            else hint.setText("No "+who+" "+operation.toLowerCase(Locale.ROOT)+" band covers this amount. Enter the fee from your receipt, or add bands under Mobile money fees.");
        }catch(RuntimeException e){hint.setText("");}};
        value.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence x,int a,int b,int c){}public void onTextChanged(CharSequence x,int a,int b,int c){suggest.run();}public void afterTextChanged(Editable e){}});
        from.setOnItemSelectedListener(new SimpleSelected(){public void selected(int p){suggest.run();}});to.setOnItemSelectedListener(new SimpleSelected(){public void selected(int p){suggest.run();}});
        String reference=UUID.randomUUID().toString();   // one per form: a retried Save cannot record twice
        f.note("A transfer is neither income nor spending. The fee is recorded as an expense from the sending wallet.");
        f.show("Move money",()->{Account a=active.get(from.getSelectedItemPosition()),b=active.get(to.getSelectedItemPosition());long amount=minor(value,a.currency,false),charge=value(fee).isEmpty()?0:minor(fee,a.currency,true);String day=actualDate(date).toString(),memo=value(notes);write(()->model.repository.recordTransfer(a.id,b.id,amount,charge,day,memo,reference));});
    }
    private static final List<String> FEE_OPERATIONS=Arrays.asList(MobileMoneyFeeBand.SEND,MobileMoneyFeeBand.WITHDRAW,MobileMoneyFeeBand.PAY);
    private void feeBands(){
        StringBuilder list=new StringBuilder("Enter the fees from your provider's current tariff. The app ships none, because tariffs change and differ by provider.\n\n");
        if(data.feeBands.isEmpty())list.append("No bands yet.");
        for(MobileMoneyFeeBand b:data.feeBands)list.append(b.provider).append(" · ").append(b.operation.toLowerCase(Locale.ROOT)).append(" · ").append(money(b.minAmountMinor,b.currency)).append("–").append(money(b.maxAmountMinor,b.currency)).append(": fee ").append(money(b.feeMinor,b.currency)).append(" (from ").append(b.effectiveFrom).append(")\n");
        MaterialAlertDialogBuilder dialog=new MaterialAlertDialogBuilder(this).setTitle("Mobile money fees").setMessage(list.toString()).setPositiveButton("Add band",(d,w)->feeBandForm()).setNegativeButton("Close",null);
        if(!data.feeBands.isEmpty())dialog.setNeutralButton("Remove a band",(d,w)->{String[] items=new String[data.feeBands.size()];for(int n=0;n<items.length;n++){MobileMoneyFeeBand b=data.feeBands.get(n);items[n]=b.provider+" "+b.operation.toLowerCase(Locale.ROOT)+" "+money(b.minAmountMinor,b.currency)+"–"+money(b.maxAmountMinor,b.currency);}
            new MaterialAlertDialogBuilder(this).setTitle("Remove which band?").setItems(items,(x,n)->{MobileMoneyFeeBand b=data.feeBands.get(n);write(()->model.repository.deleteFeeBand(b));}).show();});
        dialog.show();
    }
    private void feeBandForm(){Form f=new Form();
        EditText provider=f.field("Provider, e.g. MTN","",false);Spinner operation=f.choice("Operation",FEE_OPERATIONS,MobileMoneyFeeBand.SEND);
        EditText code=f.field("Currency code",currency,false),min=f.field("From amount","",true),max=f.field("To amount","",true),fee=f.field("Fee","",true),from=f.field("Effective from (YYYY-MM-DD)",LocalDate.now().withDayOfMonth(1).toString(),false);
        f.show("Add fee band",()->{MobileMoneyFeeBand b=new MobileMoneyFeeBand();String c=currency(code);b.provider=required(provider);b.operation=operation.getSelectedItem().toString();b.currency=c;b.minAmountMinor=minor(min,c,true);b.maxAmountMinor=minor(max,c,false);b.feeMinor=minor(fee,c,true);b.effectiveFrom=LocalDate.parse(value(from)).toString();write(()->model.repository.saveFeeBand(b));});}
    private void voidedEntries(){StringBuilder text=new StringBuilder("Voided entries stay for history and count in no total.\n\n");
        for(LedgerTransaction t:data.voidedTransactions)text.append(t.date).append(" · expense · ").append(t.description).append(" · ").append(money(t.amountMinor,t.currency)).append("\nReason: ").append(t.voidReason).append("\n\n");
        for(Income i:data.voidedIncome)text.append(i.date).append(" · income · ").append(i.source).append(" · ").append(money(i.amountMinor,i.currency)).append("\nReason: ").append(i.voidReason).append("\n\n");
        new MaterialAlertDialogBuilder(this).setTitle("Voided entries").setMessage(text.toString().trim()).setPositiveButton("Close",null).show();}
    /** Void, never delete: the entry stays in Activity → Voided with its reason and counts in no total. */
    private void voidForm(String what,java.util.function.Consumer<String> action){Form f=new Form();f.note("The "+what+" stays in your history, marked void, and is left out of every total and report. This cannot be undone.");EditText reason=f.field("Reason, e.g. entered twice","",false);f.show("Void "+what,()->{String r=required(reason);write(()->action.accept(r));});}
    private int dp(int n){return ui.dp(n);}
    private int muted(){return ui.muted();}
    private TextView text(LinearLayout parent,String value,int size,boolean bold,int color){return ui.text(parent,value,size,5,bold,color);}
    private LinearLayout card(LinearLayout parent){return ui.card(parent);}
    private void button(LinearLayout parent,String label,Runnable action){ui.outlinedButton(parent,label,action);}
    private android.widget.ArrayAdapter<String> adapter(List<String> labels){return ui.adapter(labels);}
    private Spinner spinner(LinearLayout parent,List<String> labels,String selected){return ui.spinner(parent,labels,selected);}
    private void confirm(String title,String message,Runnable action){ui.confirm(title,message,"Continue",action);}
    private void heading(String title,String subtitle){text(binding.content,title,28,true,0);text(binding.content,subtitle,14,false,muted());}
    private void section(String title){TextView view=text(binding.content,title,20,true,0);view.setPadding(0,dp(20),0,dp(8));}
    private LinearLayout card(){return card(binding.content);}
    private void stat(LinearLayout parent,String label,long value,int color){LinearLayout row=new LinearLayout(this);row.setGravity(android.view.Gravity.CENTER_VERTICAL);TextView left=new TextView(this);left.setText(label);left.setTextSize(13);row.addView(left,new LinearLayout.LayoutParams(0,-2,1));TextView right=new TextView(this);right.setText(money(value,currencyFor(parent)));right.setTextSize(14);right.setTypeface(null,android.graphics.Typeface.BOLD);if(color!=0)right.setTextColor(color);row.addView(right);row.setPadding(0,dp(7),0,dp(7));parent.addView(row);}
    private String currencyFor(LinearLayout parent){Object tag=parent.getTag();return tag instanceof String?(String)tag:currency;}
    private void progress(LinearLayout parent,long value,long total){LinearProgressIndicator bar=new LinearProgressIndicator(this);bar.setMax(100);bar.setProgress(Math.max(0,Math.min(100,percent(value,total))));bar.setIndicatorColor(total>0&&value>total?RED:GREEN);bar.setTrackThickness(dp(6));bar.setTrackCornerRadius(dp(3));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(8));p.setMargins(0,dp(8),0,dp(8));parent.addView(bar,p);}
    private void bar(LinearLayout parent,String label,long value,long max,int color){text(parent,label+" · "+money(value,currency),14,true,color);progress(parent,value,max);}
    private void empty(String title,String subtitle,String action,Runnable run){LinearLayout box=card();text(box,title,20,true,0);text(box,subtitle,14,false,muted());button(box,action,run);}
    private abstract static class SimpleSelected implements AdapterView.OnItemSelectedListener{public void onItemSelected(AdapterView<?> a,View v,int position,long id){selected(position);}public void onNothingSelected(AdapterView<?> a){}public abstract void selected(int position);}
    private class Form extends MaterialForm { Form(){super(MainActivity.this.ui);} }
}

