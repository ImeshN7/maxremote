package com.cvte.maxhub.crcp.input.client;

import com.cvte.maxhub.common.NativeObject;

/** Positions are fractions (0 to 1) of the touch area. */
public class TouchEncoder extends NativeObject {
    public TouchEncoder(long handle) { super(new Object[]{handle}); }

    @Override
    protected long createNativeInstance(Object[] args) { return (Long) args[0]; }

    @Override protected native void releaseNativeInstance();
    public native void absPointDownMT(float x, float y, int pointerId);
    public native void absPointMoveMT(float x, float y, int pointerId);
    public native void absPointUpMT(float x, float y, int pointerId);
    public native void keyDown(int key);
    public native void keyUp(int key);
    public native void mouseClick(float x, float y, int button);
    public native void mouseMove(float x, float y);
    public native void reset();
    public native void wheelBackward();
    public native void wheelForward();
}
