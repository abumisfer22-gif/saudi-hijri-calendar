package sa.hijri.calendar;

/** Prayer times by the Umm al-Qura method (same algorithm as the web page). */
final class PrayerTimes {
    static final String[] NAMES = {"الفجر", "الشروق", "الظهر", "العصر", "المغرب", "العشاء"};

    private PrayerTimes() {}

    private static double rad(double d) { return d * Math.PI / 180; }
    private static double deg(double r) { return r * 180 / Math.PI; }
    private static double fixA(double a) { a %= 360; return a < 0 ? a + 360 : a; }
    private static double fixH(double h) { h %= 24; return h < 0 ? h + 24 : h; }

    /** returns {decl, eqt} */
    private static double[] sun(double jd) {
        double D = jd - 2451545, g = fixA(357.529 + 0.98560028 * D), q = fixA(280.459 + 0.98564736 * D);
        double L = fixA(q + 1.915 * Math.sin(rad(g)) + 0.020 * Math.sin(rad(2 * g)));
        double e = 23.439 - 0.00000036 * D;
        double ra = deg(Math.atan2(Math.cos(rad(e)) * Math.sin(rad(L)), Math.cos(rad(L)))) / 15;
        return new double[]{deg(Math.asin(Math.sin(rad(e)) * Math.sin(rad(L)))), q / 15 - fixH(ra)};
    }

    /**
     * @param utcMidnight UTC midnight (ms) of the local calendar date
     * @param ramadan true when the date is in Ramadan (Isha 120 min)
     * @return six absolute times in ms: Fajr, Sunrise, Dhuhr, Asr, Maghrib, Isha
     */
    static long[] compute(long utcMidnight, int y, int m, int d, double lat, double lng, boolean ramadan) {
        int Y = y, M = m;
        if (M <= 2) { Y--; M += 12; }
        int A = Y / 100, B = 2 - A + A / 4;
        final double jd0 = Math.floor(365.25 * (Y + 4716)) + Math.floor(30.6001 * (M + 1)) + d + B - 1524.5 - lng / 360;
        Fn mid = h -> fixH(12 - sun(jd0 + h / 24)[1]);
        Ang ang = (a, h, ccw) -> {
            double decl = sun(jd0 + h / 24)[0], n = mid.f(h);
            double c = (-Math.sin(rad(a)) - Math.sin(rad(decl)) * Math.sin(rad(lat))) / (Math.cos(rad(decl)) * Math.cos(rad(lat)));
            double T = deg(Math.acos(Math.max(-1, Math.min(1, c)))) / 15;
            return n + (ccw ? -T : T);
        };
        Fn asr = h -> {
            double decl = sun(jd0 + h / 24)[0];
            return ang.f(-deg(Math.atan(1 / (1 + Math.tan(rad(Math.abs(lat - decl)))))), h, false);
        };
        double f = ang.f(18.5, 5, true), sr = ang.f(0.833, 6, true), dh = mid.f(12), as = asr.f(13), mg = ang.f(0.833, 18, false);
        f = ang.f(18.5, f, true); sr = ang.f(0.833, sr, true); dh = mid.f(dh); as = asr.f(as); mg = ang.f(0.833, mg, false);
        double is = mg + (ramadan ? 2 : 1.5);
        double[] hs = {f, sr, dh, as, mg, is};
        long[] out = new long[6];
        for (int i = 0; i < 6; i++) out[i] = utcMidnight + Math.round((hs[i] - lng / 15) * 60) * 60000L;
        return out;
    }

    private interface Fn { double f(double h); }
    private interface Ang { double f(double a, double h, boolean ccw); }
}
