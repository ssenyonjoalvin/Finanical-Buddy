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

/** The Goals tab: savings goals and contributions. */
public final class GoalsScreen extends AppScreen {
    public GoalsScreen(Shell app) { super(app); }

    public void goals(){heading("Save with a purpose","Turn future plans into steady progress.");button(app.content,"+ New savings goal",()->goalForm(null));if(app.data.goals.isEmpty())empty("Your next milestone","Start with an emergency fund, education, or a goal of your own.","Create goal",()->goalForm(null));for(SavingsGoal g:app.data.goals){LinearLayout box=card();text(box,g.name,20,true,0);text(box,money(g.currentMinor,g.currency)+" of "+money(g.targetMinor,g.currency),20,true,GREEN);progress(box,g.currentMinor,g.targetMinor,g.name+" saved");text(box,percent(g.currentMinor,g.targetMinor)+"% saved · Target "+g.targetDate,13,false,muted());text(box,"Monthly plan: "+money(g.monthlyContributionMinor,g.currency),13,false,muted());long remaining=Math.max(0,g.targetMinor-g.currentMinor);if(remaining==0)text(box,"Goal reached. Well done!",14,true,GREEN);else if(g.monthlyContributionMinor>0){long months=ceil(remaining,g.monthlyContributionMinor);text(box,"At your planned rate: "+LocalDate.now().plusMonths(Math.min(months,120000)).toString(),13,false,GREEN);}else text(box,"Set a monthly contribution to estimate completion.",13,false,muted());button(box,"Contribute or withdraw",()->contributionForm(g));button(box,"Goal details & history",()->goalDetails(g));}}
    public void goalForm(SavingsGoal old){Form f=new Form();EditText name=f.field("Goal name",old==null?"":old.name,false),code=f.field("Currency code",old==null?app.currency:old.currency,false),target=f.field("Target amount",old==null?"":amount(old.targetMinor,old.currency),true),date=f.field("Target date (YYYY-MM-DD)",old==null?LocalDate.now().plusMonths(6).toString():old.targetDate,false),monthly=f.field("Planned monthly contribution",old==null?"0":amount(old.monthlyContributionMinor,old.currency),true),priority=f.field("Priority (1 is highest)",old==null?"1":String.valueOf(old.priority),true);f.show(old==null?"New savings goal":"Edit savings goal",()->{String c=currency(code),n=required(name),day=date(date).toString();long t=minor(target,c,false),m=minor(monthly,c,true);int p=Integer.parseInt(required(priority));if(p<1)throw new IllegalArgumentException("Priority must be at least 1");if(old!=null&&!c.equals(old.currency))throw new IllegalArgumentException("Create a new goal to change currency");SavingsGoal g=old==null?new SavingsGoal():detached(old);g.name=n;g.currency=c;g.targetMinor=t;g.targetDate=day;g.monthlyContributionMinor=m;g.priority=p;g.updatedAt=System.currentTimeMillis();write(()->{if(old==null)app.model.repository.createGoal(g);else app.model.repository.updateGoalDetails(g);});});}
    void contributionForm(SavingsGoal g){Form f=new Form();Spinner type=f.choice("Action",Arrays.asList("Contribution","Withdrawal"),"Contribution");EditText amount=f.field("Amount ("+g.currency+")","",true),date=f.field("Date (YYYY-MM-DD)",LocalDate.now().toString(),false),notes=f.field("Notes","",false);f.show("Move savings · "+g.name,()->{long a=minor(amount,g.currency,false);if(type.getSelectedItemPosition()==1)a=-a;if(a<0&&-a>g.currentMinor)throw new IllegalArgumentException("Withdrawal exceeds saved funds");String day=actualDate(date).toString(),note=value(notes);long signed=a;write(()->app.model.repository.recordSavingsContribution(g.id,signed,day,note));});}
    void goalDetails(SavingsGoal g){StringBuilder history=new StringBuilder("Savings history\n");for(SavingsContribution c:app.data.contributions)if(c.goalId==g.id)history.append(c.date).append("  ").append(money(c.amountMinor,c.currency)).append("\n");new MaterialAlertDialogBuilder(activity).setTitle(g.name).setMessage(history.toString()).setPositiveButton("Edit goal",(d,w)->goalForm(g)).setNegativeButton("Close",null).show();}

}
