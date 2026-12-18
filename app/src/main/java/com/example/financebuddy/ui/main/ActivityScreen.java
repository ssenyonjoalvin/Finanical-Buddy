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

/** The Activity tab: expenses and income, their forms, quick add, voiding. */
public final class ActivityScreen extends AppScreen {
    public ActivityScreen(Shell app) { super(app); }

    /** UI refresh: title with search and ⋯, All / Income / Expenses pills, In and Out tiles, rows grouped by day. */
    public void transactions(){transactions("Activity",24);}
    /** Refocus: the Money tab shows this list under its own heading ("History"). */
    public void transactions(String heading,int size){
        LinearLayout top=new LinearLayout(activity);top.setGravity(android.view.Gravity.CENTER_VERTICAL);app.content.addView(top);
        if(size<24)top.setPadding(0,dp(16),0,0);
        TextView title=new TextView(activity);title.setText(heading);title.setTextSize(size);title.setTypeface(null,android.graphics.Typeface.BOLD);androidx.core.view.ViewCompat.setAccessibilityHeading(title,true);
        top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        iconButton(top,com.example.financebuddy.R.drawable.ic_k_search,"Search",()->{app.activitySearch=!app.activitySearch;if(!app.activitySearch)app.query="";activity.render();});
        int voided=app.data.voidedTransactions.size()+app.data.voidedIncome.size();
        iconButton(top,com.example.financebuddy.R.drawable.ic_k_more,"More activity options",()->{
            List<String> labels=new ArrayList<>(Arrays.asList("+ Expense","+ Income","Split income across budgets"));List<Runnable> actions=new ArrayList<>(Arrays.asList(()->expenseForm(null),()->incomeForm(null),this::splitIncomeForm));
            if(voided>0){labels.add("Voided entries ("+voided+") · history only");actions.add(this::voidedEntries);}
            app.kit.sheet("Activity",labels.toArray(new String[0]),actions.toArray(new Runnable[0]));});
        if(app.activitySearch||!app.query.isEmpty()){
            EditText search=new EditText(activity);search.setSingleLine();search.setMinimumHeight(dp(48));search.setHint("Search");search.setText(app.query);
            com.example.financebuddy.ui.common.A11y.label(search,"Search descriptions, sources or categories");app.content.addView(search);
            search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int st,int before,int count){app.query=s.toString();fillTransactions(listHolder);}public void afterTextChanged(Editable e){}});
            if(app.activitySearch&&app.query.isEmpty())search.requestFocus();
        }
        app.kit.pills(app.content,new String[]{"All","Income","Expenses"},app.activityFilter,i->{app.activityFilter=i;activity.render();});
        filters();
        LinearLayout list=new LinearLayout(activity);list.setOrientation(LinearLayout.VERTICAL);app.content.addView(list);listHolder=list;
        fillTransactions(list);
    }
    private LinearLayout listHolder;
    private void iconButton(LinearLayout parent,int icon,String label,Runnable action){
        ImageButton b=new ImageButton(activity);b.setImageResource(icon);b.setImageTintList(android.content.res.ColorStateList.valueOf(app.homeWidgets.color(com.example.financebuddy.R.color.fb_text)));
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setShape(android.graphics.drawable.GradientDrawable.OVAL);bg.setColor(app.homeWidgets.color(com.example.financebuddy.R.color.fb_surface));b.setBackground(bg);
        b.setContentDescription(label);b.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(48),dp(48));p.setMargins(dp(8),0,0,0);parent.addView(b,p);
    }
    void fillTransactions(LinearLayout list){
        list.removeAllViews();
        String q=app.query.toLowerCase(Locale.ROOT);
        List<ActivityRow> rows=new ArrayList<>();long in=0,out=0;
        for(Income i:app.data.income)if(matches(i.currency,i.date)&&(i.source+" "+i.notes).toLowerCase(Locale.ROOT).contains(q)){in=add(in,i.amountMinor);if(app.activityFilter!=2)rows.add(new ActivityRow(i.date,box->incomeCard(box,i)));}
        for(LedgerTransaction t:app.data.transactions)if(matches(t.currency,t.date)&&(t.description+" "+t.notes+" "+categoryName(t.categoryId)).toLowerCase(Locale.ROOT).contains(q)){out=add(out,t.amountMinor);if(app.activityFilter!=1)rows.add(new ActivityRow(t.date,box->expenseCard(box,t)));}
        LinearLayout tiles=new LinearLayout(activity);list.addView(tiles);
        sumTile(tiles,"In","+"+money(in,app.currency),GREEN,0);sumTile(tiles,"Out","−"+money(out,app.currency),RED,dp(10));
        rows.sort((a,b)->b.date.compareTo(a.date));
        LinearLayout box=card(list);
        if(rows.isEmpty()){text(box,app.query.isEmpty()?"Nothing recorded in this period yet. Tap + to add.":"Nothing matches “"+app.query+"”.",15,false,muted());return;}
        String day=null;int order=0;
        for(ActivityRow row:rows){
            if(!row.date.equals(day)){day=row.date;app.kit.dayLabel(box,dayName(day));}
            int before=box.getChildCount();row.show.accept(box);
            if(box.getChildCount()>before)app.kit.rise(box.getChildAt(box.getChildCount()-1),order++);
        }
    }
    private void sumTile(LinearLayout parent,String label,String value,int color,int marginStart){
        LinearLayout tile=card(parent);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(marginStart,dp(12),0,0);((View)tile.getParent()).setLayoutParams(p);
        text(tile,label,12,false,muted());TextView v=text(tile,value,18,true,color);v.setSingleLine();
        ((View)tile.getParent()).setContentDescription(label+" "+value);
    }
    /** "Today", "Yesterday", else "15 Dec" (with the year when it isn't this year). */
    static String dayName(String iso){
        LocalDate d=LocalDate.parse(iso),now=LocalDate.now();
        if(d.equals(now))return "Today";if(d.equals(now.minusDays(1)))return "Yesterday";
        return d.format(java.time.format.DateTimeFormatter.ofPattern(d.getYear()==now.getYear()?"d MMM":"d MMM yyyy",Locale.getDefault()));
    }
    static class ActivityRow{String date;java.util.function.Consumer<LinearLayout> show;ActivityRow(String d,java.util.function.Consumer<LinearLayout> r){date=d;show=r;}}
    public void expenseCard(LedgerTransaction t){expenseCard(card(),t);}
    public void expenseCard(LinearLayout parent,LedgerTransaction t){
        String name=t.description.isEmpty()?categoryName(t.categoryId):t.description;
        String sub=categoryName(t.categoryId)+" · "+t.paymentMethod+(t.notes.isEmpty()?"":" · "+t.notes);
        LinearLayout row=app.kit.row(parent,app.kit.forName(categoryName(t.categoryId)+" "+name,false),name,sub,"−"+money(t.amountMinor,t.currency),RED,()->expenseOptions(t));
        com.example.financebuddy.ui.common.A11y.onTap(row,"edit or void this expense");
    }
    /** Edit or void: from an Activity card or a Home row. */
    public void expenseOptions(LedgerTransaction t){app.kit.sheet("Expense options",new String[]{"Edit expense","Void expense"},new Runnable[]{()->expenseForm(t),()->voidForm("expense",reason->app.model.repository.voidTransaction(t.id,reason))});}
    void incomeCard(LinearLayout parent,Income i){
        String sub="Income"+(i.budgetId==null?"":" · "+budgetName(i.budgetId))+(i.frequency.equals("ONCE")?"":" · "+i.frequency.toLowerCase(Locale.ROOT));
        LinearLayout row=app.kit.row(parent,app.kit.forName(i.source,true),i.source,sub,"+"+money(i.amountMinor,i.currency),GREEN,()->incomeOptions(i));
        com.example.financebuddy.ui.common.A11y.onTap(row,"edit or void this income");
    }
    public void incomeOptions(Income i){app.kit.sheet("Income options",new String[]{"Edit income","Void income"},new Runnable[]{()->incomeForm(i),()->voidForm("income",reason->app.model.repository.voidIncome(i.id,reason))});}
    public void expenseForm(LedgerTransaction old){FormDialog.open(activity,FormDialog.EXPENSE,old==null?-1:old.id);}
    /** Built for FormDialog, which re-creates it after rotation. */
    public androidx.appcompat.app.AlertDialog expenseDialog(LedgerTransaction old){return expenseDialog(old,old);}
    /** @param old the expense being edited, or null for a new one; @param seed what the fields start with (old, or a quick-add draft). */
    public androidx.appcompat.app.AlertDialog expenseDialog(LedgerTransaction old,LedgerTransaction seed){Form f=new Form();EditText amount=f.field("Amount",seed==null||seed.amountMinor==0?"":amount(seed.amountMinor,seed.currency),true),code=f.field("Currency code",seed==null?app.currency:seed.currency,false),description=f.field("Description (optional)",seed==null?"":seed.description,false),date=f.field("Transaction date (YYYY-MM-DD)",seed==null?LocalDate.now().toString():seed.date,false);List<Budget> budgets=editableBudgets(seed==null?null:seed.budgetId);Spinner budget=f.choice("Budget",budgetNames(budgets),selectedBudget(seed==null?null:seed.budgetId,budgets));List<BudgetCategory> categories=new ArrayList<>();Spinner category=f.choice("Category",Collections.singletonList("Uncategorized"),"Uncategorized");Runnable updateCategories=()->{categories.clear();Budget chosen=budget.getSelectedItemPosition()==0?null:budgets.get(budget.getSelectedItemPosition()-1);List<String> labels=new ArrayList<>();labels.add("Uncategorized");for(BudgetCategory c:app.data.categories)if(chosen!=null&&c.budgetId==chosen.id){categories.add(c);labels.add(c.name);}category.setAdapter(adapter(labels));if(seed!=null&&seed.categoryId!=null)for(int j=0;j<categories.size();j++)if(categories.get(j).id==seed.categoryId)category.setSelection(j+1);};budget.setOnItemSelectedListener(new SimpleSelected(){public void selected(int p){updateCategories.run();}});updateCategories.run();Spinner method=f.choice("Payment method",Arrays.asList("Cash","Mobile Money","Bank transfer","Debit card","Other"),seed==null?"Cash":seed.paymentMethod);List<Account> expenseWallets=walletChoices(seed==null?null:seed.accountId);Spinner wallet=f.choice("Wallet (a chosen wallet sets the payment method)",walletLabels(expenseWallets,"Match payment method"),walletLabel(seed==null?null:seed.accountId,expenseWallets,"Match payment method"));EditText notes=f.field("Notes",seed==null?"":seed.notes,false);CheckBox recurring=new CheckBox(activity);recurring.setText("Mark as recurring expense (manual entry)");recurring.setChecked(seed!=null&&seed.recurring);f.body.addView(recurring);
        return f.create(old==null?"Record expense":"Edit expense",()->{String c=currency(code),desc=value(description),day=actualDate(date).toString();long value=minor(amount,c,false);Budget chosen=budget.getSelectedItemPosition()==0?null:budgets.get(budget.getSelectedItemPosition()-1);BudgetCategory selected=category.getSelectedItemPosition()==0?null:categories.get(category.getSelectedItemPosition()-1);if(chosen!=null){if(chosen.status.equals("ARCHIVED"))throw new IllegalArgumentException("Archived budgets are read-only");if(!chosen.currency.equals(c))throw new IllegalArgumentException("Expense and budget currencies must match");if(!ExpenseChecks.covers(day,chosen))throw new IllegalArgumentException("Transaction date must fall within the budget period");}LedgerTransaction t=old==null?new LedgerTransaction():detached(old);long previous=old==null?0:old.amountMinor;Runnable save=()->{t.amountMinor=value;t.currency=c;t.description=desc;t.date=day;t.budgetId=chosen==null?null:chosen.id;t.categoryId=selected==null?null:selected.id;t.paymentMethod=method.getSelectedItem().toString();t.accountId=chosenWallet(wallet,expenseWallets);t.notes=value(notes);t.recurring=recurring.isChecked();t.updatedAt=System.currentTimeMillis();write(()->{app.model.repository.saveTransaction(t);});};boolean warn=!ExpenseChecks.warnings(app.data,c,day,value,chosen,selected,old).isEmpty();if(warn)confirm("This expense exceeds your plan or recorded funds","You can still record a genuine expense. Review your income and consider reallocating your budget afterwards.",save);else save.run();});
    }
    public void incomeForm(Income old){FormDialog.open(activity,FormDialog.INCOME,old==null?-1:old.id);}
    /** Built for FormDialog, which re-creates it after rotation. */
    public androidx.appcompat.app.AlertDialog incomeDialog(Income old){Form f=new Form();EditText amount=f.field("Amount",old==null?"":amount(old.amountMinor,old.currency),true),code=f.field("Currency code",old==null?app.currency:old.currency,false),source=f.field("Income source",old==null?"":old.source,false),date=f.field("Date received (YYYY-MM-DD)",old==null?LocalDate.now().toString():old.date,false);List<Budget> budgets=editableBudgets(old==null?null:old.budgetId);Spinner budget=f.choice("Allocate to budget (optional)",budgetNames(budgets),selectedBudget(old==null?null:old.budgetId,budgets));Spinner frequency=f.choice("Frequency",Arrays.asList("ONCE","DAILY","WEEKLY","MONTHLY","YEARLY"),old==null?"ONCE":old.frequency);f.note("Frequency describes this income. Future payments are recorded when received.");List<Account> incomeWallets=walletChoices(old==null?null:old.accountId);Spinner wallet=f.choice("Received into",walletLabels(incomeWallets,"Cash (automatic)"),walletLabel(old==null?null:old.accountId,incomeWallets,"Cash (automatic)"));EditText notes=f.field("Notes",old==null?"":old.notes,false);return f.create(old==null?"Record income":"Edit income",()->{String c=currency(code),s=required(source),day=actualDate(date).toString();long value=minor(amount,c,false);Budget b=budget.getSelectedItemPosition()==0?null:budgets.get(budget.getSelectedItemPosition()-1);if(b!=null&&(!b.currency.equals(c)||b.status.equals("ARCHIVED")))throw new IllegalArgumentException("Choose an active budget in the same currency");if(b!=null&&(day.compareTo(b.startDate)<0||day.compareTo(b.endDate)>0))throw new IllegalArgumentException("Income date must fall within the budget period");Income i=old==null?new Income():detached(old);i.amountMinor=value;i.currency=c;i.source=s;i.date=day;i.budgetId=b==null?null:b.id;i.frequency=frequency.getSelectedItem().toString();i.notes=value(notes);i.accountId=chosenWallet(wallet,incomeWallets);i.updatedAt=System.currentTimeMillis();boolean fresh=old==null;write(()->{long id=app.model.repository.saveIncome(i);if(fresh)activity.runOnUiThread(()->activity.openAllocate(id));});});}
    void splitIncomeForm(){
        Form f=new Form();String code=app.currency;f.note("Allocate one received income across active "+code+" budgets. Only the allocated parts are recorded, so the total is counted once.");EditText source=f.field("Income source","",false),total=f.field("Total received ("+code+")","",true),day=f.field("Date received (YYYY-MM-DD)",LocalDate.now().toString(),false);
        List<Budget> budgets=new ArrayList<>();List<EditText> allocations=new ArrayList<>();for(Budget b:app.data.budgets)if(b.status.equals("ACTIVE")&&b.currency.equals(code)){budgets.add(b);allocations.add(f.field("Allocate to "+b.name,"0",true));}EditText unallocated=f.field("Keep outside budgets","0",true),notes=f.field("Notes","",false);
        f.show("Split income across budgets",()->{String name=required(source),date=actualDate(day).toString();long received=minor(total,code,false),sum=0;List<Income> parts=new ArrayList<>();for(int i=0;i<budgets.size();i++){long amount=minor(allocations.get(i),code,true);if(amount==0)continue;Budget b=budgets.get(i);if(!within(date,b))throw new IllegalArgumentException("Date must be within "+b.name+" to allocate income there");Income entry=new Income();entry.source=name;entry.currency=code;entry.amountMinor=amount;entry.date=date;entry.budgetId=b.id;entry.notes=value(notes);parts.add(entry);sum=add(sum,amount);}long remaining=minor(unallocated,code,true);if(remaining>0){Income entry=new Income();entry.source=name;entry.currency=code;entry.amountMinor=remaining;entry.date=date;entry.notes=value(notes);parts.add(entry);sum=add(sum,remaining);}if(sum!=received)throw new IllegalArgumentException("Allocations must total "+money(received,code)+". Current total: "+money(sum,code));write(()->app.model.repository.saveIncomeAllocations(parts));});
    }

    public void quickAdd(){if(app.screen==1){app.budgetsScreen.budgetForm(null);return;}if(app.screen==3){app.goalsScreen.goalForm(null);return;}if(app.screen==5){app.debtsScreen.debtForm(null);return;}new MaterialAlertDialogBuilder(activity).setTitle("Add to your finances").setItems(new String[]{"Expense","Income","Budget","Savings goal","Debt"},(d,w)->{switch(w){case 0:expenseForm(null);break;case 1:incomeForm(null);break;case 2:app.budgetsScreen.budgetForm(null);break;case 3:app.goalsScreen.goalForm(null);break;case 4:app.debtsScreen.debtForm(null);}}).show();}
    void voidedEntries(){StringBuilder text=new StringBuilder("Voided entries stay for history and count in no total.\n\n");
        for(LedgerTransaction t:app.data.voidedTransactions)text.append(t.date).append(" · expense · ").append(t.description).append(" · ").append(money(t.amountMinor,t.currency)).append("\nReason: ").append(t.voidReason).append("\n\n");
        for(Income i:app.data.voidedIncome)text.append(i.date).append(" · income · ").append(i.source).append(" · ").append(money(i.amountMinor,i.currency)).append("\nReason: ").append(i.voidReason).append("\n\n");
        new MaterialAlertDialogBuilder(activity).setTitle("Voided entries").setMessage(text.toString().trim()).setPositiveButton("Close",null).show();}
    /** Void, never delete: the entry stays in Activity → Voided with its reason and counts in no total. */
    public void voidForm(String what,java.util.function.Consumer<String> action){Form f=new Form();f.note("The "+what+" stays in your history, marked void, and is left out of every total and report. This cannot be undone.");EditText reason=f.field("Reason, e.g. entered twice","",false);f.show("Void "+what,()->{String r=required(reason);write(()->action.accept(r));});}
}
