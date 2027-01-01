package com.amado.bousla;

import android.os.Looper;

import android.os.Handler;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

public class AlarmReceiver extends BroadcastReceiver {
    static final String CH = "bousla_reminders";

    static void ensureChannel(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm.getNotificationChannel(CH) == null) {
                NotificationChannel ch = new NotificationChannel(CH, "تذكيرات البوصلة", NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription("تذكير بالأعمال والمتابعة والمحاسبة");
                ch.enableVibration(true);
                nm.createNotificationChannel(ch);
            }
        }
    }

    @Override
    public void onReceive(Context c, Intent in) {
        String kind = in.getStringExtra("kind");
        if (kind == null) return;
        String id = in.getStringExtra("id");
        String title = in.getStringExtra("title");
        int code = in.getIntExtra("code", 0);

        if ("snooze".equals(kind)) {
            Speaker.stopAll();
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            nm.cancel(in.getIntExtra("notif", 0));
            Intent again = Scheduler.alarmIntent(c, in.getStringExtra("orig"), id, title, 0, 0, false);
            int sc = 600000 + (code % 100000);
            again.putExtra("code", sc);
            Scheduler.setAt(c, sc, again, System.currentTimeMillis() + 30 * 60 * 1000L);
            return;
        }

        if ("widget".equals(kind)) { Widgets.updateAll(c); return; }
        if ("wdate".equals(kind)) {
            Scheduler.setDaily(c, Scheduler.CODE_WDATE, "wdate", "", "", 0, 1);
            Widgets.updateDate(c);
            return;
        }
        if ("hush".equals(kind)) { Speaker.stopAll(); return; }

        if ("lock".equals(kind)) {
            long when = in.getLongExtra("when", 0);
            Scheduler.scheduleLock(c);
            if (when > 0 && System.currentTimeMillis() - when > 15 * 60 * 1000L) return;
            if (!BuildConfig.PLAY) LockService.begin(c, in.getStringExtra("id"), in.getStringExtra("title"), 0);
            return;
        }

        if ("adhan".equals(kind)) {
            long when = in.getLongExtra("when", 0);
            Scheduler.scheduleAdhan(c);
            // skip a stale alarm (e.g. phone was off at prayer time)
            if (when > 0 && System.currentTimeMillis() - when > 10 * 60 * 1000L) return;
            long w0 = when > 0 ? when : System.currentTimeMillis();
            if (alreadyDone(c, "adhanDone", id, w0)) return;
            setDone(c, "adhanDone", id, w0);
            startAdhan(c, title, id);
            mark(c);
            return;
        }

        if ("updcheck".equals(kind)) {
            Scheduler.scheduleUpd(c);
            final PendingResult pr = goAsync();
            new Thread(() -> {
                try { checkUpdate(c); } catch (Exception ignored) {}
                try { pr.finish(); } catch (Exception ignored) {}
            }).start();
            return;
        }

        if ("wake".equals(kind)) {
            long when = in.getLongExtra("when", 0);
            if (!in.getBooleanExtra("snoozed", false)) Scheduler.scheduleWake(c);
            if (when > 0 && System.currentTimeMillis() - when > 10 * 60 * 1000L) return;
            Intent w = new Intent(c, WakeService.class).putExtra("id", id).putExtra("title", title);
            try { if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(w); else c.startService(w); } catch (Exception ignored) {}
            mark(c);
            return;
        }

        if ("preadhan".equals(kind)) {
            long when = in.getLongExtra("when", 0);
            Scheduler.schedulePre(c);
            if (when > 0 && System.currentTimeMillis() - when > 5 * 60 * 1000L) return;
            long w1 = when > 0 ? when : System.currentTimeMillis();
            if (alreadyDone(c, "preDone", id, w1)) return;
            setDone(c, "preDone", id, w1);
            String nm = title == null ? "" : title;
            String say = "اقترب وقت صلاة " + nm + ".";
            if (notifyPre(c, nm, in.getIntExtra("pre", 10), id)) {
                PrayerVideos.refreshAsync(c);
                mark(c);
                if (Speaker.enabled(c)) Speaker.say(c, "pre_" + id, say, goAsync());
            }
            return;
        }

        if ("occasion".equals(kind)) {
            if (in.getBooleanExtra("daily", false)) Scheduler.setDaily(c, Scheduler.CODE_OCC, "occasion", "", "", 11, 0);
            long w = waitMs(c);
            if (w > 0) { defer(c, in, "occasion", Scheduler.CODE_OCC, w); return; }
            if (Occasions.check(c, false)) mark(c);
            return;
        }

        if ("fastmt".equals(kind)) {
            if (in.getBooleanExtra("daily", false)) Scheduler.setDaily(c, Scheduler.CODE_FAST, "fastmt", "", "", 20, 30);
            long w = waitMs(c);
            if (w > 0) { defer(c, in, "fastmt", Scheduler.CODE_FAST, w); return; }
            if (Occasions.fastEve(c)) mark(c);
            return;
        }

        if ("wisdom".equals(kind)) {
            if (in.getBooleanExtra("daily", false)) Scheduler.scheduleWisdom(c);
            long w = waitMs(c);
            if (w > 0) { defer(c, in, "wisdom", Scheduler.CODE_WISDOM, w); return; }
            if (notifyWisdom(c)) mark(c);
            return;
        }

        if ("dhikr".equals(kind)) {
            Scheduler.scheduleDhikr(c);
            if (waitMs(c) > 0) return;   // too close to another notification: skip this one
            String[] ph = nextDhikr(c);
            if (ph == null) return;
            boolean ok = notifyDhikr(c, ph[0]);
            if (ok) mark(c);
            if (ok && Speaker.enabled(c)) Speaker.say(c, ph[1], ph[0], goAsync());
            return;
        }

        // Daily alarms re-arm themselves for tomorrow.
        if (in.getBooleanExtra("daily", false)) {
            Intent next = Scheduler.alarmIntent(c, kind, id, title, in.getIntExtra("h", 0), in.getIntExtra("m", 0), true);
            next.putExtra("code", code);
            Scheduler.setAt(c, code, next, Scheduler.nextAt(in.getIntExtra("h", 0), in.getIntExtra("m", 0)));
        }

        JSONObject st;
        try { st = new JSONObject(Store.p(c).getString("status", "{}")); } catch (Exception e) { st = new JSONObject(); }
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        Calendar now = Calendar.getInstance();
        String today = f.format(now.getTime());
        Calendar y = Calendar.getInstance(); y.add(Calendar.DAY_OF_YEAR, -1);
        String yesterday = f.format(y.getTime());
        String sd = st.optString("date", "");
        int hour = now.get(Calendar.HOUR_OF_DAY);

        String nTitle, nText, openKind, say, clip;
        switch (kind) {
            case "start":
            case "follow": {
                if (today.equals(sd) && has(st.optJSONArray("ex"), id)) return; // فترة العذر
                boolean done = false;
                if (today.equals(sd)) done = has(st.optJSONArray("done"), id);
                if (!done && hour < 6) {
                    if (yesterday.equals(sd)) done = has(st.optJSONArray("done"), id);
                    else if (today.equals(sd)) done = has(st.optJSONArray("yDone"), id);
                }
                if (done) return;
                if ("start".equals(kind)) {
                    nTitle = "⏰ " + title;
                    nText = "حان وقته الآن. هل فعلته؟ اضغط وسجّل الإثبات.";
                    say = "حان وقت " + title + ". هل فعلته؟";
                    clip = "s_" + id;
                } else {
                    nTitle = "لم تسجّل بعد: " + title;
                    nText = "أوشك وقته على الانتهاء. لا تدعه يفوتك — وسجّل الإثبات.";
                    say = "لم تسجّل " + title + " بعد. أوشك وقته على الانتهاء.";
                    clip = "f_" + id;
                }
                openKind = "prove";
                break;
            }
            case "review":
            case "review2": {
                if (today.equals(sd) && st.optBoolean("reviewed", false)) return;
                nTitle = "review".equals(kind) ? "⚖ وقت المحاسبة" : "⚖ لم تحاسب نفسك اليوم بعد";
                nText = "«حاسبوا أنفسكم قبل أن تحاسبوا» — راجع يومك قبل أن تنام.";
                openKind = "review";
                clip = kind;
                say = "review".equals(kind) ? "وقت المحاسبة. حاسبوا أنفسكم قبل أن تحاسبوا." : "لم تحاسب نفسك اليوم بعد.";
                break;
            }
            case "ycheck": {
                boolean reviewed;
                if (today.equals(sd)) reviewed = st.optBoolean("yReviewed", false) || !st.optBoolean("hasHistory", false);
                else if (yesterday.equals(sd)) reviewed = st.optBoolean("reviewed", false);
                else reviewed = sd.isEmpty(); // never opened: nothing to review
                if (reviewed) return;
                nTitle = "⚖ لم تحاسب نفسك أمس";
                nText = "أغلق محاسبة الأمس أولًا، ثم ابدأ يومك.";
                openKind = "yreview";
                say = "لم تحاسب نفسك أمس. أغلق محاسبة الأمس أولًا.";
                clip = "ycheck";
                break;
            }
            case "tbch": {
                if (Store.p(c).getBoolean("tbOff", false)) return;
                int day;
                try {
                    java.util.Date st0 = f.parse("2026-12-20"), td = f.parse(today);
                    day = (int) Math.round((td.getTime() - st0.getTime()) / 86400000.0) + 1;
                } catch (Exception ex) { return; }
                if (day < 1 || day > 50) return;
                if (today.equals(Store.p(c).getString("tbDone", ""))) return;
                nTitle = "📿 تحدّي ٥٠ يوم — اليوم " + day;
                nText = "وردك النهارده ١٠٠ استغفار. افتح السبحة وابدأ، وفيديو اليوم مستنيك 🤍";
                openKind = "tasbih";
                say = "تحدّي خمسين يوم. اليوم " + day + ". وردك مئة استغفار.";
                clip = "tbch";
                break;
            }
            case "test": {
                nTitle = "🔔 بوصلة قلبك — إشعار تجريبي";
                nText = "إذا ظهرت هذه الرسالة على الهاتف أو الساعة، فالتنبيهات تعمل ✓";
                openKind = "test";
                say = "بوصلة قلبك. التنبيهات الناطقة تعمل، والحمد لله.";
                clip = "test";
                break;
            }
            default:
                return;
        }
        if (!"test".equals(kind)) {
            long w = waitMs(c);
            if (w > 0) { defer(c, in, kind, in.getIntExtra("orig", code), w); return; }
        }
        int nid = in.getIntExtra("orig", code);
        boolean shown = notify(c, nid, nTitle, nText, openKind, id, kind, title);
        if (shown && !"test".equals(kind)) mark(c);
        if (shown && Speaker.enabled(c)) Speaker.say(c, clip, say, goAsync());
    }

    static final String CH_DHIKR = "bousla_dhikr";

    /** Minimum minutes between two notifications (0 = off). */
    /** One adhan / reminder per prayer per day, even if the times shift a minute after it played. */
    static String dayTag(String id, long when) {
        java.util.Calendar k = java.util.Calendar.getInstance(); k.setTimeInMillis(when);
        return id + ":" + k.get(java.util.Calendar.YEAR) + "-" + k.get(java.util.Calendar.DAY_OF_YEAR);
    }
    static boolean alreadyDone(Context c, String store, String id, long when) {
        return dayTag(id, when).equals(Store.p(c).getString(store, ""));
    }
    static void setDone(Context c, String store, String id, long when) {
        Store.p(c).edit().putString(store, dayTag(id, when)).apply();
    }

    static long gapMs(Context c) { return Store.p(c).getInt("gap", 10) * 60_000L; }
    static void mark(Context c) { Store.p(c).edit().putLong("lastNotif", System.currentTimeMillis()).apply(); }
    /** ms to wait before another notification may come, 0 if it can come now. */
    static long waitMs(Context c) {
        long g = gapMs(c); if (g <= 0) return 0;
        long w = Store.p(c).getLong("lastNotif", 0) + g - System.currentTimeMillis();
        return w > 0 && w <= g ? w : 0;
    }
    /** Puts this alarm off until the gap has passed (one time, keeps its daily schedule). */
    static void defer(Context c, Intent in, String kind, int code, long wait) {
        long first = in.getLongExtra("dfrom", System.currentTimeMillis());
        if (System.currentTimeMillis() - first > 90 * 60_000L) return; // waited long enough: give up quietly
        Intent again = Scheduler.alarmIntent(c, kind, in.getStringExtra("id"), in.getStringExtra("title"), in.getIntExtra("h", 0), in.getIntExtra("m", 0), false);
        int dc = 700000 + (code % 100000);
        again.putExtra("code", dc);
        again.putExtra("dfrom", first);
        again.putExtra("orig", code);
        Scheduler.setAt(c, dc, again, System.currentTimeMillis() + wait + 15_000L);
    }

    /** Swiping the notification away stops its voice. */
    static PendingIntent hush(Context c) {
        Intent i = new Intent(c, AlarmReceiver.class).putExtra("kind", "hush");
        return PendingIntent.getBroadcast(c, 7990, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    static final String CH_WISDOM = "bousla_wisdom";
    static final String CH_PRE = "bousla_pre";

    /** Once a day: if a newer version is out, a notification with a voice (only once per version). */
    static void checkUpdate(Context c) throws Exception {
        if (BuildConfig.PLAY) return;   // Google Play delivers updates itself
        java.net.HttpURLConnection h = (java.net.HttpURLConnection) new java.net.URL(Updater.VERSION_URL + "?t=" + System.currentTimeMillis()).openConnection();
        h.setInstanceFollowRedirects(true); h.setConnectTimeout(15000); h.setReadTimeout(15000);
        String body;
        try (java.io.InputStream in = h.getInputStream()) { body = new String(Updater.readAll(in), java.nio.charset.StandardCharsets.UTF_8).trim(); }
        int remote = Integer.parseInt(body);
        int mine = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode;
        Store.p(c).edit().putInt("remoteApk", remote).apply();
        if (remote <= mine || Store.p(c).getInt("updNotified", 0) >= remote) return;
        Store.p(c).edit().putInt("updNotified", remote).apply();
        new Handler(Looper.getMainLooper()).post(() -> {
            if (notifyUpdate(c, remote) && Speaker.enabled(c))
                Speaker.say(c, "update", "يوجد تحديث جديد لتطبيق بوصلة قلبك.", null);
        });
    }

    static boolean notifyUpdate(Context c, int v) {
        try {
            if (Build.VERSION.SDK_INT >= 33 &&
                    c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false;
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel("bousla_update") == null) {
                NotificationChannel ch = new NotificationChannel("bousla_update", "التحديثات", NotificationManager.IMPORTANCE_DEFAULT);
                ch.setDescription("إشعار عند صدور تحديث جديد للتطبيق");
                nm.createNotificationChannel(ch);
            }
            Intent open = new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            open.putExtra("kind", "update"); open.putExtra("id", "");
            PendingIntent pi = PendingIntent.getActivity(c, 7997, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, "bousla_update") : new Notification.Builder(c);
            b.setSmallIcon(R.drawable.ic_stat).setContentTitle("🆕 تحديث جديد لبوصلة قلبك")
                    .setContentText("النسخة " + Widgets.arDigits(String.valueOf(v)) + " صدرت — اضغط هنا ثم «حدّث الآن».")
                    .setAutoCancel(true).setDeleteIntent(hush(c)).setContentIntent(pi);
            nm.notify(7997, b.build());
            return true;
        } catch (Exception e) { return false; }
    }

    static boolean notifyPre(Context c, String prayer, int mins) { return notifyPre(c, prayer, mins, null); }

    static boolean notifyPre(Context c, String prayer, int mins, String key) { return notifyPre(c, prayer, mins, key, false); }

    static boolean notifyPre(Context c, String prayer, int mins, String key, boolean test) {
        try {
            if (Build.VERSION.SDK_INT >= 33 &&
                    c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false;
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH_PRE) == null) {
                NotificationChannel ch = new NotificationChannel(CH_PRE, "قبل الصلاة", NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription("تنبيه قبل الأذان بدقائق");
                nm.createNotificationChannel(ch);
            }
            Intent open = new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            open.putExtra("kind", "prayer"); open.putExtra("id", "");
            PendingIntent pi = PendingIntent.getActivity(c, 7996, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH_PRE) : new Notification.Builder(c);
            b.setSmallIcon(R.drawable.ic_stat).setContentTitle("🕌 اقترب وقت صلاة " + prayer)
                    .setContentText("بقي " + Widgets.arDigits(String.valueOf(mins)) + " دقائق على الأذان. قم فتوضّأ واستعدّ.")
                    .setAutoCancel(true).setDeleteIntent(hush(c)).setContentIntent(pi).setCategory(Notification.CATEGORY_REMINDER);
            if (Build.VERSION.SDK_INT >= 26) b.setTimeoutAfter((mins + 5) * 60_000L);
            String vid = key != null && PrayerVideos.enabled(c) ? PrayerVideos.pick(c, key, test) : null;
            if (vid != null) {
                Intent watch = new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                watch.putExtra("kind", "prayervid"); watch.putExtra("id", vid);
                PendingIntent wpi = PendingIntent.getActivity(c, 7997, watch, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                b.addAction(new Notification.Action.Builder(R.drawable.ic_stat, "▶ شاهد قبل الصلاة", wpi).build());
                android.graphics.Bitmap pic = PrayerVideos.picture(c, vid);
                if (pic != null) b.setLargeIcon(pic).setStyle(new Notification.BigPictureStyle().bigPicture(pic).bigLargeIcon((android.graphics.Bitmap) null));
            }
            nm.notify(7996, b.build());
            return true;
        } catch (Exception e) { return false; }
    }

    static void startAdhan(Context c, String prayerName) { startAdhan(c, prayerName, ""); }
    static void startAdhan(Context c, String prayerName, String id) {
        String sheikh = "refaat";
        try {
            JSONObject a = new JSONObject(Store.p(c).getString("adhan", "{}"));
            sheikh = a.optString("sheikh", "refaat");
            // Fajr has its own adhan with «الصلاة خير من النوم»
            if ("fajr".equals(id) && a.optBoolean("fajrSpecial", true)) sheikh = "fajr";
            // a muezzin chosen for this prayer wins
            JSONObject per = a.optJSONObject("per");
            if (per != null && id != null && !per.optString(id, "").isEmpty()) sheikh = per.optString(id);
        } catch (Exception ignored) {}
        Intent s = new Intent(c, AdhanService.class);
        s.putExtra("prayer", prayerName);
        s.putExtra("sheikh", sheikh);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(s); else c.startService(s);
        } catch (Exception e) {
            // foreground start not allowed: at least show the notification
            notify(c, 7996, "🕌 حان الآن موعد أذان " + prayerName, "«حيّ على الصلاة، حيّ على الفلاح»", "prayer", "", "adhan", prayerName);
        }
    }

    /** Same pick as the page: local day number modulo the list length. */
    static boolean notifyWisdom(Context c) {
        try {
            JSONObject w = new JSONObject(Store.p(c).getString("wisdom", "{}"));
            JSONArray items = w.optJSONArray("items");
            if (items == null || items.length() == 0) return false;
            long now = System.currentTimeMillis();
            long day = (now + java.util.TimeZone.getDefault().getOffset(now)) / 86400000L;
            JSONObject it = items.getJSONObject((int) (day % items.length()));
            String k = it.optString("k");
            String title = "q".equals(k) ? "📖 آية اليوم" : "h".equals(k) ? "💬 حديث اليوم" : "📜 حكمة من السلف";
            String body = it.optString("t") + "\n— " + it.optString("src");
            if (Build.VERSION.SDK_INT >= 33 &&
                    c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false;
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH_WISDOM) == null) {
                NotificationChannel ch = new NotificationChannel(CH_WISDOM, "حكمة اليوم", NotificationManager.IMPORTANCE_DEFAULT);
                ch.setDescription("آية أو حديث أو حكمة من السلف كل يوم");
                nm.createNotificationChannel(ch);
            }
            Intent open = new Intent(c, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            open.putExtra("kind", "wisdom");
            open.putExtra("id", "");
            PendingIntent pi = PendingIntent.getActivity(c, 7998, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH_WISDOM) : new Notification.Builder(c);
            b.setSmallIcon(R.drawable.ic_stat).setContentTitle(title).setContentText(it.optString("t"))
                    .setStyle(new Notification.BigTextStyle().bigText(body)).setAutoCancel(true).setDeleteIntent(hush(c)).setContentIntent(pi);
            nm.notify(7998, b.build());
            return true;
        } catch (Exception e) { return false; }
    }

    /** Rotates through the chosen phrases. */
    static String[] nextDhikr(Context c) {
        try {
            JSONObject d = new JSONObject(Store.p(c).getString("dhikr", "{}"));
            JSONArray l = d.optJSONArray("list");
            if (l == null || l.length() == 0) return null;
            int idx = Store.p(c).getInt("dhikrIdx", 0);
            Store.p(c).edit().putInt("dhikrIdx", idx + 1).apply();
            JSONArray ids = d.optJSONArray("ids");
            int k = idx % l.length();
            String clip = ids != null && k < ids.length() && ids.optInt(k, -1) >= 0 ? "dk" + ids.optInt(k) : null;
            return new String[]{l.optString(k), clip};
        } catch (Exception e) { return null; }
    }

    static boolean notifyDhikr(Context c, String phrase) {
        if (Build.VERSION.SDK_INT >= 33 &&
                c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH_DHIKR) == null) {
            NotificationChannel ch = new NotificationChannel(CH_DHIKR, "ذكر على مدار اليوم", NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("تذكير بذكر قصير كل فترة");
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(c, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        open.putExtra("kind", "dhikr");
        open.putExtra("id", "");
        PendingIntent pi = PendingIntent.getActivity(c, 7999, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH_DHIKR) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("📿 " + phrase)
                .setContentText("ذكر خفيف على اللسان، ثقيل في الميزان")
                .setAutoCancel(true)
                .setDeleteIntent(hush(c)).setContentIntent(pi)
                .setCategory(Notification.CATEGORY_REMINDER);
        if (Build.VERSION.SDK_INT >= 26) b.setTimeoutAfter(20 * 60 * 1000L);
        nm.notify(7999, b.build());
        return true;
    }

    private static boolean has(JSONArray a, String id) {
        if (a == null || id == null) return false;
        for (int i = 0; i < a.length(); i++) if (id.equals(a.optString(i))) return true;
        return false;
    }

    private static boolean notify(Context c, int code, String title, String text, String openKind,
                               String id, String origKind, String actTitle) {
        if (Build.VERSION.SDK_INT >= 33 &&
                c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false;
        ensureChannel(c);
        int notifId = 7000 + (code % 100000);

        Intent open = new Intent(c, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        open.putExtra("kind", openKind);
        open.putExtra("id", id == null ? "" : id);
        PendingIntent piOpen = PendingIntent.getActivity(c, notifId, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setDeleteIntent(hush(c)).setContentIntent(piOpen)
                .setCategory(Notification.CATEGORY_REMINDER);
        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);

        String btn = "prove".equals(openKind) ? "فعلته ✓ سجّل الإثبات" : "tasbih".equals(openKind) ? "افتح السبحة 📿" : "حاسب نفسك الآن";
        b.addAction(new Notification.Action.Builder(null, btn, piOpen).build());

        Intent sn = new Intent(c, AlarmReceiver.class);
        sn.putExtra("kind", "snooze");
        sn.putExtra("orig", "review2".equals(origKind) ? "review" : origKind);
        sn.putExtra("id", id);
        sn.putExtra("title", actTitle);
        sn.putExtra("code", code);
        sn.putExtra("notif", notifId);
        PendingIntent piSnooze = PendingIntent.getBroadcast(c, 800000 + (code % 100000), sn,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        b.addAction(new Notification.Action.Builder(null, "ليس بعد — ذكّرني بعد ٣٠ د", piSnooze).build());

        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.notify(notifId, b.build());
        return true;
    }
}
