package sa.hijri.calendar;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/** Small window shown when the widget is tapped: time left to the next prayer and today's times. */
public class PrayerPopup extends Activity {
    private final Handler tick = new Handler(Looper.getMainLooper());
    private PrayerInfo info;
    private TextView left;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.popup_prayer);
        int w = (int) (getResources().getDisplayMetrics().widthPixels * 0.88);
        getWindow().setLayout(w, ViewGroup.LayoutParams.WRAP_CONTENT);
        left = findViewById(R.id.p_left);
        findViewById(R.id.p_close).setOnClickListener(x -> finish());
        findViewById(R.id.p_open).setOnClickListener(x -> {
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            finish();
        });
        render();
    }

    private void render() {
        info = PrayerInfo.now(this);
        ((TextView) findViewById(R.id.p_city)).setText("الصلاة القادمة · " + info.city);
        ((TextView) findViewById(R.id.p_next)).setText(info.nextName);
        ((TextView) findViewById(R.id.p_at)).setText("الأذان " + PrayerInfo.fmt(info.nextMs));
        ((TextView) findViewById(R.id.p_date)).setText(info.weekday + " " + info.hijriDay + " " + info.hijriMonth);

        LinearLayout list = findViewById(R.id.p_list);
        list.removeAllViews();
        long now = System.currentTimeMillis();
        for (int i = 0; i < 6; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(dp(12), dp(7), dp(12), dp(7));
            boolean next = i == info.nextIdx, past = info.times[i] <= now;
            if (next) row.setBackgroundResource(R.drawable.p_row_next);
            TextView n = text(info.names[i], 15, next ? "#1F1603" : "#FFFFFF");
            TextView t = text(PrayerInfo.fmt(info.times[i]), 15, next ? "#1F1603" : "#FFFFFF");
            if (next) { n.setTypeface(null, android.graphics.Typeface.BOLD); t.setTypeface(null, android.graphics.Typeface.BOLD); }
            if (past && !next) { n.setAlpha(0.55f); t.setAlpha(0.55f); }
            n.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            row.addView(n);
            row.addView(t);
            list.addView(row);
        }
        update();
    }

    private void update() {
        long ms = info.nextMs - System.currentTimeMillis();
        if (ms <= 0) { render(); return; }
        long s = ms / 1000;
        left.setText(String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60));
        tick.postDelayed(this::update, 1000 - (System.currentTimeMillis() % 1000));
    }

    private TextView text(String s, int sizeDp, String color) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sizeDp);
        v.setTextColor(Color.parseColor(color));
        v.setGravity(Gravity.START);
        return v;
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    @Override
    protected void onDestroy() {
        tick.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
