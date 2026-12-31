package com.cvte.maxhub.crcp.input.client;

import com.cvte.maxhub.common.NativeObject;

public class EncoderManager extends NativeObject {
    public EncoderManager() { super(new Object[0]); }

    @Override
    protected long createNativeInstance(Object[] args) { return createNativeInstance(); }

    public TouchEncoder getEncoder(String sessionId) { return new TouchEncoder(getNativeEncoder(sessionId)); }

    private native long createNativeInstance();
    private native long getNativeEncoder(String sessionId);
    @Override protected native void releaseNativeInstance();
}
