package com.amado.bousla;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.graphics.Color;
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
import android.widget.LinearLayout;
import android.widget.TextView;

/** Full-screen alarm: shows over the lock screen with big «استيقظت» and «غفوة» buttons. */
public class WakeActivity extends Activity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private TextView clock;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!WakeService.running) { finish(); return; }
            clock.setText(new java.text.SimpleDateFormat("h:mm", new java.util.Locale("ar", "EG")).format(new java.util.Date()));
            h.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle s) {
        super.onCreate(s);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
            KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
            if (km != null) km.requestDismissKeyguard(this, null);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 21) { getWindow().setStatusBarColor(0xFF06482F); getWindow().setNavigationBarColor(0xFF06482F); }

        Intent in = getIntent();
        String id = in.getStringExtra("id"), title = in.getStringExtra("title"), text = in.getStringExtra("text");
        if (title == null) title = "⏰ منبّه";
        if (text == null) text = "";

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(dp(28), dp(40), dp(28), dp(40));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF0B5E3E, 0xFF04301F});
        root.setBackground(bg);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        clock = tv("", 64, 0xFFFFFFFF, true);
        TextView t1 = tv(title, 26, 0xFFD9B45A, true);
        TextView t2 = tv(text, 19, 0xFFEFEFEF, false);
        t2.setLineSpacing(0, 1.3f);
        root.addView(clock);
        root.addView(space(18));
        root.addView(t1);
        root.addView(space(14));
        root.addView(t2);
        root.addView(space(48));

        Button stop = btn("⏹  استيقظت", 0xFFD9B45A, 0xFF06301F);
        final String fTitle = title;
        stop.setOnClickListener(v -> { send("stop", id, fTitle); finish(); });
        Button snooze = btn("😴  غفوة ١٠ دقائق", 0x33FFFFFF, 0xFFFFFFFF);
        snooze.setOnClickListener(v -> { send("snooze", id, fTitle); finish(); });
        root.addView(stop, new LinearLayout.LayoutParams(-1, dp(72)));
        root.addView(space(16));
        root.addView(snooze, new LinearLayout.LayoutParams(-1, dp(64)));
        setContentView(root);
    }

    private void send(String act, String id, String title) {
        Intent i = new Intent(this, WakeService.class).setAction(act).putExtra("id", id).putExtra("title", title);
        try { startService(i); } catch (Exception e) { stopService(new Intent(this, WakeService.class)); }
    }

    @Override protected void onResume() { super.onResume(); h.post(tick); }
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(tick); }
    @Override public void onBackPressed() { /* must choose a button */ }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private View space(int h) { View v = new View(this); v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(h))); return v; }
    private TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color); t.setGravity(Gravity.CENTER);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    private Button btn(String s, int bg, int fg) {
        Button b = new Button(this);
        b.setText(s); b.setTextSize(22); b.setTextColor(fg); b.setAllCaps(false); b.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable d = new GradientDrawable(); d.setColor(bg); d.setCornerRadius(dp(20));
        b.setBackground(d);
        return b;
    }
}
