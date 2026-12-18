package com.amado.bousla;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Calendar;

/**
 * A short Alabrar video for each prayer, shown in the «اقترب وقت الصلاة» notification.
 * The list lives in docs/prayer_videos.json on GitHub Pages, so new videos need no app update:
 * {"fajr":[{"id":"YouTubeId","img":"pv/fajr.jpg"}], "dhuhr":[...], ...}
 */
final class PrayerVideos {
    static final String BASE = "https://ahmedeldegwy4-alt.github.io/Bousla/";
    static final String URL = BASE + "prayer_videos.json";
    private static final long EVERY = 6 * 60 * 60 * 1000L;

    static boolean enabled(Context c) { return Store.p(c).getBoolean("prayVid", true); }
    static void setEnabled(Context c, boolean on) { Store.p(c).edit().putBoolean("prayVid", on).apply(); }

    /** Background refresh of the list and its pictures. Safe to call often. */
    static void refreshAsync(Context ctx) {
        final Context c = ctx.getApplicationContext();
        new Thread(() -> { try { refresh(c, false); } catch (Exception ignored) {} }).start();
    }

    static void refresh(Context c, boolean force) throws Exception {
        long last = Store.p(c).getLong("pvAt", 0);
        if (!force && System.currentTimeMillis() - last < EVERY) return;
        byte[] b = Updater.get(URL + "?t=" + System.currentTimeMillis());
        if (b == null) return;
        String txt = new String(b, StandardCharsets.UTF_8);
        JSONObject j = new JSONObject(txt);
        Store.p(c).edit().putString("pvJson", txt).putLong("pvAt", System.currentTimeMillis()).apply();
        java.util.Iterator<String> it = j.keys();
        while (it.hasNext()) {
            JSONArray a = j.optJSONArray(it.next());
            if (a == null) continue;
            for (int i = 0; i < a.length(); i++) {
                JSONObject v = a.optJSONObject(i);
                if (v == null) continue;
                String id = safe(v.optString("id"));
                if (id.isEmpty()) continue;
                File f = pic(c, id);
                if (f.exists() && f.length() > 1000) continue;
                String img = v.optString("img", "");
                String u = img.isEmpty() ? "https://i.ytimg.com/vi/" + id + "/hqdefault.jpg"
                        : (img.startsWith("https://") ? img : BASE + img);
                byte[] p = Updater.get(u);
                if (p == null || p.length < 1000) continue;
                File tmp = new File(f.getPath() + ".tmp");
                try (FileOutputStream out = new FileOutputStream(tmp)) { out.write(p); }
                tmp.renameTo(f);
            }
        }
    }

    static String safe(String id) { return id == null ? "" : id.replaceAll("[^A-Za-z0-9_-]", ""); }

    static File pic(Context c, String id) { return new File(c.getFilesDir(), "pv_" + id + ".jpg"); }

    /** Today's video id for this prayer (rotates daily when there are several), or null. */
    static String pick(Context c, String key) { return pick(c, key, false); }

    /** test=true ignores publish times, so the owner can preview the notification. */
    static String pick(Context c, String key, boolean test) {
        try {
            JSONArray a = new JSONObject(Store.p(c).getString("pvJson", "{}")).optJSONArray(key);
            if (a == null || a.length() == 0) return null;
            // Only videos already published («from» = publish time, ISO-8601, optional).
            java.util.List<JSONObject> ok = new java.util.ArrayList<>();
            long now = System.currentTimeMillis();
            for (int i = 0; i < a.length(); i++) {
                JSONObject v = a.optJSONObject(i);
                if (v == null) continue;
                String f = v.optString("from", "");
                if (!test && !f.isEmpty()) {
                    try {
                        java.text.SimpleDateFormat p = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", java.util.Locale.US);
                        java.util.Date d = p.parse(f);
                        if (d != null && d.getTime() > now) continue;
                    } catch (Exception ignored) {}
                }
                ok.add(v);
            }
            if (ok.isEmpty()) return null;
            int n = Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % ok.size();
            String id = safe(ok.get(n).optString("id"));
            return id.isEmpty() ? null : id;
        } catch (Exception e) { return null; }
    }

    static Bitmap picture(Context c, String id) {
        try {
            File f = pic(c, id);
            return f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null;
        } catch (Exception e) { return null; }
    }
}
