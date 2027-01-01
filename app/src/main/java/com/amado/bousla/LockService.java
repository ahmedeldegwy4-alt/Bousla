package com.amado.bousla;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;

/** Keeps the chosen apps closed from the adhan until the lock time ends or the user confirms the prayer. */
public class LockService extends Service {
    static final String CH = "bousla_lock";
    static final int NOTIF = 7994;
    static volatile boolean running = false;
    private final Handler h = new Handler(Looper.getMainLooper());
    private Set<String> apps = new HashSet<>();
    private String lastShown = "";
    private long lastShownAt = 0;

    static JSONObject cfg(Context c) {
        try { return new JSONObject(Store.p(c).getString("lock", "{}")); } catch (Exception e) { return new JSONObject(); }
    }

    static boolean hasUsage(Context c) {
        try {
            android.app.AppOpsManager ao = (android.app.AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
            int m = Build.VERSION.SDK_INT >= 29
                    ? ao.unsafeCheckOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), c.getPackageName())
                    : ao.checkOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), c.getPackageName());
            return m == android.app.AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) { return false; }
    }

    static boolean hasOverlay(Context c) {
        return Build.VERSION.SDK_INT < 23 || android.provider.Settings.canDrawOverlays(c);
    }

    /** Called at prayer time (or for a test): lock for the configured minutes. */
    static void begin(Context c, String key, String title, int minutes) {
        JSONObject a = cfg(c);
        if (minutes <= 0) minutes = a.optInt("min", 20);
        if (minutes <= 0) minutes = 20;
        long until = System.currentTimeMillis() + minutes * 60000L;
        Store.p(c).edit().putLong("lockUntil", until).putString("lockTitle", title == null ? "" : title).apply();
        Intent i = new Intent(c, LockService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        } catch (Exception ignored) {}
    }

    static void unlock(Context c) {
        Store.p(c).edit().putLong("lockUntil", 0).apply();
        c.stopService(new Intent(c, LockService.class));
    }

    static boolean active(Context c) { return System.currentTimeMillis() < Store.p(c).getLong("lockUntil", 0); }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH) == null) {
            NotificationChannel ch = new NotificationChannel(CH, "قفل التطبيقات وقت الصلاة", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("يظهر أثناء قفل التطبيقات المختارة وقت الصلاة");
            nm.createNotificationChannel(ch);
        }
        Intent un = new Intent(this, LockActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(this, 44, un, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String title = Store.p(this).getString("lockTitle", "");
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_stat).setContentTitle("🔒 وقت صلاة" + (title.isEmpty() ? "" : " " + title))
                .setContentText("التطبيقات المختارة مقفلة حتى تصلّي").setOngoing(true).setContentIntent(pi);
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIF, b.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(NOTIF, b.build());
        } catch (Exception e) { stopSelf(); return START_NOT_STICKY; }

        apps.clear();
        JSONArray arr = cfg(this).optJSONArray("apps");
        if (arr != null) for (int k = 0; k < arr.length(); k++) apps.add(arr.optString(k));
        if (apps.isEmpty() || !active(this)) { stopSelf(); return START_NOT_STICKY; }
        running = true;
        h.removeCallbacks(tick);
        h.post(tick);
        return START_STICKY;
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!active(LockService.this)) { stopSelf(); return; }
            String fg = foreground();
            if (fg != null && apps.contains(fg)) {
                long now = System.currentTimeMillis();
                if (!fg.equals(lastShown) || now - lastShownAt > 1500 || !LockActivity.visible) {
                    lastShown = fg; lastShownAt = now;
                    Intent i = new Intent(LockService.this, LockActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            .putExtra("pkg", fg);
                    try { startActivity(i); } catch (Exception ignored) {}
                }
            }
            h.postDelayed(this, 700);
        }
    };

    private String lastFg = null;

    /** The app that most recently came to the front. */
    private String foreground() {
        try {
            UsageStatsManager um = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
            long now = System.currentTimeMillis();
            UsageEvents ev = um.queryEvents(now - 10000, now);
            UsageEvents.Event e = new UsageEvents.Event();
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e);
                int t = e.getEventType();
                if (t == UsageEvents.Event.MOVE_TO_FOREGROUND || (Build.VERSION.SDK_INT >= 29 && t == UsageEvents.Event.ACTIVITY_RESUMED))
                    lastFg = e.getPackageName();
            }
        } catch (Exception ignored) {}
        return lastFg;
    }

    @Override
    public void onDestroy() {
        running = false;
        h.removeCallbacks(tick);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
