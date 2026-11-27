package io.github.addxemmm.gnsscope;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;

/**
 * Keeps the capture process alive while GNSScope is in the background or the
 * screen is off.  The GNSS listeners themselves stay in {@link MainActivity};
 * this service only owns the foreground notification and a partial wake lock.
 *
 * <p>It is intentionally small: starting it from adb is enough to make a
 * 10-minute validation run survive MIUI's background restrictions.</p>
 */
public class GnssCaptureService extends Service {
    private static final String TAG = "GNSSCOPE";
    private static final String CHANNEL_ID = "gnss_capture";
    private static final int NOTIFICATION_ID = 1001;
    private static final String WAKE_TAG = "GNSScope:capture";

    private PowerManager.WakeLock wakeLock;

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
        if (power != null) {
            wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_TAG);
            wakeLock.setReferenceCounted(false);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String tag = intent == null ? "" : intent.getStringExtra(MainActivity.EXTRA_TAG);
        if (tag == null) tag = "";
        if (wakeLock != null && !wakeLock.isHeld()) {
            wakeLock.acquire();
        }
        Notification notification = buildNotification(tag);
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
        Log.i(TAG, "CAPTURE_SERVICE start tag=" + tag);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        Log.i(TAG, "CAPTURE_SERVICE stop");
        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
        }
        wakeLock = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private Notification buildNotification(String tag) {
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent open = PendingIntent.getActivity(
                this, 0, openIntent, pendingFlags());

        Intent stopIntent = new Intent(this, MainActivity.class);
        stopIntent.setAction(MainActivity.ACTION_STOP);
        stopIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent stop = PendingIntent.getActivity(
                this, 1, stopIntent, pendingFlags());

        String text = tag.isEmpty()
                ? "正在记录 GNSS / NMEA，锁屏后仍继续"
                : "正在记录 " + tag + "，锁屏后仍继续";
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        return builder
                .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle("GNSScope 采集中")
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(0, "停止采集", stop)
                .build();
    }

    private int pendingFlags() {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return flags;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager == null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "GNSS 采集", NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("GNSScope 采集中提示，锁屏/后台时保持记录");
        manager.createNotificationChannel(channel);
    }
}
