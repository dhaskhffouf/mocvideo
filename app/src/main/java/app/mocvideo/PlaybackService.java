package app.mocvideo;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/** Giữ tiến trình phát âm thanh YouTube chạy nền khi thoát màn hình chính hoặc tắt màn hình. */
public final class PlaybackService extends Service {
    public static final String CHANNEL_ID = "mocvideo_bg_play";
    public static final String ACTION_START = "app.mocvideo.ACTION_BG_START";
    public static final String ACTION_TOGGLE = "app.mocvideo.ACTION_BG_TOGGLE";
    public static final String ACTION_STOP = "app.mocvideo.ACTION_BG_STOP";
    public static final String EXTRA_TITLE = "title";
    public static final String EXTRA_PLAYING = "playing";

    public interface ControlListener {
        void onToggleFromNotification();
        void onStopFromNotification();
    }

    private static ControlListener listener;

    public static void setListener(ControlListener l) {
        listener = l;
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
        if (ACTION_STOP.equals(action)) {
            if (listener != null) listener.onStopFromNotification();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }

        String title = intent.getStringExtra(EXTRA_TITLE);
        if (title == null || title.isEmpty()) title = "Đang phát YouTube chạy nền";
        boolean playing = intent.getBooleanExtra(EXTRA_PLAYING, true);

        Notification notif = buildNotification(title, playing);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(1001, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(1001, notif);
        }
        return START_NOT_STICKY;
    }

    private Notification buildNotification(String title, boolean playing) {
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent contentPi = PendingIntent.getActivity(this, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent toggleIntent = new Intent(this, PlaybackService.class).setAction(ACTION_TOGGLE);
        PendingIntent togglePi = PendingIntent.getService(this, 1, toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent stopIntent = new Intent(this, PlaybackService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 2, stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        return b.setSmallIcon(R.drawable.ic_play)
                .setContentTitle(title)
                .setContentText(playing ? "Đang phát nền (bấm để mở lại)" : "Đã tạm dừng")
                .setContentIntent(contentPi)
                .setOngoing(playing)
                .addAction(playing ? R.drawable.ic_pause : R.drawable.ic_play,
                        playing ? "Tạm dừng" : "Phát tiếp", togglePi)
                .addAction(R.drawable.ic_close, "Tắt", stopPi)
                .build();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}