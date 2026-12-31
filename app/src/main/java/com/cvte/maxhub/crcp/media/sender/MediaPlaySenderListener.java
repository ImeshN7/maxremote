// Generated from the original app: signatures only, required by the native library.
package com.cvte.maxhub.crcp.media.sender;

public interface MediaPlaySenderListener {
    public void onExitMediaByServer();
    public void onMediaFail();
    public void onMediaPause();
    public void onMediaPlay();
    public void onMediaPlayTime(int a0);
    public void onMediaSuccess();
    public void onOutOfRange(int a0);
}
