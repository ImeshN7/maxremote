// Generated from the original app: signatures only, required by the native library.
package com.cvte.maxhub.crcp.photo.sender;

public interface PhotoBrowserSenderListener {
    public void onExitPhotoByServer();
    public void onLoadProgress(int a0);
    public void onOutOfRange(int a0);
    public void onPhotoFail();
    public void onPhotoSuccess();
    public void onScale(double a0, double a1, double a2);
}
