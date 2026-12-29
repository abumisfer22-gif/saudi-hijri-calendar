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

import org.json.JSONArray;

import java.util.Calendar;

/** Home-screen week strip (Sunday to Saturday) with Hijri/Gregorian days, holidays and the next prayer. */
public class WeekWidget extends AppWidgetProvider {
    static final String ACT_PREV = "sa.hijri.calendar.WEEK_PREV";
    static final String ACT_NEXT = "sa.hijri.calendar.WEEK_NEXT";

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        push(ctx, mgr, ids);
        schedule(ctx);
    }

    @Override
    public void onReceive(Context ctx, Intent in) {
        String a = in.getAction();
        if (ACT_PREV.equals(a) || ACT_NEXT.equals(a)) {
            SharedPreferences p = MonthWidget.prefs(ctx);
            p.edit().putInt("w_off", p.getInt("w_off", 0) + (ACT_NEXT.equals(a) ? 1 : -1)).apply();
            AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
            push(ctx, mgr, mgr.getAppWidgetIds(new ComponentName(ctx, WeekWidget.class)));
            return;
        }
        super.onReceive(ctx, in);
    }

    @Override
    public void onDisabled(Context ctx) {
        ((AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE)).cancel(tick(ctx));
    }

    static void refreshAll(Context ctx) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(ctx, WeekWidget.class));
        if (ids.length == 0) return;
        push(ctx, mgr, ids);
        schedule(ctx);
    }

    private static void push(Context ctx, AppWidgetManager mgr, int[] ids) {
        if (ids.length == 0) return;
        RemoteViews v;
        try {
            v = views(ctx);
        } catch (RuntimeException e) { // never leave the widget unable to load
            android.util.Log.e("SaudiCalendar", "widget", e);
            v = new RemoteViews(ctx.getPackageName(), R.layout.widget_week);
        }
        for (int id : ids) mgr.updateAppWidget(id, v);
    }

    private static PendingIntent self(Context ctx, String action, int code) {
        return PendingIntent.getBroadcast(ctx, code, new Intent(ctx, WeekWidget.class).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent tick(Context ctx) {
        Intent i = new Intent(ctx, WeekWidget.class).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
        i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS,
                AppWidgetManager.getInstance(ctx).getAppWidgetIds(new ComponentName(ctx, WeekWidget.class)));
        return PendingIntent.getBroadcast(ctx, 6, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Wake at the next prayer or just after midnight, whichever comes first. */
    private static void schedule(Context ctx) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_MONTH, 1);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 10);
        c.set(Calendar.MILLISECOND, 0);
        long at = Math.min(c.getTimeInMillis(), PrayerInfo.now(ctx).nextMs + 2000);
        ((AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE)).setWindow(AlarmManager.RTC, at, 30_000L, tick(ctx));
    }

    static RemoteViews views(Context ctx) {
        SharedPreferences p = MonthWidget.prefs(ctx);
        Calendar today = Calendar.getInstance();
        int dayKey = today.get(Calendar.YEAR) * 1000 + today.get(Calendar.DAY_OF_YEAR);
        if (p.getInt("w_day", 0) != dayKey) p.edit().putInt("w_day", dayKey).putInt("w_off", 0).apply();
        int off = p.getInt("w_off", 0);
        JSONArray hol = MonthWidget.holidays(ctx);

        Calendar start = Calendar.getInstance();
        start.set(Calendar.HOUR_OF_DAY, 12);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        start.add(Calendar.DAY_OF_MONTH, -(start.get(Calendar.DAY_OF_WEEK) - 1) + off * 7);
        Calendar end = (Calendar) start.clone();
        end.add(Calendar.DAY_OF_MONTH, 6);

        String title, sub;
        if (off == 0) {
            IslamicCalendar h = MonthWidget.hijri(today.getTimeInMillis());
            int hm = h.get(IslamicCalendar.MONTH);
            title = PrayerInfo.WD[today.get(Calendar.DAY_OF_WEEK) - 1] + " " + h.get(IslamicCalendar.DAY_OF_MONTH) + " "
                    + PrayerInfo.HM[hm] + " (" + (hm + 1) + ") " + h.get(IslamicCalendar.YEAR) + "هـ";
            sub = today.get(Calendar.DAY_OF_MONTH) + " " + MonthWidget.gName(today) + " (" + (today.get(Calendar.MONTH) + 1)
                    + ") " + today.get(Calendar.YEAR) + "م";
        } else {
            IslamicCalendar a = MonthWidget.hijri(start.getTimeInMillis()), b = MonthWidget.hijri(end.getTimeInMillis());
            int am = a.get(IslamicCalendar.MONTH), bm = b.get(IslamicCalendar.MONTH);
            title = PrayerInfo.HM[am] + (am != bm ? " – " + PrayerInfo.HM[bm] : "") + " " + b.get(IslamicCalendar.YEAR) + "هـ";
            sub = start.get(Calendar.DAY_OF_MONTH) + " " + MonthWidget.gName(start) + " – "
                    + end.get(Calendar.DAY_OF_MONTH) + " " + MonthWidget.gName(end) + " " + end.get(Calendar.YEAR) + "م";
        }

        RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget_week);
        v.setTextViewText(R.id.m_title, title);
        v.setTextViewText(R.id.m_sub, sub);
        v.setOnClickPendingIntent(R.id.m_prev, self(ctx, ACT_PREV, 20));
        v.setOnClickPendingIntent(R.id.m_next, self(ctx, ACT_NEXT, 21));
        PendingIntent open = PendingIntent.getActivity(ctx, 22,
                new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(R.id.m_head, open);
        v.setOnClickPendingIntent(R.id.k_row, open);
        MonthWidget.prayerLine(ctx, v);

        v.removeAllViews(R.id.k_row);
        Calendar d = (Calendar) start.clone();
        for (int i = 0; i < 7; i++) {
            v.addView(R.id.k_row, MonthWidget.cell(ctx, R.layout.week_cell, d, false, hol, today, false));
            d.add(Calendar.DAY_OF_MONTH, 1);
        }
        return v;
    }
}
