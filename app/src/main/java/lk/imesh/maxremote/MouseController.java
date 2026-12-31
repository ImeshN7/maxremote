package lk.imesh.maxremote;

import com.cvte.maxhub.crcp.Crcp;
import com.cvte.maxhub.crcp.input.client.ITouchClientListener;
import com.cvte.maxhub.crcp.input.client.RemoteTouchClient;
import com.cvte.maxhub.crcp.input.client.TouchEncoder;

/** Virtual mouse pad, using the same commands as the original app's mouse mode. */
final class MouseController {
    interface Listener { void onMouse(boolean ready, String status); }

    private static final String SERVICE = "remote_input.s";
    private static final int MODE_TOUCH = 100;
    private static final int MODE_MOUSE = 101;
    private static final int MODE_SCROLL = 102;

    private final TvClient client;
    private RemoteTouchClient touch;
    private ITouchClientListener touchListener;
    private TouchEncoder encoder;
    private String encoderSession;
    private volatile Listener listener;
    private int generation;
    private boolean warned;

    MouseController(TvClient client) { this.client = client; }

    void register(Crcp crcp) {
        touch = new RemoteTouchClient();
        touchListener = new ITouchClientListener() {
            @Override public void onError(String id, int code) { client.log("Touch error " + code); }
            @Override public void onStart(String id, boolean ok) { client.log("Touch started: " + ok); }
            @Override public void onStop(String id) { client.log("Touch stopped"); }
        };
        touch.setListener(touchListener);
        crcp.addService(touch);
    }

    void setListener(Listener l) { listener = l; }

    /** Call when the mouse pad becomes visible. */
    void start() {
        client.run(() -> {
            String session = client.session();
            if (session == null) {
                report(false, "Connect to the TV first");
                return;
            }
            if (!client.tvHas(SERVICE)) {
                report(false, "This TV does not offer mouse control");
                return;
            }
            report(false, "Starting mouse…");
            client.sendEventNow(1, 1, 101); // leave screen-mirroring remote control
            if (!touch.hasStarted(session)) touch.start(session);
            client.sendEventNow(0, 1000, MODE_MOUSE);
            waitUntilReady(++generation, session, 0);
        });
    }

    private void waitUntilReady(int mine, String session, int tries) {
        client.runLater(250, () -> {
            if (mine != generation || !session.equals(client.session())) return;
            if (touch.hasStarted(session)) {
                report(true, "Mouse ready");
            } else if (tries < 20) {
                waitUntilReady(mine, session, tries + 1);
            } else {
                report(false, "The TV did not start the mouse. Open this tab again to retry.");
            }
        });
    }

    /** Starts direct touch control, used with the TV screen view. Worker thread only. */
    void startTouchNow(Runnable onReady, Runnable onFail) {
        String session = client.session();
        if (session == null) {
            onFail.run();
            return;
        }
        warned = false;
        client.log("Starting touch (listed by TV: " + client.tvHas(SERVICE)
                + ", older type: " + touch.isOldVersionRemote(session) + ")");
        // Ask for control first, as the original app's touch mode does for every TV.
        client.sendEventNow(1, 1, 100);
        client.sendEventNow(2, 1, 120);
        if (!touch.hasStarted(session)) touch.start(session);
        waitForTouch(++generation, session, 0, onReady, onFail);
    }

    private void waitForTouch(int mine, String session, int tries, Runnable onReady, Runnable onFail) {
        client.runLater(250, () -> {
            if (mine != generation || !session.equals(client.session())) return;
            if (touch.hasStarted(session)) {
                client.sendEventNow(0, 1000, MODE_TOUCH);
                onReady.run();
            } else if (tries < 20) {
                waitForTouch(mine, session, tries + 1, onReady, onFail);
            } else {
                onFail.run();
            }
        });
    }

    /** Ends direct touch control. Worker thread only. */
    void stopTouchNow() {
        client.sendEventNow(1, 1, 101);
        stopNow();
    }

    /** Lifts a finger in direct touch control. */
    void lift(float x, float y, int id) {
        client.run(() -> {
            TouchEncoder e = encoder();
            if (e != null) e.absPointUpMT(x, y, id);
        });
    }

    /** The TV replaced the input channel, so fetch a new encoder next time. Worker thread only. */
    void forgetEncoder() {
        encoder = null;
        encoderSession = null;
    }

    /** Call when the mouse pad is hidden. */
    void stop() { client.run(this::stopNow); }

    /** Worker thread only. */
    void stopNow() {
        generation++;
        String session = client.session();
        if (session != null && touch.hasStarted(session)) touch.stop(session);
        reset();
    }

    void reset() {
        generation++;
        encoder = null;
        encoderSession = null;
        report(false, "Mouse stopped");
    }

    // The native encoder only exists once the TV has accepted start(), so check every time.
    private TouchEncoder encoder() {
        String session = client.session();
        if (session == null) return null;
        if (!touch.hasStarted(session)) {
            if (!warned) client.log("Touch ignored: the touch channel is not open");
            warned = true;
            return null;
        }
        if (encoder == null || !session.equals(encoderSession)) {
            encoder = touch.getEncoder(session);
            encoderSession = session;
        }
        return encoder;
    }

    void down(float x, float y, int id) {
        client.run(() -> {
            TouchEncoder e = encoder();
            if (e != null) e.absPointDownMT(x, y, id);
        });
    }

    void move(float x, float y, int id) {
        client.run(() -> {
            TouchEncoder e = encoder();
            if (e != null) e.absPointMoveMT(x, y, id);
        });
    }

    void up(float x, float y, int id) {
        client.run(() -> {
            TouchEncoder e = encoder();
            if (e == null) return;
            e.absPointUpMT(x, y, id);
            client.sendKey(MODE_MOUSE);
        });
    }

    void click() { client.sendKey(66); }

    void scrollBegin() { client.sendKey(MODE_SCROLL); }

    /** Ends a scroll that never moved. */
    void scrollCancel() { client.sendKey(MODE_MOUSE); }

    private void report(boolean ready, String status) {
        Listener l = listener;
        if (l != null) l.onMouse(ready, status);
    }
}
