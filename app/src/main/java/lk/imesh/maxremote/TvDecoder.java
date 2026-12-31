package lk.imesh.maxremote;

import android.media.MediaCodec;
import android.media.MediaFormat;
import android.view.Surface;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

/** Draws the H.264 stream from the TV onto a surface. */
final class TvDecoder {
    interface Events {
        void onVideoSize(int width, int height);
        /** Data was lost, so a full picture is needed. */
        void onNeedKeyFrame();
        void onDecoderError(String message);
    }

    private static final class Packet {
        final byte[] data;
        final long timeUs;

        Packet(byte[] data, long timeUs) {
            this.data = data;
            this.timeUs = timeUs;
        }
    }

    private final ArrayBlockingQueue<Packet> queue = new ArrayBlockingQueue<>(120);
    private final MediaCodec codec;
    private final Events events;
    private final Thread thread;
    private volatile boolean running = true;

    TvDecoder(Surface surface, Events events) throws IOException {
        this.events = events;
        MediaFormat format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, 1280, 720);
        format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 0x100000);
        format.setInteger(MediaFormat.KEY_PRIORITY, 0);
        format.setInteger("rk-immediate-out", 1);
        codec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
        try {
            codec.configure(format, surface, null, 0);
            codec.start();
        } catch (RuntimeException e) {
            codec.release();
            throw e;
        }
        thread = new Thread(this::work, "decoder");
        thread.start();
    }

    /** Any thread. The buffer is only valid during this call, so it is copied. */
    void add(ByteBuffer buffer, long timeUs) {
        if (!running || buffer == null) return;
        ByteBuffer view = buffer.duplicate();
        view.rewind(); // The frame runs from the start of the buffer to its limit.
        byte[] data = new byte[view.remaining()];
        view.get(data);
        if (!queue.offer(new Packet(data, timeUs))) {
            queue.clear();
            events.onNeedKeyFrame();
        }
    }

    private void work() {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        Packet waiting = null;
        try {
            while (running) {
                if (waiting == null) waiting = queue.poll(5, TimeUnit.MILLISECONDS);
                if (waiting != null) {
                    int index = codec.dequeueInputBuffer(5000);
                    if (index >= 0) {
                        ByteBuffer input = codec.getInputBuffer(index);
                        int length = 0;
                        if (input != null && waiting.data.length <= input.capacity()) {
                            input.clear();
                            input.put(waiting.data);
                            length = waiting.data.length;
                        } else {
                            events.onNeedKeyFrame();
                        }
                        codec.queueInputBuffer(index, 0, length, waiting.timeUs, 0);
                        waiting = null;
                    }
                }
                int out = codec.dequeueOutputBuffer(info, 0);
                while (out >= 0 || out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (out >= 0) codec.releaseOutputBuffer(out, info.size > 0);
                    else report(codec.getOutputFormat());
                    out = codec.dequeueOutputBuffer(info, 0);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            if (running) events.onDecoderError(e.toString());
        }
    }

    private void report(MediaFormat format) {
        int width = format.getInteger(MediaFormat.KEY_WIDTH);
        int height = format.getInteger(MediaFormat.KEY_HEIGHT);
        if (format.containsKey("crop-right") && format.containsKey("crop-left")) {
            width = format.getInteger("crop-right") - format.getInteger("crop-left") + 1;
        }
        if (format.containsKey("crop-bottom") && format.containsKey("crop-top")) {
            height = format.getInteger("crop-bottom") - format.getInteger("crop-top") + 1;
        }
        events.onVideoSize(width, height);
    }

    void stop() {
        running = false;
        try {
            thread.join(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        try {
            codec.stop();
        } catch (RuntimeException ignored) {
            // Already stopped after an error.
        }
        codec.release();
        queue.clear();
    }
}
