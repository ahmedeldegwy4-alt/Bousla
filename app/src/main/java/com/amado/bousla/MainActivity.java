package com.amado.bousla;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Looper;
import java.io.InputStream;
import java.io.OutputStream;
import android.os.SystemClock;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.view.KeyEvent;
import android.webkit.WebViewClient;

public class MainActivity extends Activity {
    static MainActivity current;
    private WebView web;
    private boolean loaded = false;
    private String pendingJs = null;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        current = this;
        getWindow().setStatusBarColor(Color.parseColor("#0F1F1C"));
        getWindow().setNavigationBarColor(Color.parseColor("#0B1715"));
        AlarmReceiver.ensureChannel(this);

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0F1F1C"));
        android.widget.FrameLayout frame = new android.widget.FrameLayout(this);
        frame.setBackgroundColor(Color.parseColor("#0F1F1C"));
        frame.addView(web, new android.widget.FrameLayout.LayoutParams(-1, -1));
        if (Build.VERSION.SDK_INT >= 30) {
            frame.setOnApplyWindowInsetsListener((v, ins) -> {
                android.graphics.Insets bars = ins.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.ime()
                        | android.view.WindowInsets.Type.displayCutout());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return android.view.WindowInsets.CONSUMED;
            });
        }
        setContentView(frame);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        web.addJavascriptInterface(new Bridge(this), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView v, String url) {
                loaded = true;
                if (pendingJs != null) { v.evaluateJavascript(pendingJs, null); pendingJs = null; }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if ("file".equals(u.getScheme())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) {}
                return true;
            }
        });
        loadPage();
        Updater.check(this, this::onNewPage);
        PrayerVideos.refreshAsync(this);

        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        final Context appCtx = getApplicationContext();
        new Thread(() -> { try { Scheduler.scheduleAll(appCtx); } catch (Exception ignored) {} }).start();
        handle(getIntent());
    }

    private void loadPage() {
        loaded = false;
        web.loadDataWithBaseURL("file:///android_asset/", Updater.currentPage(this), "text/html", "utf-8", null);
    }

    /** A newer page was downloaded: show it right away unless a dialog is open; otherwise on next resume. */
    private boolean pageWaiting = false;
    private void onNewPage() {
        if (!loaded) { loadPage(); return; }
        web.evaluateJavascript("(function(){var d=document.getElementById('dlg');return d&&d.classList.contains('on')?1:0})()",
                v -> { if ("1".equals(v)) pageWaiting = true; else loadPage(); });
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        handle(i);
    }

    private void handle(Intent i) {
        if (i == null) return;
        String kind = i.getStringExtra("kind");
        if (kind == null) return;
        String id = i.getStringExtra("id");
        String js = "window.openFromNotif&&openFromNotif('" + kind.replaceAll("[^a-z]", "") + "','" +
                (id == null ? "" : id.replaceAll("[^A-Za-z0-9_-]", "")) + "')";
        i.removeExtra("kind");
        if (loaded) web.evaluateJavascript(js, null); else pendingJs = js;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pageWaiting) { pageWaiting = false; loadPage(); }
        else if (loaded) web.evaluateJavascript("window.render&&render()", null);
        Updater.check(this, this::onNewPage);
        if (compassOn) registerCompass();
    }

    /* ---------- القبلة: compass + location ---------- */
    private SensorManager sm;
    private SensorEventListener sl;
    private boolean compassOn = false;
    private final float[] rot = new float[9], ori = new float[3];
    private long lastSend = 0;
    private float declination = 0;
    private int acc = 3;

    private void js(String code) {
        runOnUiThread(() -> { if (loaded && web != null) web.evaluateJavascript(code, null); });
    }

    void startCompass() {
        runOnUiThread(() -> { compassOn = true; registerCompass(); requestLocation(); });
    }

    void stopCompass() {
        runOnUiThread(() -> { compassOn = false; unregisterCompass(); });
    }

    private final SensorEventListener magAcc = new SensorEventListener() {
        @Override public void onSensorChanged(SensorEvent e) { acc = e.accuracy; }
        @Override public void onAccuracyChanged(Sensor s, int a) { acc = a; }
    };

    private void registerCompass() {
        if (sl != null) return;
        if (sm == null) sm = (SensorManager) getSystemService(SENSOR_SERVICE);
        Sensor rv = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        if (rv == null) { js("window.onHeadingError&&onHeadingError('no_sensor')"); return; }
        sl = new SensorEventListener() {
            @Override public void onSensorChanged(SensorEvent e) {
                SensorManager.getRotationMatrixFromVector(rot, e.values);
                SensorManager.getOrientation(rot, ori);
                float az = (float) Math.toDegrees(ori[0]);
                az = ((az + declination) % 360 + 360) % 360;
                long now = SystemClock.uptimeMillis();
                if (now - lastSend < 70) return;
                lastSend = now;
                js("window.onHeading&&onHeading(" + String.format(java.util.Locale.US, "%.1f", az) + "," + acc + ")");
            }
            @Override public void onAccuracyChanged(Sensor s, int a) {}
        };
        sm.registerListener(sl, rv, SensorManager.SENSOR_DELAY_UI);
        Sensor mag = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        if (mag != null) sm.registerListener(magAcc, mag, SensorManager.SENSOR_DELAY_NORMAL);
    }

    private void unregisterCompass() {
        if (sm != null) {
            if (sl != null) sm.unregisterListener(sl);
            sm.unregisterListener(magAcc);
        }
        sl = null;
    }

    private void requestLocation() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
                checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 2);
            return;
        }
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        Location best = null;
        for (String p : lm.getProviders(true)) {
            try {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            } catch (SecurityException ignored) {}
        }
        if (best != null) onLoc(best);
        String prov = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER
                : lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ? LocationManager.GPS_PROVIDER : null;
        if (prov == null) {
            if (best == null) js("window.onQiblaLocError&&onQiblaLocError('off')");
            return;
        }
        try {
            lm.requestSingleUpdate(prov, new LocationListener() {
                @Override public void onLocationChanged(Location l) { onLoc(l); }
                @Override public void onStatusChanged(String p, int s, Bundle x) {}
                @Override public void onProviderEnabled(String p) {}
                @Override public void onProviderDisabled(String p) {}
            }, Looper.getMainLooper());
        } catch (SecurityException ignored) {}
    }

    private void onLoc(Location l) {
        GeomagneticField g = new GeomagneticField((float) l.getLatitude(), (float) l.getLongitude(),
                (float) l.getAltitude(), System.currentTimeMillis());
        declination = g.getDeclination();
        Store.p(this).edit().putString("qloc", l.getLatitude() + "," + l.getLongitude()).apply();
        js(String.format(java.util.Locale.US, "window.onQiblaLoc&&onQiblaLoc(%.5f,%.5f)", l.getLatitude(), l.getLongitude()));
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code != 2) return;
        boolean ok = false;
        for (int r : res) if (r == PackageManager.PERMISSION_GRANTED) ok = true;
        if (ok) requestLocation(); else js("window.onQiblaLocError&&onQiblaLocError('denied')");
    }

    @Override
    protected void onPause() {
        super.onPause();
        unregisterCompass();
    }

    @Override
    protected void onDestroy() {
        unregisterCompass();
        if (current == this) current = null;
        super.onDestroy();
    }

    /* ---------- السبحة: العدّ بأزرار الصوت ---------- */
    static volatile boolean tasbihKeys = false;

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        if (tasbihKeys && loaded && (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) js("window.tbTap&&tbTap('key')");
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("(function(){var d=document.getElementById('dlg');if(d&&d.classList.contains('on')){d.classList.remove('on');return 1}return 0})()",
                v -> { if (!"1".equals(v)) MainActivity.super.onBackPressed(); });
    }

    /* ---------- نسخة احتياطية: حفظ واسترجاع ملف ---------- */
    private static final int REQ_BK_SAVE = 7101, REQ_BK_OPEN = 7102, REQ_ADHAN = 7103, REQ_FONT = 7104;
    private String backupOut;

    void saveBackup(String json) {
        runOnUiThread(() -> {
            backupOut = json;
            String day = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date());
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/json");
            i.putExtra(Intent.EXTRA_TITLE, "bousla-backup-" + day + ".json");
            try { startActivityForResult(i, REQ_BK_SAVE); }
            catch (Exception e) { backupOut = null; js("window.backupDone&&backupDone(0)"); }
        });
    }

    void pickBackup() {
        runOnUiThread(() -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            try { startActivityForResult(i, REQ_BK_OPEN); } catch (Exception ignored) {}
        });
    }

    private String adhanSlot = "";
    void pickAdhan(String slot) {
        adhanSlot = slot == null ? "" : slot.replaceAll("[^a-z]", "");
        runOnUiThread(() -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("audio/*");
            try { startActivityForResult(i, REQ_ADHAN); } catch (Exception ignored) {}
        });
    }

    void pickFont() {
        runOnUiThread(() -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            try { startActivityForResult(i, REQ_FONT); } catch (Exception ignored) {}
        });
    }

    void reloadPage() {
        runOnUiThread(() -> { loadPage(); Scheduler.scheduleAll(this); });
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        Uri u = (res == RESULT_OK && data != null) ? data.getData() : null;
        if (req == REQ_BK_SAVE) {
            String out = backupOut; backupOut = null;
            if (u == null || out == null) return;
            try (OutputStream os = getContentResolver().openOutputStream(u)) {
                os.write(out.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                js("window.backupDone&&backupDone(1)");
            } catch (Exception e) { js("window.backupDone&&backupDone(0)"); }
        } else if (req == REQ_FONT) {
            if (u == null) return;
            new Thread(() -> {
                String name = "خط من الهاتف";
                try (android.database.Cursor cu = getContentResolver().query(u, null, null, null, null)) {
                    if (cu != null && cu.moveToFirst()) {
                        int ix = cu.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                        if (ix >= 0) name = cu.getString(ix);
                    }
                } catch (Exception ignored) {}
                java.io.File tmp = new java.io.File(getFilesDir(), "wfont.tmp"), dst = new java.io.File(getFilesDir(), "wfont");
                boolean ok = false;
                try (InputStream is = getContentResolver().openInputStream(u); OutputStream os = new java.io.FileOutputStream(tmp)) {
                    byte[] b = new byte[65536]; int n; long tot = 0;
                    while ((n = is.read(b)) > 0) { os.write(b, 0, n); tot += n; if (tot > 20L * 1024 * 1024) throw new Exception("big"); }
                    android.graphics.Typeface tf = android.graphics.Typeface.createFromFile(tmp);
                    ok = tf != null && tf != android.graphics.Typeface.DEFAULT;
                } catch (Exception e) { ok = false; }
                if (ok) { dst.delete(); ok = tmp.renameTo(dst); } else tmp.delete();
                if (ok) { Store.p(this).edit().putString("wfont", name).apply(); Widgets.resetFonts(); Widgets.updateAll(this); }
                js("window.fontPicked&&fontPicked(" + (ok ? org.json.JSONObject.quote(name) : "null") + ")");
            }).start();
        } else if (req == REQ_ADHAN) {
            if (u == null) return;
            final String slot = adhanSlot;
            new Thread(() -> {
                String name = "أذان من الهاتف";
                try (android.database.Cursor cu = getContentResolver().query(u, null, null, null, null)) {
                    if (cu != null && cu.moveToFirst()) {
                        int ix = cu.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                        if (ix >= 0) name = cu.getString(ix);
                    }
                } catch (Exception ignored) {}
                boolean ok = false;
                java.io.File tmp = new java.io.File(getFilesDir(), "adhan_custom.tmp");
                try (InputStream is = getContentResolver().openInputStream(u);
                     OutputStream os = new java.io.FileOutputStream(tmp)) {
                    byte[] b = new byte[65536]; int n; long tot = 0;
                    while ((n = is.read(b)) > 0) { os.write(b, 0, n); tot += n; if (tot > 30L * 1024 * 1024) throw new Exception("big"); }
                    ok = tot > 1000;
                } catch (Exception e) { ok = false; }
                java.io.File dst = new java.io.File(getFilesDir(), slot.isEmpty() ? "adhan_custom" : "adhan_custom_" + slot);
                if (ok) { dst.delete(); ok = tmp.renameTo(dst); }
                else tmp.delete();
                if (ok) Store.p(this).edit().putString(slot.isEmpty() ? "customAdhan" : "customAdhan_" + slot, name).apply();
                js("window.adhanPicked&&adhanPicked(" + (ok ? org.json.JSONObject.quote(name) : "null") + "," + org.json.JSONObject.quote(slot) + ")");
            }).start();
        } else if (req == REQ_BK_OPEN) {
            if (u == null) return;
            try (InputStream is = getContentResolver().openInputStream(u)) {
                String txt = new String(Updater.readAll(is), java.nio.charset.StandardCharsets.UTF_8);
                js("window.backupGot&&backupGot(" + org.json.JSONObject.quote(txt) + ")");
            } catch (Exception e) { js("window.backupGot&&backupGot('')"); }
        }
    }

    /** Called after a new version number was fetched: ask for the update right away. */
    static void askUpdate() {
        MainActivity a = current;
        if (a != null) a.js("window.apkPrompt&&apkPrompt()");
    }
}
