package lk.imesh.maxremote;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/**
 * The mouse pad, or the scroll strip beside it. Follows one finger and sends its
 * position as a fraction of the area, which is what the TV expects.
 */
final class TouchPadView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final MouseController mouse;
    private final boolean strip;
    /** The pad whose last horizontal position a scroll strip reuses. */
    private final TouchPadView pad;
    private final int slop;
    private float lastX = 0.5f;
    private float touchX;
    private float touchY;
    private float startX;
    private float startY;
    private long startTime;
    private boolean active;
    private boolean moved;
    private int finger;

    TouchPadView(Context context, MouseController mouse, TouchPadView pad) {
        super(context);
        this.mouse = mouse;
        this.pad = pad;
        this.strip = pad != null;
        this.slop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float radius = Ui.dp(getContext(), 22);
        box.set(0, 0, getWidth(), getHeight());
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Ui.CARD);
        canvas.drawRoundRect(box, radius, radius, paint);

        paint.setColor(Ui.MUTED);
        paint.setTextAlign(Paint.Align.CENTER);
        if (strip) {
            paint.setTextSize(Ui.dp(getContext(), 22));
            canvas.drawText("▲", getWidth() / 2f, Ui.dp(getContext(), 36), paint);
            canvas.drawText("▼", getWidth() / 2f, getHeight() - Ui.dp(getContext(), 18), paint);
            for (int i = -3; i <= 3; i++) {
                float y = getHeight() / 2f + i * Ui.dp(getContext(), 14);
                canvas.drawCircle(getWidth() / 2f, y, Ui.dp(getContext(), 2), paint);
            }
        } else if (!active) {
            paint.setTextSize(Ui.dp(getContext(), 15));
            canvas.drawText("Slide to move  •  Tap to click", getWidth() / 2f, getHeight() / 2f, paint);
        }
        if (active) {
            paint.setColor(0x554C8DFF);
            canvas.drawCircle(touchX, touchY, Ui.dp(getContext(), 30), paint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            getParent().requestDisallowInterceptTouchEvent(true);
            finger = event.getPointerId(0);
            active = true;
            moved = false;
            startX = touchX = event.getX();
            startY = touchY = event.getY();
            startTime = event.getEventTime();
            if (strip) mouse.scrollBegin();
            else mouse.down(fractionX(touchX), fractionY(touchY), finger);
            invalidate();
            return true;
        }
        if (!active) return true;
        int index = event.findPointerIndex(finger);
        if (index >= 0) {
            touchX = event.getX(index);
            touchY = event.getY(index);
        }
        float x = strip ? pad.lastX : fractionX(touchX);
        float y = fractionY(touchY);
        if (action == MotionEvent.ACTION_MOVE) {
            boolean first = !moved;
            if (Math.hypot(touchX - startX, touchY - startY) > slop) moved = true;
            if (!strip) {
                mouse.move(x, y, finger);
            } else if (moved) {
                if (first) mouse.down(x, y, finger);
                mouse.move(x, y, finger);
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
                || (action == MotionEvent.ACTION_POINTER_UP
                && event.getPointerId(event.getActionIndex()) == finger)) {
            active = false;
            if (!strip) {
                lastX = x;
                mouse.up(x, y, finger);
                if (action == MotionEvent.ACTION_UP && !moved && event.getEventTime() - startTime < 250) {
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    mouse.click();
                }
            } else if (moved) {
                mouse.up(x, y, finger);
            } else {
                mouse.scrollCancel();
            }
        }
        invalidate();
        return true;
    }

    private float fractionX(float x) { return Math.max(0, Math.min(1, x / Math.max(1, getWidth()))); }

    private float fractionY(float y) { return Math.max(0, Math.min(1, y / Math.max(1, getHeight()))); }
}
