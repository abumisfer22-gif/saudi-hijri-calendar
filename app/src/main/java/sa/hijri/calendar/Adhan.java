package sa.hijri.calendar;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import java.util.Calendar;

/** Schedules one alarm at a time: the next adhan (or pre-adhan reminder) the user switched on. */
final class Adhan {
    static final String CH_ADHAN = "adhan", CH_PRE = "adhan_pre";
    static final int[] PRAYERS = {0, 2, 3, 4, 5};      // indexes into PrayerTimes.NAMES (sunrise skipped)
    static final int DEFAULT_MASK = 1 | 4 | 8 | 16 | 32;

    private Adhan() {}

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PrayerInfo.PREFS, Context.MODE_PRIVATE); }
    static boolean on(Context c) { return prefs(c).getBoolean("adhan_on", false); }
    static int mask(Context c) { return prefs(c).getInt("adhan_mask", DEFAULT_MASK); }
    static int pre(Context c) { return prefs(c).getInt("adhan_pre", 0); }

    static void save(Context c, boolean on, int mask, int pre) {
        prefs(c).edit().putBoolean("adhan_on", on).putInt("adhan_mask", mask).putInt("adhan_pre", Math.max(0, Math.min(60, pre))).apply();
        schedule(c);
    }

    private static PendingIntent pi(Context c, Intent extras) {
        Intent i = new Intent(c, AdhanReceiver.class).setAction(AdhanReceiver.ACTION_FIRE);
        if (extras != null) i.putExtras(extras);
        return PendingIntent.getBroadcast(c, 7, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void schedule(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        am.cancel(pi(c, null));
        if (!on(c)) return;
        int mask = mask(c), pre = pre(c);
        if (mask == 0) return;

        SharedPreferences p = prefs(c);
        double lat = Double.longBitsToDouble(p.getLong("lat", Double.doubleToLongBits(24.7136)));
        double lng = Double.longBitsToDouble(p.getLong("lng", Double.doubleToLongBits(46.6753)));
        long now = System.currentTimeMillis() + 1000;

        long best = Long.MAX_VALUE; int bestIdx = -1; boolean bestPre = false; long bestPrayer = 0; boolean bestFri = false;
        for (int day = 0; day < 2; day++) {
            Calendar d = Calendar.getInstance();
            d.set(Calendar.HOUR_OF_DAY, 12);
            d.add(Calendar.DAY_OF_MONTH, day);
            boolean fri = d.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY;
            long[] t = PrayerInfo.timesFor(d, lat, lng);
            for (int k : PRAYERS) {
                if ((mask & (1 << k)) == 0) continue;
                if (t[k] > now && t[k] < best) { best = t[k]; bestIdx = k; bestPre = false; bestPrayer = t[k]; bestFri = fri; }
                long tp = t[k] - pre * 60000L;
                if (pre > 0 && tp > now && tp < best) { best = tp; bestIdx = k; bestPre = true; bestPrayer = t[k]; bestFri = fri; }
            }
        }
        if (bestIdx < 0) return;

        Intent x = new Intent();
        x.putExtra("idx", bestIdx);
        x.putExtra("pre", bestPre);
        x.putExtra("prayer", bestPrayer);
        x.putExtra("at", best);
        x.putExtra("fri", bestFri);
        PendingIntent op = pi(c, x);
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, best, op);
        } else {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, best, op);
        }
    }

    static void channels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel a = new NotificationChannel(CH_ADHAN, "الأذان", NotificationManager.IMPORTANCE_HIGH);
        a.setDescription("تنبيه عند دخول وقت الصلاة");
        a.enableVibration(true);
        NotificationChannel b = new NotificationChannel(CH_PRE, "قبل الصلاة", NotificationManager.IMPORTANCE_DEFAULT);
        b.setDescription("تذكير قبل دخول وقت الصلاة");
        nm.createNotificationChannel(a);
        nm.createNotificationChannel(b);
    }

    static boolean canNotify(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        return nm.areNotificationsEnabled();
    }

    static void notify(Context c, Intent in) {
        int idx = in.getIntExtra("idx", 0);
        boolean isPre = in.getBooleanExtra("pre", false), fri = in.getBooleanExtra("fri", false);
        long prayer = in.getLongExtra("prayer", 0), at = in.getLongExtra("at", 0);
        if (at > 0 && System.currentTimeMillis() - at > 15 * 60_000L) return;  // too late (phone was off)

        channels(c);
        String name = (idx == 2 && fri) ? "الجمعة" : PrayerTimes.NAMES[idx];
        String city = prefs(c).getString("name", "الرياض");
        String title, text;
        if (isPre) {
            long mins = Math.max(1, Math.round((prayer - System.currentTimeMillis()) / 60000.0));
            title = "بقي " + mins + " دقيقة على صلاة " + name;
            text = "الأذان " + PrayerInfo.fmt(prayer) + " · " + city;
        } else {
            title = "حان الآن وقت صلاة " + name;
            text = PrayerInfo.fmt(prayer) + " · " + city;
        }
        PendingIntent open = PendingIntent.getActivity(c, 0,
                new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, isPre ? CH_PRE : CH_ADHAN)
                .setSmallIcon(R.drawable.ic_stat_adhan)
                .setColor(0xFF0A7A46)
                .setContentTitle(title)
                .setContentText(text)
                .setCategory(isPre ? Notification.CATEGORY_REMINDER : Notification.CATEGORY_ALARM)
                .setContentIntent(open)
                .setAutoCancel(true)
                .setWhen(prayer)
                .build();
        try { c.getSystemService(NotificationManager.class).notify(isPre ? 101 : 100, n); } catch (SecurityException ignored) {}
    }
}
