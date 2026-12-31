package com.cvte.maxhub.crcp.photo.sender;

import android.net.Uri;

import com.cvte.maxhub.crcp.Service;

/** Asks the TV to show a picture that the phone serves over HTTP. */
public class PhotoBrowseSender extends Service {
    public PhotoBrowseSender() { super(new Object[0]); }

    @Override public String getId() { return getServiceId(); }

    public void sendPhotoShowCommand(String ip, int port, String path, double maxZoom) {
        String url = Uri.encode("http://" + ip + ":" + port + "/" + path)
                .replace("%3A", ":").replace("%2F", "/");
        sendPhotoShowCommand(port, url, maxZoom);
    }

    @Override protected native long createNativeInstance(Object[] args);
    @Override protected native void releaseNativeInstance();
    public static native String getServiceId();
    private native void sendPhotoShowCommand(int port, String url, double maxZoom);
    public native void setListener(PhotoBrowserSenderListener listener);
    public native void sendPhotoScaleCommand(double x, double y, double scale);
    public native void sendExitPhotoCommand();
}
