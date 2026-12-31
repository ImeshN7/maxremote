package com.cvte.maxhub.crcp.input.client;

import com.cvte.maxhub.crcp.Service;

/** Remote touch / mouse input channel. */
public class RemoteTouchClient extends Service {
    // No initializer: it is assigned during the super constructor.
    private EncoderManager mEncoderManager;

    public RemoteTouchClient() { super(new Object[0]); }

    @Override
    protected long createNativeInstance(Object[] args) {
        mEncoderManager = new EncoderManager();
        return createNativeInstance(mEncoderManager);
    }

    /** Only safe to use after hasStarted() returns true for the same session. */
    public TouchEncoder getEncoder(String sessionId) { return mEncoderManager.getEncoder(sessionId); }

    @Override public String getId() { return getServiceId(); }

    private native long createNativeInstance(EncoderManager manager);
    @Override protected native void releaseNativeInstance();
    public static native String getServiceId();
    public native boolean hasStarted(String sessionId);
    public native boolean isOldVersionRemote(String sessionId);
    public native void setListener(ITouchClientListener listener);
    public native void start(String sessionId);
    public native void stop(String sessionId);
}
