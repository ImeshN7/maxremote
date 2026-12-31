// Generated from the original app: signatures only, required by the native library.
package com.cvte.maxhub.crcp.audio.server;

public interface IAudioSink {
    public void Enqueue(java.nio.ByteBuffer a0, long a1);
    public void Start();
    public void Stop();
    public boolean isStarted();
}
