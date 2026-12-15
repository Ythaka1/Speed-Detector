package ke.hakim.home;

import android.app.Activity;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Hakim's TV Home: replaces the Google TV home screen.
 * The UI lives in assets/home/index.html; this activity hosts it and exposes a small bridge:
 * installed apps (with their own TV banners), launch, HDMI input switch, recent apps, prefs and HTTP fetch.
 */
public class HomeActivity extends Activity {
    private static final String[] ALLOWED_HOSTS = {
            "https://site.api.espn.com/", "https://www.thesportsdb.com/", "https://feeds.bbci.co.uk/",
            "https://www.aljazeera.com/", "https://www.capitalfm.co.ke/", "https://api.open-meteo.com/",
            "https://ichef.bbci.co.uk/", "https://www.standardmedia.co.ke/"
    };
    private WebView web;
    private SharedPreferences prefs;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("home", MODE_PRIVATE);
        applyIntentConfig(getIntent());
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        web = new WebView(this);
        web.setBackgroundColor(0xFF000000);
        web.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        // Lay the page out at exactly 1920 CSS px wide and let WebView scale it to the real screen,
        // whatever density the TV reports. No zoom, no text scaling from system font settings.
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setTextZoom(100);
        web.addJavascriptInterface(new Bridge(), "Native");
        web.setSoundEffectsEnabled(false);   // no system click on top of our own sounds
        web.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        setContentView(web);
        web.loadUrl("file:///android_asset/home/index.html");
        web.requestFocus();
    }

    /** Home pressed while we're already on top: jump back to the first page. */
    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        applyIntentConfig(i);
        js("window.goHome && goHome()");
    }

    @Override protected void onResume() { super.onResume(); if (web != null) { web.onResume(); web.resumeTimers(); } js("window.onResumeHome && onResumeHome()"); }

    /** An app is on top: stop the animated background so it costs nothing. */
    @Override protected void onPause() { if (web != null) { web.onPause(); web.pauseTimers(); } super.onPause(); }

    /*
     * OK / Enter is handled here instead of in the page. TV remotes send a held button as a stream of repeats
     * (some even as separate presses), which made the page open the menu several times and then the app.
     * Here every press ends in exactly one call: okShort() on release, or okLong() once it's been held 600 ms.
     */
    private boolean okIsDown = false, okLongFired = false;
    private final Runnable okLongRunnable = () -> { if (okIsDown && !okLongFired) { okLongFired = true; js("window.okLong && okLong()"); } };

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int c = e.getKeyCode();
        if (c == KeyEvent.KEYCODE_SETTINGS) {
            if (e.getAction() == KeyEvent.ACTION_UP) startActivity(new Intent(this, PanelActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP));
            return true;
        }
        if (c == KeyEvent.KEYCODE_DPAD_CENTER || c == KeyEvent.KEYCODE_ENTER || c == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                if (!okIsDown) { okIsDown = true; okLongFired = false; ui.postDelayed(okLongRunnable, 600); }
                else if (!okLongFired && e.getEventTime() - e.getDownTime() >= 600) okLongRunnable.run();
            } else if (e.getAction() == KeyEvent.ACTION_UP) {
                ui.removeCallbacks(okLongRunnable);
                if (okIsDown && !okLongFired) js("window.okShort && okShort()");
                okIsDown = false; okLongFired = false;
            }
            return true;   // the page never sees raw OK events
        }
        return super.dispatchKeyEvent(e);
    }

    @Override public void onBackPressed() { js("window.onBack && onBack()"); } // a launcher never closes

    @Override protected void onDestroy() { if (web != null) web.destroy(); super.onDestroy(); }

    /** Config pushed from the computer: am start -n ke.hakim.home/.HomeActivity --es fav Arsenal --es hdmi <inputId> --es pin "Title|https://..." */
    private void applyIntentConfig(Intent i) {
        if (i == null) return;
        SharedPreferences.Editor e = prefs.edit();
        for (String k : new String[]{"fav", "hdmi", "name", "horizon", "ocean", "anim"}) { String v = i.getStringExtra(k); if (v != null) e.putString(k, v); }
        String pin = i.getStringExtra("pin");
        if (pin != null) {
            try { JSONArray a = new JSONArray(prefs.getString("pins", "[]")); a.put(pin); e.putString("pins", a.toString()); } catch (Exception ignored) { }
        }
        if (i.getBooleanExtra("clearPins", false)) e.putString("pins", "[]");
        String hide = i.getStringExtra("hide"), unhide = i.getStringExtra("unhide");
        if (hide != null || unhide != null) {
            try {
                JSONArray a = new JSONArray(prefs.getString("hidden", "[]")), b = new JSONArray();
                for (int k = 0; k < a.length(); k++) { String v = a.getString(k); if (!v.equals(hide) && !v.equals(unhide)) b.put(v); }
                if (hide != null) b.put(hide);
                e.putString("hidden", b.toString());
            } catch (Exception ignored) { }
        }
        e.apply();
    }

    private void js(String code) { ui.post(() -> { if (web != null) web.evaluateJavascript(code, null); }); }

    private String iconB64(Drawable d) { return iconB64(d, false); }
    private String iconB64(Drawable d, boolean square) {
        if (d == null) return "";
        int w = Math.max(1, Math.min(d.getIntrinsicWidth(), 640)), h = Math.max(1, Math.min(d.getIntrinsicHeight(), 360));
        if (d.getIntrinsicWidth() <= 0) { w = 320; h = 180; }
        if (square) { w = h = 192; }
        Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm); d.setBounds(0, 0, w, h); d.draw(c);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bm.compress(Bitmap.CompressFormat.PNG, 100, out);
        return "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
    }

    private final class Bridge {
        @JavascriptInterface public String apps() {
            PackageManager pm = getPackageManager();
            JSONArray out = new JSONArray(); Set<String> seen = new HashSet<>();
            List<ResolveInfo> list = new ArrayList<>();
            list.addAll(pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0));
            list.addAll(pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0));
            for (ResolveInfo r : list) {
                String p = r.activityInfo.packageName;
                if (p.equals(getPackageName()) || !seen.add(p)) continue;
                try {
                    ApplicationInfo ai = pm.getApplicationInfo(p, 0);
                    Drawable banner = pm.getApplicationBanner(ai);
                    JSONObject o = new JSONObject();
                    o.put("pkg", p);
                    o.put("label", String.valueOf(pm.getApplicationLabel(ai)));
                    o.put("banner", banner != null ? iconB64(banner) : "");
                    o.put("icon", iconB64(pm.getApplicationIcon(ai), true));
                    out.put(o);
                } catch (Exception ignored) { }
            }
            return out.toString();
        }

        @JavascriptInterface public boolean launch(String pkg) {
            PackageManager pm = getPackageManager();
            Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
            if (i == null) i = pm.getLaunchIntentForPackage(pkg);
            if (i == null) return false;
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i); return true;
        }

        @JavascriptInterface public boolean open(String url, String pkg) {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (pkg != null && !pkg.isEmpty()) i.setPackage(pkg);
                startActivity(i); return true;
            } catch (Exception e) { return false; }
        }

        /** Switch to an HDMI input: the saved id if set, else the input whose label mentions the number, else the n-th HDMI. */
        @JavascriptInterface public boolean hdmi(int n) { return Tv.hdmi(HomeActivity.this, n); }

        /** Recently used apps (needs: appops set ke.hakim.home GET_USAGE_STATS allow). */
        @JavascriptInterface public String recents() {
            JSONArray out = new JSONArray();
            try {
                UsageStatsManager u = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
                long now = System.currentTimeMillis();
                Map<String, UsageStats> m = u.queryAndAggregateUsageStats(now - 7L * 86_400_000L, now);
                List<UsageStats> l = new ArrayList<>(m.values());
                l.sort((a, c) -> Long.compare(c.getLastTimeUsed(), a.getLastTimeUsed()));
                PackageManager pm = getPackageManager();
                for (UsageStats s : l) {
                    String p = s.getPackageName();
                    if (p.equals(getPackageName()) || s.getTotalTimeInForeground() < 60000) continue;
                    if (pm.getLeanbackLaunchIntentForPackage(p) == null && pm.getLaunchIntentForPackage(p) == null) continue;
                    JSONObject o = new JSONObject(); o.put("pkg", p); o.put("last", s.getLastTimeUsed()); out.put(o);
                    if (out.length() >= 8) break;
                }
            } catch (Exception ignored) { }
            return out.toString();
        }

        @JavascriptInterface public String pref(String k, String def) { return prefs.getString(k, def); }
        @JavascriptInterface public void setPref(String k, String v) { prefs.edit().putString(k, v).apply(); }

        /**
         * Background photo as a data URL (WebGL can't use file:// images): the custom one pushed with
         * "tvctl.sh home bg photo.jpg", else the built-in one. Empty string = live ocean instead.
         */
        @JavascriptInterface public String bg() {
            if ("1".equals(prefs.getString("ocean", "0"))) return "";
            try {
                byte[] bytes;
                File f = new File(getExternalFilesDir(null), "bg.jpg");
                if (f.exists()) {
                    BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
                    BitmapFactory.decodeFile(f.getAbsolutePath(), o);
                    int sample = 1; while (o.outWidth / (sample * 2) >= 1920) sample *= 2;
                    BitmapFactory.Options o2 = new BitmapFactory.Options(); o2.inSampleSize = sample;
                    Bitmap bm = BitmapFactory.decodeFile(f.getAbsolutePath(), o2);
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    bm.compress(Bitmap.CompressFormat.JPEG, 88, out); bytes = out.toByteArray();
                } else {
                    InputStream in = getAssets().open("home/bg_default.jpg"); ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[16384]; int n; while ((n = in.read(buf)) > 0) out.write(buf, 0, n); in.close(); bytes = out.toByteArray();
                }
                return "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP);
            } catch (Exception e) { return ""; }
        }

        /** System uninstall dialog (only works for apps you installed; the TV says so for built-in ones). */
        @JavascriptInterface public void uninstall(String pkg) {
            try { startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { }
        }

        /** The app's page in TV Settings: Force stop, Clear data, Disable for built-in apps. */
        @JavascriptInterface public void appInfo(String pkg) {
            try { startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { }
        }

        @JavascriptInterface public void settings() {
            try { startActivity(new Intent(HomeActivity.this, PanelActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) { }
        }

        @JavascriptInterface public void get(final int id, final String url) {
            boolean ok = false; for (String h : ALLOWED_HOSTS) if (url.startsWith(h)) ok = true;
            if (!ok) { reply(id, "", false); return; }
            new Thread(() -> {
                HttpURLConnection c = null;
                try {
                    c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(10000); c.setReadTimeout(15000); c.setInstanceFollowRedirects(true);
                    c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 11; TV) HakimHome/1.0");
                    if (c.getResponseCode() != 200) { reply(id, "", false); return; }
                    InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[16384]; int n; while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    reply(id, Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP), true);
                } catch (Exception e) { reply(id, "", false); }
                finally { if (c != null) c.disconnect(); }
            }).start();
        }
    }

    private void reply(int id, String b64, boolean ok) { js("window.__resolve(" + id + ",'" + b64 + "'," + ok + ")"); }

}
