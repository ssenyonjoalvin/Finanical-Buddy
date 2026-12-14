package com.example.financebuddy.platform;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.work.*;
import com.example.financebuddy.MainActivity;
import com.example.financebuddy.data.FinanceRepository;
import com.example.financebuddy.data.entity.*;
import java.time.LocalDate;
import java.util.concurrent.TimeUnit;

/** Local daily check; it never generates transactions or sends financial data away. */
public final class ReminderWorker extends Worker {
    public ReminderWorker(@NonNull Context context, @NonNull WorkerParameters parameters) { super(context, parameters); }
    public static boolean isEnabled(Context context) { return context.getSharedPreferences("preferences",0).getBoolean("reminders",false); }
    public static void setEnabled(Context context, boolean enabled) {
        context.getSharedPreferences("preferences",0).edit().putBoolean("reminders",enabled).apply();
        WorkManager manager = WorkManager.getInstance(context);
        if (enabled) manager.enqueueUniquePeriodicWork("financial-review", ExistingPeriodicWorkPolicy.UPDATE,
                new PeriodicWorkRequest.Builder(ReminderWorker.class,1,TimeUnit.DAYS).build());
        else manager.cancelUniqueWork("financial-review");
    }
    @NonNull @Override public Result doWork() {
        Context context = getApplicationContext();
        if (!isEnabled(context)) return Result.success();
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return Result.success();
        try {
            FinanceRepository repository = FinanceRepository.getInstance(context);
            String through = LocalDate.now().plusDays(7).toString();
            int count = 0;
            for (Debt debt : repository.dao.getDebts()) if (!"COMPLETED".equals(debt.status) && debt.outstandingMinor > 0 && !debt.deadline.isEmpty() && debt.deadline.compareTo(through) <= 0) count++;
            for (SavingsGoal goal : repository.dao.getGoals()) if (goal.currentMinor < goal.targetMinor && !goal.targetDate.isEmpty() && goal.targetDate.compareTo(through) <= 0) count++;
            NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(new NotificationChannel("reviews","Financial reminders",NotificationManager.IMPORTANCE_DEFAULT));
            PendingIntent open = PendingIntent.getActivity(context,0,new Intent(context, MainActivity.class),PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            manager.notify(901,new NotificationCompat.Builder(context,"reviews").setSmallIcon(android.R.drawable.ic_menu_my_calendar)
                    .setContentTitle("Your financial check-in").setContentText(count > 0 ? count + " debt or savings deadlines are due within a week. Open to review." : "Review your spending and savings progress.")
                    .setContentIntent(open).setAutoCancel(true).build());
            return Result.success();
        } catch (RuntimeException error) { return Result.retry(); }
    }
}
