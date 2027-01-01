package com.amado.bousla;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.Manifest;
import android.app.NotificationManager;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.net.Uri;
import android.os.Build;
import android.webkit.JavascriptInterface;
import android.os.VibrationEffect;
import android.os.Vibrator;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/** Called from the page's JavaScript as window.Android. */
public class Bridge {
    private final Context c;

    Bridge(Context c) { this.c = c.getApplicationContext(); }

    @JavascriptInterface
    public void setSchedule(String json) {
        SharedPreferences p = Store.p(c);
        if (json == null || json.equals(p.getString("sched", ""))) return;
        p.edit().putString("sched", json).commit();
        Scheduler.scheduleAll(c);
    }

    /** السبحة: اهتزاز قصير أو نمط (مثلاً "60,40,60"). */
    @JavascriptInterface
    public void vibrate(String pattern) {
        try {
            Vibrator v = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null || !v.hasVibrator()) return;
            String[] parts = (pattern == null ? "15" : pattern).split(",");
            if (parts.length == 1) {
                long ms = Math.max(5, Math.min(400, Long.parseLong(parts[0].trim())));
                if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)); else v.vibrate(ms);
            } else {
                long[] pat = new long[parts.length + 1];
                for (int i = 0; i < parts.length; i++) pat[i + 1] = Math.max(0, Math.min(400, Long.parseLong(parts[i].trim())));
                if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(pat, -1)); else v.vibrate(pat, -1);
            }
        } catch (Exception ignored) {}
    }

    /** السبحة: تشغيل/إيقاف العدّ بأزرار الصوت (يعمل والتطبيق مفتوح على شاشة السبحة فقط). */
    @JavascriptInterface
    public void setTasbihKeys(boolean on) { MainActivity.tasbihKeys = on; }

    /** تحدّي ٥٠ يوم: اليوم اتكمّل (لا داعي للتذكير). */
    @JavascriptInterface
    public void setTasbihDone(String day) { Store.p(c).edit().putString("tbDone", day == null ? "" : day).apply(); }

    @JavascriptInterface
    public void setTasbihNotif(boolean on) { Store.p(c).edit().putBoolean("tbOff", !on).apply(); }

    @JavascriptInterface
    public boolean getTasbihNotif() { return !Store.p(c).getBoolean("tbOff", false); }

    @JavascriptInterface
    public void setStatus(String json) {
        if (json == null) return;
        Store.p(c).edit().putString("status", json).apply();
        Widgets.updateAll(c);
    }

    /** The user's data lives in the app's own storage, so page updates never touch it. */
    @JavascriptInterface
    public synchronized String loadData() {
        try {
            File f = new File(c.getFilesDir(), "data.json");
            if (!f.exists()) return "";
            return new String(Updater.Files.read(f), StandardCharsets.UTF_8);
        } catch (Exception e) { return ""; }
    }

    @JavascriptInterface
    public synchronized void saveData(String json) {
        if (json == null || json.length() < 2) return;
        try {
            File tmp = new File(c.getFilesDir(), "data.tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) { out.write(json.getBytes(StandardCharsets.UTF_8)); }
            tmp.renameTo(new File(c.getFilesDir(), "data.json"));
        } catch (Exception ignored) {}
    }

    @JavascriptInterface
    public int getAppVersion() {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? (int) pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception e) { return 0; }
    }

    @JavascriptInterface
    public int getApkUpdate() { return BuildConfig.PLAY ? 0 : Store.p(c).getInt("remoteApk", 0); }

    /** Posts a test notification now (delaySec <= 0) or after delaySec seconds. */
    @JavascriptInterface
    public String testNotification(int delaySec) {
        boolean allowed = Build.VERSION.SDK_INT < 33 ||
                c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (!allowed || !nm.areNotificationsEnabled()) {
            try {
                Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                i.putExtra(Settings.EXTRA_APP_PACKAGE, c.getPackageName());
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(i);
            } catch (Exception ignored) {}
            return "no_permission";
        }
        Intent i = Scheduler.alarmIntent(c, "test", "", "", 0, 0, false);
        i.putExtra("code", 900010);
        if (delaySec <= 0) new AlarmReceiver().onReceive(c, i);
        else Scheduler.setAt(c, 900010, i, System.currentTimeMillis() + delaySec * 1000L);
        return "ok";
    }

    @JavascriptInterface
    public void qiblaStart() { MainActivity a = MainActivity.current; if (a != null) a.startCompass(); }

    @JavascriptInterface
    public void qiblaStop() { MainActivity a = MainActivity.current; if (a != null) a.stopCompass(); }

    @JavascriptInterface
    public String getQiblaLoc() { return Store.p(c).getString("qloc", ""); }

    @JavascriptInterface
    public void openLocationSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Exception ignored) {}
    }

    @JavascriptInterface
    public void updateApk() {
        if (BuildConfig.PLAY) { openStore(); return; }
        MainActivity a = MainActivity.current;
        if (a != null) a.runOnUiThread(() -> Installer.start(a));
    }

    @JavascriptInterface
    public String updateState() { return Installer.state + "|" + Installer.progress; }

    @JavascriptInterface
    public void radioQueue(String urls, String names) {
        if (urls == null || names == null || !urls.startsWith("https://")) return;
        Intent s = new Intent(c, RadioService.class).putExtra("qUrls", urls).putExtra("qNames", names);
        RadioService.state = "buffering";
        try { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(s); else c.startService(s); } catch (Exception e) { RadioService.state = "error"; }
    }

    @JavascriptInterface
    public void radioPlay(String url, String name) {
        if (url == null || !url.startsWith("https://")) return;
        Intent s = new Intent(c, RadioService.class).putExtra("url", url).putExtra("name", name);
        RadioService.state = "buffering";
        try { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(s); else c.startService(s); } catch (Exception e) { RadioService.state = "error"; }
    }

    @JavascriptInterface
    public void radioStop() { if (!"stopped".equals(RadioService.state)) c.startService(new Intent(c, RadioService.class).setAction("stop")); RadioService.state = "stopped"; }

    @JavascriptInterface
    public String radioState() { return RadioService.state + "|" + RadioService.station + "|" + RadioService.stopAt; }

    @JavascriptInterface
    public void radioSleep(int min) { if (!"stopped".equals(RadioService.state)) c.startService(new Intent(c, RadioService.class).setAction("sleep").putExtra("min", min)); }

    @JavascriptInterface
    public void setAdhan(String json) {
        SharedPreferences p = Store.p(c);
        if (json == null || json.equals(p.getString("adhan", ""))) return;
        p.edit().putString("adhan", json).commit();
        Scheduler.scheduleAdhan(c);
        Widgets.updateAll(c);
    }

    @JavascriptInterface
    public void testAdhan(String sheikh) {
        Intent s = new Intent(c, AdhanService.class);
        s.putExtra("prayer", "(تجربة)");
        s.putExtra("sheikh", sheikh);
        try { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(s); else c.startService(s); } catch (Exception ignored) {}
    }

    @JavascriptInterface
    public void stopAdhan() { c.startService(new Intent(c, AdhanService.class).setAction("stop")); }

    @JavascriptInterface
    public void setWisdom(String json) {
        SharedPreferences p = Store.p(c);
        if (json == null || json.equals(p.getString("wisdom", ""))) return;
        p.edit().putString("wisdom", json).commit();
        Scheduler.scheduleWisdom(c);
        Widgets.updateAll(c);
    }

    @JavascriptInterface
    public void testWisdom() { AlarmReceiver.notifyWisdom(c); }

    @JavascriptInterface
    public void setDhikr(String json) {
        SharedPreferences p = Store.p(c);
        if (json == null || json.equals(p.getString("dhikr", ""))) return;
        p.edit().putString("dhikr", json).commit();
        Scheduler.scheduleDhikr(c);
    }

    @JavascriptInterface
    public void testDhikr() {
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
            String[] ph = AlarmReceiver.nextDhikr(c);
            if (ph == null) return;
            if (AlarmReceiver.notifyDhikr(c, ph[0]) && Speaker.enabled(c)) Speaker.say(c, ph[1], ph[0], null);
        });
    }

    @JavascriptInterface
    public void setSpeak(boolean on) { Store.p(c).edit().putBoolean("speak", on).apply(); }

    @JavascriptInterface
    public boolean getSpeak() { return Speaker.enabled(c); }

    @JavascriptInterface
    public void setGap(int minutes) { Store.p(c).edit().putInt("gap", Math.max(0, Math.min(60, minutes))).apply(); }

    @JavascriptInterface
    public void setFlip(boolean on) { Store.p(c).edit().putBoolean("flip", on).apply(); }

    @JavascriptInterface
    public boolean getFlip() { return CallGuard.flipEnabled(c); }

    @JavascriptInterface
    public int getGap() { return Store.p(c).getInt("gap", 10); }

    @JavascriptInterface
    public void testSpeak() {
        Store.p(c).edit().putString("ttsStatus", "pending").apply();
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() ->
                Speaker.say(c, "test", "بوصلة قلبك. التنبيهات الناطقة تعمل، والحمد لله.", null));
    }

    @JavascriptInterface
    public String getTtsStatus() { return Store.p(c).getString("ttsStatus", ""); }

    @JavascriptInterface
    public void openTtsSettings() {
        try {
            Intent i = new Intent("com.android.settings.TTS_SETTINGS");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Exception e) {
            try {
                Intent i = new Intent(android.speech.tts.TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(i);
            } catch (Exception ignored) {}
        }
    }

    @JavascriptInterface
    public void openUrl(String url) {
        if (url == null || !url.startsWith("https://")) return;
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { c.startActivity(i); } catch (Exception ignored) {}
    }

    /* ---------- نسخة احتياطية ---------- */
    private static final String[] BK_PREFS = {"gap", "flip", "speak"};

    @JavascriptInterface
    public void backupExport(String ls) {
        MainActivity a = MainActivity.current;
        if (a == null) return;
        try {
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("bousla", 1);
            o.put("t", System.currentTimeMillis());
            o.put("app", loadData());
            org.json.JSONObject p = new org.json.JSONObject();
            java.util.Map<String, ?> all = Store.p(c).getAll();
            for (String k : BK_PREFS) if (all.containsKey(k)) p.put(k, all.get(k));
            o.put("prefs", p);
            o.put("ls", new org.json.JSONObject(ls == null || ls.isEmpty() ? "{}" : ls));
            a.saveBackup(o.toString());
        } catch (Exception ignored) {}
    }

    @JavascriptInterface
    public void backupImport() {
        MainActivity a = MainActivity.current;
        if (a != null) a.pickBackup();
    }

    @JavascriptInterface
    public boolean backupApply(String json) {
        try {
            org.json.JSONObject o = new org.json.JSONObject(json);
            if (o.optInt("bousla", 0) < 1) return false;
            String app = o.optString("app", "");
            org.json.JSONObject d = new org.json.JSONObject(app);
            if (!d.has("settings")) return false;
            saveData(app);
            org.json.JSONObject p = o.optJSONObject("prefs");
            if (p != null) {
                SharedPreferences.Editor e = Store.p(c).edit();
                for (String k : BK_PREFS) {
                    if (!p.has(k)) continue;
                    Object v = p.get(k);
                    if (v instanceof Boolean) e.putBoolean(k, (Boolean) v);
                    else if (v instanceof Number) e.putInt(k, ((Number) v).intValue());
                    else if (v instanceof String) e.putString(k, (String) v);
                }
                e.apply();
            }
            return true;
        } catch (Exception e) { return false; }
    }

    @JavascriptInterface
    public void reloadPage() {
        MainActivity a = MainActivity.current;
        if (a != null) a.reloadPage();
    }

    /* ---------- المناسبات الدينية + المنبّه بملء الشاشة ---------- */
    @JavascriptInterface public boolean getOcc() { return Occasions.enabled(c); }
    @JavascriptInterface public void setOcc(boolean on) { Store.p(c).edit().putBoolean("occOn", on).apply(); }
    @JavascriptInterface public void testOcc() { Occasions.check(c, true); }
    @JavascriptInterface public String occData() { return Occasions.data(c); }
    @JavascriptInterface public boolean isPlay() { return BuildConfig.PLAY; }
    @JavascriptInterface public void openStore() {
        try { c.startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=" + c.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (Exception e) {
            try { c.startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://play.google.com/store/apps/details?id=" + c.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {}
        }
    }
    /* ---------- قفل التطبيقات وقت الصلاة ---------- */
    @JavascriptInterface public String getLock() { return LockService.cfg(c).toString(); }
    @JavascriptInterface public void setLock(String json) {
        try { new org.json.JSONObject(json); Store.p(c).edit().putString("lock", json).apply(); Scheduler.scheduleLock(c); } catch (Exception ignored) {}
    }
    @JavascriptInterface public boolean lockHasUsage() { return LockService.hasUsage(c); }
    @JavascriptInterface public boolean lockHasOverlay() { return LockService.hasOverlay(c); }
    @JavascriptInterface public void lockOpenUsage() {
        try { c.startActivity(new Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {}
    }
    @JavascriptInterface public void lockOpenOverlay() {
        if (Build.VERSION.SDK_INT < 23) return;
        try { c.startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:" + c.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (Exception e) { try { c.startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {} }
    }
    @JavascriptInterface public void lockTest() { if (BuildConfig.PLAY) return; LockService.begin(c, "test", "(تجربة)", 1); }
    @JavascriptInterface public void lockStop() { LockService.unlock(c); }
    @JavascriptInterface public boolean lockActive() { return !BuildConfig.PLAY && LockService.active(c); }
    /** Launchable apps on the phone: [{p: package, n: name}], sorted by name. */
    @JavascriptInterface public String listApps() {
        org.json.JSONArray a = new org.json.JSONArray();
        try {
            android.content.pm.PackageManager pm = c.getPackageManager();
            Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            java.util.List<android.content.pm.ResolveInfo> l = pm.queryIntentActivities(q, 0);
            java.util.TreeMap<String, String> m = new java.util.TreeMap<>();
            for (android.content.pm.ResolveInfo r : l) {
                String p = r.activityInfo.packageName;
                if (p.equals(c.getPackageName())) continue;
                m.put(String.valueOf(r.loadLabel(pm)) + "\t" + p, p);
            }
            for (java.util.Map.Entry<String, String> e : m.entrySet())
                a.put(new org.json.JSONObject().put("p", e.getValue()).put("n", e.getKey().split("\t")[0]));
        } catch (Exception ignored) {}
        return a.toString();
    }
    @JavascriptInterface public void pickFont() { MainActivity a = MainActivity.current; if (a != null) a.pickFont(); }
    @JavascriptInterface public String getWidgetFont() { return new java.io.File(c.getFilesDir(), "wfont").exists() ? Store.p(c).getString("wfont", "خط من الهاتف") : ""; }
    @JavascriptInterface public void resetWidgetFont() { new java.io.File(c.getFilesDir(), "wfont").delete(); Store.p(c).edit().remove("wfont").apply(); Widgets.resetFonts(); Widgets.updateAll(c); }
    @JavascriptInterface public void pickAdhan() { MainActivity a = MainActivity.current; if (a != null) a.pickAdhan(""); }
    @JavascriptInterface public void pickAdhanFor(String slot) { MainActivity a = MainActivity.current; if (a != null) a.pickAdhan(slot); }
    @JavascriptInterface public String getCustomAdhanFor(String slot) {
        String sl = slot == null ? "" : slot.replaceAll("[^a-z]", "");
        java.io.File f = new java.io.File(c.getFilesDir(), "adhan_custom_" + sl);
        return f.exists() && f.length() > 0 ? Store.p(c).getString("customAdhan_" + sl, "ملف") : "";
    }
    @JavascriptInterface public String getCustomAdhan() {
        java.io.File f = new java.io.File(c.getFilesDir(), "adhan_custom");
        return f.exists() && f.length() > 0 ? Store.p(c).getString("customAdhan", "أذان من الهاتف") : "";
    }
    @JavascriptInterface public String getMaker() { return (Build.MANUFACTURER + " " + Build.MODEL).toLowerCase(java.util.Locale.ROOT); }
    @JavascriptInterface
    public boolean canExact() {
        if (Build.VERSION.SDK_INT < 31) return true;
        android.app.AlarmManager am = (android.app.AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        return am != null && am.canScheduleExactAlarms();
    }
    @JavascriptInterface
    public void askExact() {
        if (Build.VERSION.SDK_INT < 31) return;
        try {
            Intent i = new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:" + c.getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Exception e) {
            try { Intent i = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + c.getPackageName())); i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(i); } catch (Exception ignored) {}
        }
    }
    @JavascriptInterface
    public boolean isBatteryFree() {
        if (Build.VERSION.SDK_INT < 23) return true;
        android.os.PowerManager pm = (android.os.PowerManager) c.getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(c.getPackageName());
    }
    @JavascriptInterface
    public void askBattery() {
        if (Build.VERSION.SDK_INT < 23) return;
        try {
            if (BuildConfig.PLAY) throw new Exception("play");
            c.startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    android.net.Uri.parse("package:" + c.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            try { c.startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {}
        }
    }
    /** Phone-maker auto-start screens (Infinix/Tecno/itel, Xiaomi, Oppo/Realme, Vivo, Huawei); falls back to app info. */
    @JavascriptInterface
    public void openAutostart() {
        String[][] cs = {
                {"com.transsion.phonemaster", "com.cyin.himgr.autostart.AutoStartActivity"},
                {"com.transsion.phonemaster", "com.cyin.himgr.applicationmanager.view.activities.AppManagerActivity"},
                {"com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"},
                {"com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"},
                {"com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"},
                {"com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"},
                {"com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"}};
        for (String[] x : cs) {
            try {
                Intent i = new Intent().setComponent(new android.content.ComponentName(x[0], x[1])).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(i); return;
            } catch (Exception ignored) {}
        }
        try {
            c.startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + c.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) {}
    }
    @JavascriptInterface
    public void shareText(String text) {
        Intent s = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                .putExtra(Intent.EXTRA_SUBJECT, "بوصلة قلبك");
        Intent ch = Intent.createChooser(s, "شارك «بوصلة قلبك»").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { c.startActivity(ch); } catch (Exception ignored) {}
    }
    @JavascriptInterface public int getWidgetAlpha() { return Store.p(c).getInt("wAlpha", 100); }
    @JavascriptInterface public void setWidgetAlpha(int a) { Store.p(c).edit().putInt("wAlpha", a).commit(); try { Widgets.updateAll(c); } catch (Exception ignored) {} }
    @JavascriptInterface public boolean getPrayVid() { return PrayerVideos.enabled(c); }
    @JavascriptInterface public void setPrayVid(boolean on) { PrayerVideos.setEnabled(c, on); if (on) PrayerVideos.refreshAsync(c); }
    @JavascriptInterface public void testPrayVid() {
        new Thread(() -> {
            try { PrayerVideos.refresh(c, true); } catch (Exception ignored) {}
            AlarmReceiver.notifyPre(c, "الظهر", 10, "dhuhr", true);
        }).start();
    }
    @JavascriptInterface public boolean getAdhanScreen() { return Store.p(c).getBoolean("adhanScreen", true); }
    @JavascriptInterface public void setAdhanScreen(boolean on) { Store.p(c).edit().putBoolean("adhanScreen", on).apply(); }

    @JavascriptInterface
    public boolean canFullScreen() {
        if (android.os.Build.VERSION.SDK_INT < 34) return true;
        android.app.NotificationManager nm = (android.app.NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        return nm.canUseFullScreenIntent();
    }

    @JavascriptInterface
    public void openFullScreen() {
        if (android.os.Build.VERSION.SDK_INT < 34) return;
        try {
            Intent i = new Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                    android.net.Uri.parse("package:" + c.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Exception e) {
            try { c.startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, c.getPackageName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {}
        }
    }
}
