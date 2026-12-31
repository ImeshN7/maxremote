package lk.imesh.maxremote;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** Type or paste text and links of any length, then send them to the TV. */
final class TextPage extends Page {
    private final LinearLayout root;
    private final EditText input;
    private final TextView count;
    private final Switch live;
    private final Handler later = new Handler(Looper.getMainLooper());
    private final Runnable liveSend = () -> send(false, true);

    TextPage(MainActivity app) {
        super(app);
        root = Ui.column(app);
        int p = Ui.dp(app, 16);
        root.setPadding(p, p, p, p);

        Ui.add(root, Ui.text(app, "Select a text box on the TV first, then send.", 13, Ui.MUTED), Ui.WRAP, 0);

        input = Ui.input(app, "Type or paste text or a link");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setGravity(Gravity.TOP | Gravity.START);
        // Very long text would be too big for Android's saved state.
        input.setSaveEnabled(false);
        LinearLayout.LayoutParams rest = new LinearLayout.LayoutParams(Ui.FILL, 0, 1);
        rest.setMargins(0, Ui.dp(app, 10), 0, 0);
        root.addView(input, rest);

        count = Ui.text(app, "0 characters", 12, Ui.MUTED);
        count.setGravity(Gravity.END);
        Ui.add(root, count, Ui.WRAP, 6);

        live = new Switch(app);
        live.setText("Update the TV while I type");
        live.setTextColor(Ui.TEXT);
        live.setOnCheckedChangeListener((CompoundButton b, boolean on) -> {
            if (on) send(false, true);
            else later.removeCallbacks(liveSend);
        });
        Ui.add(root, live, 44, 4);

        Button paste = Ui.button(app, "Paste", Ui.CARD, v -> paste());
        Button clear = Ui.button(app, "Clear", Ui.CARD, v -> input.setText(""));
        Button enter = Ui.button(app, "Enter", Ui.CARD, v -> app.key(66));
        Ui.buttonRow(root, 50, 6, paste, clear, enter);
        Button send = Ui.button(app, "Send", Ui.ACCENT, v -> send(false, false));
        Button go = Ui.button(app, "Send + Enter", Ui.CARD_HIGH, v -> send(true, false));
        Ui.buttonRow(root, 56, 10, send, go);

        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable e) {
                count.setText(e.length() + " characters");
                if (live.isChecked()) {
                    later.removeCallbacks(liveSend);
                    later.postDelayed(liveSend, 300);
                }
            }
        });
    }

    void setText(CharSequence value) {
        input.setText(value);
        input.setSelection(input.getText().length());
    }

    private void paste() {
        ClipboardManager board = (ClipboardManager) app.getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = board.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) {
            app.toast("The clipboard is empty");
            return;
        }
        CharSequence value = clip.getItemAt(0).coerceToText(app);
        int start = Math.max(0, input.getSelectionStart());
        int end = Math.max(0, input.getSelectionEnd());
        input.getText().replace(Math.min(start, end), Math.max(start, end), value);
    }

    private void send(boolean thenEnter, boolean quiet) {
        if (quiet ? !app.connected() : !app.require()) return;
        String value = input.getText().toString();
        if (value.isEmpty() && !quiet) {
            app.toast("Nothing to send");
            return;
        }
        TvClient client = app.client();
        String host = client.host();
        client.web(() -> {
            try {
                String problem = TvApi.sendText(host, value);
                if (problem != null) {
                    app.toast(problem);
                    return;
                }
                if (thenEnter) client.sendKey(66);
                if (!quiet) app.toast("Sent " + value.length() + " characters");
            } catch (Exception e) {
                client.log("Send text failed: " + e);
                app.toast("The text could not be sent");
            }
        });
    }

    @Override View view() { return root; }

    @Override void onHide() { app.hideKeyboard(); }
}
