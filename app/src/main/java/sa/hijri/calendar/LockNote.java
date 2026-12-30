package sa.hijri.calendar;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;

/**
 * A silent, ongoing notification with the next prayer and a live countdown, shown on the lock screen.
 * Re-posted at every prayer time by an alarm. On Android 16 it also asks to be a promoted "live" notification.
 */
final class LockNote {
    static final String CH = "lock_next";
    static final int ID = 110;

    private LockNote() {}

    static boolean on(Context c) { return Adhan.prefs(c).getBoolean("lock_on", false); }

    static void set(Context c, boolean on) {
        Adhan.prefs(c).edit().putBoolean("lock_on", on).apply();
        update(c);
    }

    private static PendingIntent tick(Context c) {
        Intent i = new Intent(c, AdhanReceiver.class).setAction(AdhanReceiver.ACTION_LOCK);
        return PendingIntent.getBroadcast(c, 9, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void update(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        am.cancel(tick(c));
        if (!on(c)) { nm.cancel(ID); return; }

        PrayerInfo pi = PrayerInfo.now(c);
        long now = System.currentTimeMillis();
        String title = "الصلاة القادمة: " + pi.nextName, target = pi.nextName;
        long to = pi.nextMs;
        Calendar today = Calendar.getInstance();
        today.set(Calendar.HOUR_OF_DAY, 12);
        if (PrayerInfo.ramadan(today) && now >= pi.times[0] && now < pi.times[4]) {
            title = "الإفطار (المغرب)"; to = pi.times[4];
        } else if (pi.nextIdx <= 0) {
            Calendar fd = (Calendar) today.clone();
            if (pi.nextIdx < 0) fd.add(Calendar.DAY_OF_MONTH, 1);
            if (PrayerInfo.ramadan(fd)) title = "الإمساك (الفجر)";
        }

        if (nm.getNotificationChannel(CH) == null) {
            NotificationChannel ch = new NotificationChannel(CH, "الصلاة القادمة في شاشة القفل", NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("إشعار ثابت بلا صوت يعرض الصلاة القادمة والوقت المتبقي");
            ch.setSound(null, null);
            ch.enableVibration(false);
            ch.setShowBadge(false);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
        }
        PendingIntent open = PendingIntent.getActivity(c, 3,
                new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(c, CH)
                .setSmallIcon(R.drawable.ic_stat_adhan)
                .setColor(0xFF0A7A46)
                .setContentTitle(title + " · " + PrayerInfo.fmt(to))
                .setContentText("باقي على الوقت · " + pi.city)
                .setSubText(pi.weekday + " " + pi.hijriDay + " " + pi.hijriMonth)
                .setWhen(to)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setCategory(Notification.CATEGORY_STATUS)
                .setContentIntent(open);
        if (Build.VERSION.SDK_INT >= 36) {
            b.getExtras().putBoolean("android.requestPromotedOngoing", true);
            b.setShortCriticalText(PrayerInfo.fmt(to));
        }
        try { nm.notify(ID, b.build()); } catch (SecurityException ignored) {}

        long at = to + 2000;
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms())
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, tick(c));
        else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, tick(c));
    }
}
