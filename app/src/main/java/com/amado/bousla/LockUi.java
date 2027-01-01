package com.amado.bousla;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The prayer-lock screen, built once and used both as an overlay and inside LockActivity. */
class LockUi {
    interface Actions { void done(); void pray(); }

    static FrameLayout build(Context c, String pkg, Actions act) {
        String title = Store.p(c).getString("lockTitle", "");
        FrameLayout root = new FrameLayout(c);
        root.setClickable(true);
        ImageView bg = new ImageView(c);
        bg.setImageResource(R.drawable.adhan_bg);
        bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(bg, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        col.setPadding(dp(c, 26), Math.round(c.getResources().getDisplayMetrics().heightPixels * 0.10f), dp(c, 26), dp(c, 24));

        col.addView(tv(c, "🔒", 40, 0xFFF0D28A, false));
        col.addView(tv(c, "حان وقت صلاة", 20, 0xFFEFEFEF, false));
        col.addView(tv(c, title.isEmpty() ? "الصلاة" : title, 44, 0xFFF0D28A, true));
        col.addView(space(c, 8));
        String name = "هذا التطبيق";
        if (pkg != null) {
            try { name = "«" + c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(pkg, 0)) + "»"; } catch (Exception ignored) {}
        }
        long until = Store.p(c).getLong("lockUntil", 0);
        String t = new java.text.SimpleDateFormat("h:mm", new java.util.Locale("ar", "EG")).format(new java.util.Date(until));
        col.addView(tv(c, name + " مقفل حتى الساعة " + t, 17, 0xFFFFFFFF, false));
        int m = (int) Math.max(1, Math.ceil((until - System.currentTimeMillis()) / 60000.0));
        col.addView(tv(c, "متبقٍّ " + Widgets.arDigits(String.valueOf(m)) + (m <= 10 ? " دقائق" : " دقيقة"), 15, 0xCCFFFFFF, false));
        col.addView(space(c, 18));
        TextView ay = tv(c, "﴿إِنَّ الصَّلَاةَ كَانَتْ عَلَى الْمُؤْمِنِينَ كِتَابًا مَّوْقُوتًا﴾", 20, 0xFFE8D7A8, false);
        ay.setTypeface(Typeface.SERIF, Typeface.BOLD);
        col.addView(ay);
        col.addView(space(c, 28));

        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        Button done = btn(c, "✓ صلّيت — افتح", 0xFFD9B45A, 0xFF06301F);
        done.setOnClickListener(v -> act.done());
        Button go = btn(c, "سأصلي الآن", 0x40FFFFFF, 0xFFFFFFFF);
        go.setOnClickListener(v -> act.pray());
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, dp(c, 62), 1.35f);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, dp(c, 62), 1f);
        l2.setMarginStart(dp(c, 12));
        row.addView(done, l1);
        row.addView(go, l2);
        col.addView(row, new LinearLayout.LayoutParams(-1, -2));
        col.addView(space(c, 10));
        col.addView(tv(c, "«سأصلي الآن» يفتح مواقيت الصلاة والقبلة", 13, 0xCCFFFFFF, false));
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));
        return root;
    }

    static int dp(Context c, int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
    static View space(Context c, int hh) { View v = new View(c); v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, hh))); return v; }
    static TextView tv(Context c, String s, int sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color); t.setGravity(Gravity.CENTER);
        t.setShadowLayer(8, 0, 2, 0xAA000000);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    static Button btn(Context c, String s, int bg, int fg) {
        Button b = new Button(c);
        b.setText(s); b.setTextSize(18); b.setTextColor(fg); b.setAllCaps(false); b.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable d = new GradientDrawable(); d.setColor(bg); d.setCornerRadius(dp(c, 20));
        if ((bg >>> 24) < 0xFF) d.setStroke(dp(c, 1), 0x88F0D28A);
        b.setBackground(d);
        return b;
    }
}
