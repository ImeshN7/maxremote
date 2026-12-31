package com.cvte.maxhub.crcp.video.sender;

/** Starts and stops one outgoing video stream. Created and filled in by the native library. */
public class VideoSenderController {
    private long instance;
    private String sessionId;

    public VideoSenderController() { }

    /** The library returns false even when this works, so do not rely on the result. */
    public boolean play(int mode) { return instance != 0 && nativePlay(mode); }

    public boolean pause() { return instance != 0 && nativePause(); }

    public boolean resume() { return instance != 0 && nativeResume(); }

    public boolean teardown() { return instance != 0 && nativeTeardown(); }

    public boolean keepAspectRatio(boolean keep) { return instance != 0 && nativeKeepAspectRatio(keep); }

    private native boolean nativeKeepAspectRatio(boolean keep);
    private native boolean nativePause();
    private native boolean nativePlay(int mode);
    private native boolean nativeResume();
    private native boolean nativeTeardown();
}
