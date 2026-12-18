package app.mocvideo;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.media.session.MediaSession;
import android.os.Build;
import android.os.IBinder;

/** Giữ tiến trình phát âm thanh YouTube chạy nền khi thoát màn hình chính hoặc tắt màn hình. */
public final class PlaybackService extends Service {
    public static final String CHANNEL_ID = "mocvideo_bg_play";
    public static final String ACTION_START = "app.mocvideo.ACTION_BG_START";
    public static final String ACTION_TOGGLE = "app.mocvideo.ACTION_BG_TOGGLE";
    public static final String ACTION_STOP = "app.mocvideo.ACTION_BG_STOP";
    public static final String ACTION_NEXT = "app.mocvideo.ACTION_BG_NEXT";
    public static final String ACTION_PREV = "app.mocvideo.ACTION_BG_PREV";
    public static final String EXTRA_TITLE = "title";
    public static final String EXTRA_PLAYING = "playing";

    public interface ControlListener {
        void onToggleFromNotification();
        void onStopFromNotification();
        void onNextFromNotification();
        void onPreviousFromNotification();
    }

    private static ControlListener listener;
    private static MediaSession session;
    private static Bitmap artwork;

    public static void setListener(ControlListener l) {
        listener = l;
    }

    /** Phiên media của app, để thông báo hiện như trình phát nhạc (có nút trên màn hình khóa). */
    public static void setMediaSession(MediaSession s) {
        session = s;
    }

    /** Ảnh bìa video đang phát, hiện làm ảnh lớn của thông báo (null thì không có ảnh). */
    public static void setArtwork(Bitmap b) {
        artwork = b;
    }

    public static void update(Context ctx, String title, boolean playing) {
        try {
            Intent i = new Intent(ctx, PlaybackService.class);
            i.setAction(ACTION_START);
            i.putExtra(EXTRA_TITLE, title);
            i.putExtra(EXTRA_PLAYING, playing);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ctx.startForegroundService(i);
            } else {
                ctx.startService(i);
            }
        } catch (Exception ignored) {
        }
    }

    public static void stop(Context ctx) {
        try {
            ctx.stopService(new Intent(ctx, PlaybackService.class));
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "Phát nền YouTube", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.createNotificationChannel(ch);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;
        String action = intent.getAction();
        if (ACTION_TOGGLE.equals(action)) {
            if (listener != null) listener.onToggleFromNotification();
            return START_NOT_STICKY;
        }
        if (ACTION_NEXT.equals(action)) {
            if (listener != null) listener.onNextFromNotification();
            return START_NOT_STICKY;
        }
        if (ACTION_PREV.equals(action)) {
            if (listener != null) listener.onPreviousFromNotification();
            return START_NOT_STICKY;
        }
        if (ACTION_STOP.equals(action)) {
            if (listener != null) listener.onStopFromNotification();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }

        String title = intent.getStringExtra(EXTRA_TITLE);
        if (title == null || title.isEmpty()) title = "Đang phát YouTube chạy nền";
        boolean playing = intent.getBooleanExtra(EXTRA_PLAYING, true);

        // Tên, ảnh, thời lượng trên thẻ điều khiển do MainActivity đặt (refreshMediaSession), không đặt lại ở đây
        // để khỏi ghi đè mất ảnh và thời lượng.
        Notification notif = buildNotification(title, playing);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(1001, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(1001, notif);
        }
        return START_NOT_STICKY;
    }

    private PendingIntent actionIntent(String action, int requestCode) {
        Intent i = new Intent(this, PlaybackService.class).setAction(action);
        return PendingIntent.getService(this, requestCode, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private Notification buildNotification(String title, boolean playing) {
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentPi = PendingIntent.getActivity(this, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        // Giống YouTube: Trước, Phát/Dừng, Tiếp hiện ngay ở dạng thu gọn; nút Tắt nằm ở dạng mở rộng.
        Notification.MediaStyle style = new Notification.MediaStyle().setShowActionsInCompactView(0, 1, 2);
        if (session != null) style.setMediaSession(session.getSessionToken());

        Bitmap art = artwork;
        if (art != null) b.setLargeIcon(art);

        return b.setSmallIcon(R.drawable.ic_play)
                .setContentTitle(title)
                .setContentText(playing ? "Đang phát nền (bấm để mở lại)" : "Đã tạm dừng")
                .setContentIntent(contentPi)
                .setOngoing(playing)
                .setCategory(Notification.CATEGORY_TRANSPORT)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setStyle(style)
                .addAction(R.drawable.ic_prev, "Trước", actionIntent(ACTION_PREV, 3))
                .addAction(playing ? R.drawable.ic_pause : R.drawable.ic_play,
                        playing ? "Tạm dừng" : "Phát tiếp", actionIntent(ACTION_TOGGLE, 1))
                .addAction(R.drawable.ic_next, "Tiếp", actionIntent(ACTION_NEXT, 4))
                .addAction(R.drawable.ic_close, "Tắt", actionIntent(ACTION_STOP, 2))
                .build();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}