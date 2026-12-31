package lk.imesh.maxremote;

import android.content.Context;
import android.util.DisplayMetrics;
import android.view.Surface;

import com.cvte.maxhub.crcp.Crcp;
import com.cvte.maxhub.crcp.video.receiver.IDecoderController;
import com.cvte.maxhub.crcp.video.receiver.IDecoderFactory;
import com.cvte.maxhub.crcp.video.receiver.MirrorReceiver;
import com.cvte.maxhub.crcp.video.receiver.RendererDescription;
import com.cvte.maxhub.crcp.video.receiver.ResponsMirror;
import com.cvte.maxhub.crcp.video.receiver.VideoReceiverController;
import com.cvte.maxhub.crcp.video.receiver.VideoReceiverListener;

import java.nio.ByteBuffer;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Shows the TV's screen on the phone and lets you touch it. */
final class ViewController {
    interface Listener {
        void onVideoSize(int width, int height);
        /** occupied is true when someone else holds control and you can ask to take it. */
        void onViewStatus(String text, boolean picture, boolean occupied);
        void onViewEnded(String reason);
    }

    private final TvClient client;
    private final Context context;
    private MirrorReceiver receiver;
    private IDecoderFactory factory;
    private VideoReceiverListener receiverListener;
    // Keeps the objects handed to native code alive.
    private IDecoderController decoderController;

    // Worker thread only.
    private boolean active;
    private int generation;
    private boolean occupied;
    private String status = "";
    private String touchProblem = "";
    private Listener listener;
    private VideoReceiverController controller;
    private String session;
    private volatile TvDecoder decoder;
    private volatile boolean picture;

    ViewController(TvClient client, Context context) {
        this.client = client;
        this.context = context;
    }

    void register(Crcp crcp) {
        factory = new IDecoderFactory() {
            @Override public String getDecoderList() { return "{\"codec\": [\"h264\"]}"; }
            @Override public void requestMirrorVideo(String id, String codec, boolean flag, int value,
                                                     ResponsMirror response) {
                client.log("TV offers its screen: " + codec);
                if (decoder == null) return;
                decoderController = createController();
                response.notify(decoderController);
            }
        };
        receiver = new MirrorReceiver(factory);
        receiver.inClientUse();
        receiverListener = new VideoReceiverListener() {
            @Override public void onPlay(String id) {
                client.run(() -> {
                    client.log("TV screen: the TV said play");
                    if (active && controller != null && id.equals(session)) {
                        controller.requestKeyFrameFrom(id);
                    }
                });
            }
            @Override public void onTeardown(String id) {
                client.run(() -> {
                    if (active) end("The TV stopped sending its screen");
                });
            }
            @Override public void onError(String id, int code) {
                client.run(() -> {
                    if (active) end("The TV reported screen error " + code);
                });
            }
            @Override public void onPause(String id) {
                client.run(() -> {
                    if (active) show("Paused by the TV");
                });
            }
        };
        receiver.setListener(receiverListener);
        crcp.addService(receiver);
    }

    private IDecoderController createController() {
        return new IDecoderController() {
            @Override public RendererDescription getResolution() {
                DisplayMetrics metrics = ScreenSource.metrics(context);
                RendererDescription size = new RendererDescription();
                size.width = metrics.widthPixels;
                size.height = metrics.heightPixels;
                return size;
            }
            @Override public void receiveData(ByteBuffer data, long timeUs) {
                TvDecoder to = decoder;
                if (to == null) return;
                to.add(data, timeUs);
                if (!picture) {
                    picture = true;
                    client.log("TV screen: first picture received");
                    client.run(() -> {
                        if (active) show(occupied ? status : "");
                    });
                }
            }
            @Override public void keepAspectRatio(boolean keep) { }
            @Override public void onNotifyTcpInfo(int a, int b, int c, int d) { }
            @Override public void teardown() { }
        };
    }

    void start(Surface surface, Listener to) {
        client.run(() -> {
            stopNow();
            String current = client.session();
            if (current == null || receiver == null) {
                to.onViewEnded(current == null ? "Connect to the TV first" : "TV screen is not available");
                return;
            }
            client.share.stopNow();
            client.cast.stopNow();
            final int mine = ++generation;
            active = true;
            occupied = false;
            picture = false;
            touchProblem = "";
            listener = to;
            session = current;
            try {
                decoder = new TvDecoder(surface, new TvDecoder.Events() {
                    @Override public void onVideoSize(int width, int height) {
                        client.run(() -> {
                            if (mine == generation) listener.onVideoSize(width, height);
                        });
                    }
                    @Override public void onNeedKeyFrame() {
                        client.run(() -> {
                            if (mine == generation && controller != null) {
                                controller.requestKeyFrameFrom(session);
                            }
                        });
                    }
                    @Override public void onDecoderError(String message) {
                        client.run(() -> {
                            if (mine != generation) return;
                            client.log("Decoder error: " + message);
                            end("This phone could not play the TV picture");
                        });
                    }
                });
                show("Asking the TV for its screen…");
                controller = receiver.getController();
                if (controller == null) {
                    end("This TV does not offer its screen");
                    return;
                }
                controller.playFrom(current, 0);
                client.mouse.startTouchNow(() -> {
                    if (mine == generation) client.log("Touch ready");
                }, () -> {
                    if (mine != generation) return;
                    client.log("Touch control did not start");
                    touchProblem = "Touch did not start. Close this view and open it again.";
                    show(status);
                });
                client.runLater(12000, () -> {
                    if (mine == generation && !picture) {
                        show("No picture yet. This TV may not support sending its screen.");
                    }
                });
            } catch (Exception e) {
                client.log("TV screen failed: " + e);
                end("Could not show the TV screen");
            }
        });
    }

    /** Waits until the surface is no longer used. Call from the main thread. */
    void stopAndWait() {
        CountDownLatch done = new CountDownLatch(1);
        client.run(() -> {
            try {
                stopNow();
            } finally {
                done.countDown();
            }
        });
        try {
            done.await(1500, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Worker thread only. */
    void stopNow() {
        if (!active) return;
        active = false;
        generation++;
        TvDecoder old = decoder;
        decoder = null;
        if (old != null) old.stop();
        if (client.connected()) {
            client.mouse.stopTouchNow();
            if (controller != null) controller.teardownFrom(session);
        } else {
            client.mouse.reset();
        }
        controller = null;
        listener = null;
    }

    private void end(String reason) {
        client.log("TV screen: " + reason);
        Listener to = listener;
        stopNow();
        if (to != null) to.onViewEnded(reason);
    }

    /** The connection is gone. Worker thread only. */
    void reset(String reason) {
        if (active) end(reason);
    }

    /** Asks the TV to hand control to this phone. */
    void takeControl() {
        client.run(() -> {
            if (active) client.sendEventNow(1, 1, 107);
        });
    }

    void recentApps() {
        client.run(() -> {
            if (active) client.sendEventNow(1, 1, 104);
        });
    }

    /** Control messages from the TV. Worker thread only. */
    void onTvEvent(int id) {
        if (!active) return;
        if (id == 200) {
            occupied = false;
            show("");
        } else if (id == 201) {
            occupied = true;
            show("Someone else is controlling the TV");
        } else if (id == 202) {
            client.mouse.forgetEncoder();
            occupied = true;
            show("Another device took control");
        } else if (id == 203) {
            show("The TV refused remote control");
        }
    }

    private void show(String text) {
        status = text;
        if (listener != null) {
            listener.onViewStatus(text.isEmpty() ? touchProblem : text, picture, occupied);
        }
    }
}
