package lk.imesh.maxremote;

import android.view.Surface;

/** Something that can draw into the encoder: the phone screen or a camera. */
interface VideoSource {
    /** The picture size to encode, keeping both sides within the limits. */
    int[] size(int longLimit, int shortLimit) throws Exception;

    /** Starts drawing into the surface. */
    void attach(Surface surface, int width, int height) throws Exception;

    /** Stops drawing, so the surface can be released. */
    void detach();

    void close();
}
