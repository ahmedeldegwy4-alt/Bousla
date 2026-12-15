package com.amado.bousla;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.IBinder;

/** Plays the adhan in the foreground so it is not cut off, with a stop button. */
public class AdhanService extends Service {
    static final String CH = "bousla_adhan";
    static final int NOTIF = 7997;
    static volatile boolean running = false;
    private MediaPlayer mp;
    private CallGuard guard;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent in, int flags, int startId) {
        if (in != null && "stop".equals(in.getAction())) { stopSelf(); return START_NOT_STICKY; }
        String prayer = in != null ? in.getStringExtra("prayer") : null;
        String sheikh = in != null ? in.getStringExtra("sheikh") : null;
        if (sheikh == null) sheikh = "refaat";
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH) == null) {
            NotificationChannel ch = new NotificationChannel(CH, "الأذان", NotificationManager.IMPORTANCE_HIGH);
            ch.setSound(null, null);
            ch.setDescription("الأذان في مواقيت الصلاة");
            nm.createNotificationChannel(ch);
        }
        Intent stop = new Intent(this, AdhanService.class).setAction("stop");
        PendingIntent piStop = PendingIntent.getService(this, 1, stop, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        boolean screen = Store.p(this).getBoolean("adhanScreen", true);
        Intent open = screen
                ? new Intent(this, AdhanActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION | Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("prayer", prayer)
                : new Intent(this, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("kind", "prayer").putExtra("id", "");
        PendingIntent piOpen = PendingIntent.getActivity(this, 2, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String title = prayer != null ? "🕌 حان الآن موعد أذان " + prayer : "🕌 الأذان";
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_stat).setContentTitle(title).setContentText("«حيّ على الصلاة، حيّ على الفلاح»")
                .setContentIntent(piOpen).setDeleteIntent(piStop).setCategory(Notification.CATEGORY_ALARM)
                .addAction(new Notification.Action.Builder(null, "⏹ إيقاف الأذان", piStop).build());
        if (screen) b.setFullScreenIntent(piOpen, true);
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF, b.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(NOTIF, b.build());
        if (!"stopped".equals(RadioService.state)) { try { stopService(new Intent(this, RadioService.class)); } catch (Exception ignored) {} }
        running = true;
        play(sheikh);
        if (screen && running) { try { startActivity(open); } catch (Exception ignored) {} }
        return START_NOT_STICKY;
    }

    private void play(String sheikh) {
        release();
        guard = new CallGuard(this, this::stopSelf);
        if (!guard.start(AudioAttributes.USAGE_ALARM)) { stopSelf(); return; }   // in a call: no adhan sound
        // The adhan must never be silent: the chosen voice from the app, else from the website, else Sheikh Refaat.
        if ("custom".equals(sheikh) || sheikh.startsWith("file:")) {
            String fn = "custom".equals(sheikh) ? "adhan_custom" : "adhan_custom_" + sheikh.substring(5);
            if (playFile(new java.io.File(getFilesDir(), fn))) return;
            sheikh = "refaat";
        }
        if (playAsset(sheikh)) return;
        if (playUrl("https://ahmedeldegwy4-alt.github.io/Bousla/adhan/" + sheikh + ".mp3")) return;
        if (!"refaat".equals(sheikh) && playAsset("refaat")) return;
        stopSelf();
    }

    private MediaPlayer newPlayer() {
        MediaPlayer m = new MediaPlayer();
        m.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
        m.setOnCompletionListener(x -> stopSelf());
        return m;
    }

    private boolean playAsset(String name) {
        try {
            AssetFileDescriptor fd = getAssets().openFd("adhan/" + name + ".mp3");
            mp = newPlayer();
            mp.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength());
            fd.close();
            mp.setOnErrorListener((m, w, e) -> { stopSelf(); return true; });
            mp.prepare();
            mp.start();
            return true;
        } catch (Exception e) {
            if (mp != null) { try { mp.release(); } catch (Exception ignored) {} mp = null; }
            return false;
        }
    }

    private boolean playFile(java.io.File f) {
        if (!f.exists() || f.length() == 0) return false;
        try {
            mp = newPlayer();
            mp.setDataSource(f.getAbsolutePath());
            mp.setOnErrorListener((m, w, e) -> { release(); if (!playAsset("refaat")) stopSelf(); return true; });
            mp.prepare();
            mp.start();
            return true;
        } catch (Exception e) {
            if (mp != null) { try { mp.release(); } catch (Exception ignored) {} mp = null; }
            return false;
        }
    }

    private boolean playUrl(String url) {
        try {
            mp = newPlayer();
            mp.setDataSource(url);
            mp.setOnErrorListener((m, w, e) -> { release(); if (!playAsset("refaat")) stopSelf(); return true; });
            mp.setOnPreparedListener(MediaPlayer::start);
            mp.prepareAsync();
            return true;
        } catch (Exception e) {
            if (mp != null) { try { mp.release(); } catch (Exception ignored) {} mp = null; }
            return false;
        }
    }

    private void release() {
        if (guard != null) { guard.stop(); guard = null; }
        if (mp != null) { try { mp.stop(); } catch (Exception ignored) {} try { mp.release(); } catch (Exception ignored) {} mp = null; }
    }

    @Override
    public void onDestroy() {
        running = false;
        release();
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE); else stopForeground(true);
        super.onDestroy();
    }
}
