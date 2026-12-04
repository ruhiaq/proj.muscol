// GitHub 경로: android/app/src/main/java/com/musecoll/app/MediaService.java
package com.musecoll.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;

import java.io.InputStream;
import java.net.URL;

/** 음악 재생 중 앱을 "실행 중"으로 유지하는 포그라운드 서비스 + 알림창/잠금화면/이어폰 컨트롤 */
public class MediaService extends Service {
    static final String CH = "musecoll_play";
    static final Handler MAIN = new Handler(Looper.getMainLooper());
    static volatile MediaService inst;
    static volatile String title = "Musecoll", artist = "", artUrl = "";
    static volatile boolean playing = false;
    static volatile long durMs = 0, posMs = 0, posAt = 0;
    static volatile Bitmap art = null;

    MediaSession session;
    PowerManager.WakeLock wl;

    /* ---- 웹 화면에서 오는 정보 ---- */
    static void setMeta(Context c, String t, String a, String url) {
        title = t.isEmpty() ? "Musecoll" : t;
        artist = a;
        durMs = 0;
        posMs = 0;
        posAt = SystemClock.elapsedRealtime();
        if (!url.equals(artUrl)) {
            artUrl = url;
            art = null;
            loadArt(url);
        }
        push(c);
    }

    static void setState(Context c, boolean p, long pos) {
        playing = p;
        posMs = pos;
        posAt = SystemClock.elapsedRealtime();
        push(c);
    }

    static void setPos(Context c, long d, long pos) {
        durMs = d;
        posMs = pos;
        posAt = SystemClock.elapsedRealtime();
        push(c);
    }

    static void loadArt(final String url) {
        if (url == null || url.isEmpty()) return;
        new Thread(() -> {
            try (InputStream in = new URL(url).openStream()) {
                Bitmap b = BitmapFactory.decodeStream(in);
                if (b != null && url.equals(artUrl)) {
                    art = Bitmap.createScaledBitmap(b, 256, 256, true); // 위젯·알림에 쓰기 좋게 작게
                    final MediaService s = inst;
                    if (s != null) MAIN.post(s::refresh);
                }
            } catch (Exception e) { }
        }).start();
    }

    static void push(Context c) {
        final MediaService s = inst;
        if (s != null) {
            MAIN.post(s::refresh);
            return;
        }
        if (!playing) return; // 재생이 시작될 때만 서비스를 켬
        try {
            Intent i = new Intent(c, MediaService.class);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Exception e) { }
    }

    static void stop() {
        final MediaService s = inst;
        if (s != null) MAIN.post(s::stopSelf);
    }

    static void cmd(String action) {
        MainActivity.js("window.__mc('" + action + "')");
    }

    /* ---- 서비스 본체 ---- */
    @Override
    public IBinder onBind(Intent i) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        inst = this;
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CH, "음악 재생", NotificationManager.IMPORTANCE_LOW));

        session = new MediaSession(this, "Musecoll");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { cmd("play"); }
            @Override public void onPause() { cmd("pause"); }
            @Override public void onStop() { cmd("pause"); }
            @Override public void onSkipToNext() { cmd("nexttrack"); }
            @Override public void onSkipToPrevious() { cmd("previoustrack"); }
            @Override public void onSeekTo(long p) { MainActivity.js("window.__mc('seekto'," + (p / 1000.0) + ")"); }
        });
        session.setActive(true);

        PowerManager pm = getSystemService(PowerManager.class);
        wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Musecoll:play");
    }

    @Override
    public int onStartCommand(Intent i, int flags, int startId) {
        String a = i == null ? null : i.getAction();
        if ("prev".equals(a)) cmd("previoustrack");
        else if ("next".equals(a)) cmd("nexttrack");
        else if ("toggle".equals(a)) cmd(playing ? "pause" : "play");
        refresh();
        return START_STICKY;
    }

    void refresh() {
        if (session == null) return;
        long pos = posMs + (playing ? SystemClock.elapsedRealtime() - posAt : 0);
        PlaybackState ps = new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                        | PlaybackState.ACTION_STOP | PlaybackState.ACTION_SKIP_TO_NEXT
                        | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO)
                .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, pos, playing ? 1f : 0f)
                .build();
        session.setPlaybackState(ps);

        Bitmap b = art;
        MediaMetadata.Builder mb = new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, durMs > 0 ? durMs : -1);
        if (b != null) mb.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, b);
        session.setMetadata(mb.build());

        Notification n = build(b);
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(1, n);

        if (playing) {
            if (!wl.isHeld()) wl.acquire(6L * 60 * 60 * 1000);
        } else if (wl.isHeld()) {
            wl.release();
        }
        MuseWidget.refresh(this); // 홈 화면 위젯도 같이 갱신
    }

    Notification build(Bitmap b) {
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder nb = new Notification.Builder(this, CH)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(title)
                .setContentText(artist)
                .setContentIntent(open)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setStyle(new Notification.MediaStyle()
                        .setMediaSession(session.getSessionToken())
                        .setShowActionsInCompactView(0, 1, 2));
        if (b != null) nb.setLargeIcon(b);
        nb.addAction(android.R.drawable.ic_media_previous, "이전", act("prev"));
        nb.addAction(playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play,
                playing ? "일시정지" : "재생", act("toggle"));
        nb.addAction(android.R.drawable.ic_media_next, "다음", act("next"));
        return nb.build();
    }

    PendingIntent act(String a) {
        return PendingIntent.getService(this, a.hashCode(),
                new Intent(this, MediaService.class).setAction(a),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    @Override
    public void onDestroy() {
        inst = null;
        playing = false;
        MuseWidget.refresh(getApplicationContext());
        if (wl != null && wl.isHeld()) wl.release();
        if (session != null) {
            session.setActive(false);
            session.release();
            session = null;
        }
        super.onDestroy();
    }
}
