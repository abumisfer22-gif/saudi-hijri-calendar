package sa.hijri.calendar;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.widget.RemoteViews;

/** Home-screen widget: Hijri date, previous/next prayer and a live countdown. */
public class PrayerWidget extends AppWidgetProvider {
    static final String PREFS = PrayerInfo.PREFS;
    private static final long REFRESH_MS = 10 * 60 * 1000L;

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        PrayerInfo info = PrayerInfo.now(ctx);
        for (int id : ids) mgr.updateAppWidget(id, build(ctx, info));
        schedule(ctx, info);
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
        PrayerInfo info = PrayerInfo.now(ctx);
        for (int id : ids) mgr.updateAppWidget(id, build(ctx, info));
        schedule(ctx, info);
    }

    private static PendingIntent refreshIntent(Context ctx) {
        Intent i = new Intent(ctx, PrayerWidget.class).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
        int[] ids = AppWidgetManager.getInstance(ctx).getAppWidgetIds(new ComponentName(ctx, PrayerWidget.class));
        i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
        return PendingIntent.getBroadcast(ctx, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Refresh at the next prayer (so the countdown rolls over) or in 10 minutes, whichever is first. */
    private static void schedule(Context ctx, PrayerInfo info) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        long now = System.currentTimeMillis();
        long at = Math.min(now + REFRESH_MS, info.nextMs + 2000);
        am.setWindow(AlarmManager.RTC, at, 30_000, refreshIntent(ctx));
    }

    static RemoteViews build(Context ctx, PrayerInfo info) {
        long now = System.currentTimeMillis();
        int progress = (int) Math.max(0, Math.min(1000,
                (now - info.prevMs) * 1000 / Math.max(1, info.nextMs - info.prevMs)));

        RemoteViews v = new RemoteViews(ctx.getPackageName(), R.layout.widget_prayer);
        v.setTextViewText(R.id.w_day, info.weekday);
        v.setTextViewText(R.id.w_hday, String.valueOf(info.hijriDay));
        v.setTextViewText(R.id.w_hmonth, info.hijriMonth);
        v.setTextViewText(R.id.w_next, info.nextName);
        v.setTextViewText(R.id.w_next_t, PrayerInfo.fmt(info.nextMs));
        v.setTextViewText(R.id.w_prev, info.prevName);
        v.setTextViewText(R.id.w_prev_t, PrayerInfo.fmt(info.prevMs));
        v.setProgressBar(R.id.w_bar, 1000, progress, false);
        long base = SystemClock.elapsedRealtime() + Math.max(0, info.nextMs - now);
        v.setChronometerCountDown(R.id.w_left, true);
        v.setChronometer(R.id.w_left, base, null, true);

        Intent open = new Intent(ctx, PrayerPopup.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        v.setOnClickPendingIntent(R.id.w_root,
                PendingIntent.getActivity(ctx, 1, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        return v;
    }
}
