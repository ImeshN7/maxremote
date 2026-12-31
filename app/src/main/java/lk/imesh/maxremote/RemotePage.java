package lk.imesh.maxremote;

import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;

final class RemotePage extends Page {
    private final ScrollView root;
    private final LinearLayout body;

    RemotePage(MainActivity app) {
        super(app);
        body = Ui.column(app);
        body.setGravity(Gravity.CENTER_VERTICAL);
        int p = Ui.dp(app, 16);
        body.setPadding(p, p, p, p);

        Ui.add(body, new DpadView(app, app::key), Ui.WRAP, 0);
        Ui.buttonRow(body, 60, 20, key("Back", 4), key("Home", 3), key("Menu", 82));
        Ui.buttonRow(body, 60, 10, key("Vol −", 25), key("Vol +", 24));

        // Power needs a long press, like the original app.
        Button power = Ui.button(app, "Hold for power", Ui.CARD, null);
        power.setTextColor(Ui.BAD);
        power.setOnClickListener(v -> app.toast("Press and hold to use power"));
        power.setOnLongClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            app.key(26);
            return true;
        });
        Ui.buttonRow(body, 52, 10, power);

        root = new ScrollView(app);
        root.setFillViewport(true);
        root.addView(body);
    }

    private Button key(String label, int code) {
        return Ui.button(app, label, Ui.CARD, v -> app.key(code));
    }

    @Override View view() { return root; }
}
