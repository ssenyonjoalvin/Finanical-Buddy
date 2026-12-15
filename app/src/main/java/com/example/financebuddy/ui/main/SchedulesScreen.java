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

/** The Schedules screen (from More): recurring transactions, catch-up and reminders. */
public final class SchedulesScreen extends AppScreen {
    public SchedulesScreen(Shell app) { super(app); }

    public void schedules(){
        heading("A little planning ahead","Regular transactions and reminders, managed on your device.");
        button(app.binding.content,"+ Recurring transaction",()->recurringForm(null));
        section("Scheduled transactions");
        for(RecurringTransaction r:app.data.recurring){LinearLayout box=card();text(box,r.name,18,true,0);text(box,r.type+" · "+money(r.amountMinor,r.currency),16,true,r.type.equals("INCOME")?GREEN:RED);text(box,r.frequency+" · Next "+r.nextDate+" · "+(r.enabled?"Enabled":"Paused"),13,false,muted());if(com.example.financebuddy.data.FinanceRepository.NEEDS_ATTENTION.equals(r.status))text(box,"Needs attention: this schedule stopped recording because its budget ended or changed. Edit it to choose another budget or none.",14,true,ORANGE);if(com.example.financebuddy.data.FinanceRepository.CATCH_UP.equals(r.status))catchUpCard(box,r);text(box,budgetName(r.budgetId),13,false,muted());button(box,"Edit schedule",()->recurringForm(r));button(box,r.enabled?"Pause":"Enable",()->writeSchedule(()->{RecurringTransaction copy=detached(r);copy.enabled=!r.enabled;if(copy.enabled)copy.status="ACTIVE";copy.updatedAt=System.currentTimeMillis();app.model.repository.saveRecurring(copy);}));button(box,"Delete schedule",()->confirm("Delete schedule?","Previously recorded transactions stay in your history.",()->write(()->app.model.repository.deleteRecurring(r))));}
        if(app.data.recurring.isEmpty())text(app.binding.content,"No recurring transactions yet.",14,false,muted());
        section("Your reminders");button(app.binding.content,"+ Create reminder",()->reminderForm(null));
        for(FinancialReminder r:app.data.reminders){LinearLayout box=card();text(box,r.title,18,true,0);text(box,r.type+" · "+r.dueDate+" · "+r.frequency+" · "+(r.enabled?"Enabled":"Paused"),13,false,muted());button(box,"Edit reminder",()->reminderForm(r));button(box,r.enabled?"Pause":"Enable",()->writeSchedule(()->{FinancialReminder copy=detached(r);copy.enabled=!r.enabled;copy.updatedAt=System.currentTimeMillis();app.model.repository.saveReminder(copy);}));button(box,"Delete reminder",()->confirm("Delete reminder?","You can create another reminder at any time.",()->write(()->app.model.repository.deleteReminder(r))));}
    }
    /** Missed entries older than FinanceRepository.CATCH_UP_DAYS are shown for review, never posted silently. */
    void catchUpCard(LinearLayout box,RecurringTransaction r){
        LocalDate today=LocalDate.now(),from=LocalDate.parse(r.nextDate);
        LocalDate anchor=com.example.financebuddy.domain.RecurrenceEngine.anchorOrDefault(r.anchorDate,from);
        long count=com.example.financebuddy.domain.RecurrenceEngine.countBetween(anchor,r.frequency,from,today);
        String total;try{total=money(Math.multiplyExact(r.amountMinor,count),r.currency);}catch(ArithmeticException e){total="an amount too large to display";}
        String summary=count+" missed "+(r.type.equals("INCOME")?"income":"expense")+" entr"+(count==1?"y":"ies")+" from "+r.nextDate+" to today, totalling "+total+".";
        text(box,"Missed entries: "+summary+" They were not recorded automatically because the app was closed for a long time or an older backup was restored.",14,true,ORANGE);
        button(box,"Record missed entries",()->confirm("Record "+count+" entr"+(count==1?"y":"ies")+"?",summary+" Only confirm if these really happened.",()->writeSchedule(()->app.model.repository.postMissedEntries(r.id,LocalDate.now()))));
        button(box,"Skip to today",()->confirm("Skip missed entries?","Nothing is recorded for the missed dates. The schedule continues from today.",()->writeSchedule(()->app.model.repository.skipMissedEntries(r.id,LocalDate.now()))));
    }
    void recurringForm(RecurringTransaction old){
        Form f=new Form();EditText name=f.field("Name",old==null?"":old.name,false);Spinner type=f.choice("Transaction type",Arrays.asList("INCOME","EXPENSE"),old==null?"EXPENSE":old.type);EditText amount=f.field("Amount",old==null?"":amount(old.amountMinor,old.currency),true),code=f.field("Currency code",old==null?app.currency:old.currency,false);Spinner frequency=f.choice("Frequency",Arrays.asList("DAILY","WEEKLY","MONTHLY","YEARLY"),old==null?"MONTHLY":old.frequency);EditText next=f.field("Next transaction date (YYYY-MM-DD)",old==null?LocalDate.now().toString():old.nextDate,false);List<Budget> budgets=editableBudgets(old==null?null:old.budgetId);Spinner budget=f.choice("Budget (optional)",budgetNames(budgets),selectedBudget(old==null?null:old.budgetId,budgets));List<BudgetCategory> categories=new ArrayList<>();Spinner category=f.choice("Expense category",Collections.singletonList("Uncategorized"),"Uncategorized");budget.setOnItemSelectedListener(new SimpleSelected(){public void selected(int pos){categories.clear();List<String> labels=new ArrayList<>();labels.add("Uncategorized");Budget b=pos==0?null:budgets.get(pos-1);for(BudgetCategory c:app.data.categories)if(b!=null&&c.budgetId==b.id){categories.add(c);labels.add(c.name);}category.setAdapter(adapter(labels));if(old!=null&&old.categoryId!=null)for(int j=0;j<categories.size();j++)if(categories.get(j).id==old.categoryId)category.setSelection(j+1);}});
        f.note("Enabled schedules automatically record due transactions, even offline. Review the amount and next date carefully. Linked budgets must include each transaction date. Android may delay background work to save battery.");
        f.show(old==null?"Create recurring transaction":"Edit recurring transaction",()->{String n=required(name),c=currency(code),day=date(next).toString();long a=minor(amount,c,false);Budget b=budget.getSelectedItemPosition()==0?null:budgets.get(budget.getSelectedItemPosition()-1);if(b!=null&&(!b.currency.equals(c)||!b.status.equals("ACTIVE")))throw new IllegalArgumentException("Choose an active budget in the same currency");if(b!=null&&(day.compareTo(b.startDate)<0||day.compareTo(b.endDate)>0))throw new IllegalArgumentException("Next date must fall inside the selected budget period");RecurringTransaction r=old==null?new RecurringTransaction():detached(old);r.name=n;r.type=type.getSelectedItem().toString();r.amountMinor=a;r.currency=c;r.frequency=frequency.getSelectedItem().toString();if(old==null||!day.equals(old.nextDate)||!r.frequency.equals(old.frequency))r.anchorDate=day;r.nextDate=day;if(com.example.financebuddy.data.FinanceRepository.NEEDS_ATTENTION.equals(r.status)||com.example.financebuddy.data.FinanceRepository.CATCH_UP.equals(r.status)){r.status="ACTIVE";r.enabled=true;}r.budgetId=b==null?null:b.id;r.categoryId=r.type.equals("EXPENSE")&&category.getSelectedItemPosition()>0?categories.get(category.getSelectedItemPosition()-1).id:null;r.updatedAt=System.currentTimeMillis();writeSchedule(()->{if(old==null)app.model.repository.saveRecurring(r);else app.model.repository.saveRecurring(r);});});
    }
    void reminderForm(FinancialReminder old){Form f=new Form();EditText title=f.field("Reminder title",old==null?"":old.title,false);Spinner type=f.choice("Reminder type",Arrays.asList("BILL","SPENDING_SUMMARY","BUDGET_REVIEW","SAVINGS"),old==null?"BILL":old.type),frequency=f.choice("Frequency",Arrays.asList("ONCE","DAILY","WEEKLY","MONTHLY"),old==null?"ONCE":old.frequency);EditText due=f.field("Next date (YYYY-MM-DD)",old==null?LocalDate.now().toString():old.dueDate,false);f.note("Each enabled reminder can notify you independently. Allow notifications when prompted. Android may delay background work to save battery.");f.show(old==null?"Create reminder":"Edit reminder",()->{String n=required(title),day=date(due).toString();FinancialReminder r=old==null?new FinancialReminder():detached(old);r.title=n;r.type=type.getSelectedItem().toString();r.frequency=frequency.getSelectedItem().toString();if(old==null||!day.equals(old.dueDate)||!r.frequency.equals(old.frequency))r.anchorDate=day;r.dueDate=day;r.updatedAt=System.currentTimeMillis();requestNotifications();writeSchedule(()->{if(old==null)app.model.repository.saveReminder(r);else app.model.repository.saveReminder(r);});});}
}
