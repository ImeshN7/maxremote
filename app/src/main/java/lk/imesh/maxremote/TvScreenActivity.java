package lk.imesh.maxremote;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Full screen view of the TV. Touches on the picture go to the TV. */
public class TvScreenActivity extends Activity implements ViewController.Listener, SurfaceHolder.Callback {
    private TvClient client;
    private FrameLayout stage;
    private SurfaceView picture;
    private TextView status;
    private Button take;
    private int videoWidth = 16;
    private int videoHeight = 9;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        client = TvClient.existing();
        if (client == null || !client.connected()) {
            finish();
            return;
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        LinearLayout root = Ui.row(this);
        root.setBackgroundColor(Color.BLACK);

        stage = new FrameLayout(this);
        picture = new SurfaceView(this);
        picture.getHolder().addCallback(this);
        picture.setOnTouchListener((v, event) -> touch(v, event));
        stage.addView(picture, new FrameLayout.LayoutParams(Ui.FILL, Ui.FILL, Gravity.CENTER));

        LinearLayout notice = Ui.column(this);
        notice.setGravity(Gravity.CENTER_HORIZONTAL);
        status = Ui.text(this, "", 15, Ui.TEXT);
        status.setGravity(Gravity.CENTER);
        status.setShadowLayer(6, 0, 0, Color.BLACK);
        notice.addView(status);
        take = Ui.button(this, "Take control", Ui.ACCENT, v -> client.view.takeControl());
        take.setVisibility(View.GONE);
        LinearLayout.LayoutParams under = new LinearLayout.LayoutParams(Ui.dp(this, 160), Ui.dp(this, 48));
        under.setMargins(0, Ui.dp(this, 10), 0, 0);
        notice.addView(take, under);
        stage.addView(notice, new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.CENTER));
        stage.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol || b - t != ob - ot) v.post(this::fit);
        });
        root.addView(stage, new LinearLayout.LayoutParams(0, Ui.FILL, 1));

        LinearLayout side = Ui.column(this);
        side.setGravity(Gravity.CENTER);
        int p = Ui.dp(this, 8);
        side.setPadding(p, p, p, p);
        add(side, "Back", v -> client.sendKey(4));
        add(side, "Home", v -> client.sendKey(3));
        add(side, "Recent", v -> client.view.recentApps());
        add(side, "Close", v -> finish());
        root.addView(side, new LinearLayout.LayoutParams(Ui.dp(this, 88), Ui.FILL));
        setContentView(root);
    }

    private void add(LinearLayout side, String label, View.OnClickListener click) {
        Button button = Ui.button(this, label, Ui.CARD, click);
        button.setTextSize(13);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.FILL, 0, 1);
        p.setMargins(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        side.addView(button, p);
    }

    /** Gives the picture the TV's shape, so touches land in the right place. */
    private void fit() {
        int width = stage.getWidth();
        int height = stage.getHeight();
        if (width == 0 || height == 0) return;
        double scale = Math.min((double) width / videoWidth, (double) height / videoHeight);
        picture.setLayoutParams(new FrameLayout.LayoutParams((int) Math.round(videoWidth * scale),
                (int) Math.round(videoHeight * scale), Gravity.CENTER));
    }

    private boolean touch(View view, MotionEvent event) {
        int action = event.getActionMasked();
        int changed = event.getActionIndex();
        for (int i = 0; i < event.getPointerCount(); i++) {
            float x = Math.max(0, Math.min(1, event.getX(i) / Math.max(1, view.getWidth())));
            float y = Math.max(0, Math.min(1, event.getY(i) / Math.max(1, view.getHeight())));
            int id = event.getPointerId(i);
            if (action == MotionEvent.ACTION_MOVE) {
                client.mouse.move(x, y, id);
            } else if (action == MotionEvent.ACTION_CANCEL) {
                client.mouse.lift(x, y, id);
            } else if (i == changed && (action == MotionEvent.ACTION_DOWN
                    || action == MotionEvent.ACTION_POINTER_DOWN)) {
                client.mouse.down(x, y, id);
            } else if (i == changed && (action == MotionEvent.ACTION_UP
                    || action == MotionEvent.ACTION_POINTER_UP)) {
                client.mouse.lift(x, y, id);
            }
        }
        return true;
    }

    @Override public void surfaceCreated(SurfaceHolder holder) {
        client.view.start(holder.getSurface(), this);
    }

    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) { }

    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        client.view.stopAndWait();
    }

    @Override public void onVideoSize(int width, int height) {
        runOnUiThread(() -> {
            if (width <= 0 || height <= 0) return;
            videoWidth = width;
            videoHeight = height;
            fit();
        });
    }

    @Override public void onViewStatus(String text, boolean hasPicture, boolean occupied) {
        runOnUiThread(() -> {
            status.setText(text);
            take.setVisibility(occupied ? View.VISIBLE : View.GONE);
        });
    }

    @Override public void onViewEnded(String reason) {
        runOnUiThread(() -> {
            if (isFinishing()) return;
            Toast.makeText(getApplicationContext(), reason, Toast.LENGTH_LONG).show();
            finish();
        });
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) return;
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (!isChangingConfigurations()) finish();
    }
}
