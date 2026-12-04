// GitHub 경로: android/app/src/main/java/com/musecoll/app/MuseWidget.java
package com.musecoll.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.widget.RemoteViews;
import android.widget.Toast;

/** 홈 화면 음악 위젯: 자켓 + 제목 + 이전/재생/다음 */
public class MuseWidget extends AppWidgetProvider {
    static final String A = "com.musecoll.app.W_";

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        m.updateAppWidget(ids, build(c));
    }

    @Override
    public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        String a = i.getAction();
        if (a == null || !a.startsWith(A)) return;
        if (MainActivity.web == null) {
            Toast.makeText(c, "앱을 먼저 열어 곡을 재생해 주세요", Toast.LENGTH_SHORT).show();
            return;
        }
        String k = a.substring(A.length());
        if (k.equals("prev")) MediaService.cmd("previoustrack");
        else if (k.equals("next")) MediaService.cmd("nexttrack");
        else MediaService.cmd(MediaService.playing ? "pause" : "play");
    }

    static RemoteViews build(Context c) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.setTextViewText(R.id.w_title, MediaService.title);
        v.setTextViewText(R.id.w_artist, MediaService.artist);
        Bitmap b = MediaService.art;
        if (b != null) v.setImageViewBitmap(R.id.w_art, b);
        else v.setImageViewResource(R.id.w_art, R.drawable.widget_art_empty);
        v.setImageViewResource(R.id.w_play, MediaService.playing ? R.drawable.ic_pause : R.drawable.ic_play);
        v.setOnClickPendingIntent(R.id.w_prev, bc(c, "prev"));
        v.setOnClickPendingIntent(R.id.w_play, bc(c, "toggle"));
        v.setOnClickPendingIntent(R.id.w_next, bc(c, "next"));
        PendingIntent open = PendingIntent.getActivity(c, 0,
                new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        v.setOnClickPendingIntent(R.id.w_root, open);
        return v;
    }

    static PendingIntent bc(Context c, String k) {
        Intent i = new Intent(c, MuseWidget.class).setAction(A + k);
        return PendingIntent.getBroadcast(c, k.hashCode(), i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static void refresh(Context c) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            int[] ids = m.getAppWidgetIds(new ComponentName(c, MuseWidget.class));
            if (ids.length > 0) m.updateAppWidget(ids, build(c));
        } catch (Exception e) { }
    }
}
