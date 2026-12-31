package lk.imesh.maxremote;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/** Round direction pad with OK in the middle. Holding an arrow repeats it. */
final class DpadView extends View {
    interface Listener { void onKey(int keyCode); }

    private static final int UP = 19;
    private static final int DOWN = 20;
    private static final int LEFT = 21;
    private static final int RIGHT = 22;
    private static final int OK = 23;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow = new Path();
    private final RectF ring = new RectF();
    private final Listener listener;
    private int pressed;
    private final Runnable repeat = new Runnable() {
        @Override public void run() {
            if (pressed == 0 || pressed == OK) return;
            listener.onKey(pressed);
            postDelayed(this, 160);
        }
    };

    DpadView(Context context, Listener listener) {
        super(context);
        this.listener = listener;
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int size = Math.min(MeasureSpec.getSize(widthSpec), Ui.dp(getContext(), 290));
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), size);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r = Math.min(cx, cy);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Ui.CARD);
        canvas.drawCircle(cx, cy, r, paint);

        if (pressed != 0 && pressed != OK) {
            float start = pressed == RIGHT ? -45 : pressed == DOWN ? 45 : pressed == LEFT ? 135 : 225;
            ring.set(cx - r, cy - r, cx + r, cy + r);
            paint.setColor(Ui.CARD_HIGH);
            canvas.drawArc(ring, start, 90, true, paint);
        }

        paint.setColor(pressed == OK ? Ui.ACCENT : Ui.CARD_HIGH);
        canvas.drawCircle(cx, cy, r * 0.42f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Ui.dp(getContext(), 1.5f));
        paint.setColor(Ui.LINE);
        canvas.drawCircle(cx, cy, r * 0.42f, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Ui.TEXT);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(r * 0.18f);
        paint.setFakeBoldText(true);
        canvas.drawText("OK", cx, cy - (paint.ascent() + paint.descent()) / 2, paint);

        float far = r * 0.76f;
        float s = r * 0.075f;
        triangle(canvas, cx, cy - far, 0, -s);
        triangle(canvas, cx, cy + far, 0, s);
        triangle(canvas, cx - far, cy, -s, 0);
        triangle(canvas, cx + far, cy, s, 0);
    }

    private void triangle(Canvas canvas, float x, float y, float dx, float dy) {
        arrow.reset();
        arrow.moveTo(x + dx, y + dy);
        arrow.lineTo(x - dx + dy, y - dy + dx);
        arrow.lineTo(x - dx - dy, y - dy - dx);
        arrow.close();
        canvas.drawPath(arrow, paint);
    }

    private int keyAt(float x, float y) {
        float dx = x - getWidth() / 2f;
        float dy = y - getHeight() / 2f;
        float r = Math.min(getWidth(), getHeight()) / 2f;
        double distance = Math.hypot(dx, dy);
        if (distance > r) return 0;
        if (distance < r * 0.42f) return OK;
        if (Math.abs(dx) > Math.abs(dy)) return dx > 0 ? RIGHT : LEFT;
        return dy > 0 ? DOWN : UP;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pressed = keyAt(event.getX(), event.getY());
                if (pressed == 0) return false;
                getParent().requestDisallowInterceptTouchEvent(true);
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                listener.onKey(pressed);
                postDelayed(repeat, 450);
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                release();
                return true;
            default:
                return true;
        }
    }

    private void release() {
        pressed = 0;
        removeCallbacks(repeat);
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        release();
        super.onDetachedFromWindow();
    }
}
