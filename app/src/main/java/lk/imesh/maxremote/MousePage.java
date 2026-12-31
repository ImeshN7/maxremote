package lk.imesh.maxremote;

import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

final class MousePage extends Page implements MouseController.Listener {
    private final LinearLayout root;
    private final TextView status;
    private boolean visible;

    MousePage(MainActivity app, MouseController mouse) {
        super(app);
        root = Ui.column(app);
        int p = Ui.dp(app, 16);
        root.setPadding(p, p / 2, p, p);

        status = Ui.text(app, "Connect to the TV first", 13, Ui.MUTED);
        status.setGravity(Gravity.CENTER);
        // Tapping the status line tries again.
        status.setOnClickListener(v -> mouse.start());
        Ui.add(root, status, 28, 0);

        LinearLayout area = Ui.row(app);
        TouchPadView pad = new TouchPadView(app, mouse, null);
        area.addView(pad, new LinearLayout.LayoutParams(0, Ui.FILL, 1));
        LinearLayout.LayoutParams side = new LinearLayout.LayoutParams(Ui.dp(app, 60), Ui.FILL);
        side.setMargins(Ui.dp(app, 10), 0, 0, 0);
        area.addView(new TouchPadView(app, mouse, pad), side);
        root.addView(area, new LinearLayout.LayoutParams(Ui.FILL, 0, 1));

        Button click = Ui.button(app, "Click", Ui.ACCENT, v -> mouse.click());
        Ui.buttonRow(root, 60, 12, key("Back", 4), click, key("Home", 3));
        mouse.setListener(this);
    }

    private Button key(String label, int code) {
        return Ui.button(app, label, Ui.CARD, v -> app.key(code));
    }

    @Override View view() { return root; }

    @Override void onShow() {
        visible = true;
        app.client().mouse.start();
    }

    @Override void onHide() {
        visible = false;
        app.client().mouse.stop();
    }

    @Override void onConnection(boolean connected) {
        if (connected && visible) app.client().mouse.start();
    }

    @Override public void onMouse(boolean ready, String message) {
        app.runOnUiThread(() -> {
            status.setText(message);
            status.setTextColor(ready ? Ui.GOOD : Ui.MUTED);
        });
    }
}
