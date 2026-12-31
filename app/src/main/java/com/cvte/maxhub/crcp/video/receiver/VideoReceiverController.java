package com.cvte.maxhub.crcp.video.receiver;

/** Controls the incoming video stream. Created and filled in by the native library. */
public class VideoReceiverController {
    private long instance;

    public VideoReceiverController() { }

    public void playFrom(String sessionId, int mode) { if (instance != 0) nativePlayFrom(sessionId, mode); }

    public void pauseFrom(String sessionId) { if (instance != 0) nativePauseFrom(sessionId); }

    public void requestKeyFrameFrom(String sessionId) { if (instance != 0) nativeRequestKeyFrame(sessionId); }

    public void teardownFrom(String sessionId) { if (instance != 0) nativeTeardownFrom(sessionId); }

    public void notifyAspectFrom(String sessionId, int width, int height) {
        if (instance != 0) nativeNotifyAspectFrom(sessionId, width, height);
    }

    private native void nativeNotifyAspectFrom(String sessionId, int width, int height);
    private native void nativePauseFrom(String sessionId);
    private native void nativePlayFrom(String sessionId, int mode);
    private native void nativeRequestKeyFrame(String sessionId);
    private native void nativeTeardownFrom(String sessionId);
}
