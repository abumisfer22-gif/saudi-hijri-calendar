package sa.hijri.calendar;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.content.SharedPreferences;
import android.app.AlarmManager;
import android.view.WindowInsets;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.webkit.WebViewAssetLoader;

public class MainActivity extends Activity {
    private static final String HOST = "appassets.androidplatform.net";
    private static final int REQ_LOCATION = 1;
    private static final int REQ_NOTIF = 2;

    private WebView web;
    private String geoOrigin;
    private GeolocationPermissions.Callback geoCallback;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);

        // Serve the bundled page from a secure https origin so that
        // geolocation and the compass sensor are allowed.
        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .setDomain(HOST)
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setGeolocationEnabled(true);
        s.setTextZoom(100); // keep the layout as designed even with large system fonts
        web.setBackgroundColor(0xFF0C4A30);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return loader.shouldInterceptRequest(r.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (HOST.equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) {}
                return true;
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                if (hasLocation()) {
                    callback.invoke(origin, true, false);
                } else {
                    geoOrigin = origin;
                    geoCallback = callback;
                    requestPermissions(new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
                }
            }
        });

        // Lets the page hand its chosen location to the home-screen widget.
        web.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public String getAdhan() {
                Context c = getApplicationContext();
                return "{\"on\":" + Adhan.on(c) + ",\"mask\":" + Adhan.mask(c) + ",\"pre\":" + Adhan.pre(c)
                        + ",\"perm\":" + Adhan.canNotify(c) + ",\"exact\":" + canExact() + ",\"suh\":" + Adhan.suhoor(c) + ",\"lock\":" + LockNote.on(c) + "}";
            }
            @JavascriptInterface
            public void setLock(boolean on) {
                LockNote.set(getApplicationContext(), on);
                if (on && Build.VERSION.SDK_INT >= 33
                        && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF));
                }
            }
            @JavascriptInterface
            public void setSuhoor(int min) {
                Adhan.saveSuhoor(getApplicationContext(), min);
                if (min > 0 && Build.VERSION.SDK_INT >= 33
                        && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF));
                }
            }
            @JavascriptInterface
            public void setAdhan(boolean on, int mask, int pre) {
                Adhan.save(getApplicationContext(), on, mask, pre);
                if (on && Build.VERSION.SDK_INT >= 33
                        && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF));
                }
            }
            @JavascriptInterface
            public void saveHolidays(String json) {
                if (json != null && json.length() < 200_000) MonthWidget.saveHolidays(getApplicationContext(), json);
            }
            @JavascriptInterface
            public boolean isStore() {
                return BuildConfig.STORE;
            }
            @JavascriptInterface
            public void openExactSettings() {
                if (Build.VERSION.SDK_INT < 31) return;
                runOnUiThread(() -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                Uri.parse("package:" + getPackageName())));
                    } catch (Exception ignored) {}
                });
            }
            @JavascriptInterface
            public void openNotifSettings() {
                runOnUiThread(() -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
                    } catch (Exception ignored) {}
                });
            }
            @JavascriptInterface
            public int appVersion() {
                try { return (int) getPackageManager().getPackageInfo(getPackageName(), 0).getLongVersionCode(); }
                catch (Exception e) { return 0; }
            }
            @JavascriptInterface
            public void openUrl(String url) {
                if (url == null || !url.startsWith("https://github.com/abumisfer22-gif/saudi-hijri-calendar/")) return;
                runOnUiThread(() -> {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception ignored) {}
                });
            }
            @JavascriptInterface
            public void share(String text) {
                runOnUiThread(() -> {
                    Intent i = new Intent(Intent.ACTION_SEND);
                    i.setType("text/plain");
                    i.putExtra(Intent.EXTRA_TEXT, text);
                    try { startActivity(Intent.createChooser(i, "مشاركة")); } catch (Exception ignored) {}
                });
            }
            @JavascriptInterface
            public void remind(String title, String desc, double dayUtcMs) {
                runOnUiThread(() -> {
                    long ms = (long) dayUtcMs;
                    Intent i = new Intent(Intent.ACTION_INSERT)
                            .setData(android.provider.CalendarContract.Events.CONTENT_URI)
                            .putExtra(android.provider.CalendarContract.Events.TITLE, title)
                            .putExtra(android.provider.CalendarContract.Events.DESCRIPTION, desc)
                            .putExtra(android.provider.CalendarContract.EXTRA_EVENT_ALL_DAY, true)
                            .putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, ms)
                            .putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, ms + 86400000L)
                            .putExtra(android.provider.CalendarContract.Events.HAS_ALARM, 1);
                    try { startActivity(i); } catch (Exception e) {
                        android.widget.Toast.makeText(MainActivity.this, "لا يوجد تطبيق تقويم على الجهاز", android.widget.Toast.LENGTH_SHORT).show();
                    }
                });
            }
            @JavascriptInterface
            public void saveLocation(double lat, double lng, String name) {
                if (Double.isNaN(lat) || Double.isNaN(lng) || Math.abs(lat) > 90 || Math.abs(lng) > 180) return;
                SharedPreferences.Editor e = getSharedPreferences(PrayerWidget.PREFS, MODE_PRIVATE).edit();
                e.putLong("lat", Double.doubleToLongBits(lat));
                e.putLong("lng", Double.doubleToLongBits(lng));
                e.putString("name", name == null ? "" : name);
                e.apply();
                PrayerWidget.refreshAll(getApplicationContext());
                MonthWidget.refreshAll(getApplicationContext());
                WeekWidget.refreshAll(getApplicationContext());
                Adhan.schedule(getApplicationContext());
                LockNote.update(getApplicationContext());
            }
        }, "AndroidApp");

        Adhan.channels(this);
        Adhan.schedule(this);
        DateWidget.refreshAll(this);
        MonthWidget.refreshAll(this);
        WeekWidget.refreshAll(this);
        // Android 15+ draws apps edge to edge. A WebView ignores its own padding, so the page sits
        // in a frame whose padding keeps it clear of the status bar, the navigation bar and cutouts.
        android.widget.FrameLayout frame = new android.widget.FrameLayout(this);
        frame.setBackgroundColor(0xFF0C4A30);
        frame.addView(web, new android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT));
        if (Build.VERSION.SDK_INT >= 30) {
            frame.setOnApplyWindowInsetsListener((v, in) -> {
                android.graphics.Insets b = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(b.left, b.top, b.right, b.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        setContentView(frame);
        if (state != null) web.restoreState(state);
        else web.loadUrl("https://" + HOST + "/assets/index.html");
    }

    private boolean hasLocation() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code == REQ_NOTIF) { LockNote.update(this); web.evaluateJavascript("window.adhanUI&&adhanUI()", null); }
        if (code == REQ_LOCATION && geoCallback != null) {
            geoCallback.invoke(geoOrigin, hasLocation(), false);
            geoCallback = null;
            geoOrigin = null;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        Adhan.schedule(this); // picks up an exact-alarm permission granted in settings
        LockNote.update(this);
        if (web != null) web.evaluateJavascript("window.adhanUI&&adhanUI()", null);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    private boolean canExact() {
        if (Build.VERSION.SDK_INT < 31) return true;
        return ((AlarmManager) getSystemService(Context.ALARM_SERVICE)).canScheduleExactAlarms();
    }
}
