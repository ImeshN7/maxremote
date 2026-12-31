package com.cvte.maxhub.crcp.video.receiver;

import com.cvte.maxhub.crcp.Service;

/** Receives the TV's picture. */
public class MirrorReceiver extends Service {
    private VideoReceiverController controller;

    static { System.loadLibrary("crcp_bundle"); }

    public MirrorReceiver(IDecoderFactory factory) { super(new Object[]{factory}); }

    @Override
    protected long createNativeInstance(Object[] args) {
        return nativeCreateMirrorReceiver((IDecoderFactory) args[0]);
    }

    @Override public void releaseNativeInstance() { destroyMirrorReceiver(); }

    @Override public String getId() { return getServiceId(); }

    public static String getServiceId() { return nativeGetServiceName(); }

    public static String getServiceName() { return getServiceId(); }

    public VideoReceiverController getController() { return nativeGetController(); }

    public void setListener(VideoReceiverListener listener) { nativeSetListener(listener); }

    public String[] getSupportedCryptoMethods() { return nativeGetSupportedCryptoMethods(); }

    public native void inClientUse();
    public native String[] nativeGetSupportedCryptoMethods();
    private native void destroyMirrorReceiver();
    private native long nativeCreateMirrorReceiver(IDecoderFactory factory);
    private native VideoReceiverController nativeGetController();
    private static native String nativeGetServiceName();
    private native void nativeSetListener(VideoReceiverListener listener);
}
