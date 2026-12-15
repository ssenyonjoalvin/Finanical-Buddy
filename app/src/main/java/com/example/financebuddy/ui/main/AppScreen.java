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

/** What every main screen shares: the Shell's state, view helpers, money and date helpers, and forms (moved from MainActivity in 4.1). */
public abstract class AppScreen {
    protected static final int MODE_PRIVATE = android.content.Context.MODE_PRIVATE;
    protected final Shell app;
    protected final MainActivity activity;
    protected final int GREEN, RED, ORANGE;
    protected AppScreen(Shell app) { this.app = app; activity = app.host; GREEN = app.GREEN; RED = app.RED; ORANGE = app.ORANGE; }

    public void filters() {
        LinearLayout row=new LinearLayout(activity); row.setOrientation(LinearLayout.HORIZONTAL); app.binding.content.addView(row);
        Spinner p=spinner(row,Arrays.asList("This week","This month","Last month","Last three months","Custom range"),app.period);
        Spinner c=spinner(row,currencies(),app.currency);
        p.setOnItemSelectedListener(new SimpleSelected(){public void selected(int pos){String next=p.getSelectedItem().toString();if(!next.equals(app.period)){app.period=next;if(next.equals("Custom range"))dateRange();else activity.render();}}});
        c.setOnItemSelectedListener(new SimpleSelected(){public void selected(int pos){String next=c.getSelectedItem().toString();if(!next.equals(app.currency)){app.currency=next;activity.getPreferences(MODE_PRIVATE).edit().putString("currency",app.currency).apply();activity.render();}}});
        text(app.binding.content,rangeStart()+" — "+rangeEnd()+" · "+app.currency,12,false,muted());
    }
    public List<String> currencies(){Set<String> codes=new TreeSet<>();codes.add(app.currency);codes.add("UGX");codes.add("USD");codes.add("KES");codes.add("EUR");codes.add("GBP");for(Budget b:app.data.budgets)codes.add(b.currency);for(Income i:app.data.income)codes.add(i.currency);for(LedgerTransaction t:app.data.transactions)codes.add(t.currency);for(Debt d:app.data.debts)codes.add(d.currency);for(SavingsGoal g:app.data.goals)codes.add(g.currency);return new ArrayList<>(codes);}
    public void dateRange(){Form f=new Form();EditText start=f.field("Start date (YYYY-MM-DD)",app.customStart.toString(),false),end=f.field("End date (YYYY-MM-DD)",app.customEnd.toString(),false);f.show("Select dates",()->{LocalDate a=date(start),b=date(end);if(b.isBefore(a))throw new IllegalArgumentException("End date must follow start date");app.customStart=a;app.customEnd=b;activity.render();});}
    public LocalDate rangeStart(){LocalDate now=LocalDate.now();switch(app.period){case "This week":return now.minusDays(now.getDayOfWeek().getValue()-1);case "Last month":return now.minusMonths(1).withDayOfMonth(1);case "Last three months":return now.minusMonths(2).withDayOfMonth(1);case "Custom range":return app.customStart;default:return now.withDayOfMonth(1);}}
    public LocalDate rangeEnd(){LocalDate now=LocalDate.now();if(app.period.equals("Last month"))return now.minusMonths(1).with(TemporalAdjusters.lastDayOfMonth());if(app.period.equals("Custom range"))return app.customEnd;return now;}
    public boolean matches(String c,String date){return app.currency.equals(c)&&date.compareTo(rangeStart().toString())>=0&&date.compareTo(rangeEnd().toString())<=0;}

    public long budgetExpenses(Budget b){long sum=0;for(LedgerTransaction t:app.data.transactions)if(Objects.equals(t.budgetId,b.id)&&t.currency.equals(b.currency)&&within(t.date,b))sum=add(sum,t.amountMinor);return sum;}
    public long budgetIncome(Budget b){long sum=0;for(Income i:app.data.income)if(Objects.equals(i.budgetId,b.id)&&i.currency.equals(b.currency)&&within(i.date,b))sum=add(sum,i.amountMinor);return sum;}
    public long categorySpent(BudgetCategory c,Budget b){long sum=0;for(LedgerTransaction t:app.data.transactions)if(Objects.equals(t.categoryId,c.id)&&t.currency.equals(b.currency)&&within(t.date,b))sum=add(sum,t.amountMinor);return sum;}
    public boolean within(String date,Budget b){return date.compareTo(b.startDate)>=0&&date.compareTo(b.endDate)<=0;}
    public long categoryLimit(BudgetCategory c,Budget b){return BudgetCalculations.categoryLimit(b.incomeMinor,c.allocationType,c.limitMinor,c.allocationPercentBasisPoints);}
    public long cashBeforeExpense(String code,String day,LedgerTransaction excluded){long income=0,expenses=0,savings=0,debtPayments=0;for(Income i:app.data.income)if(i.currency.equals(code)&&i.date.compareTo(day)<=0)income=add(income,i.amountMinor);for(LedgerTransaction t:app.data.transactions)if(t.currency.equals(code)&&t.date.compareTo(day)<=0&&(excluded==null||t.id!=excluded.id))expenses=add(expenses,t.amountMinor);for(SavingsContribution c:app.data.contributions)if(c.currency.equals(code)&&c.date.compareTo(day)<=0)savings=add(savings,c.amountMinor);for(DebtPayment p:app.data.payments)if(p.currency.equals(code)&&p.date.compareTo(day)<=0)debtPayments=add(debtPayments,p.amountMinor);return BudgetCalculations.actualAvailable(income,expenses,savings,debtPayments);}
    public long percentage(long base,int basis){return FinanceMath.allocatePercent(base,BigDecimal.valueOf(basis,2));}
    public long add(long a,long b){return Math.addExact(a,b);}
    public long subtract(long a,long b){return Math.subtractExact(a,b);}
    public <T> T detached(T source){try{@SuppressWarnings("unchecked") T copy=(T)source.getClass().getDeclaredConstructor().newInstance();for(java.lang.reflect.Field field:source.getClass().getFields())field.set(copy,field.get(source));return copy;}catch(Exception e){throw new IllegalStateException("Unable to edit record",e);}}
    public int percent(long a,long b){return b<=0?0:BigDecimal.valueOf(a).multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(b),0,RoundingMode.HALF_UP).min(BigDecimal.valueOf(Integer.MAX_VALUE)).max(BigDecimal.valueOf(Integer.MIN_VALUE)).intValue();}
    public long ceil(long value,long divisor){return value/divisor+(value%divisor==0?0:1);}
    public String budgetName(Long id){if(id!=null)for(Budget b:app.data.budgets)if(b.id==id)return b.name;return "No budget";}
    public String categoryName(Long id){if(id!=null)for(BudgetCategory c:app.data.categories)if(c.id==id)return c.name;return "Uncategorized";}
    public String goalName(long id){for(SavingsGoal g:app.data.goals)if(g.id==id)return g.name;return "Savings";}
    public String debtName(long id){for(Debt d:app.data.debts)if(d.id==id)return d.creditor;return "Debt";}
    public List<Budget> editableBudgets(Long old){List<Budget> result=new ArrayList<>();for(Budget b:app.data.budgets)if(!b.status.equals("ARCHIVED")||Objects.equals(old,b.id))result.add(b);return result;}
    public List<String> budgetNames(List<Budget> budgets){List<String> result=new ArrayList<>();result.add("No budget");for(Budget b:budgets)result.add(b.name+" · "+b.currency);return result;}
    public String selectedBudget(Long id,List<Budget> budgets){if(id!=null)for(Budget b:budgets)if(b.id==id)return b.name+" · "+b.currency;return "No budget";}
    public String value(EditText field){return field.getText().toString().trim();}
    public String required(EditText field){String s=value(field);if(s.isEmpty())throw new IllegalArgumentException("Please complete all required fields");return s;}
    public LocalDate date(EditText field){try{return LocalDate.parse(required(field));}catch(Exception e){throw new IllegalArgumentException("Use a valid date in YYYY-MM-DD format");}}
    public LocalDate actualDate(EditText field){LocalDate date=date(field);if(date.isAfter(LocalDate.now()))throw new IllegalArgumentException("Recorded financial activity cannot be future-dated. Use a recurring schedule for future activity.");return date;}
    public String currency(EditText field){String c=required(field).toUpperCase(Locale.ROOT);try{Currency value=Currency.getInstance(c);if(value.getDefaultFractionDigits()<0)throw new IllegalArgumentException();return c;}catch(Exception e){throw new IllegalArgumentException("Enter a valid currency code, such as UGX, USD or KES");}}
    public long minor(EditText field,String c,boolean zero){try{long amount=FinanceMath.parseMoney(required(field),c);if(amount<0||(!zero&&amount==0))throw new IllegalArgumentException();return amount;}catch(Exception e){throw new IllegalArgumentException("Enter a "+(zero?"non-negative":"positive")+" amount using "+Currency.getInstance(c).getDefaultFractionDigits()+" decimal places for "+c);}}
    public String amount(long minor,String c){return BigDecimal.valueOf(minor,Currency.getInstance(c).getDefaultFractionDigits()).toPlainString();}
    public String money(long minor,String c){java.text.NumberFormat format=java.text.NumberFormat.getNumberInstance();int digits=Currency.getInstance(c).getDefaultFractionDigits();format.setMinimumFractionDigits(digits);format.setMaximumFractionDigits(digits);return c+" "+format.format(BigDecimal.valueOf(minor,digits));}
    public void write(Runnable operation){app.model.repository.execute(()->{try{operation.run();activity.runOnUiThread(()->toast("Saved"));}catch(Exception e){activity.runOnUiThread(()->toast(e.getMessage()==null?"Unable to save this record":e.getMessage()));}});}
    public void writeSchedule(Runnable operation){write(()->{operation.run();ScheduledFinanceWorker.ensureScheduled(activity);ScheduledFinanceWorker.runNow(activity);});}
    public void requestNotifications(){if(android.os.Build.VERSION.SDK_INT>=33&&activity.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)activity.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},819);}
    public void toast(String message){Snackbar.make(app.binding.getRoot(),message,Snackbar.LENGTH_LONG).show();}

    // ---- Wallets (v5) -----------------------------------------------------------------------------
    public static final String[] WALLET_TYPES={Account.CASH,Account.MOBILE_MONEY,Account.BANK,Account.SACCO,Account.OTHER};
    public static final List<String> WALLET_TYPE_LABELS=Arrays.asList("Cash","Mobile money","Bank","SACCO","Other");
    public static String walletType(String type){int n=Arrays.asList(WALLET_TYPES).indexOf(type);return n<0?"Other":WALLET_TYPE_LABELS.get(n);}
    /** Active wallets, plus the record's current wallet even if archived (so editing never silently moves it). */
    public List<Account> walletChoices(Long current){List<Account> r=new ArrayList<>();for(Account a:app.data.accounts)if("ACTIVE".equals(a.status)||(current!=null&&a.id==current))r.add(a);return r;}
    public List<String> walletLabels(List<Account> wallets,String automatic){List<String> l=new ArrayList<>();if(automatic!=null)l.add(automatic);for(Account a:wallets)l.add(a.name+" · "+a.currency);return l;}
    public String walletLabel(Long id,List<Account> wallets,String automatic){if(id!=null)for(Account a:wallets)if(a.id==id)return a.name+" · "+a.currency;return automatic;}
    public Long chosenWallet(Spinner s,List<Account> wallets){int p=s.getSelectedItemPosition();return p<=0?null:wallets.get(p-1).id;}
    public String walletName(long id){for(Account a:app.data.accounts)if(a.id==id)return a.name;return "Wallet";}
    public int dp(int n){return app.ui.dp(n);}
    public int muted(){return app.ui.muted();}
    public TextView text(LinearLayout parent,String value,int size,boolean bold,int color){return app.ui.text(parent,value,size,5,bold,color);}
    public LinearLayout card(LinearLayout parent){return app.ui.card(parent);}
    public void button(LinearLayout parent,String label,Runnable action){app.ui.outlinedButton(parent,label,action);}
    public android.widget.ArrayAdapter<String> adapter(List<String> labels){return app.ui.adapter(labels);}
    public Spinner spinner(LinearLayout parent,List<String> labels,String selected){return app.ui.spinner(parent,labels,selected);}
    public void confirm(String title,String message,Runnable action){app.ui.confirm(title,message,"Continue",action);}
    public void heading(String title,String subtitle){text(app.binding.content,title,28,true,0);text(app.binding.content,subtitle,14,false,muted());}
    public void section(String title){TextView view=text(app.binding.content,title,20,true,0);view.setPadding(0,dp(20),0,dp(8));}
    public LinearLayout card(){return card(app.binding.content);}
    public void stat(LinearLayout parent,String label,long value,int color){LinearLayout row=new LinearLayout(activity);row.setGravity(android.view.Gravity.CENTER_VERTICAL);TextView left=new TextView(activity);left.setText(label);left.setTextSize(13);row.addView(left,new LinearLayout.LayoutParams(0,-2,1));TextView right=new TextView(activity);right.setText(money(value,currencyFor(parent)));right.setTextSize(14);right.setTypeface(null,android.graphics.Typeface.BOLD);if(color!=0)right.setTextColor(color);row.addView(right);row.setPadding(0,dp(7),0,dp(7));parent.addView(row);}
    public String currencyFor(LinearLayout parent){Object tag=parent.getTag();return tag instanceof String?(String)tag:app.currency;}
    public void progress(LinearLayout parent,long value,long total){LinearProgressIndicator bar=new LinearProgressIndicator(activity);bar.setMax(100);bar.setProgress(Math.max(0,Math.min(100,percent(value,total))));bar.setIndicatorColor(total>0&&value>total?RED:GREEN);bar.setTrackThickness(dp(6));bar.setTrackCornerRadius(dp(3));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(8));p.setMargins(0,dp(8),0,dp(8));parent.addView(bar,p);}
    public void bar(LinearLayout parent,String label,long value,long max,int color){text(parent,label+" · "+money(value,app.currency),14,true,color);progress(parent,value,max);}
    public void empty(String title,String subtitle,String action,Runnable run){LinearLayout box=card();text(box,title,20,true,0);text(box,subtitle,14,false,muted());button(box,action,run);}
    abstract static class SimpleSelected implements AdapterView.OnItemSelectedListener{public void onItemSelected(AdapterView<?> a,View v,int position,long id){selected(position);}public void onNothingSelected(AdapterView<?> a){}public abstract void selected(int position);}
    class Form extends MaterialForm { Form(){super(app.ui);} }
}
