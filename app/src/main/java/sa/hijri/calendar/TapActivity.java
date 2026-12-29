package sa.hijri.calendar;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;

/**
 * Invisible step between a widget tap and the app: the first tap only records the time,
 * a second tap on the same target within a short window opens it. Stops accidental opens.
 */
public class TapActivity extends Activity {
    private static final long WINDOW_MS = 900;
    static final String MAIN = "main", POPUP = "popup";

    static PendingIntent pi(Context ctx, String target, int code) {
        Intent i = new Intent(ctx, TapActivity.class).putExtra("t", target)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION
                        | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
        return PendingIntent.getActivity(ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        String t = getIntent().getStringExtra("t");
        if (t == null) t = MAIN;
        SharedPreferences p = getSharedPreferences("widget", MODE_PRIVATE);
        long now = SystemClock.elapsedRealtime();
        long last = p.getLong("tap_at", 0);
        if (t.equals(p.getString("tap_t", "")) && now - last >= 0 && now - last < WINDOW_MS) {
            p.edit().remove("tap_at").remove("tap_t").apply();
            Class<?> c = POPUP.equals(t) ? PrayerPopup.class : MainActivity.class;
            startActivity(new Intent(this, c).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else {
            p.edit().putLong("tap_at", now).putString("tap_t", t).apply();
        }
        finish();
        overridePendingTransition(0, 0);
    }
}
