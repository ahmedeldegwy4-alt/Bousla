package com.amado.bousla;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;

/** Fallback lock screen (when drawing over other apps is not allowed), and the target of the lock notification. */
public class LockActivity extends Activity {
    static volatile boolean visible = false;

    @Override
    protected void onCreate(Bundle s) {
        super.onCreate(s);
        if (Build.VERSION.SDK_INT >= 21) { getWindow().setStatusBarColor(0xFF04281B); getWindow().setNavigationBarColor(0xFF021A11); }
        show(getIntent());
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); show(i); }

    private void show(Intent i) {
        if (!LockService.active(this)) { finish(); return; }
        setContentView(LockUi.build(this, i == null ? null : i.getStringExtra("pkg"), new LockUi.Actions() {
            @Override public void done() { LockService.unlock(LockActivity.this); finish(); }
            @Override public void pray() {
                startActivity(new Intent(LockActivity.this, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        .putExtra("kind", "prayer").putExtra("id", ""));
                finish();
            }
        }));
    }

    @Override protected void onResume() { super.onResume(); visible = true; }
    @Override protected void onPause() { super.onPause(); visible = false; finish(); }

    @Override
    public void onBackPressed() {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(home); } catch (Exception ignored) {}
        finish();
    }
}
