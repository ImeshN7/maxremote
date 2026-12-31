// Generated from the original app: signatures only, required by the native library.
package com.cvte.maxhub.crcp.video.receiver;

public interface IDecoderController {
    public com.cvte.maxhub.crcp.video.receiver.RendererDescription getResolution();
    public void keepAspectRatio(boolean a0);
    public void onNotifyTcpInfo(int a0, int a1, int a2, int a3);
    public void receiveData(java.nio.ByteBuffer a0, long a1);
    public void teardown();
}
