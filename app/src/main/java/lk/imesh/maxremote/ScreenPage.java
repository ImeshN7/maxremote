package lk.imesh.maxremote;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Mirror the phone, share a camera, or see the TV on the phone. */
final class ScreenPage extends Page implements ShareController.Listener {
    private static final int CAPTURE = 200;
    private static final int ASK_NOTIFY = 201;
    private static final int ASK_CAMERA = 202;

    private final SharedPreferences prefs;
    private final ScrollView root;
    private final TextView status;
    private final Button mirror;
    private final Button smooth;
    private final Button sharp;
    private final Button back;
    private final Button front;
    private final Button stopCamera;
    private ShareController.Mode mode = ShareController.Mode.OFF;
    private boolean wantFront;

    ScreenPage(MainActivity app) {
        super(app);
        prefs = app.getSharedPreferences("remote", Context.MODE_PRIVATE);
        LinearLayout body = Ui.column(app);
        int p = Ui.dp(app, 16);
        body.setPadding(p, p, p, p);

        status = Ui.text(app, "", 13, Ui.WARN);
        status.setVisibility(View.GONE);
        Ui.add(body, status, Ui.WRAP, 0);

        LinearLayout phone = card(body, "Mirror this phone",
                "Everything on your screen appears on the TV, including notifications. "
                        + "Sound stays on the phone.");
        smooth = Ui.button(app, "Smooth", Ui.CARD_HIGH, v -> quality(false));
        sharp = Ui.button(app, "Sharp", Ui.CARD_HIGH, v -> quality(true));
        Ui.buttonRow(phone, 44, 12, smooth, sharp);
        mirror = Ui.button(app, "Start mirroring", Ui.ACCENT, v -> {
            if (mode == ShareController.Mode.SCREEN) app.client().share.stop();
            else if (app.require()) askNotifications();
        });
        Ui.add(phone, mirror, 56, 10);

        LinearLayout camera = card(body, "Camera on the TV",
                "Hold the phone sideways with its top to the left. Keep this app open.");
        back = Ui.button(app, "Back camera", Ui.CARD_HIGH, v -> camera(false));
        front = Ui.button(app, "Front camera", Ui.CARD_HIGH, v -> camera(true));
        Ui.buttonRow(camera, 52, 12, back, front);
        stopCamera = Ui.button(app, "Stop camera", Ui.CARD_HIGH, v -> app.client().share.stop());
        stopCamera.setTextColor(Ui.BAD);
        Ui.add(camera, stopCamera, 48, 10);

        LinearLayout tv = card(body, "TV screen on this phone",
                "See what the TV shows and tap or swipe it from here.");
        Ui.add(tv, Ui.button(app, "Open TV screen", Ui.ACCENT, v -> {
            if (app.require()) app.startActivity(new Intent(app, TvScreenActivity.class));
        }), 56, 12);

        root = new ScrollView(app);
        root.addView(body);
        quality(prefs.getBoolean("sharp", false));
        app.client().share.setListener(this);
    }

    private LinearLayout card(LinearLayout body, String title, String explanation) {
        LinearLayout card = Ui.card(app);
        Ui.add(card, Ui.title(app, title), Ui.WRAP, 0);
        Ui.add(card, Ui.text(app, explanation, 13, Ui.MUTED), Ui.WRAP, 4);
        Ui.add(body, card, Ui.WRAP, 12);
        return card;
    }

    private void quality(boolean high) {
        prefs.edit().putBoolean("sharp", high).apply();
        smooth.setBackground(Ui.pressable(app, high ? Ui.CARD_HIGH : Ui.LINE, 16));
        sharp.setBackground(Ui.pressable(app, high ? Ui.LINE : Ui.CARD_HIGH, 16));
        smooth.setText(high ? "Smooth" : "✓ Smooth");
        sharp.setText(high ? "✓ Sharp" : "Sharp");
    }

    // The notification carries the Stop button. Mirroring still works if it is refused.
    private void askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            app.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, ASK_NOTIFY);
        } else {
            askCapture();
        }
    }

    private void askCapture() {
        MediaProjectionManager manager =
                (MediaProjectionManager) app.getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        app.startActivityForResult(manager.createScreenCaptureIntent(), CAPTURE);
    }

    private void camera(boolean useFront) {
        if (!app.require()) return;
        wantFront = useFront;
        if (app.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            app.requestPermissions(new String[]{Manifest.permission.CAMERA}, ASK_CAMERA);
        } else {
            startCamera();
        }
    }

    private void startCamera() {
        ShareController share = app.client().share;
        share.start(ShareController.Mode.CAMERA, new CameraSource(app.getApplicationContext(),
                wantFront, share.failureHandler()), prefs.getBoolean("sharp", false));
    }

    /** Returns true if the result belonged to this screen. */
    boolean onResult(int request, int result, Intent data) {
        if (request != CAPTURE) return false;
        if (result == Activity.RESULT_OK && data != null) {
            MirrorService.start(app, result, data, prefs.getBoolean("sharp", false));
        }
        return true;
    }

    void onPermission(int request, int[] results) {
        if (results.length == 0) return; // The question was interrupted.
        if (request == ASK_NOTIFY) {
            askCapture();
        } else if (request == ASK_CAMERA) {
            if (results[0] == PackageManager.PERMISSION_GRANTED) startCamera();
            else app.toast("Camera permission is needed. You can allow it in the phone's app settings.");
        }
    }

    @Override View view() { return root; }

    @Override public void onShare(ShareController.Snapshot s) {
        app.runOnUiThread(() -> render(s));
    }

    private void render(ShareController.Snapshot s) {
        mode = s.mode;
        boolean screen = mode == ShareController.Mode.SCREEN;
        boolean camera = mode == ShareController.Mode.CAMERA;
        status.setText(s.status);
        status.setTextColor(s.live ? Ui.GOOD : Ui.WARN);
        status.setVisibility(s.status.isEmpty() ? View.GONE : View.VISIBLE);
        mirror.setText(screen ? "Stop mirroring" : "Start mirroring");
        mirror.setTextColor(screen ? Ui.BAD : Ui.TEXT);
        mirror.setBackground(Ui.pressable(app, screen ? Ui.CARD_HIGH : Ui.ACCENT, 16));
        stopCamera.setVisibility(camera ? View.VISIBLE : View.GONE);
        // A new quality applies the next time sharing starts.
        Ui.enable(smooth, mode == ShareController.Mode.OFF);
        Ui.enable(sharp, mode == ShareController.Mode.OFF);
        app.keepScreenOn(MainActivity.AWAKE_CAMERA, camera);
    }
}
