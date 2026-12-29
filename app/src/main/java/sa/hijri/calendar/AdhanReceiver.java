package sa.hijri.calendar;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Fires the adhan notification, then schedules the next one; re-schedules after reboot or a clock change. */
public class AdhanReceiver extends BroadcastReceiver {
    static final String ACTION_FIRE = "sa.hijri.calendar.ADHAN";

    @Override
    public void onReceive(Context c, Intent in) {
        if (ACTION_FIRE.equals(in.getAction())) Adhan.notify(c, in);
        Adhan.schedule(c);
        if (!ACTION_FIRE.equals(in.getAction())) { DateWidget.refreshAll(c); MonthWidget.refreshAll(c); WeekWidget.refreshAll(c); }
    }
}
