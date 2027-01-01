package com.amado.bousla;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shown over a locked app during prayer time. */
public class LockActivity extends Activity {
    static volatile boolean visible = false;
    private final Handler h = new Handler(Looper.getMainLooper());
    private TextView left, appLine;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            long until = Store.p(LockActivity.this).getLong("lockUntil", 0), now = System.currentTimeMillis();
            if (now >= until) { finish(); return; }
            int m = (int) Math.ceil((until - now) / 60000.0);
            left.setText("متبقٍّ " + Widgets.arDigits(String.valueOf(m)) + (m <= 10 ? " دقائق" : " دقيقة"));
            h.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle s) {
        super.onCreate(s);
        if (Build.VERSION.SDK_INT >= 21) { getWindow().setStatusBarColor(0xFF04281B); getWindow().setNavigationBarColor(0xFF021A11); }
        String title = Store.p(this).getString("lockTitle", "");

        FrameLayout root = new FrameLayout(this);
        ImageView bg = new ImageView(this);
        bg.setImageResource(R.drawable.adhan_bg);
        bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(bg, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        col.setPadding(dp(26), Math.round(getResources().getDisplayMetrics().heightPixels * 0.10f), dp(26), dp(24));

        TextView lock = tv("🔒", 40, 0xFFF0D28A, false);
        col.addView(lock);
        col.addView(tv("حان وقت صلاة", 20, 0xFFEFEFEF, false));
        col.addView(tv(title.isEmpty() ? "الصلاة" : title, 44, 0xFFF0D28A, true));
        col.addView(space(8));
        appLine = tv("", 17, 0xFFFFFFFF, false);
        col.addView(appLine);
        left = tv("", 15, 0xCCFFFFFF, false);
        col.addView(left);
        col.addView(space(18));
        TextView ay = tv("﴿إِنَّ الصَّلَاةَ كَانَتْ عَلَى الْمُؤْمِنِينَ كِتَابًا مَّوْقُوتًا﴾", 20, 0xFFE8D7A8, false);
        ay.setTypeface(Typeface.SERIF, Typeface.BOLD);
        col.addView(ay);
        col.addView(space(28));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        Button done = btn("✓ صلّيت — افتح", 0xFFD9B45A, 0xFF06301F);
        done.setOnClickListener(v -> { LockService.unlock(this); finish(); });
        Button go = btn("سأصلي الآن", 0x40FFFFFF, 0xFFFFFFFF);
        go.setOnClickListener(v -> {
            Intent i = new Intent(this, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra("kind", "prayer").putExtra("id", "");
            startActivity(i);
            finish();
        });
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, dp(62), 1.35f);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, dp(62), 1f);
        l2.setMarginStart(dp(12));
        row.addView(done, l1);
        row.addView(go, l2);
        col.addView(row, new LinearLayout.LayoutParams(-1, -2));
        col.addView(space(10));
        col.addView(tv("«سأصلي الآن» يفتح مواقيت الصلاة والقبلة", 13, 0xCCFFFFFF, false));

        root.addView(col, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        showApp(getIntent());
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); showApp(i); }

    private void showApp(Intent i) {
        String pkg = i == null ? null : i.getStringExtra("pkg");
        String name = "هذا التطبيق";
        if (pkg != null) {
            try { name = "«" + getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)) + "»"; } catch (Exception ignored) {}
        }
        long until = Store.p(this).getLong("lockUntil", 0);
        String t = new java.text.SimpleDateFormat("h:mm", new java.util.Locale("ar", "EG")).format(new java.util.Date(until));
        appLine.setText(name + " مقفل حتى الساعة " + t);
    }

    @Override protected void onResume() { super.onResume(); visible = true; h.post(tick); }
    @Override protected void onPause() { super.onPause(); visible = false; h.removeCallbacks(tick); }

    @Override
    public void onBackPressed() {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(home); } catch (Exception ignored) {}
        finish();
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private View space(int hh) { View v = new View(this); v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(hh))); return v; }
    private TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color); t.setGravity(Gravity.CENTER);
        t.setShadowLayer(8, 0, 2, 0xAA000000);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    private Button btn(String s, int bg, int fg) {
        Button b = new Button(this);
        b.setText(s); b.setTextSize(18); b.setTextColor(fg); b.setAllCaps(false); b.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable d = new GradientDrawable(); d.setColor(bg); d.setCornerRadius(dp(20));
        if ((bg >>> 24) < 0xFF) d.setStroke(dp(1), 0x88F0D28A);
        b.setBackground(d);
        return b;
    }
}
