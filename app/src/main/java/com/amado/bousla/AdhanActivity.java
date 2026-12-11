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
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Full-screen adhan over the lock screen: Islamic background, «إخفاء» keeps the adhan, «إيقاف» stops it. */
public class AdhanActivity extends Activity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private TextView clock;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!AdhanService.running) { finish(); return; }
            clock.setText(new java.text.SimpleDateFormat("h:mm", new java.util.Locale("ar", "EG")).format(new java.util.Date()));
            h.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle s) {
        super.onCreate(s);
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); }
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 21) { getWindow().setStatusBarColor(0xFF04281B); getWindow().setNavigationBarColor(0xFF021A11); }

        String prayer = getIntent().getStringExtra("prayer");

        FrameLayout root = new FrameLayout(this);
        ImageView bg = new ImageView(this);
        bg.setImageResource(R.drawable.adhan_bg);
        bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(bg, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int top = Math.round(getResources().getDisplayMetrics().heightPixels * 0.12f);
        col.setPadding(dp(28), top, dp(28), dp(24));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo3d);
        col.addView(logo, new LinearLayout.LayoutParams(dp(84), dp(84)));
        col.addView(space(14));
        col.addView(tv("حان الآن موعد أذان", 20, 0xFFEFEFEF, false));
        col.addView(tv(prayer == null ? "الصلاة" : prayer, 46, 0xFFF0D28A, true));
        clock = tv("", 30, 0xFFFFFFFF, true);
        col.addView(clock);
        col.addView(space(16));
        TextView call = tv("«حيَّ على الصلاة، حيَّ على الفلاح»", 21, 0xFFE8D7A8, false);
        call.setTypeface(Typeface.SERIF, Typeface.BOLD);
        col.addView(call);
        col.addView(space(34));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        Button stop = btn("⏹  إيقاف الأذان", 0xFFD9B45A, 0xFF06301F);
        stop.setOnClickListener(v -> {
            try { startService(new Intent(this, AdhanService.class).setAction("stop")); }
            catch (Exception e) { stopService(new Intent(this, AdhanService.class)); }
            finish();
        });
        Button hide = btn("إخفاء", 0x40FFFFFF, 0xFFFFFFFF);
        hide.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, dp(64), 1.4f);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, dp(64), 1f);
        lp2.setMarginStart(dp(12));
        row.addView(stop, lp1);
        row.addView(hide, lp2);
        col.addView(row, new LinearLayout.LayoutParams(-1, -2));
        col.addView(space(10));
        col.addView(tv("«إخفاء» يغلق الشاشة ويُكمل الأذان", 13, 0xCCFFFFFF, false));

        root.addView(col, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
    }

    @Override protected void onResume() { super.onResume(); h.post(tick); }
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(tick); }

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
        b.setText(s); b.setTextSize(20); b.setTextColor(fg); b.setAllCaps(false); b.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable d = new GradientDrawable(); d.setColor(bg); d.setCornerRadius(dp(20));
        if ((bg >>> 24) < 0xFF) d.setStroke(dp(1), 0x88F0D28A);
        b.setBackground(d);
        return b;
    }
}
