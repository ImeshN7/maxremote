package lk.imesh.maxremote;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

/** Header with the connection, one screen in the middle, and a bottom bar to switch. */
public class MainActivity extends Activity implements TvClient.Listener {
    static final int AWAKE_MEDIA = 1;
    static final int AWAKE_CAMERA = 2;

    private int awake;
    private TvClient client;
    private SharedPreferences prefs;
    private TvClient.State state = TvClient.State.DISCONNECTED;

    private View dot;
    private TextView heading;
    private TextView subheading;
    private LinearLayout panel;
    private EditText address;
    private Button connect;
    private Button disconnect;

    private Page[] pages;
    private LinearLayout[] tabs;
    private ScreenPage screen;
    private MediaPage media;
    private AppsPage apps;
    private TextPage text;
    private int current = -1;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("remote", MODE_PRIVATE);

        String failure = null;
        try {
            client = TvClient.shared(this);
        } catch (Throwable e) {
            // Show native library problems on screen instead of crashing.
            failure = "Could not start the native library:\n" + e;
        }
        if (client == null) {
            TextView message = Ui.text(this, failure, 14, Ui.TEXT);
            message.setTextIsSelectable(true);
            message.setPadding(40, 80, 40, 40);
            setContentView(message);
            return;
        }

        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        root.addView(header());
        root.addView(connectionPanel());

        FrameLayout content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(Ui.FILL, 0, 1));
        screen = new ScreenPage(this);
        media = new MediaPage(this);
        apps = new AppsPage(this);
        text = new TextPage(this);
        pages = new Page[]{new RemotePage(this), new MousePage(this, client.mouse), screen, media,
                apps, text};
        for (Page page : pages) {
            page.view().setVisibility(View.GONE);
            content.addView(page.view(), new FrameLayout.LayoutParams(Ui.FILL, Ui.FILL));
        }
        root.addView(bottomBar());
        setContentView(root);
        select(0);
        render(TvClient.State.DISCONNECTED, "Not connected");
        // Mirroring may have kept an earlier connection open.
        boolean idle = client.idle();
        client.setListener(this);

        if (saved == null) handleShare(getIntent());
        String last = prefs.getString("address", "");
        if (idle && !last.isEmpty()) client.connect(last);
    }

    private View header() {
        LinearLayout header = Ui.row(this);
        int p = Ui.dp(this, 16);
        header.setPadding(p, p, p, Ui.dp(this, 8));

        dot = new View(this);
        LinearLayout.LayoutParams small = new LinearLayout.LayoutParams(Ui.dp(this, 12), Ui.dp(this, 12));
        small.setMargins(0, 0, Ui.dp(this, 12), 0);
        header.addView(dot, small);

        LinearLayout names = Ui.column(this);
        heading = Ui.title(this, "Max Remote");
        heading.setTextSize(19);
        subheading = Ui.text(this, "", 13, Ui.MUTED);
        names.addView(heading);
        names.addView(subheading);
        header.addView(names, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));

        header.addView(Ui.button(this, "TV", Ui.CARD, v -> togglePanel()),
                new LinearLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 44)));
        header.setOnClickListener(v -> togglePanel());
        return header;
    }

    private View connectionPanel() {
        panel = Ui.card(this);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.FILL, Ui.WRAP);
        int side = Ui.dp(this, 16);
        p.setMargins(side, Ui.dp(this, 4), side, 0);
        panel.setLayoutParams(p);

        address = Ui.input(this, "TV IP address or connect code");
        address.setSingleLine(true);
        address.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setText(prefs.getString("address", ""));
        address.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_GO) return false;
            connect();
            return true;
        });
        Ui.add(panel, address, Ui.WRAP, 0);

        connect = Ui.button(this, "Connect", Ui.ACCENT, v -> connect());
        disconnect = Ui.button(this, "Disconnect", Ui.CARD_HIGH, v -> client.disconnect());
        Button logButton = Ui.button(this, "Log", Ui.CARD_HIGH, v -> showLog());
        Ui.buttonRow(panel, 48, 10, connect, disconnect, logButton);
        return panel;
    }

    private View bottomBar() {
        String[] names = {"Remote", "Mouse", "Screen", "Media", "Apps", "Text"};
        int[] icons = {R.drawable.ic_remote, R.drawable.ic_mouse, R.drawable.ic_screen,
                R.drawable.ic_media, R.drawable.ic_apps, R.drawable.ic_text};
        LinearLayout bar = Ui.row(this);
        bar.setBackgroundColor(Ui.CARD);
        tabs = new LinearLayout[names.length];
        for (int i = 0; i < names.length; i++) {
            final int index = i;
            LinearLayout tab = Ui.column(this);
            tab.setGravity(Gravity.CENTER);
            ImageView icon = new ImageView(this);
            icon.setImageResource(icons[i]);
            tab.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24)));
            TextView label = Ui.text(this, names[i], 11, Ui.MUTED);
            label.setGravity(Gravity.CENTER);
            tab.addView(label);
            tab.setContentDescription(names[i]);
            tab.setOnClickListener(v -> select(index));
            tabs[i] = tab;
            bar.addView(tab, new LinearLayout.LayoutParams(0, Ui.dp(this, 64), 1));
        }
        return bar;
    }

    private void select(int index) {
        if (index == current) return;
        if (current >= 0) {
            pages[current].onHide();
            pages[current].view().setVisibility(View.GONE);
        }
        current = index;
        pages[index].view().setVisibility(View.VISIBLE);
        for (int i = 0; i < tabs.length; i++) {
            int color = i == index ? Ui.ACCENT : Ui.MUTED;
            ((ImageView) tabs[i].getChildAt(0)).setColorFilter(color);
            ((TextView) tabs[i].getChildAt(1)).setTextColor(color);
        }
        pages[index].onShow();
    }

    private void select(Page page) {
        for (int i = 0; i < pages.length; i++) {
            if (pages[i] == page) select(i);
        }
    }

    private void connect() {
        String value = address.getText().toString().trim();
        if (value.isEmpty()) {
            toast("Enter the TV IP address or connect code");
            return;
        }
        prefs.edit().putString("address", value).apply();
        hideKeyboard();
        client.connect(value);
    }

    private void togglePanel() {
        panel.setVisibility(panel.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
    }

    private void render(TvClient.State next, String detail) {
        boolean changed = next != state;
        state = next;
        int color = next == TvClient.State.CONNECTED ? Ui.GOOD
                : next == TvClient.State.CONNECTING ? Ui.WARN : Ui.BAD;
        dot.setBackground(Ui.shape(this, color, 6));
        heading.setText(next == TvClient.State.CONNECTED ? detail : "Max Remote");
        subheading.setText(next == TvClient.State.CONNECTED ? "Connected" : detail);
        Ui.enable(connect, next != TvClient.State.CONNECTING);
        Ui.enable(disconnect, next != TvClient.State.DISCONNECTED);
        if (changed) {
            panel.setVisibility(next == TvClient.State.CONNECTED ? View.GONE : View.VISIBLE);
            for (Page page : pages) page.onConnection(next == TvClient.State.CONNECTED);
        }
    }

    TvClient client() { return client; }

    boolean connected() { return client != null && client.connected(); }

    /** True when connected; otherwise tells the user why nothing happened. */
    boolean require() {
        if (connected()) return true;
        toast("Connect to the TV first");
        return false;
    }

    void key(int code) {
        if (require()) client.sendKey(code);
    }

    private Toast lastToast;

    void toast(String message) {
        runOnUiThread(() -> {
            if (lastToast != null) lastToast.cancel();
            lastToast = Toast.makeText(this, message, Toast.LENGTH_SHORT);
            lastToast.show();
        });
    }

    /** The screen stays on while any reason is active. */
    void keepScreenOn(int reason, boolean on) {
        awake = on ? awake | reason : awake & ~reason;
        if (awake != 0) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus == null) return;
        InputMethodManager keyboard = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        keyboard.hideSoftInputFromWindow(focus.getWindowToken(), 0);
        focus.clearFocus();
    }

    private void showLog() {
        TextView view = new TextView(this);
        String value = client.logText();
        view.setText(value);
        view.setTextIsSelectable(true);
        int p = Ui.dp(this, 20);
        view.setPadding(p, p, p, p);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(view);
        new AlertDialog.Builder(this)
                .setTitle("Log")
                .setView(scroll)
                .setPositiveButton("Close", null)
                .setNeutralButton("Copy", (dialog, which) -> {
                    ClipboardManager board = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    board.setPrimaryClip(ClipData.newPlainText("Max Remote log", value));
                })
                .show();
    }

    /** Text, links and media shared from other apps. */
    private void handleShare(Intent intent) {
        if (intent == null || (intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return;
        String action = intent.getAction();
        boolean one = Intent.ACTION_SEND.equals(action);
        if (!one && !Intent.ACTION_SEND_MULTIPLE.equals(action)) return;
        String type = intent.getType() == null ? "" : intent.getType();

        ArrayList<Uri> files = new ArrayList<>();
        if (one) {
            Uri file = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (file != null) files.add(file);
        } else {
            ArrayList<Uri> many = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (many != null) files.addAll(many);
        }

        CastController.Kind kind = type.startsWith("image/") ? CastController.Kind.PHOTO
                : type.startsWith("video/") ? CastController.Kind.VIDEO
                : type.startsWith("audio/") ? CastController.Kind.AUDIO : null;
        if (kind != null && !files.isEmpty()) {
            select(media);
            media.open(files, kind);
            return;
        }
        CharSequence shared = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        if (shared != null) {
            text.setText(shared);
            select(text);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (client != null) handleShare(intent);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (screen != null && screen.onResult(request, result, data)) return;
        if (media != null) media.onResult(request, result, data);
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (screen != null) screen.onPermission(request, results);
    }

    @Override
    protected void onStop() {
        // The camera is only shared while this app is in front.
        if (client != null && !isChangingConfigurations()) client.share.stopCamera();
        super.onStop();
    }

    @Override
    public void onState(TvClient.State next, String detail) {
        runOnUiThread(() -> {
            if (!isDestroyed()) render(next, detail);
        });
    }

    @Override
    protected void onDestroy() {
        if (apps != null) apps.close();
        if (client != null) {
            client.removeListener(this);
            // Closing the app ends the connection, unless the screen is still being mirrored.
            if (isFinishing() && !client.share.mirroringScreen()) client.disconnect();
        }
        super.onDestroy();
    }
}
