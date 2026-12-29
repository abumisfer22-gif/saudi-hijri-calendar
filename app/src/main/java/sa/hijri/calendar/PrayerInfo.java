package sa.hijri.calendar;

import android.content.Context;
import android.content.SharedPreferences;
import android.icu.util.IslamicCalendar;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Today's prayer times and the previous/next prayer, shared by the widget and the popup. */
final class PrayerInfo {
    static final String PREFS = "widget";
    static final String[] HM = {"محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
            "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة"};
    static final String[] WD = {"الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"};

    long[] times;          // Fajr, Sunrise, Dhuhr, Asr, Maghrib, Isha (today)
    String[] names = new String[6];
    int nextIdx = -1;      // index into times, or -1 when the next prayer is tomorrow's Fajr
    long prevMs, nextMs;
    String prevName, nextName, city, weekday, hijriMonth;
    int hijriDay;

    private PrayerInfo() {}

    static SimpleDateFormat timeFormat() {
        return new SimpleDateFormat("h:mm a", Locale.forLanguageTag("ar-SA-u-nu-latn"));
    }

    static String fmt(long ms) { return timeFormat().format(new Date(ms)); }

    static long[] timesFor(Calendar day, double lat, double lng) {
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

    /** True when the given day is in Ramadan (Umm al-Qura). */
    static boolean ramadan(Calendar day) {
        IslamicCalendar ic = new IslamicCalendar();
        ic.setCalculationType(IslamicCalendar.CalculationType.ISLAMIC_UMALQURA);
        ic.setTimeInMillis(day.getTimeInMillis());
        return ic.get(IslamicCalendar.MONTH) == IslamicCalendar.RAMADAN;
    }

    static PrayerInfo now(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        double lat = Double.longBitsToDouble(p.getLong("lat", Double.doubleToLongBits(24.7136)));
        double lng = Double.longBitsToDouble(p.getLong("lng", Double.doubleToLongBits(46.6753)));

        PrayerInfo r = new PrayerInfo();
        r.city = p.getString("name", "الرياض");
        long now = System.currentTimeMillis();
        Calendar today = Calendar.getInstance();
        today.set(Calendar.HOUR_OF_DAY, 12);
        boolean friday = today.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY;

        r.times = timesFor(today, lat, lng);
        for (int i = 0; i < 6; i++) r.names[i] = (i == 2 && friday) ? "الجمعة" : PrayerTimes.NAMES[i];
        for (int k : new int[]{0, 2, 3, 4, 5}) {   // sunrise is not a prayer
            if (r.times[k] <= now) { r.prevMs = r.times[k]; r.prevName = r.names[k]; }
            else if (r.nextName == null) { r.nextMs = r.times[k]; r.nextName = r.names[k]; r.nextIdx = k; }
        }
        if (r.prevName == null) {
            Calendar y = (Calendar) today.clone(); y.add(Calendar.DAY_OF_MONTH, -1);
            r.prevMs = timesFor(y, lat, lng)[5]; r.prevName = PrayerTimes.NAMES[5];
        }
        if (r.nextName == null) {
            Calendar t = (Calendar) today.clone(); t.add(Calendar.DAY_OF_MONTH, 1);
            r.nextMs = timesFor(t, lat, lng)[0]; r.nextName = PrayerTimes.NAMES[0];
        }

        IslamicCalendar ic = new IslamicCalendar();
        ic.setCalculationType(IslamicCalendar.CalculationType.ISLAMIC_UMALQURA);
        ic.setTimeInMillis(now);
        r.hijriDay = ic.get(IslamicCalendar.DAY_OF_MONTH);
        r.hijriMonth = HM[ic.get(IslamicCalendar.MONTH)];
        r.weekday = WD[today.get(Calendar.DAY_OF_WEEK) - 1];
        return r;
    }
}
