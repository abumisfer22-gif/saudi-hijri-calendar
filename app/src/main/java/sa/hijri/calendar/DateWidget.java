package sa.hijri.calendar;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.icu.util.IslamicCalendar;
import android.widget.RemoteViews;

import java.util.Calendar;

/** Home-screen widget with today's Hijri and Gregorian dates; refreshes just after midnight. */
public class DateWidget extends AppWidgetProvider {
    static final String[] GM = {"يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
            "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"};

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        RemoteViews v = views(ctx);
        for (int id : ids) mgr.updateAppWidget(id, v);
        scheduleMidnight(ctx);
    }

    @Override
    public void onDisabled(Context ctx) {
        ((AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE)).cancel(tick(ctx));
    }

    static void refreshAll(Context ctx) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(ctx, DateWidget.class));
        if (ids.length == 0) return;
        RemoteViews v = views(ctx);
        for (int id : ids) mgr.updateAppWidget(id, v);
        scheduleMidnight(ctx);
    }

    private static PendingIntent tick(Context ctx) {
        Intent i = new Intent(ctx, DateWidget.class).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
        int[] ids = AppWidgetManager.getInstance(ctx).getAppWidgetIds(new ComponentName(ctx, DateWidget.class));
        i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
        return PendingIntent.getBroadcast(ctx, 3, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void scheduleMidnight(Context ctx) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_MONTH, 1);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 5);
        c.set(Calendar.MILLISECOND, 0);
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        am.setWindow(AlarmManager.RTC, c.getTimeInMillis(), 5 * 60_000L, tick(ctx));
    }

    static RemoteViews views(Context ctx) {
        Calendar now = Calendar.getInstance();
        IslamicCalendar ic = new IslamicCalendar();
        ic.setCalculationType(IslamicCalendar.CalculationType.ISLAMIC_UMALQURA);
        ic.setTimeInMillis(now.getTimeInMillis());
        int hd = ic.get(IslamicCalendar.DAY_OF_MONTH), hm = ic.get(IslamicCalendar.MONTH), hy = ic.get(IslamicCalendar.YEAR);

        RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget_date);
        v.setTextViewText(R.id.d_hday, String.valueOf(hd));
        v.setTextViewText(R.id.d_hmon_s, PrayerInfo.HM[hm]);
        v.setTextViewText(R.id.d_wday, PrayerInfo.WD[now.get(Calendar.DAY_OF_WEEK) - 1]);
        v.setTextViewText(R.id.d_hijri, hd + " " + PrayerInfo.HM[hm] + " (" + (hm + 1) + ") " + hy + "هـ");
        v.setTextViewText(R.id.d_greg, now.get(Calendar.DAY_OF_MONTH) + " " + GM[now.get(Calendar.MONTH)]
                + " (" + (now.get(Calendar.MONTH) + 1) + ") " + now.get(Calendar.YEAR) + "م");
        Intent open = new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        v.setOnClickPendingIntent(R.id.d_root,
                PendingIntent.getActivity(ctx, 4, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        return v;
    }
}
