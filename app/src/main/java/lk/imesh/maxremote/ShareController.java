package lk.imesh.maxremote;

import android.content.Context;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;

import com.cvte.maxhub.crcp.Crcp;
import com.cvte.maxhub.crcp.video.sender.IDataController;
import com.cvte.maxhub.crcp.video.sender.IDataSource;
import com.cvte.maxhub.crcp.video.sender.MirrorSender;
import com.cvte.maxhub.crcp.video.sender.VideoSenderController;
import com.cvte.maxhub.crcp.video.sender.VideoSenderListener;

import java.util.function.Consumer;

/** Sends the phone's screen or camera to the TV. */
final class ShareController implements MirrorOutput.Events {
    enum Mode { OFF, SCREEN, CAMERA }

    static final class Snapshot {
        final Mode mode;
        final boolean live;
        final String status;

        Snapshot(Mode mode, boolean live, String status) {
            this.mode = mode;
            this.live = live;
            this.status = status;
        }
    }

    interface Listener { void onShare(Snapshot snapshot); }

    private final TvClient client;
    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private MirrorSender sender;
    private IDataSource dataSource;
    private VideoSenderListener senderListener;
    private DisplayManager.DisplayListener rotation;
    private volatile Listener listener;
    private volatile Snapshot last = new Snapshot(Mode.OFF, false, "");

    // Worker thread only.
    private Mode mode = Mode.OFF;
    private boolean live;
    private int generation;
    private boolean sharp;
    private VideoSource source;
    private VideoSenderController controller;
    private VideoEncoder encoder;
    // The same object for every stream, as the original app does.
    private final MirrorOutput output = new MirrorOutput(this);
    private volatile byte[] streamHeader;

    ShareController(TvClient client, Context context) {
        this.client = client;
        this.context = context;
    }

    void register(Crcp crcp) {
        dataSource = new IDataSource() {
            @Override public String getEncoderList() { return "{\"codec\": [\"h264\"]}"; }
            @Override public IDataController createDataController(String sessionId) {
                client.log("Mirroring: the TV channel is set up");
                return output;
            }
        };
        sender = new MirrorSender(dataSource);
        senderListener = new VideoSenderListener() {
            @Override public void onPlay(String id) {
                client.run(() -> {
                    client.log("Mirroring: the TV said play");
                    if (id.equals(client.session())) goLive();
                });
            }
            @Override public void onTeardown(String id) {
                client.run(() -> {
                    if (mode == Mode.OFF) return;
                    controller = null; // The TV already closed it.
                    end("Stopped on the TV", false);
                });
            }
            @Override public void onError(String id, int code) {
                client.run(() -> {
                    if (mode != Mode.OFF) end("The TV reported mirroring error " + code, false);
                });
            }
            @Override public void onPause(String id) {
                client.run(() -> {
                    if (mode != Mode.OFF) status("Paused by the TV");
                });
            }
            @Override public void onResume(String id) {
                client.run(() -> {
                    if (mode == Mode.OFF) return;
                    status("Sharing");
                    if (encoder != null) encoder.requestKeyFrame();
                });
            }
            @Override public void onTcpInfoNotify(String id, int a, int b, int c, int d) { }
        };
        sender.setListener(senderListener);
        crcp.addService(sender);
    }

    /** The TV accepted the stream. */
    private void goLive() {
        String session = client.session();
        if (mode == Mode.OFF || session == null || live) return;
        live = true;
        client.approval.lock(session);
        status(mode == Mode.SCREEN ? "Your screen is on the TV" : "Your camera is on the TV");
        startEncoder();
    }

    void setListener(Listener l) {
        listener = l;
        if (l != null) l.onShare(last);
    }

    /** Safe to read from any thread. */
    boolean mirroringScreen() { return last.mode == Mode.SCREEN; }

    void start(Mode wanted, VideoSource from, boolean highQuality) {
        client.run(() -> {
            // A new screen share keeps the foreground service that was just started for it.
            end("", wanted == Mode.SCREEN);
            String session = client.session();
            if (session == null || sender == null) {
                from.close();
                if (wanted == Mode.SCREEN) stopService();
                publish(session == null ? "Connect to the TV first" : "Mirroring is not available");
                return;
            }
            client.cast.stopNow();
            client.view.stopNow();
            final int mine = ++generation;
            mode = wanted;
            source = from;
            sharp = highQuality;
            if (wanted == Mode.SCREEN) watchRotation();
            Runnable play = () -> {
                if (mine != generation) return;
                controller = sender.getController(session);
                if (controller == null) {
                    end("This TV did not accept mirroring", false);
                    return;
                }
                status("Waiting for the TV…");
                // The result is ignored: the library returns false even on success.
                controller.play(0);
                client.runLater(15000, () -> {
                    if (mine == generation && !live) end("The TV did not answer", false);
                });
            };
            if (client.approval.needed(session)) {
                status("Waiting for approval on the TV…");
                client.approval.ask(session, play, () -> {
                    if (mine == generation) end("The TV declined the request", false);
                });
            } else {
                play.run();
            }
        });
    }

    void stop() { client.run(this::stopNow); }

    /** Ends a camera share only, used when the app leaves the screen. */
    void stopCamera() {
        client.run(() -> {
            if (mode == Mode.CAMERA) stopNow();
        });
    }

    /** Ends the share that uses this source, used when Android stops it. */
    void stopSource(VideoSource stopped) {
        client.run(() -> {
            if (source == stopped) stopNow();
        });
    }

    /** Ends a screen share only, used when the foreground service goes away. */
    void stopScreen() {
        client.run(() -> {
            if (mode == Mode.SCREEN) stopNow();
        });
    }

    /** Worker thread only. */
    void stopNow() {
        if (mode != Mode.OFF) end("Stopped", false);
    }

    /** The connection is gone. Worker thread only. */
    void reset(String reason) {
        if (mode == Mode.OFF) return;
        controller = null;
        end(reason, false);
    }

    private void end(String reason, boolean keepService) {
        generation++;
        Mode previous = mode;
        mode = Mode.OFF;
        live = false;
        if (previous != Mode.OFF) client.approval.cancel();
        // The encoder stops first, so nothing is being sent when the stream is torn down.
        if (source != null) source.detach();
        if (encoder != null) encoder.stop();
        encoder = null;
        if (source != null) source.close();
        source = null;
        if (controller != null && client.connected()) controller.teardown();
        controller = null;
        client.approval.unlock();
        if (rotation != null) {
            ((DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE))
                    .unregisterDisplayListener(rotation);
            rotation = null;
        }
        if (previous == Mode.SCREEN && !keepService) stopService();
        publish(reason);
    }

    private void stopService() {
        context.stopService(new Intent(context, MirrorService.class));
    }

    private void watchRotation() {
        rotation = new DisplayManager.DisplayListener() {
            @Override public void onDisplayAdded(int id) { }
            @Override public void onDisplayRemoved(int id) { }
            @Override public void onDisplayChanged(int id) { client.run(() -> resizeIfNeeded()); }
        };
        ((DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE))
                .registerDisplayListener(rotation, main);
    }

    private int[] wantedSize() throws Exception {
        int longLimit = sharp ? 1920 : 1280;
        int shortLimit = sharp ? 1080 : 720;
        if (output.maxWidth > 0 && output.maxHeight > 0) {
            longLimit = Math.min(longLimit, Math.max(output.maxWidth, output.maxHeight));
            shortLimit = Math.min(shortLimit, Math.min(output.maxWidth, output.maxHeight));
        }
        return source.size(longLimit, shortLimit);
    }

    private void startEncoder() {
        try {
            int[] size = wantedSize();
            streamHeader = null;
            // The original app repeats the header inside full pictures for the camera.
            encoder = new VideoEncoder(size[0], size[1], sharp ? 6000000 : 3000000,
                    mode == Mode.CAMERA, new VideoEncoder.Output() {
                        @Override public void onData(byte[] data, boolean config, long timeUs) {
                            if (config) streamHeader = data;
                            output.send(data, config, timeUs, streamHeader);
                        }
                        @Override public void onEncoderError(String message) {
                            fail("Video encoder error: " + message);
                        }
                    });
            source.attach(encoder.surface(), size[0], size[1]);
            client.log("Mirroring at " + size[0] + " x " + size[1]);
        } catch (Exception e) {
            client.log("Mirroring failed: " + e);
            if (encoder != null) {
                source.detach();
                encoder.stop();
                encoder = null;
            }
            if (sharp) {
                sharp = false; // Some phones cannot encode the larger size.
                startEncoder();
            } else {
                end("Could not start mirroring on this phone", false);
            }
        }
    }

    private void resizeIfNeeded() {
        if (mode == Mode.OFF || encoder == null) return;
        try {
            int[] size = wantedSize();
            if (size[0] == encoder.width && size[1] == encoder.height) return;
        } catch (Exception e) {
            client.log("Could not read the size: " + e);
            return;
        }
        source.detach();
        encoder.stop();
        encoder = null;
        startEncoder();
    }

    private void fail(String message) {
        client.run(() -> {
            if (mode == Mode.OFF) return;
            client.log(message);
            end(message, false);
        });
    }

    /** Lets a source report that it stopped working. */
    Consumer<String> failureHandler() { return this::fail; }

    // Calls from the native library arrive on its own threads.
    @Override public void onStreamStart() {
        client.run(() -> {
            client.log("Mirroring: the TV is ready for pictures");
            goLive();
            if (encoder != null) encoder.requestKeyFrame();
        });
    }

    @Override public void onFirstPicture(boolean accepted) {
        client.log(accepted ? "Mirroring: first picture sent"
                : "Mirroring: the first picture could not be sent");
    }

    @Override public void onKeyFrameWanted() {
        client.run(() -> {
            if (encoder != null) encoder.requestKeyFrame();
        });
    }

    @Override public void onMaxSize(int width, int height) {
        client.run(() -> {
            client.log("TV maximum size " + width + " x " + height);
            resizeIfNeeded();
        });
    }

    @Override public void onBitrate(int bitrate) {
        client.run(() -> {
            if (encoder != null && bitrate >= 100000) encoder.setBitrate(bitrate);
        });
    }

    private void status(String text) { publish(text); }

    private void publish(String text) {
        if (!text.isEmpty()) client.log("Share: " + text);
        last = new Snapshot(mode, live, text);
        Listener l = listener;
        if (l != null) l.onShare(last);
    }
}
