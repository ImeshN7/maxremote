package lk.imesh.maxremote;

import android.content.Context;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.projection.MediaProjection;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.Surface;

/** The phone's own screen. */
final class ScreenSource implements VideoSource {
    private final Context context;
    private final MediaProjection projection;
    private VirtualDisplay display;

    ScreenSource(Context context, MediaProjection projection) {
        this.context = context;
        this.projection = projection;
    }

    static DisplayMetrics metrics(Context context) {
        DisplayManager manager = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
        DisplayMetrics metrics = new DisplayMetrics();
        manager.getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(metrics);
        return metrics;
    }

    @Override public int[] size(int longLimit, int shortLimit) {
        DisplayMetrics m = metrics(context);
        return fit(m.widthPixels, m.heightPixels, longLimit, shortLimit);
    }

    /** Shrinks to the limits, keeping the shape, with both sides a multiple of 8. */
    static int[] fit(int width, int height, int longLimit, int shortLimit) {
        double scale = Math.min(1.0, Math.min((double) longLimit / Math.max(width, height),
                (double) shortLimit / Math.min(width, height)));
        return new int[]{Math.max(8, (int) Math.round(width * scale) / 8 * 8),
                Math.max(8, (int) Math.round(height * scale) / 8 * 8)};
    }

    // Android allows one virtual display per permission, so later sizes reuse it.
    @Override public void attach(Surface surface, int width, int height) {
        int density = metrics(context).densityDpi;
        if (display == null) {
            display = projection.createVirtualDisplay("MaxRemote", width, height, density,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, surface, null, null);
        } else {
            display.resize(width, height, density);
            display.setSurface(surface);
        }
    }

    @Override public void detach() {
        if (display != null) display.setSurface(null);
    }

    @Override public void close() {
        if (display != null) display.release();
        display = null;
        projection.stop();
    }
}
