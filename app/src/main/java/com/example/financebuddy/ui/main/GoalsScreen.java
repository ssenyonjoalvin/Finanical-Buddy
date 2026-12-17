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

    /** UI refresh: title with + New, a hero ring of everything saved, one card of goal rows (tap for actions). */
    public void goals(){
        titleRow("Your goals","+ New","Create goal",()->goalForm(null));
        if(app.data.goals.isEmpty()){empty("Your next milestone","Start with an emergency fund, education, or a goal of your own.","Create goal",()->goalForm(null));return;}
        long saved=0,target=0;int count=0;
        for(SavingsGoal g:app.data.goals)if(g.currency.equals(app.currency)){saved=add(saved,g.currentMinor);target=add(target,g.targetMinor);count++;}
        if(count>0){
            LinearLayout hero=app.homeWidgets.gradientCard(app.content);hero.setOrientation(LinearLayout.HORIZONTAL);hero.setGravity(android.view.Gravity.CENTER_VERTICAL);
            int pct=percent(saved,target);
            FrameLayout ring=new FrameLayout(activity);
            com.google.android.material.progressindicator.CircularProgressIndicator c=new com.google.android.material.progressindicator.CircularProgressIndicator(activity);
            c.setIndicatorSize(dp(80));c.setTrackThickness(dp(9));c.setTrackCornerRadius(dp(5));c.setIndicatorColor(0xFF9FE3C6);c.setTrackColor(0x2EFFFFFF);c.setMax(100);
            if(app.kit.motion()){c.setProgress(0);c.post(()->c.setProgressCompat(Math.min(100,pct),true));}else c.setProgress(Math.min(100,pct));
            c.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);ring.addView(c);
            TextView p=new TextView(activity);p.setText(pct+"%");p.setTextSize(17);p.setTypeface(null,android.graphics.Typeface.BOLD);p.setTextColor(app.homeWidgets.onCard());p.setGravity(android.view.Gravity.CENTER);
            p.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            ring.addView(p,new FrameLayout.LayoutParams(dp(80),dp(80)));hero.addView(ring,new LinearLayout.LayoutParams(dp(80),dp(80)));
            LinearLayout words=new LinearLayout(activity);words.setOrientation(LinearLayout.VERTICAL);words.setPadding(dp(18),0,0,0);hero.addView(words,new LinearLayout.LayoutParams(0,-2,1));
            TextView cap=new TextView(activity);cap.setText("Saved so far");cap.setTextSize(13);cap.setTextColor(app.homeWidgets.onCardMuted());words.addView(cap);
            TextView big=new TextView(activity);big.setTextSize(24);big.setTypeface(null,android.graphics.Typeface.BOLD);big.setTextColor(app.homeWidgets.onCard());words.addView(big);
            final String cur=app.currency;app.kit.countUp(big,saved,v->money(v,cur));
            TextView of=new TextView(activity);of.setText("of "+money(target,app.currency)+" · "+count+(count==1?" goal":" goals"));of.setTextSize(13);of.setTextColor(app.homeWidgets.onCardMuted());words.addView(of);
            hero.setFocusable(true);hero.setContentDescription("Saved so far "+money(saved,app.currency)+" of "+money(target,app.currency)+", "+pct+" percent");
        }
        LinearLayout list=card();int order=0;
        for(SavingsGoal g:app.data.goals){
            long remaining=Math.max(0,g.targetMinor-g.currentMinor);
            String when=remaining==0?"Reached":g.monthlyContributionMinor>0?LocalDate.now().plusMonths(Math.min(ceil(remaining,g.monthlyContributionMinor),120000)).format(java.time.format.DateTimeFormatter.ofPattern("MMM yyyy",Locale.getDefault())):"Target "+g.targetDate;
            String state=statusLabel(g.status);
            LinearLayout r=app.kit.row(list,app.kit.forName(g.name+" savings",false),g.name,(state.isEmpty()?"":state+" · ")+money(g.currentMinor,g.currency)+" of "+money(g.targetMinor,g.currency)+" · "+when,percent(g.currentMinor,g.targetMinor)+"%",remaining==0?GREEN:muted(),()->goalSheet(g));
            if("PAUSED".equals(g.status)||"COMPLETED".equals(g.status))r.setAlpha(0.6f);
            com.example.financebuddy.ui.common.A11y.onTap(r,"contribute, see history or edit");
            progress(list,g.currentMinor,g.targetMinor,g.name+" saved");app.kit.rise(r,order++);
        }
    }
    static String statusLabel(String status){
        switch(status){case "NOT_STARTED":return "Not started";case "PAUSED":return "Paused";case "COMPLETED":return "Completed";default:return "";}
    }
    /** v9: the goal's actions, including the status the user controls. */
    void goalSheet(SavingsGoal g){
        List<String> labels=new ArrayList<>(Arrays.asList("Save or withdraw","Goal details & history","Edit goal"));
        List<Runnable> actions=new ArrayList<>(Arrays.asList(()->contributionForm(g),()->goalDetails(g),()->goalForm(g)));
        if("PAUSED".equals(g.status)||"NOT_STARTED".equals(g.status)){labels.add("PAUSED".equals(g.status)?"Resume goal":"Start goal");actions.add(()->setStatus(g,"ACTIVE"));}
        if("ACTIVE".equals(g.status)){labels.add("Pause goal");actions.add(()->setStatus(g,"PAUSED"));}
        if(!"COMPLETED".equals(g.status)){labels.add("Mark as completed");actions.add(()->askCompleted(g));}
        else{labels.add("Reopen goal");actions.add(()->setStatus(g,"ACTIVE"));}
        app.kit.sheet(g.name,labels.toArray(new String[0]),actions.toArray(new Runnable[0]));
    }
    private void setStatus(SavingsGoal g,String status){write(()->app.model.repository.setGoalStatus(g.id,status));}
    void askCompleted(SavingsGoal g){
        app.ui.confirm("Mark "+g.name+" as completed?",(g.currentMinor>=g.targetMinor?"You have saved the full target. ":"You have saved "+money(g.currentMinor,g.currency)+" of "+money(g.targetMinor,g.currency)+". ")
                +"The money stays reserved until you spend or release it.","Mark completed",()->setStatus(g,"COMPLETED"));
    }

    /** Screen title with a small action on the right. */
    void titleRow(String title,String action,String actionLabel,Runnable run){
        LinearLayout top=new LinearLayout(activity);top.setGravity(android.view.Gravity.CENTER_VERTICAL);top.setPadding(0,dp(8),0,0);app.content.addView(top);
        TextView t=new TextView(activity);t.setText(title);t.setTextSize(24);t.setTypeface(null,android.graphics.Typeface.BOLD);androidx.core.view.ViewCompat.setAccessibilityHeading(t,true);top.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        com.google.android.material.button.MaterialButton b=app.ui.outlinedButton(top,action,run);b.setContentDescription(actionLabel);
    }
    public void goalForm(SavingsGoal old){Form f=new Form();EditText name=f.field("Goal name",old==null?"":old.name,false),code=f.field("Currency code",old==null?app.currency:old.currency,false),target=f.field("Target amount",old==null?"":amount(old.targetMinor,old.currency),true),date=f.field("Target date (YYYY-MM-DD)",old==null?LocalDate.now().plusMonths(6).toString():old.targetDate,false),monthly=f.field("Planned monthly contribution",old==null?"0":amount(old.monthlyContributionMinor,old.currency),true),priority=f.field("Priority (1 is highest)",old==null?"1":String.valueOf(old.priority),true);f.show(old==null?"New savings goal":"Edit savings goal",()->{String c=currency(code),n=required(name),day=date(date).toString();long t=minor(target,c,false),m=minor(monthly,c,true);int p=Integer.parseInt(required(priority));if(p<1)throw new IllegalArgumentException("Priority must be at least 1");if(old!=null&&!c.equals(old.currency))throw new IllegalArgumentException("Create a new goal to change currency");SavingsGoal g=old==null?new SavingsGoal():detached(old);g.name=n;g.currency=c;g.targetMinor=t;g.targetDate=day;g.monthlyContributionMinor=m;g.priority=p;g.updatedAt=System.currentTimeMillis();write(()->{if(old==null)app.model.repository.createGoal(g);else app.model.repository.updateGoalDetails(g);});});}
    /** v9: saving reserves money inside the chosen wallet (its balance is unchanged); a withdrawal releases it from there. */
    void contributionForm(SavingsGoal g){Form f=new Form();
        Spinner type=f.choice("Action",Arrays.asList("Save (reserve in a wallet)","Withdraw (release)"),"Save (reserve in a wallet)");
        List<Account> wallets=new ArrayList<>();List<String> names=new ArrayList<>();String chosen=null;
        java.util.Map<Long,Long> reserved=new java.util.HashMap<>();
        for(Reservation r:app.data.reservations)if(r.goalId!=null&&r.goalId==g.id&&Reservation.ACTIVE.equals(r.status))reserved.put(r.accountId,reserved.getOrDefault(r.accountId,0L)+r.amountMinor);
        for(Account a:app.data.accounts)if(a.currency.equals(g.currency)&&"ACTIVE".equals(a.status)){wallets.add(a);
            String label=a.name+(reserved.getOrDefault(a.id,0L)>0?" · "+money(reserved.get(a.id),g.currency)+" for this goal":"");names.add(label);
            if(chosen==null&&a.liquid)chosen=label;}
        if(wallets.isEmpty()){names.add("Cash");}
        Spinner wallet=f.choice("Wallet the money is in",names,chosen==null?names.get(0):chosen);
        EditText amount=f.field("Amount ("+g.currency+")","",true),date=f.field("Date (YYYY-MM-DD)",LocalDate.now().toString(),false),notes=f.field("Notes","",false);
        f.note("Saving does not move money: it stays in the wallet and is marked as reserved for "+g.name+".");
        f.show("Save for "+g.name,()->{long a=minor(amount,g.currency,false);
            if(type.getSelectedItemPosition()==1)a=-a;
            if(a<0&&-a>g.currentMinor)throw new IllegalArgumentException("Withdrawal exceeds saved funds");
            String day=actualDate(date).toString(),note=value(notes);long signed=a;
            Long account=wallets.isEmpty()?null:wallets.get(wallet.getSelectedItemPosition()).id;
            write(()->{app.model.repository.recordSavingsContribution(g.id,signed,day,note,java.util.UUID.randomUUID().toString(),account);
                SavingsGoal now=app.model.repository.dao.getGoal(g.id);
                if(signed>0&&now!=null&&now.currentMinor>=now.targetMinor&&!"COMPLETED".equals(now.status))activity.runOnUiThread(()->askCompleted(now));});
        });
    }
    void goalDetails(SavingsGoal g){StringBuilder history=new StringBuilder("Savings history\n");for(SavingsContribution c:app.data.contributions)if(c.goalId==g.id)history.append(c.date).append("  ").append(money(c.amountMinor,c.currency)).append("\n");new MaterialAlertDialogBuilder(activity).setTitle(g.name).setMessage(history.toString()).setPositiveButton("Edit goal",(d,w)->goalForm(g)).setNegativeButton("Close",null).show();}

}
