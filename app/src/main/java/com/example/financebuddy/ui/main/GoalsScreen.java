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

/** The Goals tab: savings goals and contributions, and the wish list (WishlistScreen) as its second half. */
public final class GoalsScreen extends AppScreen {
    public GoalsScreen(Shell app) { super(app); }

    /** Back on the wish list returns to the goals first, like History on the Money page. */
    private final androidx.activity.OnBackPressedCallback back=new androidx.activity.OnBackPressedCallback(false){@Override public void handleOnBackPressed(){show(0);}};
    void handleBack(androidx.lifecycle.LifecycleOwner owner){activity.getOnBackPressedDispatcher().addCallback(owner,back);}
    private void show(int tab){app.goalsSegment=tab;activity.render();if(app.content!=null&&app.content.getParent() instanceof ScrollView)((ScrollView)app.content.getParent()).scrollTo(0,0);}

    /** UI refresh: title with + New, a hero ring of everything saved, one card of goal rows (tap for actions). */
    public void goals(){
        boolean wishes=app.goalsSegment==1;back.setEnabled(wishes);
        if(wishes)titleRow("Your wish list","+ New","Add to wish list",()->app.wishlistScreen.form(null));
        else titleRow("Your goals","+ New","Create goal",()->goalForm(null));
        app.homeWidgets.segmented(app.content,new String[]{"Goals","Wish list"},wishes?1:0,this::show);
        if(wishes){app.wishlistScreen.wishes();return;}
        if(app.data.goals.isEmpty()){empty("Your next milestone","Start with an emergency fund, education, or a goal of your own.","Create goal",()->goalForm(null));return;}
        long saved=0,target=0;int count=0;
        for(SavingsGoal g:app.data.goals)if(g.currency.equals(app.currency)){saved=add(saved,g.currentMinor);target=add(target,g.targetMinor);count++;}
        if(count>1){   // with one goal, its own card already says it all
            LinearLayout hero=app.homeWidgets.gradientCard(app.content);hero.setOrientation(LinearLayout.HORIZONTAL);hero.setGravity(android.view.Gravity.CENTER_VERTICAL);
            int pct=percent(saved,target);
            FrameLayout ring=new FrameLayout(activity);
            com.google.android.material.progressindicator.CircularProgressIndicator c=new com.google.android.material.progressindicator.CircularProgressIndicator(activity);
            c.setIndicatorSize(dp(80));c.setIndicatorInset(0);c.setIndicatorTrackGapSize(0);c.setTrackThickness(dp(9));c.setTrackCornerRadius(dp(5));c.setIndicatorColor(0xFF9FE3C6);c.setTrackColor(0x2EFFFFFF);c.setMax(100);
            if(app.kit.motion()){c.setProgress(0);c.post(()->c.setProgressCompat(Math.min(100,pct),true));}else c.setProgress(Math.min(100,pct));
            c.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);ring.addView(c);
            TextView p=new TextView(activity);p.setText(pct+"%");p.setTextSize(16);p.setTypeface(null,android.graphics.Typeface.BOLD);p.setTextColor(app.homeWidgets.onCard());p.setGravity(android.view.Gravity.CENTER);
            p.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            ring.addView(p,new FrameLayout.LayoutParams(dp(80),dp(80)));hero.addView(ring,new LinearLayout.LayoutParams(dp(80),dp(80)));
            LinearLayout words=new LinearLayout(activity);words.setOrientation(LinearLayout.VERTICAL);words.setPadding(dp(18),0,0,0);hero.addView(words,new LinearLayout.LayoutParams(0,-2,1));
            TextView cap=new TextView(activity);cap.setText("Saved so far");cap.setTextSize(14);cap.setTextColor(app.homeWidgets.onCardMuted());words.addView(cap);
            TextView big=new TextView(activity);big.setTextSize(24);big.setTypeface(null,android.graphics.Typeface.BOLD);big.setTextColor(app.homeWidgets.onCard());words.addView(big);
            final String cur=app.currency;app.kit.countUp(big,saved,v->money(v,cur));
            TextView of=new TextView(activity);of.setText("of "+money(target,app.currency)+" · "+count+(count==1?" goal":" goals"));of.setTextSize(14);of.setTextColor(app.homeWidgets.onCardMuted());words.addView(of);
            hero.setFocusable(true);hero.setContentDescription("Saved so far "+money(saved,app.currency)+" of "+money(target,app.currency)+", "+pct+" percent");
        }
        // P1.3: the user's order. The first open goal is the top priority; completed goals sit at the bottom, crossed out.
        List<SavingsGoal> open=new ArrayList<>(),done=new ArrayList<>();
        for(SavingsGoal g:app.data.goals)("COMPLETED".equals(g.status)?done:open).add(g);
        SavingsGoal top=null;for(SavingsGoal g:open)if(!"PAUSED".equals(g.status)){top=g;break;}
        if(top!=null)topCard(top);
        final SavingsGoal first=top;
        if(open.size()<2)app.goalsReorder=false;
        if(open.size()>1||top==null&&!open.isEmpty()){
            app.homeWidgets.sectionHeader(app.content,app.goalsReorder?"Drag ≡ to reorder":top==null?"Paused":"Next goals",open.size()<2?null:app.goalsReorder?"Done":"Change order",()->{app.goalsReorder=!app.goalsReorder;activity.render();});
            LinearLayout list=card();
            if(!app.goalsReorder){for(SavingsGoal g:open)if(g!=first){goalRow(g,list);extraButton(g,list);}}
            else{
                final List<SavingsGoal> completed=done;
                list.addView(com.example.financebuddy.ui.common.ReorderList.create(activity,open,(g,into)->goalRow(g,into),g->g.name,"goal",muted(),
                        inOrder->{List<Long> ids=new ArrayList<>();for(SavingsGoal g:inOrder)ids.add(g.id);for(SavingsGoal g:completed)ids.add(g.id);
                            write(()->app.model.repository.reorderGoals(ids));}));
            }
        }
        if(!done.isEmpty()){
            section("Completed");
            LinearLayout list=card();
            for(SavingsGoal g:done){LinearLayout r=(LinearLayout)goalRow(g,list);strike(r);r.setAlpha(0.55f);extraButton(g,list);}
        }
    }
    /** One goal: name, status, progress and when it should be reached. Returns the tappable row. */
    private View goalRow(SavingsGoal g,LinearLayout into){
        long remaining=Math.max(0,g.targetMinor-g.currentMinor);
        String when=remaining==0?"reached":"by "+com.example.financebuddy.ui.common.Dates.day(g.targetDate);
        String state=statusLabel(g.status);
        LinearLayout r=app.kit.row(into,app.kit.forName(g.name+" savings",false),g.name,(state.isEmpty()?"":state+" · ")+com.example.financebuddy.ui.common.Money.bare(g.currentMinor,g.currency)+" of "+money(g.targetMinor,g.currency)+" · "+when,percent(g.currentMinor,g.targetMinor)+"%",remaining==0?GREEN:muted(),()->goalSheet(g));
        if("PAUSED".equals(g.status))r.setAlpha(0.6f);
        com.example.financebuddy.ui.common.A11y.onTap(r,"save, see history or edit");
        if(!"COMPLETED".equals(g.status)){progress(into,g.currentMinor,g.targetMinor,g.name+" saved");paceNote(into,g);}
        return r;
    }
    /** Only when the planned monthly saving would miss the target date: the date it leads to instead, clearly a forecast. */
    private void paceNote(LinearLayout into,SavingsGoal g){
        long remaining=Math.max(0,g.targetMinor-g.currentMinor);
        if(remaining==0||g.monthlyContributionMinor<=0||"PAUSED".equals(g.status))return;
        LocalDate reached=LocalDate.now().plusMonths(Math.min(ceil(remaining,g.monthlyContributionMinor),12000));
        if(!reached.isAfter(safeDate(g.targetDate)))return;
        text(into,"At "+money(g.monthlyContributionMinor,g.currency)+" a month you'd reach it in "+reached.format(java.time.format.DateTimeFormatter.ofPattern("MMM yyyy",Locale.getDefault())),12,false,ORANGE);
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
        if(g.description!=null&&!g.description.isEmpty()){TextView about=text(box,g.description,14,false,muted());about.setMaxLines(2);about.setEllipsize(android.text.TextUtils.TruncateAt.END);}
        long remaining=Math.max(0,g.targetMinor-g.currentMinor);
        LinearLayout sums=new LinearLayout(activity);sums.setGravity(android.view.Gravity.BOTTOM);box.addView(sums);
        text(sums,money(g.currentMinor,g.currency),20,true,0);
        TextView of=text(sums,"of "+com.example.financebuddy.ui.common.Money.bare(g.targetMinor,g.currency),14,false,muted());of.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));of.setPadding(dp(6),0,0,dp(7));
        TextView share=text(sums,percent(g.currentMinor,g.targetMinor)+"%",14,true,GREEN);share.setPadding(0,0,0,dp(7));
        progress(box,g.currentMinor,g.targetMinor,g.name+" saved");
        text(box,remaining>0?money(remaining,g.currency)+" to go · by "+com.example.financebuddy.ui.common.Dates.day(g.targetDate):"Target reached",14,false,muted());
        paceNote(box,g);
        if(remaining>0&&g.monthlyContributionMinor<=0){
            long months=Math.max(1,java.time.temporal.ChronoUnit.MONTHS.between(LocalDate.now().withDayOfMonth(1),safeDate(g.targetDate).withDayOfMonth(1)));
            text(box,"About "+money(ceil(remaining,months),g.currency)+" a month gets you there",13,false,muted());
        }
        extraButton(g,box);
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
        List<String> labels=new ArrayList<>(Arrays.asList("Save for it","Goal details & history","Edit goal"));
        List<Runnable> actions=new ArrayList<>(Arrays.asList(()->contributionForm(g),()->goalDetails(g),()->goalForm(g)));
        if(g.currentMinor>0){labels.add(1,"Withdraw");actions.add(1,()->moneyForm(g,false));}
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
    public void goalForm(SavingsGoal old){goalForm(old,null);}
    /** @param wish the wish list item a new goal is for ("Start saving"), or null; its name and cost start the form. */
    void goalForm(SavingsGoal old,WishlistItem wish){
        Form f=new Form();
        EditText name=f.field("Goal name",old!=null?old.name:wish!=null?wish.name:"",false),code=f.extraField("Currency code",old!=null?old.currency:wish!=null?wish.currency:app.currency,false),
                target=f.field("Target amount",old==null?wish==null||wish.estimatedMinor==0?"":amount(wish.estimatedMinor,wish.currency):amount(old.targetMinor,old.currency),true),
                date=f.dateField("Target date",old==null?LocalDate.now().plusMonths(6).toString():old.targetDate),
                monthly=f.field("Planned monthly saving (optional)",old==null?"0":amount(old.monthlyContributionMinor,old.currency),true),
                description=f.extraField("Description (optional)",old!=null?old.description:wish!=null?wish.description:"",false),
                notes=f.extraField("Notes (optional)",old==null?"":old.notes,false);
        List<Account> wallets=walletChoices(old==null?null:old.fundAccountId);
        Spinner fund=f.extraChoice("Usually saved in",walletLabels(wallets,"Ask each time"),walletLabel(old==null?null:old.fundAccountId,wallets,"Ask each time"));
        f.note("When you save, the money moves into your savings wallet and is kept there for this goal.");
        f.show(old==null?"New goal":"Edit goal",()->{
            String c=currency(code),n=required(name),day=date(date).toString();long t=minor(target,c,false),m=minor(monthly,c,true);
            if(old!=null&&!c.equals(old.currency))throw new IllegalArgumentException("Create a new goal to change currency");
            SavingsGoal g=old==null?new SavingsGoal():detached(old);
            g.name=n;g.currency=c;g.targetMinor=t;g.targetDate=day;g.monthlyContributionMinor=m;g.description=value(description);g.notes=value(notes);g.fundAccountId=chosenWallet(fund,wallets);
            g.updatedAt=System.currentTimeMillis();
            write(()->{if(wish!=null)app.model.repository.startSavingFor(wish.id,g);else if(old==null)app.model.repository.createGoal(g);else app.model.repository.updateGoalDetails(g);});
        });
    }
    void contributionForm(SavingsGoal g){moneyForm(g,true);}
    void withdrawForm(SavingsGoal g){moneyForm(g,false);}
    /**
     * Saving moves money from one wallet into a savings wallet and keeps it there for the goal; withdrawing is the way back.
     * The same wallet twice only reserves or frees it. What will happen is spelled out while typing.
     */
    private void moneyForm(SavingsGoal g,boolean saving){
        Form f=new Form();
        List<Account> all=new ArrayList<>(),from=new ArrayList<>();Map<Long,Long> held=heldFor(g);
        for(Account a:app.data.accounts)if(a.currency.equals(g.currency)&&"ACTIVE".equals(a.status)){all.add(a);if(saving||held.getOrDefault(a.id,0L)>0)from.add(a);}
        if(all.isEmpty()){app.ui.info("Add a wallet first","Add the wallets your money is in, such as your bank and your SACCO, under Money › + Wallet.");return;}
        if(from.isEmpty()){app.ui.info("Nothing to withdraw","No active wallet holds money for "+g.name+".");return;}
        long best=from.get(0).id,most=-1;
        for(Account a:from){long m=!saving?held.get(a.id):a.liquid&&!isSavings(a)?freeIn(a.id):0;if(m>most){most=m;best=a.id;}}
        long other=saving?savingsWallet(g,best):best;
        if(!saving)for(Account a:all)if(a.id!=best&&a.liquid&&!isSavings(a)){other=a.id;break;}
        List<String> fromNames=new ArrayList<>(),toNames=new ArrayList<>();int fromAt=0,toAt=0;
        for(int i=0;i<from.size();i++){Account a=from.get(i);if(a.id==best)fromAt=i;
            fromNames.add(a.name+" · "+com.example.financebuddy.ui.common.Money.bare(saving?freeIn(a.id):held.get(a.id),g.currency)+(saving?" free":" saved"));}
        for(int i=0;i<all.size();i++){Account a=all.get(i);if(a.id==other)toAt=i;toNames.add(a.name+(saving&&held.getOrDefault(a.id,0L)>0?" · "+com.example.financebuddy.ui.common.Money.bare(held.get(a.id),g.currency)+" saved":""));}
        EditText amount=f.amountField("Amount ("+g.currency+")","");
        Spinner source=f.choice("From",fromNames,fromNames.get(fromAt)),target=f.choice(saving?"Save into":"Move to",toNames,toNames.get(toAt));
        source.setSelection(fromAt);target.setSelection(toAt);
        EditText fee=f.field("Fee (empty if none)","",true);
        TextView plan=f.note("");plan.setTextSize(14);plan.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        Runnable preview=()->{Account a=from.get(Math.max(0,source.getSelectedItemPosition())),b=all.get(Math.max(0,target.getSelectedItemPosition()));
            f.setVisible(fee,a.id!=b.id);String words="";
            try{words=moneyWords(g,saving,minor(amount,g.currency,false),a.id==b.id||value(fee).isEmpty()?0:minor(fee,g.currency,true),a,b);}
            catch(IllegalStateException tooMuch){words=tooMuch.getMessage();}catch(RuntimeException stillTyping){}
            plan.setText(words);plan.setVisibility(words.isEmpty()?View.GONE:View.VISIBLE);};
        android.text.TextWatcher typing=new android.text.TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            @Override public void onTextChanged(CharSequence s,int a,int b,int c){}
            @Override public void afterTextChanged(android.text.Editable e){preview.run();}};
        amount.addTextChangedListener(typing);fee.addTextChangedListener(typing);
        for(Spinner choice:new Spinner[]{source,target})choice.setOnItemSelectedListener(new SimpleSelected(){@Override public void selected(int position){preview.run();}});
        EditText date=f.dateField("Date",LocalDate.now().toString()),notes=f.extraField("Notes","",false);
        f.note("The app only keeps the record. Make the real transfer with your bank or SACCO.");
        preview.run();
        String ref=java.util.UUID.randomUUID().toString();   // one per form: a retried Save cannot record twice
        f.show((saving?"Save for ":"Withdraw from ")+g.name,()->{
            Account a=from.get(source.getSelectedItemPosition()),b=all.get(target.getSelectedItemPosition());
            long m=minor(amount,g.currency,false),charge=a.id==b.id||value(fee).isEmpty()?0:minor(fee,g.currency,true);
            try{moneyWords(g,saving,m,charge,a,b);}catch(IllegalStateException tooMuch){throw new IllegalArgumentException(tooMuch.getMessage());}
            String day=actualDate(date).toString(),note=value(notes);
            write(()->{if(saving)askReached(app.model.repository.saveForGoal(g.id,m,charge,day,note,ref,a.id,b.id));
                else app.model.repository.withdrawFromGoal(g.id,m,charge,day,note,ref,a.id,b.id);});
        });
    }
    /** What Save will do, in words. IllegalStateException: why it cannot. */
    private String moneyWords(SavingsGoal g,boolean saving,long amount,long fee,Account from,Account to){
        com.example.financebuddy.domain.GoalWaterfall.Split split=saving?splitOf(g,amount):null;
        long taken=saving?split.total():amount,here=saving?0:heldFor(g).getOrDefault(from.id,0L);
        if(saving&&taken==0)throw new IllegalStateException(com.example.financebuddy.data.FinanceRepository.ALL_GOALS_FULL);
        if(!saving&&amount>here)throw new IllegalStateException("Only "+money(here,g.currency)+" of this goal is in "+from.name+".");
        boolean moves=from.id!=to.id;
        long available=saving?freeIn(from.id):Math.max(0,balances().getOrDefault(from.id,0L)-Math.max(0,com.example.financebuddy.data.WalletMath.reserved(app.data.reservations).getOrDefault(from.id,0L)-amount));
        if((saving||moves)&&add(taken,fee)>available)throw new IllegalStateException("Only "+money(available,g.currency)+" is free in "+from.name+(fee>0?", fee included.":"."));
        String moved=com.example.financebuddy.ui.common.Money.bare(taken,g.currency)+" moves from "+from.name+" to "+to.name;
        if(!saving)return moves?moved+" and is free to use.":com.example.financebuddy.ui.common.Money.bare(amount,g.currency)+" stays in "+from.name+" and is free to use.";
        if(split.spills())return (moves?moved+". ":"")+splitWords(g,split);
        return moves?moved+" and is kept there for "+g.name+".":com.example.financebuddy.ui.common.Money.bare(taken,g.currency)+" stays in "+from.name+", kept for "+g.name+".";
    }
    private Map<Long,Long> balances(){return com.example.financebuddy.data.WalletMath.balances(app.data.accounts,app.data.income,app.data.transactions,app.data.payments,app.data.transfers);}
    private long freeIn(long wallet){return com.example.financebuddy.data.WalletMath.free(balances().getOrDefault(wallet,0L),com.example.financebuddy.data.WalletMath.reserved(app.data.reservations).getOrDefault(wallet,0L));}
    /** This goal's money per wallet. */
    private Map<Long,Long> heldFor(SavingsGoal g){Map<Long,Long> held=new HashMap<>();
        for(Reservation r:app.data.reservations)if(r.goalId!=null&&r.goalId==g.id&&Reservation.ACTIVE.equals(r.status))held.merge(r.accountId,r.amountMinor,Math::addExact);
        return held;}
    private static boolean isSavings(Account a){return Account.SACCO.equals(a.type)||!a.liquid;}
    /** Where a goal's money goes unless the user says otherwise: the wallet it remembers, the one already holding most of it, a savings wallet, else {@code from}. */
    long savingsWallet(SavingsGoal g,long from){
        Map<Long,Long> held=heldFor(g);Long holding=null,savings=null;
        for(Account a:app.data.accounts){if(!a.currency.equals(g.currency)||!"ACTIVE".equals(a.status))continue;
            if(g.fundAccountId!=null&&g.fundAccountId==a.id)return a.id;
            if(held.getOrDefault(a.id,0L)>(holding==null?0L:held.get(holding)))holding=a.id;
            if(savings==null&&isSavings(a))savings=a.id;}
        return holding!=null?holding:savings!=null?savings:from;
    }
    /** Offers "completed" for each goal this money filled. Call off the main thread. */
    private void askReached(com.example.financebuddy.domain.GoalWaterfall.Split split){
        for(com.example.financebuddy.domain.GoalWaterfall.Part p:split.parts){SavingsGoal now=app.model.repository.dao.getGoal(p.goalId);
            if(now!=null&&now.currentMinor>=now.targetMinor&&!"COMPLETED".equals(now.status))activity.runOnUiThread(()->askCompleted(now));}
    }
    /** Where an amount would go: this goal up to its target, then the next open goals. */
    private com.example.financebuddy.domain.GoalWaterfall.Split splitOf(SavingsGoal g,long amount){
        return com.example.financebuddy.domain.GoalWaterfall.split(java.util.Collections.singletonList(new com.example.financebuddy.domain.GoalWaterfall.Request(g.id,0,amount)),
                com.example.financebuddy.data.FinanceRepository.waterfallGoals(app.data.goals));
    }
    /** "100,000 fills Buy Land. 900,000 goes to Buy a Laptop."; empty when it all fits. */
    private String splitWords(SavingsGoal g,com.example.financebuddy.domain.GoalWaterfall.Split split){
        if(!split.spills())return "";
        List<String> words=new ArrayList<>();boolean own=false;
        for(com.example.financebuddy.domain.GoalWaterfall.Part p:split.parts){own|=p.extraFrom==null;
            words.add(com.example.financebuddy.ui.common.Money.bare(p.amount,g.currency)+(p.extraFrom==null?" fills ":" goes to ")+goalName(p.goalId)+".");}
        if(!own)words.add(0,g.name+" is already full.");
        if(split.left>0)words.add(com.example.financebuddy.ui.common.Money.bare(split.left,g.currency)+" stays free: no other goal needs it.");
        return String.join(" ",words);
    }
    /** Only on a goal holding more than its target: one button that passes the extra on. */
    private void extraButton(SavingsGoal g,LinearLayout into){
        long extra=g.currentMinor-g.targetMinor;if(extra<=0)return;
        com.example.financebuddy.domain.GoalWaterfall.Split split=splitOf(g,extra);
        String amount=com.example.financebuddy.ui.common.Money.bare(extra,g.currency);
        String label=split.parts.isEmpty()?"Free up extra "+amount:"Move extra "+amount+" to "+(split.parts.size()==1?goalName(split.parts.get(0).goalId):"other goals");
        StringBuilder what=new StringBuilder();
        for(com.example.financebuddy.domain.GoalWaterfall.Part p:split.parts)what.append(money(p.amount,g.currency)).append(" goes to ").append(goalName(p.goalId)).append(".\n");
        if(split.left>0)what.append(money(split.left,g.currency)).append(" becomes free to use.\n");
        what.append(g.name).append(" keeps its full ").append(money(g.targetMinor,g.currency)).append(". The money stays in the same wallet.");
        app.ui.outlinedButton(into,label,()->app.ui.confirm(label+"?",what.toString(),split.parts.isEmpty()?"Free up":"Move",
                ()->write(()->askReached(app.model.repository.moveExtra(g.id,LocalDate.now().toString())))));
    }
    void goalDetails(SavingsGoal g){
        StringBuilder m=new StringBuilder();
        if(g.description!=null&&!g.description.isEmpty())m.append(g.description).append("\n\n");
        m.append(statusLabel(g.status).isEmpty()?"Active":statusLabel(g.status)).append(" · target ").append(money(g.targetMinor,g.currency)).append(" by ").append(com.example.financebuddy.ui.common.Dates.day(g.targetDate)).append("\n");
        m.append("Saved ").append(money(g.currentMinor,g.currency));
        Map<Long,Long> where=new LinkedHashMap<>();
        for(Reservation r:app.data.reservations)if(r.goalId!=null&&r.goalId==g.id&&Reservation.ACTIVE.equals(r.status))where.put(r.accountId,add(where.getOrDefault(r.accountId,0L),r.amountMinor));
        for(Map.Entry<Long,Long> w:where.entrySet())if(w.getValue()!=0)for(Account a:app.data.accounts)if(a.id==w.getKey())m.append("\n  in ").append(a.name).append(": ").append(money(w.getValue(),g.currency));
        if(g.fundAccountId!=null)for(Account a:app.data.accounts)if(a.id==g.fundAccountId)m.append("\nUsually saved in ").append(a.name);
        if(g.notes!=null&&!g.notes.isEmpty())m.append("\n\nNotes: ").append(g.notes);
        m.append("\n\nHistory");
        boolean any=false;for(SavingsContribution c:app.data.contributions)if(c.goalId==g.id){any=true;m.append("\n").append(com.example.financebuddy.ui.common.Dates.day(c.date)).append("  ").append(money(c.amountMinor,c.currency));}
        if(!any)m.append("\nNothing saved yet");
        new MaterialAlertDialogBuilder(activity).setTitle(g.name).setMessage(m.toString()).setPositiveButton("Edit goal",(d,w)->goalForm(g)).setNegativeButton("Close",null).show();
    }

}
