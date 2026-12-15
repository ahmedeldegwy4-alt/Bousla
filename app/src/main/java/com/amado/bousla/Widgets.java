package com.amado.bousla;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.SystemClock;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.HashSet;
import java.util.Locale;

/** Home-screen widgets: next prayer with live countdown, Hijri date, today's progress, wisdom. */
public final class Widgets {
    public static class Small extends AppWidgetProvider {
        @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { updateAll(c); }
    }
    public static class Large extends AppWidgetProvider {
        @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { updateAll(c); }
    }

    public static class DateW extends AppWidgetProvider {
        @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { updateDate(c); }
    }
    public static class Prayer extends AppWidgetProvider {
        @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { updateAll(c); }
    }

    static final int CODE_WIDGET = 900050;
    static final int[] PC = {R.id.p_c0, R.id.p_c1, R.id.p_c2, R.id.p_c3, R.id.p_c4};
    static final int[] PL = {R.id.p_l0, R.id.p_l1, R.id.p_l2, R.id.p_l3, R.id.p_l4};
    static final int[] PN = {R.id.p_n0, R.id.p_n1, R.id.p_n2, R.id.p_n3, R.id.p_n4};
    static final int[] PT = {R.id.p_t0, R.id.p_t1, R.id.p_t2, R.id.p_t3, R.id.p_t4};

    static String hm(long t) {
        Calendar cal = Calendar.getInstance(); cal.setTimeInMillis(t);
        String s = new SimpleDateFormat("h:mm", Locale.US).format(new java.util.Date(t));
        return arDigits(s) + (cal.get(Calendar.HOUR_OF_DAY) < 12 ? " ص" : " م");
    }

    static long dayKey(long t) { Calendar c = Calendar.getInstance(); c.setTimeInMillis(t); return c.get(Calendar.YEAR) * 1000L + c.get(Calendar.DAY_OF_YEAR); }

    static void updatePrayer(Context c, AppWidgetManager m, int[] ids, long now) {
        if (ids.length == 0) return;
        long[] rowT = new long[5]; String[] rowN = new String[5]; int nextIdx = -1, curIdx = -1; long next = 0; String nextName = "";
        try {
            JSONArray t = new JSONObject(Store.p(c).getString("adhan", "{}")).optJSONArray("times");
            int ni = -1;
            if (t != null) for (int k = 0; k < t.length(); k++) if (t.getJSONArray(k).getLong(0) > now) { ni = k; break; }
            if (ni >= 0) {
                JSONArray ne = t.getJSONArray(ni); next = ne.getLong(0); nextName = ne.optString(2, "");
                long dk = dayKey(next); int start = ni;
                while (start > 0 && dayKey(t.getJSONArray(start - 1).getLong(0)) == dk) start--;
                for (int j = 0; j < 5 && start + j < t.length(); j++) {
                    JSONArray e = t.getJSONArray(start + j);
                    if (dayKey(e.getLong(0)) != dk) break;
                    rowT[j] = e.getLong(0); rowN[j] = e.optString(2, "");
                    if (start + j == ni) nextIdx = j;
                }
                if (nextIdx > 0) curIdx = nextIdx - 1;
            }
        } catch (Exception ignored) {}
        String date = "";
        try { date = new SimpleDateFormat("EEEE", new Locale("ar")).format(new java.util.Date(now)) + "، " + hijri().replace("📅 ", ""); } catch (Exception ignored) {}
        for (int id : ids) {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_prayer);
            v.setInt(R.id.w_root, "setBackgroundResource", bgRes(c));
            v.setTextViewText(R.id.p_date, date);
            if (next > 0) {
                v.setTextViewText(R.id.p_next, nextName);
                v.setChronometer(R.id.p_count, SystemClock.elapsedRealtime() + (next - now), "%s", true);
                v.setChronometerCountDown(R.id.p_count, true);
            } else {
                v.setTextViewText(R.id.p_next, "افتح التطبيق");
                v.setChronometer(R.id.p_count, SystemClock.elapsedRealtime(), "--", false);
            }
            for (int j = 0; j < 5; j++) {
                boolean isN = j == nextIdx, isC = j == curIdx;
                v.setInt(PC[j], "setBackgroundResource", isN ? R.drawable.wp_cell_next : isC ? R.drawable.wp_cell_cur : R.drawable.wp_cell);
                v.setTextViewText(PL[j], isN ? "القادمة" : isC ? "الحالية" : " ");
                v.setTextColor(PL[j], isN ? 0xFF0F2A23 : 0xFF5FC59A);
                v.setTextViewText(PN[j], rowN[j] != null ? rowN[j] : "—");
                v.setTextViewText(PT[j], rowT[j] > 0 ? hm(rowT[j]).replace(" ص", "").replace(" م", "") : "");
                v.setTextColor(PN[j], isN ? 0xFF0F2A23 : 0xFFC9D8D3);
                v.setTextColor(PT[j], isN ? 0xFF0F2A23 : rowT[j] > 0 && rowT[j] < now && !isC ? 0x99EEF3EF : 0xFFEEF3EF);
            }
            Intent open = new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            open.putExtra("kind", "prayer"); open.putExtra("id", "");
            v.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(c, 7992, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            m.updateAppWidget(id, v);
        }
    }

    static String arDigits(String s) {
        StringBuilder b = new StringBuilder();
        for (char ch : s.toCharArray()) b.append(ch >= '0' && ch <= '9' ? (char) ('٠' + (ch - '0')) : ch);
        return b.toString();
    }

    static String hijri() {
        try {
            android.icu.util.ULocale loc = new android.icu.util.ULocale("ar_EG@calendar=islamic-umalqura");
            android.icu.text.DateFormat df = android.icu.text.DateFormat.getDateInstance(android.icu.text.DateFormat.LONG, loc);
            return "📅 " + df.format(new java.util.Date());
        } catch (Exception e) { return ""; }
    }

    static void updateAll(Context ctx) {
        try { updateDate(ctx); } catch (Exception ignored) {}
        Context c = ctx.getApplicationContext();
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] small = m.getAppWidgetIds(new ComponentName(c, Small.class));
        int[] large = m.getAppWidgetIds(new ComponentName(c, Large.class));
        int[] pray = m.getAppWidgetIds(new ComponentName(c, Prayer.class));
        if (small.length == 0 && large.length == 0 && pray.length == 0) return;
        long now = System.currentTimeMillis();
        updatePrayer(c, m, pray, now);

        // next prayer from the times the page computed
        String prayer = "🕌 افتح التطبيق لتحديد المواقيت";
        long next = 0;
        try {
            JSONArray t = new JSONObject(Store.p(c).getString("adhan", "{}")).optJSONArray("times");
            if (t != null) for (int k = 0; k < t.length(); k++) {
                JSONArray e = t.getJSONArray(k);
                if (e.getLong(0) > now) {
                    next = e.getLong(0);
                    String time = new SimpleDateFormat("h:mm", Locale.US).format(new java.util.Date(next));
                    Calendar cal = Calendar.getInstance(); cal.setTimeInMillis(next);
                    prayer = "🕌 " + e.optString(2, "") + " " + arDigits(time) + (cal.get(Calendar.HOUR_OF_DAY) < 12 ? " ص" : " م");
                    break;
                }
            }
        } catch (Exception ignored) {}

        // today's progress: distinct pillars with at least one proven action
        String progress = "";
        try {
            JSONObject st = new JSONObject(Store.p(c).getString("status", "{}"));
            String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new java.util.Date());
            HashSet<String> pillars = new HashSet<>();
            if (today.equals(st.optString("date"))) {
                JSONArray d = st.optJSONArray("done");
                if (d != null) for (int i = 0; i < d.length(); i++) { String id = d.optString(i); int a = id.indexOf('a'); if (a > 0) pillars.add(id.substring(0, a)); }
            }
            progress = "🧭 " + arDigits(String.valueOf(pillars.size())) + " من ١٠";
        } catch (Exception ignored) {}

        // wisdom of the day (same pick as the page)
        String wis = "", src = "";
        try {
            JSONArray items = new JSONObject(Store.p(c).getString("wisdom", "{}")).optJSONArray("items");
            if (items != null && items.length() > 0) {
                long day = (now + java.util.TimeZone.getDefault().getOffset(now)) / 86400000L;
                JSONObject it = items.getJSONObject((int) (day % items.length()));
                wis = "h".equals(it.optString("k")) ? "«" + it.optString("t") + "»" : it.optString("t");
                src = "— " + it.optString("src");
            }
        } catch (Exception ignored) {}

        String hijri = hijri();
        for (int[] ids : new int[][]{small, large}) {
            boolean big = ids == large;
            for (int id : ids) {
                RemoteViews v = new RemoteViews(c.getPackageName(), big ? R.layout.widget_large : R.layout.widget_small);
                v.setInt(R.id.w_root, "setBackgroundResource", bgRes(c));
                v.setTextViewText(R.id.w_prayer, prayer);
                v.setTextViewText(R.id.w_hijri, hijri);
                if (next > 0) {
                    v.setChronometer(R.id.w_count, SystemClock.elapsedRealtime() + (next - now), "بقي %s", true);
                    v.setChronometerCountDown(R.id.w_count, true);
                } else v.setChronometer(R.id.w_count, SystemClock.elapsedRealtime(), "", false);
                if (big) {
                    v.setTextViewText(R.id.w_progress, progress);
                    v.setTextViewText(R.id.w_wisdom, wis);
                    v.setTextViewText(R.id.w_src, src);
                }
                Intent open = new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                open.putExtra("kind", big ? "today" : "prayer");
                open.putExtra("id", "");
                v.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(c, big ? 7990 : 7991, open,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
                m.updateAppWidget(id, v);
            }
        }
        // refresh right after the next prayer and at midnight
        Calendar mid = Calendar.getInstance();
        mid.add(Calendar.DAY_OF_YEAR, 1);
        mid.set(Calendar.HOUR_OF_DAY, 0); mid.set(Calendar.MINUTE, 1); mid.set(Calendar.SECOND, 0);
        long at = mid.getTimeInMillis();
        if (next > 0 && next + 60000 < at) at = next + 60000;
        Intent i = Scheduler.alarmIntent(c, "widget", "", "", 0, 0, false);
        i.putExtra("code", CODE_WIDGET);
        Scheduler.setAt(c, CODE_WIDGET, i, at);
    }

    /** Background opacity chosen in the app: 100, 80, 60, 40, 20 or 0 percent. */
    static int bgRes(Context c) {
        switch (Store.p(c).getInt("wAlpha", 100)) {
            case 80: return R.drawable.widget_bg_80;
            case 60: return R.drawable.widget_bg_60;
            case 40: return R.drawable.widget_bg_40;
            case 20: return R.drawable.widget_bg_20;
            case 0: return R.drawable.widget_bg_0;
            default: return R.drawable.widget_bg_100;
        }
    }

    /* ---------- ويدجت التاريخ: ميلادي وهجري بخط الرقعة ---------- */
    static final String[] GMONTHS = {"يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"};
    static final String[] HMONTHS = {"", "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة"};
    static final String[] GMONTHS_T = {"يَنَايِرُ", "فِبْرَايِرُ", "مَارِسُ", "أَبْرِيلُ", "مَايُو", "يُونْيُو", "يُولْيُو", "أَغُسْطُسُ", "سِبْتَمْبَرُ", "أُكْتُوبَرُ", "نُوفَمْبَرُ", "دِيسَمْبَرُ"};
    static final String[] HMONTHS_T = {"", "مُحَرَّمٌ", "صَفَرٌ", "رَبِيعٌ الأَوَّلُ", "رَبِيعٌ الآخِرُ", "جُمَادَى الأُولَى", "جُمَادَى الآخِرَةُ", "رَجَبٌ", "شَعْبَانُ", "رَمَضَانُ", "شَوَّالٌ", "ذُو القَعْدَةِ", "ذُو الحِجَّةِ"};
    private static android.graphics.Typeface tfNum, tfMonth;

    static void updateDate(Context ctx) {
        Context c = ctx.getApplicationContext();
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, DateW.class));
        if (ids.length == 0) return;
        android.graphics.Bitmap bmp = dateBitmap(c);
        Intent open = new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        open.putExtra("kind", "wisdom"); open.putExtra("id", "");
        PendingIntent pi = PendingIntent.getActivity(c, 7993, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        for (int id : ids) {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_date);
            v.setImageViewBitmap(R.id.d_img, bmp);
            v.setOnClickPendingIntent(R.id.d_img, pi);
            m.updateAppWidget(id, v);
        }
    }

    static void resetFonts() { tfNum = null; tfMonth = null; }

    static String two(int n) { return arDigits((n < 10 ? "0" : "") + n); }

    static android.graphics.Bitmap dateBitmap(Context c) {
        if (tfNum == null) {
            try {
                if (Build.VERSION.SDK_INT >= 26)
                    tfNum = new android.graphics.Typeface.Builder(c.getAssets(), "fonts/Cairo.ttf").setFontVariationSettings("'wght' 800").build();
                else tfNum = android.graphics.Typeface.create(android.graphics.Typeface.createFromAsset(c.getAssets(), "fonts/Cairo.ttf"), android.graphics.Typeface.BOLD);
                if (tfNum == null) tfNum = android.graphics.Typeface.DEFAULT_BOLD;
            } catch (Exception e) { tfNum = android.graphics.Typeface.DEFAULT_BOLD; }
            tfMonth = null;
            java.io.File wf = new java.io.File(c.getFilesDir(), "wfont");
            if (wf.exists()) { try { tfMonth = android.graphics.Typeface.createFromFile(wf); } catch (Exception ignored) {} }
            if (tfMonth == null) {
                try { tfMonth = android.graphics.Typeface.createFromAsset(c.getAssets(), "fonts/Amiri-Regular.ttf"); }
                catch (Exception e) { tfMonth = android.graphics.Typeface.SERIF; }
            }
        }
        java.util.Calendar g = java.util.Calendar.getInstance();
        int[] h = Occasions.hijri(System.currentTimeMillis());
        String gNum = two(g.get(java.util.Calendar.DAY_OF_MONTH)), gMon = GMONTHS[g.get(java.util.Calendar.MONTH)];
        String hNum = two(h[1]), hMon = HMONTHS[h[0]];

        int W = 1000, H = 230;
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(W, H, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas cv = new android.graphics.Canvas(b);
        android.graphics.Paint bg = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        int a;
        switch (Store.p(c).getInt("wAlpha", 100)) {
            case 80: a = 0x70; break; case 60: a = 0x55; break; case 40: a = 0x3A; break;
            case 20: a = 0x1F; break; case 0: a = 0; break; default: a = 0x8C;
        }
        android.graphics.RectF r = new android.graphics.RectF(4, 4, W - 4, H - 4);
        if (a > 0) {
            bg.setColor(android.graphics.Color.argb(a, 20, 30, 28));
            cv.drawRoundRect(r, 56, 56, bg);
            bg.setStyle(android.graphics.Paint.Style.STROKE); bg.setStrokeWidth(2);
            bg.setColor(android.graphics.Color.argb(Math.min(0x55, a), 255, 255, 255));
            cv.drawRoundRect(r, 56, 56, bg);
        }
        android.graphics.Paint ln = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        ln.setColor(0x55FFFFFF); ln.setStrokeWidth(2);
        cv.drawLine(W / 2f, H * 0.22f, W / 2f, H * 0.78f, ln);

        // right half: Gregorian (number outside, month inside); left half: Hijri (month inside, number outside)
        boolean amiri = !new java.io.File(c.getFilesDir(), "wfont").exists();
        int gm = g.get(java.util.Calendar.MONTH);
        drawHalf(cv, W / 2f + 14, W - 30, gNum, gMon, amiri ? GMONTHS_T[gm] : null, true, H);
        drawHalf(cv, 30, W / 2f - 14, hNum, hMon, amiri ? HMONTHS_T[h[0]] : null, false, H);
        return b;
    }

    private static void drawHalf(android.graphics.Canvas cv, float x0, float x1, String num, String mon, String monT, boolean numRight, int H) {
        android.graphics.Paint pn = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        pn.setTypeface(tfNum); pn.setColor(0xFFFFFFFF); pn.setShadowLayer(8, 0, 3, 0x66000000);
        android.graphics.Paint pm = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        pm.setTypeface(tfMonth); pm.setColor(0xFFFFFFFF); pm.setShadowLayer(8, 0, 3, 0x66000000);
        float sN = 132, sM = 112, gap = 22, avail = x1 - x0;
        pn.setTextSize(sN); pm.setTextSize(sM);
        float wn = pn.measureText(num), wm = pm.measureText(mon);
        float k = Math.min(1f, avail / (wn + gap + wm));
        pn.setTextSize(sN * k); pm.setTextSize(sM * k);
        wn = pn.measureText(num); wm = pm.measureText(mon);
        float total = wn + gap * k + wm, start = x0 + (avail - total) / 2f;
        float baseN = H / 2f + pn.getTextSize() * 0.36f, baseM = H / 2f + pm.getTextSize() * 0.30f;
        float xm = numRight ? start : start + wn + gap * k, xn = numRight ? start + wm + gap * k : start;
        if (monT != null) {
            // the vowel marks in a fainter white, like decorative calligraphy; the letters drawn over them in full white
            android.graphics.Paint pt = new android.graphics.Paint(pm);
            pt.setColor(0x99FFFFFF); pt.clearShadowLayer();
            float wt = pt.measureText(monT);
            cv.drawText(monT, xm + (wm - wt) / 2f, baseM, pt);
        }
        cv.drawText(mon, xm, baseM, pm);
        cv.drawText(num, xn, baseN, pn);
    }
}
