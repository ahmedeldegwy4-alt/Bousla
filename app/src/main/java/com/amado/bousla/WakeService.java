package com.amado.bousla;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;

/** Wake-up alarm (before Fajr / at sunrise): rings with the phone's alarm tone until stopped or snoozed. */
public class WakeService extends Service {
    static final String CH = "bousla_wake";
    static final int NOTIF = 7995;
    static volatile boolean running = false;
    private MediaPlayer mp;
    private CallGuard guard;
    private Vibrator vib;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable autoStop = this::stopSelf;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent in, int flags, int startId) {
        String act = in != null ? in.getAction() : null;
        if ("stop".equals(act)) { stopSelf(); return START_NOT_STICKY; }
        if ("snooze".equals(act)) {
            Scheduler.wakeSnooze(this, in.getStringExtra("id"), in.getStringExtra("title"));
            stopSelf(); return START_NOT_STICKY;
        }
        String id = in != null ? in.getStringExtra("id") : "fajr";
        String title = in != null && in.getStringExtra("title") != null ? in.getStringExtra("title") : "⏰ منبّه";
        String text = "sunrise".equals(id) ? "أشرقت الشمس — «اللهم بك أصبحنا». بعد ربع ساعة يبدأ وقت الضحى."
                : "قم يا عبد الله — توضّأ وصلِّ ركعتين قبل الفجر، واستغفر في السحر.";
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH) == null) {
            NotificationChannel ch = new NotificationChannel(CH, "المنبّه", NotificationManager.IMPORTANCE_HIGH);
            ch.setSound(null, null);
            ch.setDescription("منبّه قبل الفجر ومنبّه الشروق");
            nm.createNotificationChannel(ch);
        }
        PendingIntent piStop = PendingIntent.getService(this, 11, new Intent(this, WakeService.class).setAction("stop"),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent piSnooze = PendingIntent.getService(this, 12, new Intent(this, WakeService.class).setAction("snooze")
                .putExtra("id", id).putExtra("title", title), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent open = new Intent(this, WakeActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        open.putExtra("id", id).putExtra("title", title).putExtra("text", text);
        PendingIntent piOpen = PendingIntent.getActivity(this, 13, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_stat).setContentTitle(title).setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(piOpen).setCategory(Notification.CATEGORY_ALARM).setOngoing(true)
                .setFullScreenIntent(piOpen, true)
                .addAction(new Notification.Action.Builder(null, "⏹ استيقظت", piStop).build())
                .addAction(new Notification.Action.Builder(null, "😴 بعد ١٠ دقائق", piSnooze).build());
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF, b.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(NOTIF, b.build());
        if (!"stopped".equals(RadioService.state)) { try { stopService(new Intent(this, RadioService.class)); } catch (Exception ignored) {} }
        running = true;
        ring();
        try { startActivity(open); } catch (Exception ignored) {}
        h.removeCallbacks(autoStop);
        h.postDelayed(autoStop, 3 * 60_000L);
        return START_NOT_STICKY;
    }

    private void ring() {
        release();
        guard = new CallGuard(this, this::stopSelf);
        if (!guard.start(AudioAttributes.USAGE_ALARM)) { stopSelf(); return; }
        try {
            Uri u = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM);
            if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            mp.setDataSource(this, u);
            mp.setLooping(true);
            mp.prepare();
            mp.start();
        } catch (Exception e) { /* no tone: vibration still wakes */ }
        try {
            vib = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            long[] pat = {0, 800, 600};
            if (vib != null) { if (Build.VERSION.SDK_INT >= 26) vib.vibrate(VibrationEffect.createWaveform(pat, 0)); else vib.vibrate(pat, 0); }
        } catch (Exception ignored) {}
    }

    private void release() {
        if (guard != null) { guard.stop(); guard = null; }
        if (mp != null) { try { mp.stop(); } catch (Exception ignored) {} try { mp.release(); } catch (Exception ignored) {} mp = null; }
        if (vib != null) { try { vib.cancel(); } catch (Exception ignored) {} vib = null; }
    }

    @Override
    public void onDestroy() {
        running = false;
        h.removeCallbacks(autoStop);
        release();
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE); else stopForeground(true);
        super.onDestroy();
    }
}
