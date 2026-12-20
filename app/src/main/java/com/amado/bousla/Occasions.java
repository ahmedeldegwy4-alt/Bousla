package com.amado.bousla;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.icu.util.IslamicCalendar;
import android.os.Build;

/** Religious and historical occasions by the Umm al-Qura calendar: a notice the day before and on the day. */
public class Occasions {
    static final String CH = "bousla_occasions";
    static final String[] DAYS = {"", "الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"};
    static final String[] MONTHS = {"", "المحرّم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
            "رجب", "شعبان", "رمضان", "شوّال", "ذو القعدة", "ذو الحجة"};

    static boolean enabled(Context c) { return Store.p(c).getBoolean("occOn", true); }

    /** {month, day} of the given moment in Umm al-Qura. */
    static int[] hijri(long ms) {
        IslamicCalendar cal = new IslamicCalendar();
        cal.setCalculationType(IslamicCalendar.CalculationType.ISLAMIC_UMALQURA);
        cal.setTimeInMillis(ms);
        return new int[]{cal.get(IslamicCalendar.MONTH) + 1, cal.get(IslamicCalendar.DAY_OF_MONTH)};
    }

    /** Notice for the evening before (tomorrow is m/d). {title, text} or null. */
    static String[] eve(int m, int d, String night) {
        String n = "تبدأ الليلة (ليلة " + night + ") ";
        if (m == 1 && d == 1) return new String[]{"🌙 عام هجري جديد",
                n + "أولى ليالي السنة الهجرية الجديدة. اجعل أول أيامها توبةً صادقة وعزمًا جديدًا على الطاعة."};
        if (m == 1 && d == 9) return new String[]{"📿 غدًا تاسوعاء",
                "غدًا التاسع من المحرّم، ويُستحب صيامه مع عاشوراء، لقول النبي ﷺ: «لئن بقيتُ إلى قابلٍ لأصومنّ التاسع» (رواه مسلم)."};
        if (m == 1 && d == 10) return new String[]{"📿 غدًا يوم عاشوراء",
                "صيام يوم عاشوراء يكفّر السنة التي قبله (رواه مسلم). وهو اليوم الذي نجّى الله فيه موسى عليه السلام وقومه."};
        if (m == 7 && d == 1) return new String[]{"اللهم بارك لنا في رجب وشعبان، وبلّغنا رمضان",
                n + "أولى ليالي شهر رجب، أحد الأشهر الحُرُم التي يعظُم فيها العمل الصالح. وخير ما نستقبل به مواسم الطاعات: التوبة والذكر والاستغفار."};
        if (m == 8 && d == 1) return new String[]{"🌙 دخول شهر شعبان",
                n + "أولى ليالي شهر شعبان. كان النبي ﷺ يُكثر فيه من الصيام، وهو شهر تُرفع فيه الأعمال إلى ربّ العالمين (رواه النسائي)."};
        if (m == 9 && d == 1) return new String[]{"🌙 رمضان كريم",
                n + "أولى ليالي رمضان حسب تقويم أم القرى، والعبرة بإعلان رؤية الهلال في بلدك. أحسِن استقباله بالنية والتوبة، ولا تفُتك صلاة التراويح."};
        if (m == 9 && d == 21) return new String[]{"✨ العشر الأواخر من رمضان",
                n + "أولى ليالي العشر الأواخر، وفيها ليلة القدر خيرٌ من ألف شهر. أكثِر من القيام والدعاء: «اللهم إنك عفوٌّ تحب العفو فاعفُ عني»."};
        if (m == 10 && d == 1) return new String[]{"🎉 عيد الفطر المبارك",
                "غدًا عيد الفطر حسب تقويم أم القرى، والعبرة بإعلان الرؤية. أخرِج زكاة الفطر قبل صلاة العيد، وكبّر من غروب شمس آخر يوم من رمضان."};
        if (m == 12 && d == 1) return new String[]{"🕋 العشر من ذي الحجة",
                n + "أولى ليالي العشر من ذي الحجة، أفضل أيام الدنيا. أكثِر من التكبير والتهليل والتحميد والصيام. ومن أراد أن يضحّي فلا يأخذ من شعره ولا من أظفاره شيئًا."};
        if (m == 12 && d == 9) return new String[]{"🤲 غدًا يوم عرفة",
                "صيام يوم عرفة يكفّر السنة الماضية والباقية (رواه مسلم). وخير الدعاء دعاء يوم عرفة: «لا إله إلا الله وحده لا شريك له، له الملك وله الحمد وهو على كل شيء قدير»."};
        if (m == 12 && d == 10) return new String[]{"🐑 غدًا عيد الأضحى المبارك",
                "التكبير المطلق والمقيّد، ثم صلاة العيد، ثم الأضحية. تقبّل الله منا ومنكم."};
        if (d == 13 && m != 12) return new String[]{"☀ الأيام البيض",
                "تبدأ غدًا الأيام البيض: ١٣ و١٤ و١٥ من شهر " + MONTHS[m] + ". وصيام ثلاثة أيام من كل شهر كصيام الدهر (متفق عليه)."};
        return null;
    }

    /** Notice on the day itself (today is m/d). */
    static String[] day(int m, int d) {
        if (m == 7 && d == 27) return new String[]{"📜 ذكرى الإسراء والمعراج",
                "على المشهور عند كثير من أهل السِّيَر، في مثل هذه الليلة كانت رحلة الإسراء والمعراج، وفيها فُرضت الصلوات الخمس. فحافظ عليها."};
        if (m == 9 && d == 17) return new String[]{"⚔ ذكرى غزوة بدر الكبرى",
                "في السابع عشر من رمضان سنة ٢ هـ كانت غزوة بدر، يوم الفرقان، نصر الله فيه المؤمنين وهم قلّة."};
        if (m == 9 && d == 20) return new String[]{"🕋 ذكرى فتح مكة",
                "في العشرين من رمضان سنة ٨ هـ فُتحت مكة، ودخلها النبي ﷺ متواضعًا لله، وعفا عن أهلها."};
        if (m == 10 && d == 2) return new String[]{"🌿 ستٌّ من شوّال",
                "«من صام رمضان ثم أتبعه ستًّا من شوّال كان كصيام الدهر» (رواه مسلم)."};
        if (m == 12 && d == 8) return new String[]{"🕋 يوم التروية",
                "اليوم يتوجّه الحجاج إلى منى. اللهم تقبّل من الحجاج، وارزقنا حجّ بيتك الحرام."};
        if (m == 12 && d == 9) return new String[]{"🤲 اليوم يوم عرفة",
                "«ما من يومٍ أكثر من أن يُعتق الله فيه عبدًا من النار من يوم عرفة» (رواه مسلم). أكثِر من الدعاء حتى غروب الشمس."};
        if (m == 12 && d == 11) return new String[]{"📿 أيام التشريق",
                "«أيام التشريق أيام أكلٍ وشربٍ وذكرٍ لله» (رواه مسلم). لا تُصام، ويستمر التكبير بعد الصلوات حتى عصر الثالث عشر."};
        return null;
    }

    /** Evening reminder before Monday/Thursday sunnah fasting. Posts at most once a day. */
    static boolean fastEve(Context c) {
        if (!enabled(c)) return false;
        java.util.Calendar now = java.util.Calendar.getInstance();
        String today = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(now.getTime());
        if (today.equals(Store.p(c).getString("fastLast", ""))) return false;
        int dow = now.get(java.util.Calendar.DAY_OF_WEEK);
        if (dow != java.util.Calendar.SUNDAY && dow != java.util.Calendar.WEDNESDAY) return false;
        int[] tm = hijri(System.currentTimeMillis() + 86400000L);
        int m = tm[0], d = tm[1];
        if (m == 9 || (m == 10 && d == 1) || (m == 12 && d >= 10 && d <= 13)) return false;
        String sahur = " انوِ الصيام من الليلة وتسحّر، فإن في السحور بركة.";
        if (d >= 13 && d <= 15) sahur = " ويوافق غدًا يومًا من الأيام البيض." + sahur;
        String[] tt = dow == java.util.Calendar.SUNDAY
                ? new String[]{"🌙 غدًا الاثنين",
                    "سُئل النبي ﷺ عن صوم يوم الاثنين فقال: «ذاك يومٌ وُلدتُ فيه، ويومٌ بُعثتُ أو أُنزل عليّ فيه» (رواه مسلم)." + sahur}
                : new String[]{"🌙 غدًا الخميس",
                    "قال النبي ﷺ: «تُعرض الأعمال يوم الاثنين والخميس، فأحبّ أن يُعرض عملي وأنا صائم» (رواه الترمذي وحسّنه)." + sahur};
        boolean ok = post(c, 7992, tt);
        if (ok) Store.p(c).edit().putString("fastLast", today).apply();
        return ok;
    }

    /** Daily check: today's occasion and tomorrow's. Returns true if something was posted. */
    static boolean check(Context c, boolean force) {
        if (!force && !enabled(c)) return false;
        long now = System.currentTimeMillis();
        java.util.Calendar g = java.util.Calendar.getInstance();
        g.setTimeInMillis(now + 86400000L);
        String night = DAYS[g.get(java.util.Calendar.DAY_OF_WEEK)];
        int[] t = hijri(now), tm = hijri(now + 86400000L);
        String[] a = day(t[0], t[1]), b = eve(tm[0], tm[1], night);
        if (force && a == null && b == null)
            b = new String[]{"📅 المناسبات الدينية", "ستصلك هنا تنبيهات المناسبات الدينية والتاريخية: دخول الأشهر، ورمضان، والعيدين، وعرفة، وعاشوراء، والأيام البيض."};
        boolean any = false;
        if (a != null) any |= post(c, 7990, a);
        if (b != null) any |= post(c, 7991, b);
        return any;
    }

    static boolean post(Context c, int id, String[] tt) {
        try {
            if (Build.VERSION.SDK_INT >= 33 &&
                    c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false;
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH) == null) {
                NotificationChannel ch = new NotificationChannel(CH, "المناسبات الدينية", NotificationManager.IMPORTANCE_DEFAULT);
                ch.setDescription("دخول الأشهر الهجرية، ورمضان، والعيدين، وعرفة، وعاشوراء، والأيام البيض، والذكريات التاريخية");
                nm.createNotificationChannel(ch);
            }
            Intent open = new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            open.putExtra("kind", "occasion"); open.putExtra("id", "");
            PendingIntent pi = PendingIntent.getActivity(c, id, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH) : new Notification.Builder(c);
            b.setSmallIcon(R.drawable.ic_stat).setContentTitle(tt[0]).setContentText(tt[1])
                    .setStyle(new Notification.BigTextStyle().bigText(tt[1])).setAutoCancel(true).setContentIntent(pi);
            nm.notify(id, b.build());
            log(c, tt);
            return true;
        } catch (Exception e) { return false; }
    }

    /** Keep the last notices so they can be read again in the app. */
    static synchronized void log(Context c, String[] tt) {
        try {
            org.json.JSONArray a = new org.json.JSONArray(Store.p(c).getString("occLog", "[]"));
            org.json.JSONArray n = new org.json.JSONArray();
            n.put(new org.json.JSONObject().put("t", System.currentTimeMillis()).put("title", tt[0]).put("text", tt[1]));
            for (int i = 0; i < a.length() && n.length() < 40; i++) {
                org.json.JSONObject o = a.getJSONObject(i);
                if (o.optString("title").equals(tt[0]) && System.currentTimeMillis() - o.optLong("t") < 86400000L) continue;
                n.put(o);
            }
            Store.p(c).edit().putString("occLog", n.toString()).apply();
        } catch (Exception ignored) {}
    }

    /** Received notices plus the occasions of the coming year (by date), for the occasions screen. */
    static String data(Context c) {
        try {
            org.json.JSONObject r = new org.json.JSONObject();
            r.put("log", new org.json.JSONArray(Store.p(c).getString("occLog", "[]")));
            org.json.JSONArray next = new org.json.JSONArray();
            java.util.Calendar g = java.util.Calendar.getInstance();
            g.set(java.util.Calendar.HOUR_OF_DAY, 12); g.set(java.util.Calendar.MINUTE, 0);
            for (int i = 0; i < 360; i++) {
                long ms = g.getTimeInMillis() + i * 86400000L;
                int[] h = hijri(ms);
                String[] e = h[1] == 13 ? null : eve(h[0], h[1], "");
                String[] d = day(h[0], h[1]);
                if (h[0] == 12 && h[1] == 9) e = null;   // Arafah: keep the day entry only
                for (String[] x : new String[][]{e, d}) {
                    if (x == null) continue;
                    String t = x[0].replace("غدًا ", "").replace("اليوم ", "");
                    if (h[0] == 7 && h[1] == 1) t = "🌙 دخول شهر رجب";
                    next.put(new org.json.JSONObject().put("t", ms).put("title", t));
                }
            }
            r.put("next", next);
            return r.toString();
        } catch (Exception e) { return "{\"log\":[],\"next\":[]}"; }
    }
}
