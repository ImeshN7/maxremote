package lk.imesh.maxremote;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Colours and small view builders, so every screen looks the same. */
final class Ui {
    static final int BG = 0xFF0E1116;
    static final int CARD = 0xFF191E27;
    static final int CARD_HIGH = 0xFF232A36;
    static final int LINE = 0xFF2C3441;
    static final int ACCENT = 0xFF4C8DFF;
    static final int TEXT = 0xFFF1F4F9;
    static final int MUTED = 0xFF8D97A8;
    static final int GOOD = 0xFF3DD68C;
    static final int WARN = 0xFFFFB547;
    static final int BAD = 0xFFFF6B6B;

    static final int FILL = ViewGroup.LayoutParams.MATCH_PARENT;
    static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private Ui() { }

    static int dp(Context c, float value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable shape(Context c, int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radius));
        return d;
    }

    static RippleDrawable pressable(Context c, int color, float radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),
                shape(c, color, radius), shape(c, 0xFFFFFFFF, radius));
    }

    static TextView text(Context c, String value, float size, int color) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    static TextView title(Context c, String value) {
        TextView t = text(c, value, 16, TEXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    static Button button(Context c, String label, int color, View.OnClickListener click) {
        Button b = new Button(c);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTextColor(TEXT);
        b.setStateListAnimator(null);
        b.setBackground(pressable(c, color, 16));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(dp(c, 8), 0, dp(c, 8), 0);
        if (click != null) {
            b.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                click.onClick(v);
            });
        }
        return b;
    }

    static void enable(View v, boolean enabled) {
        v.setEnabled(enabled);
        v.setAlpha(enabled ? 1f : 0.4f);
    }

    static EditText input(Context c, String hint) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setTextColor(TEXT);
        e.setHintTextColor(MUTED);
        e.setTextSize(15);
        e.setBackground(shape(c, CARD_HIGH, 14));
        int p = dp(c, 14);
        e.setPadding(p, p, p, p);
        return e;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout card(Context c) {
        LinearLayout l = column(c);
        l.setBackground(shape(c, CARD, 20));
        int p = dp(c, 16);
        l.setPadding(p, p, p, p);
        return l;
    }

    /** Adds a full-width child with a gap above it. */
    static void add(LinearLayout column, View child, int height, int topGap) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(FILL,
                height > 0 ? dp(column.getContext(), height) : height);
        p.setMargins(0, dp(column.getContext(), topGap), 0, 0);
        column.addView(child, p);
    }

    /** Adds equally wide buttons side by side. */
    static LinearLayout buttonRow(LinearLayout column, int height, int topGap, View... children) {
        Context c = column.getContext();
        LinearLayout row = row(c);
        for (int i = 0; i < children.length; i++) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, FILL, 1);
            p.setMargins(i == 0 ? 0 : dp(c, 10), 0, 0, 0);
            row.addView(children[i], p);
        }
        add(column, row, height, topGap);
        return row;
    }
}
