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

    public void debts(){heading("A path to debt freedom","Record every repayment and keep your next payment in view.");app.payoff.card(app.content);button(app.content,"+ Add debt",()->debtForm(null));filters();text(app.content,"Sort the list by",14,false,muted());Spinner strategy=spinner(app.content,Arrays.asList("Custom priority","Snowball · smallest balance","Avalanche · highest interest"),"Custom priority");LinearLayout list=new LinearLayout(activity);list.setOrientation(LinearLayout.VERTICAL);app.content.addView(list);Runnable fill=()->{list.removeAllViews();List<Debt> debts=new ArrayList<>();for(Debt debt:app.data.debts)if(debt.currency.equals(app.currency))debts.add(debt);int s=strategy.getSelectedItemPosition();debts.sort(s==1?Comparator.comparingLong(d->d.outstandingMinor):s==2?(a,b)->Integer.compare(b.interestRateBasisPoints,a.interestRateBasisPoints):Comparator.comparingInt(d->d.priority));for(Debt d:debts)debtCard(list,d);if(debts.isEmpty())text(list,"No debts recorded. Add only the obligations you want to track.",15,false,muted());};strategy.setOnItemSelectedListener(new SimpleSelected(){public void selected(int p){fill.run();}});fill.run();}
    void debtCard(LinearLayout parent,Debt d){LinearLayout box=card(parent);boolean overdue=d.outstandingMinor>0&&d.deadline.compareTo(LocalDate.now().toString())<0;text(box,d.creditor,20,true,0);text(box,money(d.outstandingMinor,d.currency)+" remaining",22,true,overdue?RED:ORANGE);progress(box,Math.max(0,d.originalMinor-d.outstandingMinor),d.originalMinor,d.creditor+" repaid");text(box,(overdue?"OVERDUE · ":"")+"Due "+d.deadline+" · "+d.frequency,13,false,overdue?RED:muted());text(box,"Minimum "+money(d.minimumPaymentMinor,d.currency)+" · "+BigDecimal.valueOf(d.interestRateBasisPoints,2)+"% annual interest",13,false,muted());if(d.outstandingMinor==0)text(box,"Paid in full",14,true,GREEN);else if(d.minimumPaymentMinor>0&&d.interestRateBasisPoints==0){long count=ceil(d.outstandingMinor,d.minimumPaymentMinor);LocalDate finish=d.frequency.equals("WEEKLY")?LocalDate.now().plusWeeks(Math.min(count,500000)):d.frequency.equals("DAILY")?LocalDate.now().plusDays(Math.min(count,3000000)):LocalDate.now().plusMonths(Math.min(count,120000));text(box,"At minimum payments, estimated payoff "+finish,13,false,muted());}if(d.outstandingMinor>0&&d.minimumPaymentMinor>0&&d.interestRateBasisPoints>0&&d.frequency.equals("MONTHLY")){java.util.OptionalInt estimate=FinanceMath.debtFreeMonths(d.outstandingMinor,d.minimumPaymentMinor,BigDecimal.valueOf(d.interestRateBasisPoints,2));if(estimate.isPresent())text(box,"Illustrative payoff with monthly interest: "+LocalDate.now().plusMonths(estimate.getAsInt()),13,false,muted());else text(box,"At this rate, the minimum payment may not clear the debt within 100 years. Review your repayment plan.",13,false,ORANGE);}DebtTerms terms=termsFor(d.id);if(terms!=null){text(box,loanLabel(terms)+" · true cost "+trueCost(d,terms)+"% a year",13,false,muted());DebtInstallment next=nextInstallment(d.id);if(next!=null&&d.outstandingMinor>0)text(box,"Next installment "+next.dueDate+" · "+money(next.principalMinor+next.interestMinor,d.currency)+" (interest "+money(next.interestMinor,d.currency)+")",13,true,next.dueDate.compareTo(LocalDate.now().toString())<0?RED:0);}
        if(d.outstandingMinor>0)button(box,"Record repayment",()->repaymentForm(d));button(box,terms==null?"Add loan terms (rate, installments)":"Loan terms & schedule",()->{if(terms==null)loanTermsForm(d,null);else loanSchedule(d,terms);});button(box,"Details & repayment history",()->debtDetails(d));}
    public void debtForm(Debt old){Form f=new Form();EditText creditor=f.field("Creditor name",old==null?"":old.creditor,false),code=f.field("Currency code",old==null?app.currency:old.currency,false),amount=f.field("Original amount",old==null?"":amount(old.originalMinor,old.currency),true),interest=f.field("Annual interest % (0 for interest-free)",old==null?"0":BigDecimal.valueOf(old.interestRateBasisPoints,2).toPlainString(),true),minimum=f.field("Minimum payment",old==null?"0":amount(old.minimumPaymentMinor,old.currency),true),deadline=f.field("Repayment deadline (YYYY-MM-DD)",old==null?LocalDate.now().plusMonths(6).toString():old.deadline,false),priority=f.field("Priority (1 is highest)",old==null?"1":String.valueOf(old.priority),true);Spinner frequency=f.choice("Payment frequency",Arrays.asList("DAILY","WEEKLY","MONTHLY"),old==null?"MONTHLY":old.frequency);f.note("Interest rate is tracked for repayment ordering. Interest is not automatically charged.");f.show(old==null?"Register debt":"Edit debt",()->{String c=currency(code),n=required(creditor),day=date(deadline).toString();long original=minor(amount,c,false),min=minor(minimum,c,true);int rate=new BigDecimal(required(interest)).movePointRight(2).intValueExact(),p=Integer.parseInt(required(priority));if(rate<0||rate>100000||p<1)throw new IllegalArgumentException("Check interest rate and priority");if(old!=null&&(!c.equals(old.currency)||original!=old.originalMinor))throw new IllegalArgumentException("Original debt and currency cannot change after registration");Debt d=old==null?new Debt():detached(old);d.creditor=n;d.currency=c;d.originalMinor=original;if(old==null)d.outstandingMinor=original;d.interestRateBasisPoints=rate;d.minimumPaymentMinor=min;d.deadline=day;d.priority=p;d.frequency=frequency.getSelectedItem().toString();d.updatedAt=System.currentTimeMillis();write(()->{if(old==null)app.model.repository.createDebt(d);else app.model.repository.updateDebtDetails(d);});});}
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
                ()->write(()->app.model.repository.saveDebtTerms(t)));});}
    void loanSchedule(Debt d,DebtTerms t){StringBuilder text=new StringBuilder(loanLabel(t)+"\nTrue cost "+trueCost(d,t)+"% a year\n\n");long interest=0;
        for(DebtInstallment i:app.data.installments)if(i.debtId==d.id){interest=add(interest,i.interestMinor);text.append(i.number).append(". ").append(i.dueDate).append("  ").append(money(i.principalMinor+i.interestMinor,d.currency)).append("\n    balance ").append(money(i.principalMinor,d.currency)).append(" · interest ").append(money(i.interestMinor,d.currency)).append(" · left ").append(money(i.balanceAfterMinor,d.currency)).append("\n");}
        text.append("\nTotal interest ").append(money(interest,d.currency));if(t.upfrontFeeMinor>0)text.append(" + fees at start ").append(money(t.upfrontFeeMinor,d.currency));
        new MaterialAlertDialogBuilder(activity).setTitle(d.creditor+" · schedule").setMessage(text.toString()).setPositiveButton("Close",null).setNeutralButton("Edit terms",(x,w)->loanTermsForm(d,t)).show();}
    void repaymentForm(Debt d){Form f=new Form();EditText amount=f.field("Amount ("+d.currency+")","",true),date=f.field("Payment date (YYYY-MM-DD)",LocalDate.now().toString(),false),notes=f.field("Notes","",false);f.note("Remaining balance: "+money(d.outstandingMinor,d.currency));DebtInstallment next=nextInstallment(d.id);if(next!=null){amount.setText(amount(next.principalMinor+next.interestMinor,d.currency));f.note("Payments cover interest first, then the balance. Paying only the interest is accepted; the balance stays the same.");}f.show("Repay "+d.creditor,()->{long a=minor(amount,d.currency,false);String day=actualDate(date).toString(),note=value(notes);write(()->app.model.repository.recordDebtPayment(d.id,a,day,note));});}
    void debtDetails(Debt debt){StringBuilder history=new StringBuilder("Original: "+money(debt.originalMinor,debt.currency)+"\nRepayment history\n");long interestPaid=0;for(DebtPayment p:app.data.payments)if(p.debtId==debt.id){interestPaid=add(interestPaid,p.interestMinor);history.append(p.date).append("  ").append(money(p.amountMinor,p.currency));if(p.interestMinor>0)history.append(" (interest ").append(money(p.interestMinor,p.currency)).append(", balance ").append(money(p.principalMinor,p.currency)).append(")");history.append("\n");}if(interestPaid>0)history.append("\nInterest paid so far: ").append(money(interestPaid,debt.currency)).append(" (a cost, not a reduction of the balance)");new MaterialAlertDialogBuilder(activity).setTitle(debt.creditor).setMessage(history.toString()).setPositiveButton("Edit details",(d,w)->debtForm(debt)).setNegativeButton("Close",null).show();}
}
