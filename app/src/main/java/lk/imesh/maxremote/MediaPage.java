package lk.imesh.maxremote;

import android.app.Activity;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Pick photos, video or music and control what the TV is showing. */
final class MediaPage extends Page implements CastController.Listener {
    private static final int PICK = 100;

    private final ScrollView root;
    private final TextView title;
    private final TextView status;
    private final TextView elapsed;
    private final TextView total;
    private final ImageView preview;
    private final SeekBar seek;
    private final LinearLayout timeRow;
    private final Button previous;
    private final Button play;
    private final Button next;
    private final Button stop;

    private final List<Uri> items = new ArrayList<>();
    private CastController.Kind kind = CastController.Kind.PHOTO;
    private int index;
    private boolean waiting;
    private boolean dragging;
    private boolean casting;
    private String shownPreview = "";

    MediaPage(MainActivity app) {
        super(app);
        LinearLayout body = Ui.column(app);
        int p = Ui.dp(app, 16);
        body.setPadding(p, p, p, p);

        Ui.add(body, Ui.title(app, "Send to the TV"), Ui.WRAP, 0);
        Ui.buttonRow(body, 76, 12,
                pickButton("Photos", CastController.Kind.PHOTO),
                pickButton("Video", CastController.Kind.VIDEO),
                pickButton("Music", CastController.Kind.AUDIO));

        LinearLayout card = Ui.card(app);
        title = Ui.title(app, "Nothing playing");
        title.setMaxLines(2);
        Ui.add(card, title, Ui.WRAP, 0);
        status = Ui.text(app, "Pick something above. Keep this app open while it plays.", 13, Ui.MUTED);
        Ui.add(card, status, Ui.WRAP, 4);

        preview = new ImageView(app);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.setVisibility(View.GONE);
        Ui.add(card, preview, 200, 12);

        seek = new SeekBar(app);
        seek.setMax(1000);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) { }
            @Override public void onStartTrackingTouch(SeekBar bar) { dragging = true; }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                dragging = false;
                cast(c -> c.seek(bar.getProgress() / 1000.0));
            }
        });
        Ui.add(card, seek, 40, 8);

        timeRow = Ui.row(app);
        elapsed = Ui.text(app, "0:00", 12, Ui.MUTED);
        total = Ui.text(app, "0:00", 12, Ui.MUTED);
        total.setGravity(Gravity.END);
        timeRow.addView(elapsed, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        timeRow.addView(total, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        Ui.add(card, timeRow, Ui.WRAP, 0);

        previous = Ui.button(app, "Previous", Ui.CARD_HIGH, v -> step(-1));
        // When nothing is playing, the middle button sends the chosen item again.
        play = Ui.button(app, "Play", Ui.ACCENT, v -> {
            if (casting) cast(CastController::togglePlay);
            else if (!items.isEmpty() && app.require()) showCurrent();
        });
        next = Ui.button(app, "Next", Ui.CARD_HIGH, v -> step(1));
        Ui.buttonRow(card, 52, 12, previous, play, next);
        stop = Ui.button(app, "Stop", Ui.CARD_HIGH, v -> cast(CastController::stop));
        stop.setTextColor(Ui.BAD);
        Ui.buttonRow(card, 52, 10,
                Ui.button(app, "Vol −", Ui.CARD_HIGH, v -> app.key(25)),
                stop,
                Ui.button(app, "Vol +", Ui.CARD_HIGH, v -> app.key(24)));
        Ui.add(body, card, Ui.WRAP, 16);

        root = new ScrollView(app);
        root.addView(body);
        app.client().cast.setListener(this);
    }

    private interface CastAction { void apply(CastController c); }

    private void cast(CastAction action) {
        if (app.client() != null) action.apply(app.client().cast);
    }

    private Button pickButton(String label, CastController.Kind wanted) {
        return Ui.button(app, label, Ui.CARD, v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType(wanted == CastController.Kind.PHOTO ? "image/*"
                    : wanted == CastController.Kind.VIDEO ? "video/*" : "audio/*");
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            app.startActivityForResult(intent, PICK + wanted.ordinal());
        });
    }

    /** Returns true if the result belonged to this screen. */
    boolean onResult(int request, int result, Intent data) {
        int which = request - PICK;
        if (which < 0 || which >= CastController.Kind.values().length) return false;
        if (result != Activity.RESULT_OK || data == null) return true;
        List<Uri> picked = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                picked.add(data.getClipData().getItemAt(i).getUri());
            }
        } else if (data.getData() != null) {
            picked.add(data.getData());
        }
        open(picked, CastController.Kind.values()[which]);
        return true;
    }

    /** Shows the first item now, or as soon as the TV is connected. */
    void open(List<Uri> picked, CastController.Kind wanted) {
        if (picked.isEmpty()) return;
        items.clear();
        items.addAll(picked);
        kind = wanted;
        index = 0;
        if (app.connected()) {
            showCurrent();
        } else {
            waiting = true;
            status.setText("It will be sent when the TV connects.");
        }
        refreshButtons();
    }

    private void step(int by) {
        if (items.isEmpty()) return;
        index = (index + by + items.size()) % items.size();
        if (app.require()) showCurrent();
    }

    private void showCurrent() {
        waiting = false;
        app.client().cast.show(items.get(index), kind);
    }

    @Override View view() { return root; }

    @Override void onConnection(boolean connected) {
        if (connected && waiting) showCurrent();
    }

    @Override public void onCast(CastController.Snapshot s) {
        app.runOnUiThread(() -> render(s));
    }

    private void render(CastController.Snapshot s) {
        casting = s.kind != null;
        boolean timed = s.kind == CastController.Kind.VIDEO || s.kind == CastController.Kind.AUDIO;
        String count = items.size() > 1 ? "  (" + (index + 1) + " of " + items.size() + ")" : "";
        title.setText(casting ? s.title + count : "Nothing playing");
        status.setText(s.status.isEmpty() ? "Pick something above. Keep this app open while it plays." : s.status);
        root.setKeepScreenOn(casting);
        app.keepScreenOn(MainActivity.AWAKE_MEDIA, casting);

        seek.setVisibility(timed ? View.VISIBLE : View.GONE);
        timeRow.setVisibility(timed ? View.VISIBLE : View.GONE);
        if (timed) {
            elapsed.setText(time(s.positionMs));
            total.setText(time(s.durationMs));
            if (!dragging && s.durationMs > 0) {
                seek.setProgress((int) Math.min(1000, s.positionMs * 1000L / s.durationMs));
            }
            Ui.enable(seek, s.durationMs > 0);
        }
        play.setText(s.playing ? "Pause" : "Play");

        String path = s.preview == null ? "" : s.preview.getAbsolutePath();
        if (!path.equals(shownPreview)) {
            shownPreview = path;
            if (path.isEmpty()) {
                preview.setImageDrawable(null);
                preview.setVisibility(View.GONE);
            } else {
                BitmapFactory.Options small = new BitmapFactory.Options();
                small.inSampleSize = 3;
                preview.setImageBitmap(BitmapFactory.decodeFile(path, small));
                preview.setVisibility(View.VISIBLE);
            }
        }
        refreshButtons();
    }

    private void refreshButtons() {
        boolean timed = casting && kind != CastController.Kind.PHOTO;
        Ui.enable(previous, items.size() > 1);
        Ui.enable(next, items.size() > 1);
        Ui.enable(play, timed || (!casting && !items.isEmpty()));
        if (!casting) play.setText(items.isEmpty() ? "Play" : "Send");
        Ui.enable(stop, casting);
    }

    private static String time(int millis) {
        int s = Math.max(0, millis) / 1000;
        if (s >= 3600) return String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }
}
