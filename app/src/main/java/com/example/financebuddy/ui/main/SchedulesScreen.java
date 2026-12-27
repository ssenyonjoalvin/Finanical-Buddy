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

/** The Schedules screen (from More): recurring transactions, catch-up and reminders. */
public final class SchedulesScreen extends AppScreen {
    public SchedulesScreen(Shell app) { super(app); }

    /** UI refresh: bills and income on a schedule as rows, then reminders; actions in a sheet. */
    public void schedules(){
        app.goalsScreen.titleRow("Bills & reminders","+ Schedule","Add a recurring transaction",()->recurringForm(null));
        LinearLayout box=card();
        TextView h=text(box,"Scheduled",16,true,0);androidx.core.view.ViewCompat.setAccessibilityHeading(h,true);
        if(app.data.recurring.isEmpty())text(box,"No recurring bills or income yet.",14,false,muted());
        int order=0;
        for(RecurringTransaction r:app.data.recurring){
            boolean income=r.type.equals("INCOME"),attention=com.example.financebuddy.data.FinanceRepository.NEEDS_ATTENTION.equals(r.status);
            String sub=r.frequency.charAt(0)+r.frequency.substring(1).toLowerCase(java.util.Locale.ROOT)+" · next "+com.example.financebuddy.ui.common.Dates.day(r.nextDate)+(r.enabled?"":" · paused")+(attention?" · needs attention":"");
            LinearLayout row=app.kit.row(box,app.kit.forName(r.name,income),r.name,sub,(income?"+ ":"− ")+money(r.amountMinor,r.currency),income?GREEN:0,()->app.kit.sheet(r.name,
                    new String[]{"Edit schedule",r.enabled?"Pause":"Enable","Delete schedule"},
                    new Runnable[]{()->recurringForm(r),()->writeSchedule(()->{RecurringTransaction copy=detached(r);copy.enabled=!r.enabled;if(copy.enabled)copy.status="ACTIVE";copy.updatedAt=System.currentTimeMillis();app.model.repository.saveRecurring(copy);}),
                            ()->confirm("Delete schedule?","Previously recorded transactions stay in your history.",()->write(()->app.model.repository.deleteRecurring(r)))}));
            if(!r.enabled)row.setAlpha(0.6f);
            com.example.financebuddy.ui.common.A11y.onTap(row,"edit, pause or delete");app.kit.rise(row,order++);
            if(attention)text(box,"Stopped recording: its budget ended or changed. Edit it to choose another budget or none.",13,false,ORANGE);
            if(com.example.financebuddy.data.FinanceRepository.CATCH_UP.equals(r.status))catchUpCard(box,r);
        }
        LinearLayout rem=card();
        LinearLayout top=new LinearLayout(activity);top.setGravity(android.view.Gravity.CENTER_VERTICAL);rem.addView(top);
        TextView rh=new TextView(activity);rh.setText("Reminders");rh.setTextSize(16);rh.setTypeface(null,android.graphics.Typeface.BOLD);androidx.core.view.ViewCompat.setAccessibilityHeading(rh,true);top.addView(rh,new LinearLayout.LayoutParams(0,-2,1));
        TextView add=new TextView(activity);add.setText("+ Add");add.setTextSize(14);add.setTypeface(null,android.graphics.Typeface.BOLD);add.setTextColor(app.homeWidgets.color(com.example.financebuddy.R.color.fb_on_tint));
        add.setMinHeight(dp(48));add.setGravity(android.view.Gravity.CENTER_VERTICAL);add.setPadding(dp(12),0,0,0);add.setContentDescription("Create reminder");add.setOnClickListener(v->reminderForm(null));top.addView(add);
        if(app.data.reminders.isEmpty())text(rem,"No reminders yet.",14,false,muted());
        for(FinancialReminder r:app.data.reminders){
            LinearLayout row=app.kit.row(rem,new com.example.financebuddy.ui.common.Kit.Icon(com.example.financebuddy.R.drawable.ic_k_bell,GREEN),r.title,com.example.financebuddy.ui.common.Dates.day(r.dueDate)+" · "+r.frequency.toLowerCase(java.util.Locale.ROOT)+(r.enabled?"":" · paused"),null,0,()->app.kit.sheet(r.title,
                    new String[]{"Edit reminder",r.enabled?"Pause":"Enable","Delete reminder"},
                    new Runnable[]{()->reminderForm(r),()->writeSchedule(()->{FinancialReminder copy=detached(r);copy.enabled=!r.enabled;copy.updatedAt=System.currentTimeMillis();app.model.repository.saveReminder(copy);}),
                            ()->confirm("Delete reminder?","You can create another reminder at any time.",()->write(()->app.model.repository.deleteReminder(r)))}));
            if(!r.enabled)row.setAlpha(0.6f);
            com.example.financebuddy.ui.common.A11y.onTap(row,"edit, pause or delete");
        }
    }
    /** Missed entries older than FinanceRepository.CATCH_UP_DAYS are shown for review, never posted silently. */
    void catchUpCard(LinearLayout box,RecurringTransaction r){
        LocalDate today=LocalDate.now(),from=LocalDate.parse(r.nextDate);
        LocalDate anchor=com.example.financebuddy.domain.RecurrenceEngine.anchorOrDefault(r.anchorDate,from);
        long count=com.example.financebuddy.domain.RecurrenceEngine.countBetween(anchor,r.frequency,from,today);
        String total;try{total=money(Math.multiplyExact(r.amountMinor,count),r.currency);}catch(ArithmeticException e){total="an amount too large to display";}
        String summary=count+" missed "+(r.type.equals("INCOME")?"income":"expense")+" entr"+(count==1?"y":"ies")+" from "+com.example.financebuddy.ui.common.Dates.day(r.nextDate)+" to today, totalling "+total+".";
        text(box,"Missed entries: "+summary+" They were not recorded automatically because the app was closed for a long time or an older backup was restored.",14,true,ORANGE);
        button(box,"Record missed entries",()->confirm("Record "+count+" entr"+(count==1?"y":"ies")+"?",summary+" Only confirm if these really happened.",()->writeSchedule(()->app.model.repository.postMissedEntries(r.id,LocalDate.now()))));
        button(box,"Skip to today",()->confirm("Skip missed entries?","Nothing is recorded for the missed dates. The schedule continues from today.",()->writeSchedule(()->app.model.repository.skipMissedEntries(r.id,LocalDate.now()))));
    }
    void recurringForm(RecurringTransaction old){
        Form f=new Form();EditText name=f.field("Name",old==null?"":old.name,false);Spinner type=f.choice("Type",Arrays.asList("INCOME","EXPENSE"),old==null?"EXPENSE":old.type);EditText amount=f.amountField("Amount",old==null?"":amount(old.amountMinor,old.currency)),code=f.extraField("Currency code",old==null?app.currency:old.currency,false);CategorySpinner category=f.add("Category",new CategorySpinner(app,"Uncategorized",old==null?null:old.globalCategoryId));
        type.setOnItemSelectedListener(new SimpleSelected(){public void selected(int pos){f.setVisible(category,pos==1);}});   // income has no spending category
        Spinner frequency=f.choice("Frequency",Arrays.asList("DAILY","WEEKLY","MONTHLY","YEARLY"),old==null?"MONTHLY":old.frequency);EditText next=f.dateField(old==null?"First date":"Next date",old==null?LocalDate.now().toString():old.nextDate);List<Budget> budgets=editableBudgets(old==null?null:old.budgetId);Spinner budget=f.extraChoice("Budget (optional)",budgetNames(budgets),selectedBudget(old==null?null:old.budgetId,budgets));
        f.note("Recorded automatically on this date, then repeats, even offline. A linked budget must cover each date.");
        f.show(old==null?"Create recurring transaction":"Edit recurring transaction",()->{String n=required(name),c=currency(code),day=date(next).toString();long a=minor(amount,c,false);Budget b=budget.getSelectedItemPosition()==0?null:budgets.get(budget.getSelectedItemPosition()-1);if(b!=null&&(!b.currency.equals(c)||!b.status.equals("ACTIVE")))throw new IllegalArgumentException("Choose an active budget in the same currency");if(b!=null&&!ExpenseChecks.covers(day,b))throw new IllegalArgumentException("Next date must fall inside the selected budget period");Long global=type.getSelectedItemPosition()==1?category.categoryId():null;BudgetCategory limit=b==null?null:Categories.line(app.data.categories,b.id,global,old==null?null:old.categoryId);
            if(b==null&&global!=null){Categories.Match m=Categories.match(app.data.budgets,app.data.categories,global,c,day);if(m.mustAsk())throw new IllegalArgumentException(ActivityScreen.chooseBudget(category.name(),m.choices)+" It is under More details.");}
            RecurringTransaction r=old==null?new RecurringTransaction():detached(old);r.name=n;r.type=type.getSelectedItem().toString();r.amountMinor=a;r.currency=c;r.frequency=frequency.getSelectedItem().toString();if(old==null||!day.equals(old.nextDate)||!r.frequency.equals(old.frequency))r.anchorDate=day;r.nextDate=day;if(com.example.financebuddy.data.FinanceRepository.NEEDS_ATTENTION.equals(r.status)||com.example.financebuddy.data.FinanceRepository.CATCH_UP.equals(r.status)){r.status="ACTIVE";r.enabled=true;}r.budgetId=b==null?null:b.id;r.globalCategoryId=global;r.categoryId=limit==null?null:limit.id;r.updatedAt=System.currentTimeMillis();writeSchedule(()->{if(old==null)app.model.repository.saveRecurring(r);else app.model.repository.saveRecurring(r);});});
    }
    void reminderForm(FinancialReminder old){Form f=new Form();EditText title=f.field("Reminder title",old==null?"":old.title,false);Spinner type=f.choice("Reminder type",Arrays.asList("BILL","SPENDING_SUMMARY","BUDGET_REVIEW","SAVINGS"),old==null?"BILL":old.type),frequency=f.choice("Frequency",Arrays.asList("ONCE","DAILY","WEEKLY","MONTHLY"),old==null?"ONCE":old.frequency);EditText due=f.dateField("Next date",old==null?LocalDate.now().toString():old.dueDate);f.note("Allow notifications when asked. Android may deliver a reminder a little late to save battery.");f.show(old==null?"Create reminder":"Edit reminder",()->{String n=required(title),day=date(due).toString();FinancialReminder r=old==null?new FinancialReminder():detached(old);r.title=n;r.type=type.getSelectedItem().toString();r.frequency=frequency.getSelectedItem().toString();if(old==null||!day.equals(old.dueDate)||!r.frequency.equals(old.frequency))r.anchorDate=day;r.dueDate=day;r.updatedAt=System.currentTimeMillis();requestNotifications();writeSchedule(()->{if(old==null)app.model.repository.saveReminder(r);else app.model.repository.saveReminder(r);});});}
}
