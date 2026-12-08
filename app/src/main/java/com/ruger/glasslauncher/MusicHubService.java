package com.ruger.glasslauncher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

/**
 * Android Foreground Service for uninterrupted background audio playback.
 * Ensures "Music Hub Ruger" keeps playing smoothly while navigating menus or other TV apps.
 */
public final class MusicHubService extends Service {
    public static final String ACTION_PLAY = "com.ruger.glasslauncher.ACTION_PLAY";
    public static final String ACTION_PAUSE = "com.ruger.glasslauncher.ACTION_PAUSE";
    public static final String ACTION_NEXT = "com.ruger.glasslauncher.ACTION_NEXT";
    public static final String ACTION_PREV = "com.ruger.glasslauncher.ACTION_PREV";

    private static final String CHANNEL_ID = "ruger_music_playback";
    private static final int NOTIF_ID = 8801;

    private MusicHubEngine engine;

    @Override
    public void onCreate() {
        super.onCreate();
        engine = MusicHubEngine.getInstance(this);
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.getAction() != null) {
            String action = intent.getAction();
            if (ACTION_PLAY.equals(action)) {
                if (!engine.isPlaying()) engine.togglePlayPause();
            } else if (ACTION_PAUSE.equals(action)) {
                if (engine.isPlaying()) engine.togglePlayPause();
            } else if (ACTION_NEXT.equals(action)) {
                engine.playNext();
            } else if (ACTION_PREV.equals(action)) {
                engine.playPrev();
            }
        }

        Notification notif = buildNotification();
        try {
            startForeground(NOTIF_ID, notif);
        } catch (Exception ignored) {}

        return START_STICKY;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel chan = new NotificationChannel(
                    CHANNEL_ID, "Music Hub Playback", NotificationManager.IMPORTANCE_LOW);
            chan.setDescription("Background audio playback for Glass Launcher");
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(chan);
        }
    }

    private Notification buildNotification() {
        Intent launchIntent = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ? PendingIntent.FLAG_IMMUTABLE : 0));

        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder = new Notification.Builder(this, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(this);
        }

        MusicHubEngine.Track cur = engine != null ? engine.getCurrentTrack() : null;
        String title = cur != null ? cur.title : "Music Hub Ruger";
        String artist = cur != null ? cur.artist : "Background Music Engine";

        return builder
                .setContentTitle(title)
                .setContentText(artist)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
    }
}
