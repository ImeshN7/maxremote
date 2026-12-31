// Generated from the original app: signatures only, required by the native library.
package com.cvte.maxhub.crcp.video.sender;

public interface VideoSenderListener {
    public void onError(java.lang.String a0, int a1);
    public void onPause(java.lang.String a0);
    public void onPlay(java.lang.String a0);
    public void onResume(java.lang.String a0);
    public void onTcpInfoNotify(java.lang.String a0, int a1, int a2, int a3, int a4);
    public void onTeardown(java.lang.String a0);
}
