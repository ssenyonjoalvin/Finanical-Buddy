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

/** The Activity tab: expenses and income, their forms, quick add, voiding. */
public final class ActivityScreen extends AppScreen {
    public ActivityScreen(Shell app) { super(app); }

    /** The history's page title, with search and ⋯. */
    public void historyTitle(String heading){
        LinearLayout top=new LinearLayout(activity);top.setGravity(android.view.Gravity.CENTER_VERTICAL);app.content.addView(top);
        top.setPadding(0,dp(8),0,0);
        TextView title=new TextView(activity);title.setText(heading);title.setTextSize(24);title.setTypeface(null,android.graphics.Typeface.BOLD);androidx.core.view.ViewCompat.setAccessibilityHeading(title,true);
        top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        iconButton(top,com.example.financebuddy.R.drawable.ic_k_search,"Search",()->{app.activitySearch=!app.activitySearch;if(!app.activitySearch)app.query="";activity.render();});
        int voided=app.data.voidedTransactions.size()+app.data.voidedIncome.size();
        iconButton(top,com.example.financebuddy.R.drawable.ic_k_more,"More activity options",()->{
            List<String> labels=new ArrayList<>(Arrays.asList("+ Expense","+ Income"));List<Runnable> actions=new ArrayList<>(Arrays.asList(()->expenseForm(null),()->incomeForm(null)));
            if(voided>0){labels.add("Voided entries ("+voided+") · history only");actions.add(this::voidedEntries);}
            app.kit.sheet("Activity",labels.toArray(new String[0]),actions.toArray(new Runnable[0]));});
    }
    /** The search field when asked for, which filters are on, In and Out tiles, then the entries grouped by day. */
    public void history(){
        if(app.activitySearch||!app.query.isEmpty()){
            EditText search=new EditText(activity);search.setSingleLine();search.setMinimumHeight(dp(48));search.setHint("Search");search.setText(app.query);
            com.example.financebuddy.ui.common.A11y.label(search,"Search descriptions, sources or categories");app.content.addView(search);
            search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int st,int before,int count){app.query=s.toString();fillTransactions(listHolder);}public void afterTextChanged(Editable e){}});
            if(app.activitySearch&&app.query.isEmpty())search.requestFocus();
        }
        text(app.content,filter().summary(),14,true,0).setPadding(0,dp(16),0,0);
        text(app.content,com.example.financebuddy.ui.common.Dates.range(rangeStart(),rangeEnd()),12,false,muted());
        LinearLayout list=new LinearLayout(activity);list.setOrientation(LinearLayout.VERTICAL);app.content.addView(list);listHolder=list;
        fillTransactions(list);
    }
    private LinearLayout listHolder;
    private HistoryFilter filter(){return new HistoryFilter(app.activityFilter,app.period,app.currency,app.customStart,app.customEnd);}
    /** Slides up from the bottom. Every choice goes into a draft; only "Show results" applies it, so several can be set at once. */
    public void filterSheet(){
        HistoryFilter draft=filter();
        com.google.android.material.bottomsheet.BottomSheetDialog dialog=new com.google.android.material.bottomsheet.BottomSheetDialog(activity);
        LinearLayout body=app.ui.column(20,16);
        TextView title=text(body,"Filter",20,true,0);androidx.core.view.ViewCompat.setAccessibilityHeading(title,true);
        LinearLayout choices=new LinearLayout(activity);choices.setOrientation(LinearLayout.VERTICAL);body.addView(choices);
        EditText[] range=new EditText[2];
        Runnable[] draw=new Runnable[1];
        draw[0]=()->{
            choices.removeAllViews();
            chips(choices,"Show",Arrays.asList(HistoryFilter.SHOW),HistoryFilter.SHOW[draft.show],v->draft.show=Arrays.asList(HistoryFilter.SHOW).indexOf(v));
            LinearLayout dates=new LinearLayout(activity);dates.setOrientation(LinearLayout.VERTICAL);
            Runnable custom=()->dates.setVisibility(HistoryFilter.CUSTOM.equals(draft.period)?View.VISIBLE:View.GONE);
            chips(choices,"Period",PERIODS,draft.period,v->{draft.period=v;custom.run();});
            choices.addView(dates);custom.run();
            range[0]=com.example.financebuddy.ui.common.Fields.date(app.ui,dates,"Start date",draft.start.toString());
            range[1]=com.example.financebuddy.ui.common.Fields.date(app.ui,dates,"End date",draft.end.toString());
            chips(choices,"Currency (for the whole app)",currencies(),draft.currency,v->draft.currency=v);
        };
        draw[0].run();
        LinearLayout buttons=new LinearLayout(activity);buttons.setGravity(android.view.Gravity.CENTER_VERTICAL);buttons.setPadding(0,dp(8),0,0);body.addView(buttons);
        app.ui.outlinedButton(buttons,"Reset",()->{draft.reset();draw[0].run();});
        MaterialButton apply=app.kit.primary(buttons,"Show results",()->{
            if(HistoryFilter.CUSTOM.equals(draft.period)){draft.start=date(range[0]);draft.end=date(range[1]);}
            if(draft.problem()!=null){toast(draft.problem());return;}
            dialog.dismiss();apply(draft);});
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(12),0,0,0);apply.setLayoutParams(p);
        androidx.core.widget.NestedScrollView scroll=new androidx.core.widget.NestedScrollView(activity);scroll.addView(body);
        dialog.setContentView(scroll);
        dialog.getBehavior().setSkipCollapsed(true);dialog.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        dialog.show();
    }
    private void apply(HistoryFilter f){
        app.activityFilter=f.show;app.period=f.period;app.customStart=f.start;app.customEnd=f.end;
        if(!f.currency.equals(app.currency)){app.currency=f.currency;activity.getPreferences(MODE_PRIVATE).edit().putString("currency",f.currency).apply();}
        activity.render();
    }
    /** A labelled group of chips that wraps onto more lines, exactly one chosen. */
    private void chips(LinearLayout into,String label,List<String> options,String chosen,java.util.function.Consumer<String> onChoose){
        text(into,label,14,true,muted()).setPadding(0,dp(12),0,0);
        com.google.android.material.chip.ChipGroup group=new com.google.android.material.chip.ChipGroup(activity);group.setSingleSelection(true);group.setSelectionRequired(true);group.setChipSpacingHorizontal(dp(8));
        int[][] states={{android.R.attr.state_checked},{}};
        for(String option:options){
            com.google.android.material.chip.Chip chip=new com.google.android.material.chip.Chip(activity);chip.setId(View.generateViewId());chip.setText(option);chip.setTextSize(14);
            chip.setCheckable(true);chip.setCheckedIconVisible(false);chip.setChipStrokeWidth(0);chip.setChipMinHeight(dp(40));chip.setEnsureMinTouchTargetSize(true);
            chip.setChipBackgroundColor(new android.content.res.ColorStateList(states,new int[]{app.homeWidgets.color(com.example.financebuddy.R.color.fb_card_end),app.homeWidgets.color(com.example.financebuddy.R.color.fb_tint)}));
            chip.setTextColor(new android.content.res.ColorStateList(states,new int[]{app.homeWidgets.color(com.example.financebuddy.R.color.fb_on_card),app.homeWidgets.color(com.example.financebuddy.R.color.fb_on_tint)}));
            group.addView(chip);
            if(option.equals(chosen))group.check(chip.getId());
            chip.setOnClickListener(v->onChoose.accept(option));
        }
        into.addView(group,new LinearLayout.LayoutParams(-1,-2));
    }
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
        for(LedgerTransaction t:app.data.transactions)if(matches(t.currency,t.date)&&(t.description+" "+t.notes+" "+app.data.categoryName(t)).toLowerCase(Locale.ROOT).contains(q)){out=add(out,t.amountMinor);if(app.activityFilter!=1)rows.add(new ActivityRow(t.date,box->expenseCard(box,t)));}
        LinearLayout tiles=new LinearLayout(activity);list.addView(tiles);
        sumTile(tiles,"In","+"+money(in,app.currency),GREEN,0);sumTile(tiles,"Out","−"+money(out,app.currency),RED,dp(10));
        rows.sort((a,b)->b.date.compareTo(a.date));
        LinearLayout box=card(list);
        if(rows.isEmpty()){text(box,app.query.isEmpty()?"Nothing here for these filters. Tap Filter to choose another period.":"Nothing matches “"+app.query+"”.",15,false,muted());return;}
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
        return com.example.financebuddy.ui.common.Dates.day(iso);
    }
    static class ActivityRow{String date;java.util.function.Consumer<LinearLayout> show;ActivityRow(String d,java.util.function.Consumer<LinearLayout> r){date=d;show=r;}}
    public void expenseCard(LedgerTransaction t){expenseCard(card(),t);}
    public void expenseCard(LinearLayout parent,LedgerTransaction t){
        String name=t.description.isEmpty()?app.data.categoryName(t):t.description;
        String sub=app.data.categoryName(t)+" · "+t.paymentMethod+(t.notes.isEmpty()?"":" · "+t.notes);
        LinearLayout row=app.kit.row(parent,app.kit.forName(app.data.categoryName(t)+" "+name,false),name,sub,"−"+money(t.amountMinor,t.currency),RED,()->expenseOptions(t));
        com.example.financebuddy.ui.common.A11y.onTap(row,"edit or void this expense");
    }
    /** Edit or void: from an Activity card or a Home row. */
    public void expenseOptions(LedgerTransaction t){app.kit.sheet("Expense options",new String[]{"Edit expense","Void expense"},new Runnable[]{()->expenseForm(t),()->voidForm("expense",reason->app.model.repository.voidTransaction(t.id,reason))});}
    void incomeCard(LinearLayout parent,Income i){
        String sub="Income"+(i.frequency.equals("ONCE")?"":" · "+i.frequency.toLowerCase(Locale.ROOT));
        LinearLayout row=app.kit.row(parent,app.kit.forName(i.source,true),i.source,sub,"+"+money(i.amountMinor,i.currency),GREEN,()->incomeOptions(i));
        com.example.financebuddy.ui.common.A11y.onTap(row,"edit or void this income");
    }
    public void incomeOptions(Income i){app.kit.sheet("Income options",new String[]{"Edit income","Void income"},new Runnable[]{()->incomeForm(i),()->voidForm("income",reason->app.model.repository.voidIncome(i.id,reason))});}
    public void expenseForm(LedgerTransaction old){FormDialog.open(activity,FormDialog.EXPENSE,old==null?-1:old.id);}
    /** Built for FormDialog, which re-creates it after rotation. */
    public androidx.appcompat.app.AlertDialog expenseDialog(LedgerTransaction old){return expenseDialog(old,old);}
    /** @param old the expense being edited, or null for a new one; @param seed what the fields start with (old, or a quick-add draft). */
    public androidx.appcompat.app.AlertDialog expenseDialog(LedgerTransaction old,LedgerTransaction seed){
        Form f=new Form();
        EditText amount=f.amountField("Amount",seed==null||seed.amountMinor==0?"":amount(seed.amountMinor,seed.currency)),code=f.extraField("Currency code",seed==null?app.currency:seed.currency,false);
        CategorySpinner category=f.add("Category",new CategorySpinner(app,"Uncategorized",seed==null?null:seed.globalCategoryId));
        EditText description=f.field("Description (optional)",seed==null?"":seed.description,false),date=f.dateField("Date",seed==null?LocalDate.now().toString():seed.date);
        Spinner method=f.extraChoice("Payment method",Arrays.asList("Cash","Mobile Money","Bank transfer","Debit card","Other"),seed==null?"Cash":seed.paymentMethod);
        List<Account> expenseWallets=walletChoices(seed==null?null:seed.accountId);
        Spinner wallet=f.choice("Wallet",walletLabels(expenseWallets,"Match payment method"),walletLabel(seed==null?null:seed.accountId,expenseWallets,"Match payment method"));
        EditText notes=f.extraField("Notes",seed==null?"":seed.notes,false);CheckBox recurring=f.extraCheck("Mark as recurring (entered by hand)",seed!=null&&seed.recurring);
        return f.create(old==null?"Record expense":"Edit expense",()->{
            String c=currency(code),desc=value(description),day=actualDate(date).toString();long value=minor(amount,c,false);
            Long global=category.categoryId();
            LedgerTransaction t=old==null?new LedgerTransaction():detached(old);
            Runnable save=()->{
                t.amountMinor=value;t.currency=c;t.description=desc;t.date=day;t.budgetId=null;t.categoryId=null;t.globalCategoryId=global;
                t.paymentMethod=method.getSelectedItem().toString();t.accountId=chosenWallet(wallet,expenseWallets);t.notes=value(notes);t.recurring=recurring.isChecked();t.updatedAt=System.currentTimeMillis();
                write(()->app.model.repository.saveTransaction(t));
            };
            if(ExpenseChecks.overCash(app.data,c,day,value,old)==0)save.run();
            else confirm("This is more than the money you have recorded","You can still save it. Check that all your income is recorded.",save);
        });
    }
    public void incomeForm(Income old){FormDialog.open(activity,FormDialog.INCOME,old==null?-1:old.id);}
    /** Built for FormDialog, which re-creates it after rotation. */
    public androidx.appcompat.app.AlertDialog incomeDialog(Income old){Form f=new Form();EditText amount=f.amountField("Amount",old==null?"":amount(old.amountMinor,old.currency)),code=f.extraField("Currency code",old==null?app.currency:old.currency,false),source=f.field("Income source",old==null?"":old.source,false),date=f.dateField("Date received",old==null?LocalDate.now().toString():old.date);Spinner frequency=f.extraChoice("How often you get it",Arrays.asList("ONCE","DAILY","WEEKLY","MONTHLY","YEARLY"),old==null?"ONCE":old.frequency);List<Account> incomeWallets=walletChoices(old==null?null:old.accountId);Spinner wallet=f.choice("Received into",walletLabels(incomeWallets,"Cash (automatic)"),walletLabel(old==null?null:old.accountId,incomeWallets,"Cash (automatic)"));EditText notes=f.extraField("Notes",old==null?"":old.notes,false);return f.create(old==null?"Record income":"Edit income",()->{String c=currency(code),s=required(source),day=actualDate(date).toString();long value=minor(amount,c,false);Income i=old==null?new Income():detached(old);i.amountMinor=value;i.currency=c;i.source=s;i.date=day;i.budgetId=null;i.frequency=frequency.getSelectedItem().toString();i.notes=value(notes);i.accountId=chosenWallet(wallet,incomeWallets);i.updatedAt=System.currentTimeMillis();boolean fresh=old==null;write(()->{long id=app.model.repository.saveIncome(i);if(fresh)activity.runOnUiThread(()->activity.openAllocate(id));});});}
    public void quickAdd(){new MaterialAlertDialogBuilder(activity).setTitle("Add to your finances").setItems(new String[]{"Expense","Income","Savings goal","Debt"},(d,w)->{switch(w){case 0:expenseForm(null);break;case 1:incomeForm(null);break;case 2:app.goalsScreen.goalForm(null);break;case 3:app.debtsScreen.debtForm(null);}}).show();}
    void voidedEntries(){StringBuilder text=new StringBuilder("Voided entries stay for history and count in no total.\n\n");
        for(LedgerTransaction t:app.data.voidedTransactions)text.append(com.example.financebuddy.ui.common.Dates.day(t.date)).append(" · expense · ").append(t.description).append(" · ").append(money(t.amountMinor,t.currency)).append("\nReason: ").append(t.voidReason).append("\n\n");
        for(Income i:app.data.voidedIncome)text.append(com.example.financebuddy.ui.common.Dates.day(i.date)).append(" · income · ").append(i.source).append(" · ").append(money(i.amountMinor,i.currency)).append("\nReason: ").append(i.voidReason).append("\n\n");
        new MaterialAlertDialogBuilder(activity).setTitle("Voided entries").setMessage(text.toString().trim()).setPositiveButton("Close",null).show();}
    /** Void, never delete: the entry stays in Activity → Voided with its reason and counts in no total. */
    public void voidForm(String what,java.util.function.Consumer<String> action){Form f=new Form();f.note("The "+what+" stays in your history, marked void, and is left out of every total and report. This cannot be undone.");EditText reason=f.field("Reason, e.g. entered twice","",false);f.show("Void "+what,()->{String r=required(reason);write(()->action.accept(r));});}
}
