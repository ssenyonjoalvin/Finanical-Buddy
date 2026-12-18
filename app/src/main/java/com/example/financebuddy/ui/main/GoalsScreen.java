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
        // P1.3: the user's order. The first open goal is the top priority; completed goals sit at the bottom, crossed out.
        List<SavingsGoal> open=new ArrayList<>(),done=new ArrayList<>();
        for(SavingsGoal g:app.data.goals)("COMPLETED".equals(g.status)?done:open).add(g);
        SavingsGoal top=null;for(SavingsGoal g:open)if(!"PAUSED".equals(g.status)){top=g;break;}
        if(top!=null)topCard(top);
        if(!open.isEmpty()){
            section(open.size()>1?"Your order · drag ≡ to change":"Your goal");
            LinearLayout list=card();
            final List<SavingsGoal> completed=done;
            list.addView(com.example.financebuddy.ui.common.ReorderList.create(activity,open,(g,into)->goalRow(g,into),g->g.name,"goal",muted(),
                    inOrder->{List<Long> ids=new ArrayList<>();for(SavingsGoal g:inOrder)ids.add(g.id);for(SavingsGoal g:completed)ids.add(g.id);
                        write(()->app.model.repository.reorderGoals(ids));}));
        }
        if(!done.isEmpty()){
            section("Completed");
            LinearLayout list=card();
            for(SavingsGoal g:done){LinearLayout r=(LinearLayout)goalRow(g,list);strike(r);r.setAlpha(0.55f);}
        }
    }
    /** One goal: name, status, progress and when it should be reached. Returns the tappable row. */
    private View goalRow(SavingsGoal g,LinearLayout into){
        long remaining=Math.max(0,g.targetMinor-g.currentMinor);
        String when=remaining==0?"Reached":g.monthlyContributionMinor>0?LocalDate.now().plusMonths(Math.min(ceil(remaining,g.monthlyContributionMinor),120000)).format(java.time.format.DateTimeFormatter.ofPattern("MMM yyyy",Locale.getDefault())):"Target "+g.targetDate;
        String state=statusLabel(g.status);
        LinearLayout r=app.kit.row(into,app.kit.forName(g.name+" savings",false),g.name,(state.isEmpty()?"":state+" · ")+money(g.currentMinor,g.currency)+" of "+money(g.targetMinor,g.currency)+" · "+when,percent(g.currentMinor,g.targetMinor)+"%",remaining==0?GREEN:muted(),()->goalSheet(g));
        if("PAUSED".equals(g.status))r.setAlpha(0.6f);
        com.example.financebuddy.ui.common.A11y.onTap(r,"save, see history or edit");
        if(!"COMPLETED".equals(g.status))progress(into,g.currentMinor,g.targetMinor,g.name+" saved");
        return r;
    }
    private static void strike(View v){
        if(v instanceof TextView){TextView t=(TextView)v;t.setPaintFlags(t.getPaintFlags()|android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);}
        else if(v instanceof android.view.ViewGroup)for(int i=0;i<((android.view.ViewGroup)v).getChildCount();i++)strike(((android.view.ViewGroup)v).getChildAt(i));
    }
    /** P1.3: the goal that matters most right now, with what is left and a one-tap Save. */
    private void topCard(SavingsGoal g){
        LinearLayout box=card();
        TextView tag=text(box,"TOP PRIORITY",11,true,app.homeWidgets.color(com.example.financebuddy.R.color.fb_on_tint));tag.setLetterSpacing(0.08f);
        TextView name=text(box,g.name,20,true,0);androidx.core.view.ViewCompat.setAccessibilityHeading(name,true);
        if(g.description!=null&&!g.description.isEmpty())text(box,g.description,13,false,muted());
        long remaining=Math.max(0,g.targetMinor-g.currentMinor);
        text(box,money(g.currentMinor,g.currency)+" of "+money(g.targetMinor,g.currency)+(remaining>0?" · "+money(remaining,g.currency)+" to go":" · reached"),14,false,0);
        progress(box,g.currentMinor,g.targetMinor,g.name+" saved");
        if(remaining>0&&g.monthlyContributionMinor<=0){
            long months=Math.max(1,java.time.temporal.ChronoUnit.MONTHS.between(LocalDate.now().withDayOfMonth(1),safeDate(g.targetDate).withDayOfMonth(1)));
            text(box,"About "+money(ceil(remaining,months),g.currency)+" a month reaches it by "+g.targetDate,13,false,muted());
        }
        LinearLayout buttons=new LinearLayout(activity);buttons.setPadding(0,dp(8),0,0);box.addView(buttons);
        com.google.android.material.button.MaterialButton save=app.kit.primary(buttons,"Save for it",()->contributionForm(g));
        save.setContentDescription("Save for "+g.name);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(0,0,dp(8),0);save.setLayoutParams(lp);
        app.ui.outlinedButton(buttons,"Options",()->goalSheet(g)).setContentDescription(g.name+" options");
    }
    private static LocalDate safeDate(String d){try{return LocalDate.parse(d);}catch(RuntimeException e){return LocalDate.now().plusMonths(1);}}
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
    /** P1.3: name, target and date, then optional description, notes and the wallet savings usually go to. Order is set by dragging, not typed. */
    public void goalForm(SavingsGoal old){
        Form f=new Form();
        EditText name=f.field("Goal name",old==null?"":old.name,false),code=f.field("Currency code",old==null?app.currency:old.currency,false),
                target=f.field("Target amount",old==null?"":amount(old.targetMinor,old.currency),true),
                date=f.field("Target date (YYYY-MM-DD)",old==null?LocalDate.now().plusMonths(6).toString():old.targetDate,false),
                monthly=f.field("Planned monthly saving (optional)",old==null?"0":amount(old.monthlyContributionMinor,old.currency),true),
                description=f.field("Description (optional)",old==null?"":old.description,false),
                notes=f.field("Notes (optional)",old==null?"":old.notes,false);
        List<Account> wallets=walletChoices(old==null?null:old.fundAccountId);
        Spinner fund=f.choice("Usually saved in",walletLabels(wallets,"Ask each time"),walletLabel(old==null?null:old.fundAccountId,wallets,"Ask each time"));
        f.note("Saving reserves money inside the wallet; it does not move it.");
        f.show(old==null?"New goal":"Edit goal",()->{
            String c=currency(code),n=required(name),day=date(date).toString();long t=minor(target,c,false),m=minor(monthly,c,true);
            if(old!=null&&!c.equals(old.currency))throw new IllegalArgumentException("Create a new goal to change currency");
            SavingsGoal g=old==null?new SavingsGoal():detached(old);
            g.name=n;g.currency=c;g.targetMinor=t;g.targetDate=day;g.monthlyContributionMinor=m;g.description=value(description);g.notes=value(notes);g.fundAccountId=chosenWallet(fund,wallets);
            g.updatedAt=System.currentTimeMillis();
            write(()->{if(old==null)app.model.repository.createGoal(g);else app.model.repository.updateGoalDetails(g);});
        });
    }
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
    void goalDetails(SavingsGoal g){
        StringBuilder m=new StringBuilder();
        if(g.description!=null&&!g.description.isEmpty())m.append(g.description).append("\n\n");
        m.append(statusLabel(g.status).isEmpty()?"Active":statusLabel(g.status)).append(" · target ").append(money(g.targetMinor,g.currency)).append(" by ").append(g.targetDate).append("\n");
        m.append("Saved ").append(money(g.currentMinor,g.currency));
        Map<Long,Long> where=new LinkedHashMap<>();
        for(Reservation r:app.data.reservations)if(r.goalId!=null&&r.goalId==g.id&&Reservation.ACTIVE.equals(r.status))where.put(r.accountId,add(where.getOrDefault(r.accountId,0L),r.amountMinor));
        for(Map.Entry<Long,Long> w:where.entrySet())if(w.getValue()!=0)for(Account a:app.data.accounts)if(a.id==w.getKey())m.append("\n  in ").append(a.name).append(": ").append(money(w.getValue(),g.currency));
        if(g.fundAccountId!=null)for(Account a:app.data.accounts)if(a.id==g.fundAccountId)m.append("\nUsually saved in ").append(a.name);
        if(g.notes!=null&&!g.notes.isEmpty())m.append("\n\nNotes: ").append(g.notes);
        m.append("\n\nHistory");
        boolean any=false;for(SavingsContribution c:app.data.contributions)if(c.goalId==g.id){any=true;m.append("\n").append(c.date).append("  ").append(money(c.amountMinor,c.currency));}
        if(!any)m.append("\nNothing saved yet");
        new MaterialAlertDialogBuilder(activity).setTitle(g.name).setMessage(m.toString()).setPositiveButton("Edit goal",(d,w)->goalForm(g)).setNegativeButton("Close",null).show();
    }

}
