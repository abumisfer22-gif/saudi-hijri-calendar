package sa.hijri.calendar;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.icu.util.IslamicCalendar;
import android.widget.RemoteViews;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Home-screen widget: Hijri date plus the span between the previous and next prayer. */
public class PrayerWidget extends AppWidgetProvider {
    static final String PREFS = "widget";
    private static final String[] HM = {"محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
            "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة"};
    private static final String[] WD = {"الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"};
    private static final long REFRESH_MS = 10 * 60 * 1000L;

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        for (int id : ids) mgr.updateAppWidget(id, build(ctx));
        schedule(ctx);
    }

    @Override
    public void onDisabled(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(refreshIntent(ctx));
    }

    /** Redraw every placed widget now (called when the app saves a new location). */
    static void refreshAll(Context ctx) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(ctx, PrayerWidget.class));
        if (ids.length == 0) return;
        for (int id : ids) mgr.updateAppWidget(id, build(ctx));
        schedule(ctx);
    }

    private static PendingIntent refreshIntent(Context ctx) {
        Intent i = new Intent(ctx, PrayerWidget.class).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
        int[] ids = AppWidgetManager.getInstance(ctx).getAppWidgetIds(new ComponentName(ctx, PrayerWidget.class));
        i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
        return PendingIntent.getBroadcast(ctx, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void schedule(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.set(AlarmManager.RTC, System.currentTimeMillis() + REFRESH_MS, refreshIntent(ctx));
    }

    private static long[] timesFor(Calendar day, double lat, double lng) {
        int y = day.get(Calendar.YEAR), m = day.get(Calendar.MONTH) + 1, d = day.get(Calendar.DAY_OF_MONTH);
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.clear();
        utc.set(y, m - 1, d);
        IslamicCalendar ic = new IslamicCalendar();
        ic.setCalculationType(IslamicCalendar.CalculationType.ISLAMIC_UMALQURA);
        ic.setTimeInMillis(day.getTimeInMillis());
        boolean ramadan = ic.get(IslamicCalendar.MONTH) == IslamicCalendar.RAMADAN;
        return PrayerTimes.compute(utc.getTimeInMillis(), y, m, d, lat, lng, ramadan);
    }

    static RemoteViews build(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        double lat = Double.longBitsToDouble(p.getLong("lat", Double.doubleToLongBits(24.7136)));
        double lng = Double.longBitsToDouble(p.getLong("lng", Double.doubleToLongBits(46.6753)));

        long now = System.currentTimeMillis();
        Calendar today = Calendar.getInstance();
        today.set(Calendar.HOUR_OF_DAY, 12);
        Calendar yesterday = (Calendar) today.clone();
        yesterday.add(Calendar.DAY_OF_MONTH, -1);
        Calendar tomorrow = (Calendar) today.clone();
        tomorrow.add(Calendar.DAY_OF_MONTH, 1);

        long[] t = timesFor(today, lat, lng);
        int[] prayers = {0, 2, 3, 4, 5}; // skip sunrise
        long prevMs = 0, nextMs = 0;
        String prevName = null, nextName = null;
        boolean friday = today.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY;
        for (int k : prayers) {
            String name = (k == 2 && friday) ? "الجمعة" : PrayerTimes.NAMES[k];
            if (t[k] <= now) { prevMs = t[k]; prevName = name; }
            else if (nextName == null) { nextMs = t[k]; nextName = name; }
        }
        if (prevName == null) { prevMs = timesFor(yesterday, lat, lng)[5]; prevName = PrayerTimes.NAMES[5]; }
        if (nextName == null) { nextMs = timesFor(tomorrow, lat, lng)[0]; nextName = PrayerTimes.NAMES[0]; }

        SimpleDateFormat tf = new SimpleDateFormat("h:mm a", Locale.forLanguageTag("ar-SA-u-nu-latn"));
        int progress = (int) Math.max(0, Math.min(1000, (now - prevMs) * 1000 / Math.max(1, nextMs - prevMs)));

        IslamicCalendar ic = new IslamicCalendar();
        ic.setCalculationType(IslamicCalendar.CalculationType.ISLAMIC_UMALQURA);
        ic.setTimeInMillis(now);

        RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget_prayer);
        v.setTextViewText(R.id.w_day, WD[today.get(Calendar.DAY_OF_WEEK) - 1]);
        v.setTextViewText(R.id.w_hday, String.valueOf(ic.get(IslamicCalendar.DAY_OF_MONTH)));
        v.setTextViewText(R.id.w_hmonth, HM[ic.get(IslamicCalendar.MONTH)]);
        v.setTextViewText(R.id.w_next, nextName);
        v.setTextViewText(R.id.w_next_t, tf.format(new Date(nextMs)));
        v.setTextViewText(R.id.w_prev, prevName);
        v.setTextViewText(R.id.w_prev_t, tf.format(new Date(prevMs)));
        v.setProgressBar(R.id.w_bar, 1000, progress, false);

        Intent open = new Intent(ctx, MainActivity.class);
        v.setOnClickPendingIntent(R.id.w_root,
                PendingIntent.getActivity(ctx, 1, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        return v;
    }
}
