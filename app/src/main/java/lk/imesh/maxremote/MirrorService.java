package lk.imesh.maxremote;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/** Keeps screen mirroring alive while you use other apps, with a Stop button in a notification. */
public class MirrorService extends Service {
    private static final String START = "lk.imesh.maxremote.MIRROR_START";
    private static final String STOP = "lk.imesh.maxremote.MIRROR_STOP";
    private static final String CHANNEL = "mirroring";
    private static final int NOTIFICATION = 1;

    /** result and data are what Android returned from the screen capture question. */
    static void start(Context context, int result, Intent data, boolean sharp) {
        Intent intent = new Intent(context, MirrorService.class).setAction(START)
                .putExtra("result", result).putExtra("data", data).putExtra("sharp", sharp);
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent);
        else context.startService(intent);
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || !START.equals(intent.getAction())) {
            if (intent != null && STOP.equals(intent.getAction())) {
                TvClient client = TvClient.existing();
                if (client != null) client.share.stop();
            }
            stopSelf();
            return START_NOT_STICKY;
        }
        TvClient client = null;
        try {
            // Android 14 needs this before the screen can be captured.
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION, notification(),
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            } else {
                startForeground(NOTIFICATION, notification());
            }
            client = TvClient.shared(this);
            MediaProjectionManager manager =
                    (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            Intent data = intent.getParcelableExtra("data");
            MediaProjection projection = manager.getMediaProjection(
                    intent.getIntExtra("result", Activity.RESULT_CANCELED), data);
            if (projection == null) {
                stopSelf();
                return START_NOT_STICKY;
            }
            ScreenSource source = new ScreenSource(getApplicationContext(), projection);
            TvClient connected = client;
            projection.registerCallback(new MediaProjection.Callback() {
                @Override public void onStop() { connected.share.stopSource(source); }
            }, new Handler(Looper.getMainLooper()));
            client.share.start(ShareController.Mode.SCREEN, source,
                    intent.getBooleanExtra("sharp", false));
        } catch (Exception e) {
            if (client != null) client.log("Screen capture failed: " + e);
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private Notification notification() {
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager manager =
                    (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Screen mirroring",
                    NotificationManager.IMPORTANCE_LOW));
            builder = new Notification.Builder(this, CHANNEL);
        } else {
            builder = new Notification.Builder(this);
        }
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, MirrorService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        return builder.setSmallIcon(R.drawable.ic_screen)
                .setContentTitle("Mirroring your screen to the TV")
                .setContentText("Tap to open Max Remote")
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, R.drawable.ic_screen), "Stop", stop).build())
                .build();
    }

    @Override
    public void onDestroy() {
        TvClient client = TvClient.existing();
        if (client != null) client.share.stopScreen();
        super.onDestroy();
    }
}
