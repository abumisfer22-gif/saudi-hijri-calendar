package sa.hijri.calendar;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Fires the adhan notification, then schedules the next one; re-schedules after reboot or a clock change. */
public class AdhanReceiver extends BroadcastReceiver {
    static final String ACTION_FIRE = "sa.hijri.calendar.ADHAN", ACTION_SUHOOR = "sa.hijri.calendar.SUHOOR";

    @Override
    public void onReceive(Context c, Intent in) {
        String a = in.getAction();
        if (ACTION_FIRE.equals(a)) Adhan.notify(c, in);
        else if (ACTION_SUHOOR.equals(a)) Adhan.notifySuhoor(c, in);
        Adhan.schedule(c);
        if (!ACTION_FIRE.equals(a) && !ACTION_SUHOOR.equals(a)) { DateWidget.refreshAll(c); MonthWidget.refreshAll(c); WeekWidget.refreshAll(c); }
    }
}
