package com.cvte.maxhub.crcp.media.sender;

import android.net.Uri;

import com.cvte.maxhub.crcp.Service;

/** Asks the TV to play video or audio that the phone serves over HTTP. */
public class MediaPlaySender extends Service {
    public MediaPlaySender() { super(new Object[0]); }

    @Override public String getId() { return getServiceId(); }

    /** type: 1 = video, 2 = audio. */
    public void sendMediaShowCommand(String ip, int port, String path, String name, int type) {
        String url = Uri.encode("http://" + ip + ":" + port + "/" + path)
                .replace("%3A", ":").replace("%2F", "/");
        sendMediaShowCommand(port, url, name, type);
    }

    @Override protected native long createNativeInstance(Object[] args);
    @Override protected native void releaseNativeInstance();
    public static native String getServiceId();
    public native void init(MediaPlaySenderListener listener);
    public native void setListener(MediaPlaySenderListener listener);
    public native void sendMediaShowCommand(int port, String url, String name, int type);
    public native void sendMediaStartCommand();
    public native void sendMediaPauseCommand();
    public native void sendMediaProgressCommand(double fraction);
    public native void sendChangeVolumeCommand(int volume);
    public native void sendExitMediaCommand();
}
