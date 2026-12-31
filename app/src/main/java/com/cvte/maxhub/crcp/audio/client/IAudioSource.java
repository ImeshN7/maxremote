// Generated from the original app: signatures only, required by the native library.
package com.cvte.maxhub.crcp.audio.client;

public interface IAudioSource {
    public int getChannelCount();
    public int getFrameCountPerPacket();
    public int getSampleRate();
    public void setOutput(com.cvte.maxhub.crcp.audio.client.IAudioSource.Output a0);
    public void start();
    public void stop();
    public static class Output extends com.cvte.maxhub.common.NativeObject {
         Output(long a0) { super((Object[]) null); }
        protected long createNativeInstance(java.lang.Object[] a0) { return 0; }
        protected native void releaseNativeInstance();
        public native void send(byte[] a0, int a1, long a2);
    }
}
