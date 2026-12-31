// Generated from the original app: signatures only, required by the native library.
package com.cvte.maxhub.crcp.audio.client;

public class MirrorAudioClient extends com.cvte.maxhub.crcp.Service {
    public static int MODE_JOIN;
    public static int MODE_OCCUPY;
    public MirrorAudioClient(com.cvte.maxhub.crcp.audio.client.IAudioSourceFactory a0) { super((Object[]) null); }
    private native long createNativeInstance(com.cvte.maxhub.crcp.audio.client.IAudioSourceFactory a0);
    public static native java.lang.String getServiceId();
    protected long createNativeInstance(java.lang.Object[] a0) { return 0; }
    public java.lang.String getId() { return null; }
    protected native void releaseNativeInstance();
    public native void setListener(com.cvte.maxhub.crcp.audio.client.MirrorAudioClient.IListener a0);
    public native void start(int a0);
    public native void stop();
    public static interface IListener {
        public void onError(int a0);
        public void onStarted();
        public void onStopped();
    }
}
