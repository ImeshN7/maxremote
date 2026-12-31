package lk.imesh.maxremote;

import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The apps installed on the TV. Tap one to open it, hold it to uninstall. */
final class AppsPage extends Page {
    private final LinearLayout root;
    private final TextView status;
    private final EditText search;
    private final List<TvApi.App> all = new ArrayList<>();
    private final List<TvApi.App> shown = new ArrayList<>();
    private final ExecutorService iconLoader = Executors.newFixedThreadPool(3);
    private final LruCache<String, Bitmap> icons = new LruCache<>(150);
    private final BaseAdapter adapter;
    private boolean visible;
    private boolean loading;

    AppsPage(MainActivity app) {
        super(app);
        root = Ui.column(app);
        int p = Ui.dp(app, 16);
        root.setPadding(p, p, p, 0);

        LinearLayout top = Ui.row(app);
        search = Ui.input(app, "Search apps");
        search.setSingleLine(true);
        top.addView(search, new LinearLayout.LayoutParams(0, Ui.dp(app, 52), 1));
        LinearLayout.LayoutParams side = new LinearLayout.LayoutParams(Ui.dp(app, 96), Ui.dp(app, 52));
        side.setMargins(Ui.dp(app, 10), 0, 0, 0);
        top.addView(Ui.button(app, "Refresh", Ui.CARD, v -> load()), side);
        Ui.add(root, top, Ui.WRAP, 0);

        status = Ui.text(app, "Connect to the TV to see its apps", 13, Ui.MUTED);
        status.setGravity(Gravity.CENTER);
        Ui.add(root, status, Ui.WRAP, 10);

        adapter = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int position) { return shown.get(position); }
            @Override public long getItemId(int position) { return position; }
            @Override public View getView(int position, View old, ViewGroup parent) {
                return tile(shown.get(position), (LinearLayout) old);
            }
        };
        GridView grid = new GridView(app);
        grid.setNumColumns(3);
        grid.setHorizontalSpacing(Ui.dp(app, 10));
        grid.setVerticalSpacing(Ui.dp(app, 10));
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((parent, view, position, id) -> open(shown.get(position)));
        grid.setOnItemLongClickListener((parent, view, position, id) -> {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            askUninstall(shown.get(position));
            return true;
        });
        LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(Ui.FILL, 0, 1);
        rest.setMargins(0, Ui.dp(app, 10), 0, 0);
        root.addView(grid, rest);

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable e) { filter(); }
        });
    }

    private View tile(TvApi.App item, LinearLayout tile) {
        if (tile == null) {
            tile = Ui.column(app);
            tile.setGravity(Gravity.CENTER_HORIZONTAL);
            tile.setBackground(Ui.shape(app, Ui.CARD, 16));
            int p = Ui.dp(app, 10);
            tile.setPadding(p, p, p, p);
            ImageView icon = new ImageView(app);
            tile.addView(icon, new LinearLayout.LayoutParams(Ui.dp(app, 52), Ui.dp(app, 52)));
            TextView name = Ui.text(app, "", 12, Ui.TEXT);
            name.setGravity(Gravity.CENTER);
            name.setLines(2);
            name.setEllipsize(TextUtils.TruncateAt.END);
            Ui.add(tile, name, Ui.WRAP, 6);
        }
        ImageView icon = (ImageView) tile.getChildAt(0);
        ((TextView) tile.getChildAt(1)).setText(item.title);
        loadIcon(icon, item.iconUrl);
        return tile;
    }

    private void loadIcon(ImageView view, String url) {
        view.setTag(url);
        Bitmap cached = icons.get(url);
        view.setImageBitmap(cached);
        view.setBackground(cached == null ? Ui.shape(app, Ui.CARD_HIGH, 14) : null);
        if (cached != null || url.isEmpty()) return;
        iconLoader.execute(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(5000);
                c.setReadTimeout(5000);
                try (InputStream in = c.getInputStream()) {
                    byte[] data = TvApi.readAll(in);
                    Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length);
                    if (bitmap == null) return;
                    icons.put(url, bitmap);
                    app.runOnUiThread(() -> {
                        if (url.equals(view.getTag())) {
                            view.setBackground(null);
                            view.setImageBitmap(bitmap);
                        }
                    });
                } finally {
                    c.disconnect();
                }
            } catch (Exception ignored) {
                // The grey placeholder stays.
            }
        });
    }

    private void load() {
        if (!app.require() || loading) return;
        TvClient client = app.client();
        String host = client.host();
        loading = true;
        status.setText("Loading apps…");
        status.setVisibility(View.VISIBLE);
        client.web(() -> {
            try {
                List<TvApi.App> result = TvApi.apps(host);
                Collections.sort(result, (a, b) -> a.system != b.system
                        ? (a.system ? 1 : -1) : a.title.compareToIgnoreCase(b.title));
                app.runOnUiThread(() -> {
                    loading = false;
                    all.clear();
                    all.addAll(result);
                    filter();
                });
            } catch (Exception e) {
                client.log("App list failed: " + e);
                app.runOnUiThread(() -> {
                    loading = false;
                    status.setText("Could not load the apps. Tap Refresh to retry.");
                    status.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    private void filter() {
        String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        shown.clear();
        for (TvApi.App a : all) {
            if (a.title.toLowerCase(Locale.ROOT).contains(query)) shown.add(a);
        }
        adapter.notifyDataSetChanged();
        status.setVisibility(View.VISIBLE);
        status.setText(!shown.isEmpty() ? "Tap to open  •  Hold to uninstall"
                : all.isEmpty() ? "No apps to show" : "No app matches your search");
    }

    private void open(TvApi.App item) {
        if (!app.require()) return;
        TvClient client = app.client();
        String host = client.host();
        app.toast("Opening " + item.title);
        client.web(() -> {
            try {
                String problem = TvApi.openApp(host, item.packageName);
                if (problem != null) app.toast(problem);
            } catch (Exception e) {
                client.log("Open app failed: " + e);
                app.toast("Could not open " + item.title);
            }
        });
    }

    private void askUninstall(TvApi.App item) {
        if (!app.require()) return;
        String name = item.packageName.toLowerCase(Locale.ROOT);
        if (name.contains("cvte") || name.contains("maxhub")) {
            app.toast("This belongs to the TV's casting system, so it is not removed here");
            return;
        }
        if (item.system) {
            app.toast(item.title + " is built into the TV and cannot be removed");
            return;
        }
        new AlertDialog.Builder(app)
                .setTitle("Uninstall " + item.title + "?")
                .setMessage("It will be removed from the TV.\n\n" + item.packageName)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Uninstall", (dialog, which) -> uninstall(item))
                .show();
    }

    private void uninstall(TvApi.App item) {
        if (!app.require()) return;
        TvClient client = app.client();
        String host = client.host();
        client.web(() -> {
            try {
                String problem = TvApi.uninstallApp(host, item.packageName);
                app.toast(problem != null ? problem
                        : "Sent. Check the TV, then tap Refresh.");
            } catch (Exception e) {
                client.log("Uninstall failed: " + e);
                app.toast("Could not uninstall " + item.title);
            }
        });
    }

    @Override View view() { return root; }

    @Override void onShow() {
        visible = true;
        if (all.isEmpty() && app.connected()) load();
    }

    @Override void onHide() {
        visible = false;
        app.hideKeyboard();
    }

    @Override void onConnection(boolean connected) {
        if (connected) {
            if (visible && all.isEmpty()) load();
        } else {
            all.clear();
            loading = false;
            filter();
            status.setText("Connect to the TV to see its apps");
        }
    }

    void close() { iconLoader.shutdownNow(); }
}
