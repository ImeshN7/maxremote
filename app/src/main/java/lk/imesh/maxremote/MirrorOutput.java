package lk.imesh.maxremote;

import com.cvte.maxhub.crcp.video.sender.DataSender;
import com.cvte.maxhub.crcp.video.sender.IDataController;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/** The TV's side of one outgoing stream: the native library calls it, the encoder feeds it. */
final class MirrorOutput implements IDataController {
    interface Events {
        void onStreamStart();
        /** accepted is false if the library refused the first picture of a stream. */
        void onFirstPicture(boolean accepted);
        void onKeyFrameWanted();
        void onMaxSize(int width, int height);
        void onBitrate(int bitrate);
    }

    private final Events events;
    private final ReentrantLock lock = new ReentrantLock();
    private DataSender sender;
    private volatile boolean started;
    private byte[] sentHeader;
    private boolean pictureSent;

    volatile int maxWidth;
    volatile int maxHeight;

    MirrorOutput(Events events) { this.events = events; }

    /**
     * Encoder thread. Frames are dropped until the TV is ready for them. header is the
     * current stream header, sent again whenever the TV has not had it yet.
     */
    void send(byte[] data, boolean config, long timeUs, byte[] header) {
        boolean wantKeyFrame = false;
        boolean first = false;
        boolean accepted = false;
        lock.lock();
        try {
            if (!started || sender == null) return;
            if (!config && header != null && sentHeader != header) {
                sender.sendData(header, 0, header.length, timeUs);
                sentHeader = header;
                // Pictures dropped before now may include the only full one.
                wantKeyFrame = true;
            }
            boolean sent = sender.sendData(data, 0, data.length, timeUs);
            if (config) {
                sentHeader = data;
            } else if (!pictureSent) {
                pictureSent = true;
                first = true;
                accepted = sent;
            }
        } finally {
            lock.unlock();
        }
        if (first) events.onFirstPicture(accepted);
        if (wantKeyFrame) events.onKeyFrameWanted();
    }

    @Override public void setSender(DataSender value) {
        lock.lock();
        try {
            sender = value;
        } finally {
            lock.unlock();
        }
    }

    @Override public void start() {
        lock.lock();
        try {
            // A new stream needs the header again.
            sentHeader = null;
            pictureSent = false;
            started = true;
        } finally {
            lock.unlock();
        }
        events.onStreamStart();
    }

    /** Waits briefly for a frame already on its way, without risking a deadlock. */
    @Override public void teardown() {
        started = false;
        try {
            // The sender is kept: the library may not hand it over again for the next stream.
            if (lock.tryLock(500, TimeUnit.MILLISECONDS)) lock.unlock();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override public void requestKeyFrame() { events.onKeyFrameWanted(); }

    @Override public void setMaxOutputSize(int width, int height) {
        maxWidth = width;
        maxHeight = height;
        events.onMaxSize(width, height);
    }

    @Override public void setBitrate(int bitrate) { events.onBitrate(bitrate); }

    @Override public void setFramerate(int framerate) { }

    @Override public void beginConfguration() { }

    @Override public void commitConfiguration() { }

    @Override public void feedbackRecevierBufferCount(int count) { }
}
