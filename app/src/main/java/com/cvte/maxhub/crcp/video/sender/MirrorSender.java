package com.cvte.maxhub.crcp.video.sender;

import com.cvte.maxhub.crcp.Service;

/** Sends the phone's picture to the TV. */
public class MirrorSender extends Service {
    private VideoSenderController controller;

    public MirrorSender(IDataSource source) { super(new Object[]{source}); }

    @Override
    protected long createNativeInstance(Object[] args) {
        return nativeCreateMirrorSender((IDataSource) args[0]);
    }

    @Override protected void releaseNativeInstance() { destroyMirrorSender(); }

    @Override public String getId() { return getServiceId(); }

    public static String getServiceId() { return nativeGetServiceName(); }

    public static String getServiceName() { return getServiceId(); }

    public VideoSenderController getController(String sessionId) { return nativeGetController(sessionId); }

    public void setListener(VideoSenderListener listener) { nativeSetListener(listener); }

    public void setOnRequestMirrorVideoListener(OnRequestMirrorVideoListener listener) {
        nativeSetOnRequestListener(listener);
    }

    private native void destroyMirrorSender();
    private native long nativeCreateMirrorSender(IDataSource source);
    private native VideoSenderController nativeGetController(String sessionId);
    private static native String nativeGetServiceName();
    private native void nativeSetListener(VideoSenderListener listener);
    private native void nativeSetOnRequestListener(OnRequestMirrorVideoListener listener);

    public interface OnRequestMirrorVideoListener {
        boolean onRequestMirrorVideo(String sessionId);
    }
}
