// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.app.*;
import android.content.*;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.IBinder;

/** Radio with the screen off: keeps the app alive and puts the station with its buttons on the lock screen. */
public final class Sound extends Service {
    private static String title = "", sub = "";
    private static Bitmap pic;
    private static boolean plays, many, up;
    private MediaSession ms;

    static void show(Context c, String t, String s, Bitmap b, boolean p, boolean m) {
        title = t; sub = s; pic = b; plays = p; many = m;
        Intent i = new Intent(c, Sound.class);
        // begins while the station can be seen; later changes only bring it up to date
        if (!up && !p) return;
        if (Build.VERSION.SDK_INT >= 26 && !up) c.startForegroundService(i); else c.startService(i);
        up = true;
    }
    static void stop(Context c) { if (!up) return; up = false; c.stopService(new Intent(c, Sound.class)); }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        ms = new MediaSession(this, "TV-Plus");
        ms.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { act("play"); }
            @Override public void onPause() { act("pause"); }
            @Override public void onSkipToNext() { act("next"); }
            @Override public void onSkipToPrevious() { act("prev"); }
            @Override public void onStop() { act("stop"); }
        });
        ms.setActive(true);
        if (Build.VERSION.SDK_INT >= 26) { NotificationChannel n = new NotificationChannel("sound", U.t("Radio", "רדיו"), NotificationManager.IMPORTANCE_LOW); n.setShowBadge(false); getSystemService(NotificationManager.class).createNotificationChannel(n); }
    }

    private static void act(String s) {
        Deck d = Deck.now;
        if (d == null) return;
        if (s.equals("play") || s.equals("pause")) { if (d.playing() != s.equals("play")) d.toggle(); }
        else if (s.equals("toggle")) d.toggle(); else if (s.equals("next")) d.skip(1); else if (s.equals("prev")) d.skip(-1); else { if (d.playing()) d.toggle(); d.leave(); }
    }

    @Override public int onStartCommand(Intent i, int f, int id) {
        startForeground(7, note());
        if (i != null && i.getAction() != null) act(i.getAction());
        if (Deck.now == null) stopSelf();
        return START_NOT_STICKY;
    }

    private Notification.Action button(int icon, String t, String act) {
        return new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, icon), t, PendingIntent.getService(this, act.hashCode(), new Intent(this, Sound.class).setAction(act), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build();
    }

    @SuppressWarnings("deprecation")
    private Notification note() {
        MediaMetadata.Builder m = new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title).putString(MediaMetadata.METADATA_KEY_ARTIST, sub).putLong(MediaMetadata.METADATA_KEY_DURATION, -1);
        if (pic != null) m.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, pic);
        ms.setMetadata(m.build());
        long can = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_STOP | (many ? PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS : 0);
        ms.setPlaybackState(new PlaybackState.Builder().setActions(can).setState(plays ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1).build());
        Notification.Builder n = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "sound") : new Notification.Builder(this);
        int icon = getResources().getIdentifier("tvp_note", "drawable", getPackageName());
        n.setSmallIcon(icon).setContentTitle(title).setContentText(sub).setLargeIcon(pic).setShowWhen(false).setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(plays).setColor(U.ACC)
                .setContentIntent(PendingIntent.getActivity(this, 1, getPackageManager().getLaunchIntentForPackage(getPackageName()), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE))
                .setDeleteIntent(PendingIntent.getService(this, 2, new Intent(this, Sound.class).setAction("stop"), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        if (many) n.addAction(button(android.R.drawable.ic_media_previous, U.t("Previous", "הקודם"), "prev"));
        n.addAction(plays ? button(android.R.drawable.ic_media_pause, U.t("Pause", "השהיה"), "toggle") : button(android.R.drawable.ic_media_play, U.t("Play", "ניגון"), "toggle"));
        if (many) n.addAction(button(android.R.drawable.ic_media_next, U.t("Next", "הבא"), "next"));
        n.setStyle(new Notification.MediaStyle().setMediaSession(ms.getSessionToken()).setShowActionsInCompactView(many ? new int[]{0, 1, 2} : new int[]{0}));
        return n.build();
    }

    @Override public void onTaskRemoved(Intent i) { act("stop"); stopSelf(); }
    @Override public void onDestroy() { up = false; ms.release(); super.onDestroy(); }
}
