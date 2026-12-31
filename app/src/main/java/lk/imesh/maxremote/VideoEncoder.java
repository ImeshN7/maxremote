package lk.imesh.maxremote;

import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.os.Bundle;
import android.view.Surface;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;

/** Turns whatever is drawn on its surface into an H.264 stream. */
final class VideoEncoder {
    interface Output {
        /** config marks the stream header, which the receiver needs before any picture. */
        void onData(byte[] data, boolean config, long timeUs);
        void onEncoderError(String message);
    }

    final int width;
    final int height;
    private final MediaCodec codec;
    private final Surface surface;
    private final Thread drain;
    private final boolean headerInKeyFrames;
    private byte[] header; // Encoder thread only.
    private volatile boolean running = true;

    VideoEncoder(int width, int height, int bitrate, boolean headerInKeyFrames, Output output)
            throws IOException {
        this.headerInKeyFrames = headerInKeyFrames;
        this.width = width;
        this.height = height;
        MediaFormat format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height);
        format.setInteger(MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
        format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate);
        format.setInteger(MediaFormat.KEY_FRAME_RATE, 30);
        format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2);
        // Keep sending while the picture is still, so the TV does not stall.
        format.setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 100000L);
        codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
        Surface input = null;
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            input = codec.createInputSurface();
            codec.start();
        } catch (RuntimeException e) {
            if (input != null) input.release();
            codec.release();
            throw e;
        }
        surface = input;
        drain = new Thread(() -> drain(output), "encoder");
        drain.start();
    }

    Surface surface() { return surface; }

    private void drain(Output output) {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        try {
            while (running) {
                int index = codec.dequeueOutputBuffer(info, 20000);
                if (index < 0) continue;
                ByteBuffer buffer = codec.getOutputBuffer(index);
                if (buffer != null && info.size > 0) {
                    byte[] data = new byte[info.size];
                    buffer.position(info.offset);
                    buffer.get(data);
                    boolean config = (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0;
                    if (config) {
                        header = data;
                    } else if (headerInKeyFrames && header != null
                            && (info.flags & MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0) {
                        byte[] full = Arrays.copyOf(header, header.length + data.length);
                        System.arraycopy(data, 0, full, header.length, data.length);
                        data = full;
                    }
                    output.onData(data, config, System.nanoTime() / 1000);
                }
                codec.releaseOutputBuffer(index, false);
            }
        } catch (RuntimeException e) {
            if (running) output.onEncoderError(e.toString());
        }
    }

    void requestKeyFrame() {
        Bundle request = new Bundle();
        request.putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0);
        change(request);
    }

    void setBitrate(int bitrate) {
        Bundle request = new Bundle();
        request.putInt(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE, bitrate);
        change(request);
    }

    private void change(Bundle request) {
        if (!running) return;
        try {
            codec.setParameters(request);
        } catch (RuntimeException ignored) {
            // The encoder is stopping.
        }
    }

    void stop() {
        running = false;
        try {
            drain.join(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        try {
            codec.stop();
        } catch (RuntimeException ignored) {
            // Already stopped after an error.
        }
        codec.release();
        surface.release();
    }
}
