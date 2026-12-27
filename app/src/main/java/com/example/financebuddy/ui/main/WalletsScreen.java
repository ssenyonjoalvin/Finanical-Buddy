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

/** The Wallets screen (from More): wallets, transfers and mobile-money fee bands. */
public final class WalletsScreen extends AppScreen {
    public WalletsScreen(Shell app) { super(app); }

    /** UI refresh: per currency a hero of what's available, wallet rows, then transfers as rows. */
    public void wallets(){
        app.goalsScreen.titleRow("Wallets","+ Wallet","Add a wallet",()->walletForm(null));
        LinearLayout actions=new LinearLayout(activity);app.content.addView(actions);
        com.google.android.material.button.MaterialButton move=app.ui.outlinedButton(actions,"Move money",this::transferForm);move.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        com.google.android.material.button.MaterialButton fees=app.ui.outlinedButton(actions,"Fees · "+app.data.feeBands.size(),this::feeBands);
        LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(0,-2,1);fp.setMargins(dp(8),0,0,0);fees.setLayoutParams(fp);fees.setContentDescription("Mobile money fees, "+app.data.feeBands.size()+" bands");
        Map<Long,Long> balances=com.example.financebuddy.data.WalletMath.balances(app.data.accounts,app.data.income,app.data.transactions,app.data.payments,app.data.transfers);
        Map<Long,Long> reserved=com.example.financebuddy.data.WalletMath.reserved(app.data.reservations);
        if(app.data.accounts.isEmpty())text(app.content,"Wallets appear when you record money (Cash, Mobile Money or Bank). Add one to set an opening balance.",14,false,muted());
        List<String> currencies=new ArrayList<>();for(Account a:app.data.accounts)if(!currencies.contains(a.currency))currencies.add(a.currency);
        int order=0;
        for(String cur:currencies){
            long total=0;for(Account x:app.data.accounts)if(x.currency.equals(cur)&&x.liquid&&"ACTIVE".equals(x.status))total=add(total,com.example.financebuddy.data.WalletMath.free(balances.get(x.id),reserved.getOrDefault(x.id,0L)));
            LinearLayout hero=app.homeWidgets.gradientCard(app.content);
            text(hero,"Free to use · "+cur,13,false,app.homeWidgets.onCardMuted());
            TextView big=text(hero,"",28,true,app.homeWidgets.onCard());final String c=cur;app.kit.countUp(big,total,v->money(v,c));
            LinearLayout list=card();
            for(Account a:app.data.accounts){if(!a.currency.equals(cur))continue;
                boolean archived="ARCHIVED".equals(a.status);long balance=balances.get(a.id);
                String sub=walletType(a.type)+(a.provider.isEmpty()?"":" · "+a.provider)+(a.liquid?"":" · not counted")+(archived?" · archived":"")+(reserved.getOrDefault(a.id,0L)>0?" · "+money(reserved.get(a.id),a.currency)+" reserved":"")+(balance<0?" · below zero, check entries":"");
                LinearLayout r=app.kit.row(list,new com.example.financebuddy.ui.common.Kit.Icon(Account.BANK.equals(a.type)?com.example.financebuddy.R.drawable.ic_k_bills:Account.CASH.equals(a.type)?com.example.financebuddy.R.drawable.ic_k_wallet:com.example.financebuddy.R.drawable.ic_k_phone,GREEN),
                        a.name,sub,money(balance,a.currency),archived?muted():balance<0?RED:0,()->walletMenu(a));
                com.example.financebuddy.ui.common.A11y.onTap(r,"open wallet options");app.kit.rise(r,order++);
            }
        }
        section("Transfers");
        LinearLayout box=card();
        if(app.data.transfers.isEmpty())text(box,"Moving money between wallets is neither income nor spending. Only its fee is an expense.",14,false,muted());
        int shown=0;
        for(Transfer t:app.data.transfers){if(shown++==20)break;boolean isVoid="VOID".equals(t.status);
            String sub=com.example.financebuddy.ui.common.Dates.day(t.date)+(t.feeMinor>0?" · fee "+money(t.feeMinor,t.currency):"")+(t.notes.isEmpty()?"":" · "+t.notes)+(isVoid?" · void: "+t.voidReason:"");
            LinearLayout r=app.kit.row(box,new com.example.financebuddy.ui.common.Kit.Icon(com.example.financebuddy.R.drawable.ic_k_transfer,GREEN),walletName(t.fromAccountId)+" → "+walletName(t.toAccountId),sub,money(t.amountMinor,t.currency),isVoid?muted():0,
                    isVoid?null:()->app.activityScreen.voidForm(t.clientReference.startsWith("saving:")?"transfer, its fee and the saving":"transfer and its fee",reason->app.model.repository.voidTransfer(t.id,reason)));
            if(!isVoid)com.example.financebuddy.ui.common.A11y.onTap(r,"void this transfer");
        }
    }
    void walletMenu(Account a){boolean archived="ARCHIVED".equals(a.status);new MaterialAlertDialogBuilder(activity).setTitle(a.name).setItems(new String[]{"Edit wallet",archived?"Restore wallet":"Archive or delete wallet"},(d,w)->{if(w==0)walletForm(a);else if(archived)write(()->app.model.repository.restoreAccount(a.id));else confirm("Archive "+a.name+"?","A wallet with records is archived: its history stays and it takes no new entries. A wallet that was never used is deleted.",()->write(()->app.model.repository.archiveOrDeleteAccount(a.id)));}).show();}
    void walletForm(Account old){Form f=new Form();
        EditText name=f.field("Name, e.g. MTN MoMo",old==null?"":old.name,false),code=f.extraField("Currency code",old==null?app.currency:old.currency,false);if(old!=null)code.setEnabled(false);
        Spinner type=f.choice("Type",WALLET_TYPE_LABELS,walletType(old==null?Account.CASH:old.type));
        EditText provider=f.suggestField("Provider, e.g. MTN or Airtel",old==null?"":old.provider,com.example.financebuddy.data.WalletMath.providers(app.data.accounts,app.data.feeBands));
        Runnable showProvider=()->f.setVisible(provider,!Account.CASH.equals(WALLET_TYPES[type.getSelectedItemPosition()]));   // cash has no provider
        showProvider.run();type.setOnItemSelectedListener(new SimpleSelected(){public void selected(int p){showProvider.run();}});
        EditText opening=f.field("Money already in it",old==null?"0":amount(old.openingBalanceMinor,old.currency),true),date=f.extraDate("Opening date",old==null?LocalDate.now().toString():old.openingDate);
        CheckBox liquid=f.extraCheck("Counts as available cash",old==null||old.liquid);
        f.note("Money already in it isn't counted as income.");
        f.show(old==null?"Add wallet":"Edit wallet",()->{Account a=old==null?new Account():detached(old);String c=currency(code);a.name=required(name);a.currency=c;a.type=WALLET_TYPES[type.getSelectedItemPosition()];a.provider=Account.CASH.equals(a.type)?"":value(provider);a.openingBalanceMinor=minor(opening,c,true);a.openingDate=com.example.financebuddy.ui.common.Dates.parse(value(date)).toString();a.liquid=liquid.isChecked();write(()->app.model.repository.saveAccount(a));});}
    void transferForm(){
        List<Account> active=walletChoices(null);
        if(active.size()<2){new MaterialAlertDialogBuilder(activity).setTitle("Move money").setMessage("Add at least two wallets in the same currency first.").setPositiveButton("OK",null).show();return;}
        List<String> labels=walletLabels(active,null);Form f=new Form();
        Spinner from=f.choice("From",labels,labels.get(0)),to=f.choice("To",labels,labels.get(1));
        EditText value=f.amountField("Amount",""),fee=f.field("Fee (empty or 0 if none)","",true),date=f.dateField("Date",LocalDate.now().toString()),notes=f.extraField("Notes","",false);
        TextView hint=text(f.body,"",12,false,muted());String[] filled={""};
        Runnable suggest=()->{try{Account a=active.get(from.getSelectedItemPosition()),b=active.get(to.getSelectedItemPosition());
            if(!Account.MOBILE_MONEY.equals(a.type)){hint.setText("");return;}
            String operation=Account.CASH.equals(b.type)?MobileMoneyFeeBand.WITHDRAW:MobileMoneyFeeBand.SEND,who=a.provider.isEmpty()?a.name:a.provider;
            Optional<Long> found=com.example.financebuddy.data.WalletMath.suggestFee(app.data.feeBands,who,operation,a.currency,minor(value,a.currency,false),com.example.financebuddy.ui.common.Dates.parse(value(date)));
            if(found.isPresent()){String shown=amount(found.get(),a.currency);if(value(fee).isEmpty()||value(fee).equals(filled[0])){fee.setText(shown);filled[0]=shown;}hint.setText("Fee filled from your "+who+" "+operation.toLowerCase(Locale.ROOT)+" band. Change it if your receipt differs.");}
            else hint.setText("No "+who+" "+operation.toLowerCase(Locale.ROOT)+" band covers this amount. Enter the fee from your receipt, or add bands under Mobile money fees.");
        }catch(RuntimeException e){hint.setText("");}};
        value.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence x,int a,int b,int c){}public void onTextChanged(CharSequence x,int a,int b,int c){suggest.run();}public void afterTextChanged(Editable e){}});
        from.setOnItemSelectedListener(new SimpleSelected(){public void selected(int p){suggest.run();}});to.setOnItemSelectedListener(new SimpleSelected(){public void selected(int p){suggest.run();}});
        String reference=UUID.randomUUID().toString();   // one per form: a retried Save cannot record twice
        f.note("A transfer is neither income nor spending. The fee is recorded as an expense from the sending wallet.");
        f.show("Move money",()->{Account a=active.get(from.getSelectedItemPosition()),b=active.get(to.getSelectedItemPosition());long amount=minor(value,a.currency,false),charge=value(fee).isEmpty()?0:minor(fee,a.currency,true);String day=actualDate(date).toString(),memo=value(notes);write(()->app.model.repository.recordTransfer(a.id,b.id,amount,charge,day,memo,reference));});
    }
    static final List<String> FEE_OPERATIONS=Arrays.asList(MobileMoneyFeeBand.SEND,MobileMoneyFeeBand.WITHDRAW,MobileMoneyFeeBand.PAY);
    void feeBands(){
        StringBuilder list=new StringBuilder("Enter the fees from your provider's current tariff. The app ships none, because tariffs change and differ by provider.\n\n");
        if(app.data.feeBands.isEmpty())list.append("No bands yet.");
        for(MobileMoneyFeeBand b:app.data.feeBands)list.append(b.provider).append(" · ").append(b.operation.toLowerCase(Locale.ROOT)).append(" · ").append(money(b.minAmountMinor,b.currency)).append("–").append(money(b.maxAmountMinor,b.currency)).append(": fee ").append(money(b.feeMinor,b.currency)).append(" (from ").append(com.example.financebuddy.ui.common.Dates.day(b.effectiveFrom)).append(")\n");
        MaterialAlertDialogBuilder dialog=new MaterialAlertDialogBuilder(activity).setTitle("Mobile money fees").setMessage(list.toString()).setPositiveButton("Add band",(d,w)->feeBandForm()).setNegativeButton("Close",null);
        if(!app.data.feeBands.isEmpty())dialog.setNeutralButton("Remove a band",(d,w)->{String[] items=new String[app.data.feeBands.size()];for(int n=0;n<items.length;n++){MobileMoneyFeeBand b=app.data.feeBands.get(n);items[n]=b.provider+" "+b.operation.toLowerCase(Locale.ROOT)+" "+money(b.minAmountMinor,b.currency)+"–"+money(b.maxAmountMinor,b.currency);}
            new MaterialAlertDialogBuilder(activity).setTitle("Remove which band?").setItems(items,(x,n)->{MobileMoneyFeeBand b=app.data.feeBands.get(n);write(()->app.model.repository.deleteFeeBand(b));}).show();});
        dialog.show();
    }
    void feeBandForm(){Form f=new Form();
        EditText provider=f.suggestField("Provider, e.g. MTN","",com.example.financebuddy.data.WalletMath.providers(app.data.accounts,app.data.feeBands));Spinner operation=f.choice("Operation",FEE_OPERATIONS,MobileMoneyFeeBand.SEND);
        EditText code=f.extraField("Currency code",app.currency,false),min=f.field("From amount","",true),max=f.field("To amount","",true),fee=f.field("Fee","",true),from=f.dateField("Effective from",LocalDate.now().withDayOfMonth(1).toString());
        f.show("Add fee band",()->{MobileMoneyFeeBand b=new MobileMoneyFeeBand();String c=currency(code);b.provider=required(provider);b.operation=operation.getSelectedItem().toString();b.currency=c;b.minAmountMinor=minor(min,c,true);b.maxAmountMinor=minor(max,c,false);b.feeMinor=minor(fee,c,true);b.effectiveFrom=com.example.financebuddy.ui.common.Dates.parse(value(from)).toString();write(()->app.model.repository.saveFeeBand(b));});}
}
