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

/** The Debts screen (from More): debts, loan terms, schedules and repayments. */
public final class DebtsScreen extends AppScreen {
    public DebtsScreen(Shell app) { super(app); }

    /** UI refresh: title with + Add, a hero of what's owed, the payoff card, sort pills, compact debt rows. */
    public void debts(){
        app.goalsScreen.titleRow("Your debts","+ Add","Add debt",()->debtForm(null));
        List<Debt> debts=new ArrayList<>();long owed=0,minimum=0;
        for(Debt debt:app.data.debts)if(debt.currency.equals(app.currency)){debts.add(debt);owed=add(owed,debt.outstandingMinor);if(debt.outstandingMinor>0)minimum=add(minimum,debt.minimumPaymentMinor);}
        if(!debts.isEmpty()){
            LinearLayout hero=app.homeWidgets.gradientCard(app.content);
            TextView cap=new TextView(activity);cap.setText("Still owed");cap.setTextSize(14);cap.setTextColor(app.homeWidgets.onCardMuted());hero.addView(cap);
            TextView big=new TextView(activity);big.setTextSize(32);big.setTypeface(null,android.graphics.Typeface.BOLD);big.setTextColor(app.homeWidgets.onCard());hero.addView(big);
            final String cur=app.currency;app.kit.countUp(big,owed,v->money(v,cur));
            TextView sub=new TextView(activity);sub.setText("Minimum payments "+money(minimum,app.currency)+" · "+debts.size()+(debts.size()==1?" debt":" debts"));sub.setTextSize(14);sub.setTextColor(app.homeWidgets.onCardMuted());hero.addView(sub);
        }
        else for(Debt other:app.data.debts)if(other.outstandingMinor>0){LinearLayout row=new LinearLayout(activity);row.setPadding(0,dp(12),0,0);app.content.addView(row);currencyPill(row);break;}   // debts, but in another currency
        int openCount=0;for(Debt d:debts)if(!"COMPLETED".equals(d.status))openCount++;
        if(openCount>1)app.kit.pills(app.content,new String[]{"Priority","Smallest first","Highest rate"},app.debtSort,i->{app.debtSort=i;app.host.render();});
        int s=app.debtSort;
        debts.sort(s==1?Comparator.comparingLong(d->d.outstandingMinor):s==2?(x,y)->Integer.compare(y.interestRateBasisPoints,x.interestRateBasisPoints):Comparator.comparingInt(d->d.priority));
        List<Debt> open=new ArrayList<>(),done=new ArrayList<>();
        for(Debt d:debts)(("COMPLETED".equals(d.status))?done:open).add(d);
        LinearLayout list=card();int order=0;
        for(Debt d:open){int before=list.getChildCount();debtCard(list,d);if(list.getChildCount()>before)app.kit.rise(list.getChildAt(before),order++);}
        if(open.isEmpty())text(list,debts.isEmpty()?"No debts in "+app.currency+". Add only the ones you want to track.":"Nothing owed. Well done!",15,false,debts.isEmpty()?muted():GREEN);
        app.payoff.card(app.content);
        if(!done.isEmpty()){
            section("Completed");
            LinearLayout old=card();
            for(Debt d:done){
                String when=d.completedAt==null?"":java.time.Instant.ofEpochMilli(d.completedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString();if(!when.isEmpty())when=com.example.financebuddy.ui.common.Dates.day(when);
                LinearLayout r=app.kit.row(old,app.kit.forName(d.creditor+" loan",false),d.creditor,"Completed"+(when.isEmpty()?"":" · "+when),money(d.originalMinor,d.currency),0,()->debtDetails(d));
                ((TextView)((LinearLayout)r.getChildAt(1)).getChildAt(0)).setPaintFlags(((TextView)((LinearLayout)r.getChildAt(1)).getChildAt(0)).getPaintFlags()|android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
                ((TextView)r.getChildAt(2)).setPaintFlags(((TextView)r.getChildAt(2)).getPaintFlags()|android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
                r.setAlpha(0.55f);r.setContentDescription(d.creditor+", completed"+(when.isEmpty()?"":" "+when)+", "+money(d.originalMinor,d.currency));
                com.example.financebuddy.ui.common.A11y.onTap(r,"see repayment history");
            }
        }
    }
    void debtCard(LinearLayout parent,Debt d){
        boolean overdue=d.outstandingMinor>0&&d.deadline.compareTo(LocalDate.now().toString())<0;
        DebtTerms terms=termsFor(d.id);DebtInstallment next=terms==null?null:nextInstallment(d.id);
        boolean toConfirm=d.outstandingMinor==0;
        String sub=toConfirm?"Paid off · confirm to complete":(overdue?"Overdue · ":"")+(next!=null?"Next "+com.example.financebuddy.ui.common.Dates.day(next.dueDate)+" · "+money(next.principalMinor+next.interestMinor,d.currency):"Min "+money(d.minimumPaymentMinor,d.currency)+" · due "+com.example.financebuddy.ui.common.Dates.day(d.deadline));
        List<String> labels=new ArrayList<>();List<Runnable> actions=new ArrayList<>();
        if(toConfirm){labels.add("Mark as fully paid");actions.add(()->askPaid(d));}
        if(d.outstandingMinor>0){labels.add("Record repayment");actions.add(()->repaymentForm(d));}
        labels.add(terms==null?"Add loan terms (rate, installments)":"Loan terms & schedule");actions.add(()->{if(terms==null)loanTermsForm(d,null);else loanSchedule(d,terms);});
        labels.add("Details & repayment history");actions.add(()->debtDetails(d));
        LinearLayout r=app.kit.row(parent,app.kit.forName(d.creditor+" loan",false),d.creditor,sub,money(d.outstandingMinor,d.currency),toConfirm?GREEN:overdue?RED:0,()->app.kit.sheet(d.creditor,labels.toArray(new String[0]),actions.toArray(new Runnable[0])));
        if(overdue||toConfirm)((TextView)((LinearLayout)r.getChildAt(1)).getChildAt(1)).setTextColor(toConfirm?ORANGE:RED);
        com.example.financebuddy.ui.common.A11y.onTap(r,"record a repayment or see details");
        progress(parent,Math.max(0,d.originalMinor-d.outstandingMinor),d.originalMinor,d.creditor+" repaid");
        if(d.outstandingMinor>0&&d.minimumPaymentMinor>0&&d.interestRateBasisPoints>0&&d.frequency.equals("MONTHLY")&&!FinanceMath.debtFreeMonths(d.outstandingMinor,d.minimumPaymentMinor,BigDecimal.valueOf(d.interestRateBasisPoints,2)).isPresent())
            text(parent,"The minimum payment may never clear this debt. Review the plan.",12,false,ORANGE);
    }
    public void debtForm(Debt old){Form f=new Form();EditText creditor=f.field("Creditor name",old==null?"":old.creditor,false),code=f.extraField("Currency code",old==null?app.currency:old.currency,false),amount=f.field("Original amount",old==null?"":amount(old.originalMinor,old.currency),true),interest=f.field("Annual interest % (0 for interest-free)",old==null?"0":BigDecimal.valueOf(old.interestRateBasisPoints,2).toPlainString(),true),minimum=f.field("Minimum payment",old==null?"0":amount(old.minimumPaymentMinor,old.currency),true),deadline=f.dateField("Repayment deadline",old==null?LocalDate.now().plusMonths(6).toString():old.deadline),priority=f.extraField("Priority (1 is highest)",old==null?"1":String.valueOf(old.priority),true);Spinner frequency=f.extraChoice("Payment frequency",Arrays.asList("DAILY","WEEKLY","MONTHLY"),old==null?"MONTHLY":old.frequency);f.note("Interest is used for estimates. It is never added to the debt by itself.");f.show(old==null?"Register debt":"Edit debt",()->{String c=currency(code),n=required(creditor),day=date(deadline).toString();long original=minor(amount,c,false),min=minor(minimum,c,true);int rate=new BigDecimal(required(interest)).movePointRight(2).intValueExact(),p=Integer.parseInt(required(priority));if(rate<0||rate>100000||p<1)throw new IllegalArgumentException("Check interest rate and priority");if(old!=null&&(!c.equals(old.currency)||original!=old.originalMinor))throw new IllegalArgumentException("Original debt and currency cannot change after registration");Debt d=old==null?new Debt():detached(old);d.creditor=n;d.currency=c;d.originalMinor=original;if(old==null)d.outstandingMinor=original;d.interestRateBasisPoints=rate;d.minimumPaymentMinor=min;d.deadline=day;d.priority=p;d.frequency=frequency.getSelectedItem().toString();d.updatedAt=System.currentTimeMillis();write(()->{if(old==null)app.model.repository.createDebt(d);else app.model.repository.updateDebtDetails(d);});});}
    // ---- Loan terms (stage 3.2) ------------------------------------------------------------------
    static final String[] LOAN_METHODS={DebtTerms.REDUCING,DebtTerms.FLAT,DebtTerms.FIXED_FEE};
    static final List<String> LOAN_LABELS=Arrays.asList("Reducing balance (bank)","Flat rate (SACCO, microfinance)","Fixed fee (mobile money loan)");
    DebtTerms termsFor(long debtId){for(DebtTerms t:app.data.debtTerms)if(t.debtId==debtId)return t;return null;}
    /** The first installment not yet covered by recorded repayments (in schedule order). */
    DebtInstallment nextInstallment(long debtId){long paid=0;for(DebtPayment p:app.data.payments)if(p.debtId==debtId)paid=add(paid,p.amountMinor);long due=0;for(DebtInstallment i:app.data.installments)if(i.debtId==debtId){due=add(due,i.principalMinor+i.interestMinor);if(due>paid)return i;}return null;}
    String loanLabel(DebtTerms t){String type=LOAN_LABELS.get(Arrays.asList(LOAN_METHODS).indexOf(t.method));String rate=DebtTerms.FIXED_FEE.equals(t.method)?"":" · "+BigDecimal.valueOf(t.rateBasisPoints,2).stripTrailingZeros().toPlainString()+(DebtTerms.FLAT.equals(t.method)?"% per installment":"% a year");return type+rate+" · "+t.termCount+" "+t.frequency.toLowerCase(Locale.ROOT)+" installment"+(t.termCount==1?"":"s");}
    AmortisationEngine.Schedule scheduleFor(Debt d,DebtTerms t){return AmortisationEngine.schedule(new AmortisationEngine.Terms(t.method,d.originalMinor,t.rateBasisPoints,t.termCount,t.frequency,LocalDate.parse(t.firstDueDate),t.financeFeeMinor,t.upfrontFeeMinor));}
    String trueCost(Debt d,DebtTerms t){try{return scheduleFor(d,t).aprPercent.toPlainString();}catch(RuntimeException e){return "?";}}
    void loanTermsForm(Debt d,DebtTerms old){Form f=new Form();f.note("Loan amount: "+money(d.originalMinor,d.currency)+" (the original amount of this debt)");
        Spinner method=f.choice("Loan type",LOAN_LABELS,LOAN_LABELS.get(old==null?0:Arrays.asList(LOAN_METHODS).indexOf(old.method)));
        EditText rate=f.field("Interest rate % (a year for reducing balance; per installment for flat rate)",old==null?"":BigDecimal.valueOf(old.rateBasisPoints,2).stripTrailingZeros().toPlainString(),true);
        EditText count=f.field("Number of installments",old==null?"12":String.valueOf(old.termCount),true);
        Spinner frequency=f.choice("Installments are",Arrays.asList("MONTHLY","WEEKLY"),old==null?"MONTHLY":old.frequency);
        EditText first=f.dateField("First installment due",old==null?LocalDate.now().plusMonths(1).toString():old.firstDueDate);
        EditText fee=f.field("Fixed-fee loans: the fee",old==null?"":amount(old.financeFeeMinor,d.currency),true);
        EditText upfront=f.field("Fees taken at the start (processing, insurance) · optional",old==null?"":amount(old.upfrontFeeMinor,d.currency),true);
        f.note("Example: \"3% per month flat\" is Flat rate with 3. A mobile money loan of 100,000 repaid as 110,000 is Fixed fee with fee 10,000.");
        f.show(old==null?"Add loan terms":"Edit loan terms",()->{DebtTerms t=new DebtTerms();t.debtId=d.id;t.method=LOAN_METHODS[method.getSelectedItemPosition()];
            t.rateBasisPoints=value(rate).isEmpty()?0:new BigDecimal(value(rate)).movePointRight(2).intValueExact();
            t.termCount=DebtTerms.FIXED_FEE.equals(t.method)?1:Integer.parseInt(value(count));t.frequency=frequency.getSelectedItem().toString();
            t.firstDueDate=com.example.financebuddy.ui.common.Dates.parse(value(first)).toString();t.financeFeeMinor=value(fee).isEmpty()?0:minor(fee,d.currency,true);t.upfrontFeeMinor=value(upfront).isEmpty()?0:minor(upfront,d.currency,true);
            if(DebtTerms.FIXED_FEE.equals(t.method))t.rateBasisPoints=0;else t.financeFeeMinor=0;
            AmortisationEngine.Schedule preview=scheduleFor(d,t);
            confirm("Save these loan terms?",loanLabel(t)+"\nFirst installment "+money(preview.installments.get(0).total(),d.currency)+"\nTotal interest and fees "+money(add(preview.totalInterest,t.upfrontFeeMinor),d.currency)+"\nTotal repaid "+money(preview.totalRepaid,d.currency)+"\nTrue cost "+preview.aprPercent.toPlainString()+"% a year\n\nThe installment schedule is saved with the debt. Repayments then cover interest first.",
                ()->write(()->app.model.repository.saveDebtTerms(t)));});}
    void loanSchedule(Debt d,DebtTerms t){StringBuilder text=new StringBuilder(loanLabel(t)+"\nTrue cost "+trueCost(d,t)+"% a year\n\n");long interest=0;
        for(DebtInstallment i:app.data.installments)if(i.debtId==d.id){interest=add(interest,i.interestMinor);text.append(i.number).append(". ").append(com.example.financebuddy.ui.common.Dates.day(i.dueDate)).append("  ").append(money(i.principalMinor+i.interestMinor,d.currency)).append("\n    balance ").append(money(i.principalMinor,d.currency)).append(" · interest ").append(money(i.interestMinor,d.currency)).append(" · left ").append(money(i.balanceAfterMinor,d.currency)).append("\n");}
        text.append("\nTotal interest ").append(money(interest,d.currency));if(t.upfrontFeeMinor>0)text.append(" + fees at start ").append(money(t.upfrontFeeMinor,d.currency));
        new MaterialAlertDialogBuilder(activity).setTitle(d.creditor+" · schedule").setMessage(text.toString()).setPositiveButton("Close",null).setNeutralButton("Edit terms",(x,w)->loanTermsForm(d,t)).show();}
    void repaymentForm(Debt d){Form f=new Form();
        List<Account> wallets=new ArrayList<>();List<String> names=new ArrayList<>();
        for(Account a:app.data.accounts)if(a.currency.equals(d.currency)&&"ACTIVE".equals(a.status)){wallets.add(a);names.add(a.name);}
        if(names.isEmpty())names.add("Cash");
        Spinner wallet=f.choice("Paid from",names,names.get(0));
        EditText amount=f.amountField("Amount ("+d.currency+")",""),date=f.dateField("Payment date",LocalDate.now().toString()),notes=f.extraField("Notes","",false);
        f.note("Remaining balance: "+money(d.outstandingMinor,d.currency));
        DebtInstallment next=nextInstallment(d.id);
        if(next!=null){amount.setText(amount(next.principalMinor+next.interestMinor,d.currency));f.note("Payments cover interest first, then the balance. Paying only the interest is accepted; the balance stays the same.");}
        f.show("Repay "+d.creditor,()->{long a=minor(amount,d.currency,false);
            String day=actualDate(date).toString(),note=value(notes);
            Long account=wallets.isEmpty()?null:wallets.get(wallet.getSelectedItemPosition()).id;
            write(()->{app.model.repository.recordDebtPayment(d.id,a,day,note,java.util.UUID.randomUUID().toString(),account);
                Debt now=app.model.repository.dao.getDebt(d.id);
                if(now!=null&&now.outstandingMinor==0)activity.runOnUiThread(()->askPaid(now));});
        });
    }
    /** v9: a debt is completed only when the user confirms it is fully paid. */
    void askPaid(Debt d){
        app.ui.confirm("Mark "+d.creditor+" as fully paid?","Nothing is outstanding now. It moves to Completed. Keep it open if you still owe something not recorded here.","Mark as paid",
                ()->write(()->app.model.repository.confirmDebtPaid(d.id)));
    }
    void debtDetails(Debt debt){StringBuilder history=new StringBuilder("Original: "+money(debt.originalMinor,debt.currency)+"\nRepayment history\n");long interestPaid=0;for(DebtPayment p:app.data.payments)if(p.debtId==debt.id){interestPaid=add(interestPaid,p.interestMinor);history.append(p.date).append("  ").append(money(p.amountMinor,p.currency));if(p.interestMinor>0)history.append(" (interest ").append(money(p.interestMinor,p.currency)).append(", balance ").append(money(p.principalMinor,p.currency)).append(")");history.append("\n");}if(interestPaid>0)history.append("\nInterest paid so far: ").append(money(interestPaid,debt.currency)).append(" (a cost, not a reduction of the balance)");new MaterialAlertDialogBuilder(activity).setTitle(debt.creditor).setMessage(history.toString()).setPositiveButton("Edit details",(d,w)->debtForm(debt)).setNegativeButton("Close",null).show();}
}
