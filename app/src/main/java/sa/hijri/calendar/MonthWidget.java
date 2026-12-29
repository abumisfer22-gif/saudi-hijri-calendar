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
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * Home-screen month calendar. Shows the current Gregorian or Hijri month, Hijri/Gregorian
 * day under each day, today's cell, holidays sent from the page, and recommended fasting days.
 * Moves to the new day and month by itself just after midnight.
 */
public class MonthWidget extends AppWidgetProvider {
    static final String ACT_PREV = "sa.hijri.calendar.MONTH_PREV";
    static final String ACT_NEXT = "sa.hijri.calendar.MONTH_NEXT";
    static final String ACT_MODE = "sa.hijri.calendar.MONTH_MODE";
    private static final String[] GM = DateWidget.GM;

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        push(ctx, mgr, ids);
        scheduleNext(ctx);
    }

    @Override
    public void onReceive(Context ctx, Intent in) {
        String a = in.getAction();
        if (ACT_PREV.equals(a) || ACT_NEXT.equals(a) || ACT_MODE.equals(a)) {
            SharedPreferences p = prefs(ctx);
            SharedPreferences.Editor e = p.edit();
            if (ACT_MODE.equals(a)) {
                e.putBoolean("m_hijri", !p.getBoolean("m_hijri", false)).putInt("m_off", 0);
            } else {
                e.putInt("m_off", p.getInt("m_off", 0) + (ACT_NEXT.equals(a) ? 1 : -1));
            }
            e.apply();
            AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
            push(ctx, mgr, mgr.getAppWidgetIds(new ComponentName(ctx, MonthWidget.class)));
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
        int[] ids = mgr.getAppWidgetIds(new ComponentName(ctx, MonthWidget.class));
        if (ids.length == 0) return;
        push(ctx, mgr, ids);
        scheduleNext(ctx);
    }

    static void saveHolidays(Context ctx, String json) {
        prefs(ctx).edit().putString("m_hol", json).apply();
        refreshAll(ctx);
        WeekWidget.refreshAll(ctx);
    }

    static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences("widget", Context.MODE_PRIVATE);
    }

    private static void push(Context ctx, AppWidgetManager mgr, int[] ids) {
        if (ids.length == 0) return;
        RemoteViews v;
        try {
            v = views(ctx);
        } catch (RuntimeException e) { // never leave the widget unable to load
            android.util.Log.e("SaudiCalendar", "widget", e);
            v = new RemoteViews(ctx.getPackageName(), R.layout.widget_month);
        }
        for (int id : ids) mgr.updateAppWidget(id, v);
    }

    private static PendingIntent self(Context ctx, String action, int code) {
        Intent i = new Intent(ctx, MonthWidget.class).setAction(action);
        return PendingIntent.getBroadcast(ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static PendingIntent tick(Context ctx) {
        Intent i = new Intent(ctx, MonthWidget.class).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
        i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS,
                AppWidgetManager.getInstance(ctx).getAppWidgetIds(new ComponentName(ctx, MonthWidget.class)));
        return PendingIntent.getBroadcast(ctx, 5, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Wake at the next prayer (countdown rolls over) or just after midnight (new day / month). */
    static void scheduleNext(Context ctx) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_MONTH, 1);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 10);
        c.set(Calendar.MILLISECOND, 0);
        long at = Math.min(c.getTimeInMillis(), PrayerInfo.now(ctx).nextMs + 2000);
        ((AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE))
                .setWindow(AlarmManager.RTC, at, 30_000L, tick(ctx));
    }

    static IslamicCalendar hijri(long t) {
        IslamicCalendar ic = new IslamicCalendar();
        ic.setCalculationType(IslamicCalendar.CalculationType.ISLAMIC_UMALQURA);
        ic.setTimeInMillis(t);
        return ic;
    }

    /** Holiday kind for a local date: 0 official, 1 school, 2 other, -1 none. */
    private static int holiday(JSONArray hol, Calendar day) {
        if (hol == null) return -1;
        Calendar u = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        u.clear();
        u.set(day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH));
        long key = u.getTimeInMillis();
        int best = -1;
        for (int i = 0; i < hol.length(); i++) {
            JSONArray e = hol.optJSONArray(i);
            if (e == null || key < e.optLong(0) || key > e.optLong(1)) continue;
            int k = e.optInt(2, 2);
            if (best < 0 || k < best) best = k;
        }
        return best;
    }

    private static boolean fasting(int hm, int hd) { // hm 0-based
        if (hm == 8) return false;                                   // Ramadan
        if (hm == 11 && hd == 13) return false;                      // days of Tashreeq
        if (hm == 11 && hd == 9) return true;                        // Arafah
        if (hm == 0 && (hd == 9 || hd == 10)) return true;           // Tasu'a, Ashura
        return hd >= 13 && hd <= 15;                                 // white days
    }

    static RemoteViews views(Context ctx) {
        SharedPreferences p = prefs(ctx);
        boolean hMode = p.getBoolean("m_hijri", false);
        // A browsed month goes back to the current one when the day changes.
        Calendar now0 = Calendar.getInstance();
        int dayKey = now0.get(Calendar.YEAR) * 1000 + now0.get(Calendar.DAY_OF_YEAR);
        if (p.getInt("m_day", 0) != dayKey) p.edit().putInt("m_day", dayKey).putInt("m_off", 0).apply();
        int off = p.getInt("m_off", 0);
        JSONArray hol = null;
        try { hol = new JSONArray(p.getString("m_hol", "[]")); } catch (Exception ignored) {}

        Calendar today = Calendar.getInstance();
        Calendar first = Calendar.getInstance();
        first.set(Calendar.HOUR_OF_DAY, 12);
        first.set(Calendar.MINUTE, 0);
        first.set(Calendar.SECOND, 0);
        first.set(Calendar.MILLISECOND, 0);
        int days;
        String title, sub;
        if (hMode) {
            IslamicCalendar ic = hijri(first.getTimeInMillis());
            ic.add(IslamicCalendar.MONTH, off);
            ic.set(IslamicCalendar.DAY_OF_MONTH, 1);
            days = ic.getActualMaximum(IslamicCalendar.DAY_OF_MONTH);
            int hm = ic.get(IslamicCalendar.MONTH);
            title = PrayerInfo.HM[hm] + " (" + (hm + 1) + ") " + ic.get(IslamicCalendar.YEAR) + "هـ";
            first.setTimeInMillis(ic.getTimeInMillis());
            Calendar last = (Calendar) first.clone();
            last.add(Calendar.DAY_OF_MONTH, days - 1);
            sub = gName(first) + (first.get(Calendar.MONTH) != last.get(Calendar.MONTH) ? " – " + gName(last) : "")
                    + " " + last.get(Calendar.YEAR) + "م";
        } else {
            first.add(Calendar.MONTH, off);
            first.set(Calendar.DAY_OF_MONTH, 1);
            days = first.getActualMaximum(Calendar.DAY_OF_MONTH);
            title = GM[first.get(Calendar.MONTH)] + " (" + (first.get(Calendar.MONTH) + 1) + ") " + first.get(Calendar.YEAR);
            Calendar last = (Calendar) first.clone();
            last.add(Calendar.DAY_OF_MONTH, days - 1);
            IslamicCalendar a = hijri(first.getTimeInMillis()), b = hijri(last.getTimeInMillis());
            int am = a.get(IslamicCalendar.MONTH), bm = b.get(IslamicCalendar.MONTH);
            sub = PrayerInfo.HM[am] + (am != bm ? " – " + PrayerInfo.HM[bm] : "") + " " + b.get(IslamicCalendar.YEAR) + "هـ";
        }

        RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget_month);
        v.setTextViewText(R.id.m_title, title);
        v.setTextViewText(R.id.m_sub, sub);
        v.setTextViewText(R.id.m_mode, hMode ? "ميلادي" : "هجري");
        v.setOnClickPendingIntent(R.id.m_prev, self(ctx, ACT_PREV, 10));
        v.setOnClickPendingIntent(R.id.m_next, self(ctx, ACT_NEXT, 11));
        v.setOnClickPendingIntent(R.id.m_mode, self(ctx, ACT_MODE, 12));
        PendingIntent open = TapActivity.pi(ctx, TapActivity.MAIN, 13);
        v.setOnClickPendingIntent(R.id.m_head, open);
        v.setOnClickPendingIntent(R.id.m_grid, open);

        prayerLine(ctx, v);

        v.removeAllViews(R.id.m_grid);
        int lead = first.get(Calendar.DAY_OF_WEEK) - 1; // Sunday first
        int rows = (lead + days + 6) / 7;
        Calendar d = (Calendar) first.clone();
        d.add(Calendar.DAY_OF_MONTH, -lead);
        for (int r = 0; r < rows; r++) {
            RemoteViews row = new RemoteViews(ctx.getPackageName(), R.layout.month_row);
            for (int c = 0; c < 7; c++) {
                int idx = r * 7 + c;
                RemoteViews cell = (idx >= lead && idx < lead + days)
                        ? cell(ctx, R.layout.month_cell, d, hMode, hol, today, true)
                        : new RemoteViews(ctx.getPackageName(), R.layout.month_cell);
                row.addView(R.id.r_row, cell);
                d.add(Calendar.DAY_OF_MONTH, 1);
            }
            v.addView(R.id.m_grid, row);
        }
        return v;
    }

    /** One day cell: main number, the other calendar's number, today / holiday colours, fasting dot. */
    static RemoteViews cell(Context ctx, int layout, Calendar d, boolean hMode, JSONArray hol, Calendar today, boolean weekendTint) {
        RemoteViews cell = new RemoteViews(ctx.getPackageName(), layout);
        IslamicCalendar h = hijri(d.getTimeInMillis());
        int hd = h.get(IslamicCalendar.DAY_OF_MONTH), hm = h.get(IslamicCalendar.MONTH);
        int gd = d.get(Calendar.DAY_OF_MONTH);
        cell.setTextViewText(R.id.c_a, String.valueOf(hMode ? hd : gd));
        cell.setTextViewText(R.id.c_b, String.valueOf(hMode ? gd : hd));
        boolean isToday = d.get(Calendar.YEAR) == today.get(Calendar.YEAR)
                && d.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR);
        int k = holiday(hol, d);
        int dow = d.get(Calendar.DAY_OF_WEEK);
        if (isToday) {
            cell.setInt(R.id.c_bg, "setBackgroundResource", R.drawable.m_today);
            cell.setTextColor(R.id.c_b, 0xFFFFFFFF);
        } else if (k == 0) {
            cell.setInt(R.id.c_bg, "setBackgroundResource", R.drawable.m_off);
            cell.setTextColor(R.id.c_b, 0xFFE4F5EA);
        } else if (k == 1) {
            cell.setInt(R.id.c_bg, "setBackgroundResource", R.drawable.m_sch);
        } else if (k == 2) {
            cell.setInt(R.id.c_bg, "setBackgroundResource", R.drawable.m_oth);
        } else if (weekendTint && (dow == Calendar.FRIDAY || dow == Calendar.SATURDAY)) {
            cell.setTextColor(R.id.c_a, 0xFF7EE0A8);
        }
        if (fasting(hm, hd)) cell.setViewVisibility(R.id.c_dot, View.VISIBLE);
        return cell;
    }

    /** Next prayer name, time, live countdown and progress bar (ids shared by the month and week layouts). */
    static void prayerLine(Context ctx, RemoteViews v) {
        PrayerInfo pi = PrayerInfo.now(ctx);
        long nowMs = System.currentTimeMillis();
        String label = "الصلاة القادمة:", name = pi.nextName;
        long from = pi.prevMs, to = pi.nextMs;
        // Ramadan: while fasting count down to iftar; at night count down to imsak (Fajr of a Ramadan day).
        Calendar today = Calendar.getInstance();
        today.set(Calendar.HOUR_OF_DAY, 12);
        if (PrayerInfo.ramadan(today) && nowMs >= pi.times[0] && nowMs < pi.times[4]) {
            label = "باقي على الإفطار:"; name = "المغرب"; from = pi.times[0]; to = pi.times[4];
        } else if (pi.nextIdx <= 0) {
            Calendar fd = (Calendar) today.clone();
            if (pi.nextIdx < 0) fd.add(Calendar.DAY_OF_MONTH, 1);
            if (PrayerInfo.ramadan(fd)) { label = "باقي على الإمساك:"; name = "الفجر"; }
        }
        v.setTextViewText(R.id.m_pl, label);
        v.setTextViewText(R.id.m_pn, name);
        v.setTextViewText(R.id.m_pt, PrayerInfo.fmt(to));
        v.setChronometerCountDown(R.id.m_left, true);
        v.setChronometer(R.id.m_left, SystemClock.elapsedRealtime() + Math.max(0, to - nowMs), null, true);
        v.setProgressBar(R.id.m_bar, 1000, (int) Math.max(0, Math.min(1000,
                (nowMs - from) * 1000 / Math.max(1, to - from))), false);
        PendingIntent popup = TapActivity.pi(ctx, TapActivity.POPUP, 14);
        v.setOnClickPendingIntent(R.id.m_pr, popup);

    }

    static JSONArray holidays(Context ctx) {
        try { return new JSONArray(prefs(ctx).getString("m_hol", "[]")); } catch (Exception e) { return null; }
    }

    static String gName(Calendar c) {
        return GM[c.get(Calendar.MONTH)];
    }
}
