package com.example.financebuddy.platform;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.work.*;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.entity.FinancialReminder;
import com.example.financebuddy.domain.RecurrenceEngine;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Best-effort Android background scheduling, also checked when the app opens. */
public final class ScheduledFinanceWorker extends Worker {
    public ScheduledFinanceWorker(@NonNull Context context,@NonNull WorkerParameters parameters){super(context,parameters);}
    public static void ensureScheduled(Context context){
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("scheduled-finances",ExistingPeriodicWorkPolicy.KEEP,
                new PeriodicWorkRequest.Builder(ScheduledFinanceWorker.class,12,TimeUnit.HOURS).build());
    }
    public static void runNow(Context context){
        WorkManager.getInstance(context).enqueueUniqueWork("scheduled-finances-now",ExistingWorkPolicy.KEEP,
                new OneTimeWorkRequest.Builder(ScheduledFinanceWorker.class).build());
    }
    /** Retries cover transient failures (e.g. the database busy during a restore); after that, stop. */
    static final int MAX_ATTEMPTS = 3;

    @NonNull @Override public Result doWork(){
        Context context=getApplicationContext();
        FinanceRepository repository=FinanceRepository.getInstance(context);
        try {
            List<String> attention=repository.runSerially(()->repository.processRecurring(LocalDate.now()));
            if(Build.VERSION.SDK_INT>=33&&context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return Result.success();
            NotificationManager manager=(NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
            if(Build.VERSION.SDK_INT>=26)manager.createNotificationChannel(new NotificationChannel("scheduled","Scheduled financial reminders",NotificationManager.IMPORTANCE_DEFAULT));
            PendingIntent open=PendingIntent.getActivity(context,0,new Intent(context,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            if(!attention.isEmpty())manager.notify("schedules",0,new NotificationCompat.Builder(context,"scheduled")
                    .setSmallIcon(android.R.drawable.ic_dialog_alert).setContentTitle("Recurring entries need your attention")
                    .setContentText(String.join(", ",attention)+": review in More → Schedules.")
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(String.join(", ",attention)
                            +" stopped recording automatically: either the linked budget ended, or older entries were missed and need your review before they are recorded. Open More → Schedules."))
                    .setContentIntent(open).setAutoCancel(true).build());
            LocalDate today=LocalDate.now();
            for(FinancialReminder reminder:repository.runSerially(repository.dao::getReminders)){
                try{
                    if(!reminder.enabled||!"ACTIVE".equals(reminder.status)||LocalDate.parse(reminder.dueDate).isAfter(today))continue;
                    manager.notify("reminder",(int)reminder.id,new NotificationCompat.Builder(context,"scheduled")
                        .setSmallIcon(android.R.drawable.ic_menu_my_calendar).setContentTitle("FinanceBuddy reminder")
                        .setContentText(reminder.title).setContentIntent(open).setAutoCancel(true).build());
                    if("ONCE".equals(reminder.frequency)){reminder.enabled=false;reminder.status="COMPLETED";}
                    else{LocalDate due=LocalDate.parse(reminder.dueDate);LocalDate anchor=RecurrenceEngine.anchorOrDefault(reminder.anchorDate,due);
                        reminder.anchorDate=anchor.toString();reminder.dueDate=RecurrenceEngine.nextAfter(anchor,reminder.frequency,today).toString();}
                    repository.runSerially(()->repository.saveReminder(reminder));
                }catch(RuntimeException badReminder){/* one invalid reminder must not block the others */}
            }
            return Result.success();
        }catch(RuntimeException error){return getRunAttemptCount()+1<MAX_ATTEMPTS?Result.retry():Result.failure();}
    }
}
