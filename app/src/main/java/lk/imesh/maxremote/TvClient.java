package lk.imesh.maxremote;

import android.content.Context;
import android.content.SharedPreferences;

import com.cvte.maxhub.aircode.AirCodeManager;
import com.cvte.maxhub.aircode.AirParseResult;
import com.cvte.maxhub.crcp.ConnectCallback;
import com.cvte.maxhub.crcp.Crcp;
import com.cvte.maxhub.crcp.ICrcpListener;
import com.cvte.maxhub.crcp.info.DeviceInfoOffer;
import com.cvte.maxhub.crcp.notify.receiver.EventNotifyListener;
import com.cvte.maxhub.crcp.notify.receiver.EventNotifyReceiver;
import com.cvte.maxhub.crcp.notify.sender.EventNotifySender;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Connection to the MAXHUB ScreenShare receiver. Native calls run on one worker thread,
 * web requests on another so a slow request never delays the buttons or the mouse.
 */
final class TvClient {
    enum State { DISCONNECTED, CONNECTING, CONNECTED }

    interface Listener {
        void onState(State state, String detail);
    }

    interface Job { void run() throws Exception; }

    private static final int MAX_LOG = 20000;
    // One connection for the whole app, so mirroring carries on while you use other apps.
    private static TvClient shared;

    final Approval approval;
    final MouseController mouse;
    final CastController cast;
    final ShareController share;
    final ViewController view;

    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private final ExecutorService web = Executors.newSingleThreadExecutor();
    private final StringBuilder log = new StringBuilder();
    private Listener listener;
    private State state = State.DISCONNECTED;
    private String detail = "Not connected";
    private final Crcp crcp;
    // Fields keep the Java objects alive while native code uses them.
    private final DeviceInfoOffer info;
    private final EventNotifySender sender;
    private final EventNotifyReceiver receiver;
    private final EventNotifyListener events;
    private final ICrcpListener crcpListener;
    private ConnectCallback pending;
    private int attempt;
    private volatile String session;
    private volatile String host;
    private volatile List<String> services = Arrays.asList(new String[0]);

    static synchronized TvClient shared(Context context) {
        if (shared == null) {
            Context app = context.getApplicationContext();
            SharedPreferences prefs = app.getSharedPreferences("remote", Context.MODE_PRIVATE);
            String uuid = prefs.getString("uuid", null);
            if (uuid == null) {
                uuid = java.util.UUID.randomUUID().toString();
                prefs.edit().putString("uuid", uuid).apply();
            }
            shared = new TvClient(app, uuid);
        }
        return shared;
    }

    static synchronized TvClient existing() { return shared; }

    private TvClient(Context context, String uuid) {
        crcp = new Crcp(uuid);
        info = new DeviceInfoOffer();
        crcp.addService(info);
        approval = new Approval(this);
        approval.register(crcp);
        share = new ShareController(this, context);
        optional("Screen mirroring", () -> share.register(crcp));
        cast = new CastController(this, context);
        cast.register(crcp);
        mouse = new MouseController(this);
        mouse.register(crcp);
        view = new ViewController(this, context);
        optional("TV screen view", () -> view.register(crcp));
        crcpListener = new ICrcpListener() {
            @Override public void onDisconnected(String id) {
                run(() -> {
                    if (id == null || !id.equals(session)) return;
                    session = null;
                    share.reset("Connection lost");
                    view.reset("Connection lost");
                    mouse.reset();
                    cast.reset("Connection lost");
                    approval.reset();
                    log("The TV disconnected");
                    publish(State.DISCONNECTED, "The TV disconnected");
                });
            }
            @Override public void onError(String id, int code) {
                log("Connection error " + code);
            }
        };
        crcp.setListener(crcpListener);
        sender = new EventNotifySender();
        receiver = new EventNotifyReceiver();
        events = (id, json) -> run(() -> onTvEvent(id, json));
        receiver.setListener(events);
        crcp.addService(sender);
        crcp.addService(receiver);
    }

    String session() { return session; }

    /** IP address of the connected TV, or null. */
    String host() { return session == null ? null : host; }

    boolean connected() { return session != null; }

    boolean tvHas(String service) { return services.contains(service); }

    /** A missing extra feature must not stop the remote from working. */
    private void optional(String name, Runnable setup) {
        try {
            setup.run();
        } catch (Throwable e) {
            log(name + " is not available: " + e);
        }
    }

    private void onTvEvent(String id, String json) throws JSONException {
        log("TV says: " + json);
        if (!id.equals(session)) return;
        JSONObject event = new JSONObject(json);
        if (event.optInt("mType") == 1) view.onTvEvent(event.optInt("mId"));
    }

    void log(String message) {
        synchronized (log) {
            log.append(message).append('\n');
            if (log.length() > MAX_LOG) log.delete(0, log.length() - MAX_LOG);
        }
    }

    String logText() {
        synchronized (log) {
            return log.toString();
        }
    }

    /** The new listener is told the current state straight away. */
    synchronized void setListener(Listener l) {
        listener = l;
        l.onState(state, detail);
    }

    synchronized void removeListener(Listener l) {
        if (listener == l) listener = null;
    }

    synchronized boolean idle() { return state == State.DISCONNECTED; }

    private synchronized void publish(State next, String text) {
        state = next;
        detail = text;
        if (listener != null) listener.onState(next, text);
    }

    /** Runs a job on the native worker thread. */
    void run(Job job) {
        try {
            worker.execute(() -> guard(job));
        } catch (RejectedExecutionException ignored) {
            // The app is closing.
        }
    }

    void runLater(long millis, Job job) {
        try {
            worker.schedule(() -> guard(job), millis, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException ignored) {
            // The app is closing.
        }
    }

    /** Runs a job on the web request thread. */
    void web(Job job) {
        try {
            web.execute(() -> guard(job));
        } catch (RejectedExecutionException ignored) {
            // The app is closing.
        }
    }

    private void guard(Job job) {
        try {
            job.run();
        } catch (Throwable e) {
            log("Error: " + e);
        }
    }

    void connect(String input) {
        run(() -> {
            closeCurrent();
            final int mine = ++attempt;
            publish(State.CONNECTING, "Looking for the TV…");
            try {
                String code = input;
                if (input.contains(".")) {
                    log("Asking the TV for its connect code…");
                    code = TvApi.query(input).getString("connectCode");
                }
                code = code.toUpperCase(Locale.ROOT);
                AirParseResult target = AirCodeManager.parsePinCode(code);
                if (target == null || target.getIp() == null || target.getPort() == 0) {
                    fail("Could not read connect code " + code);
                    return;
                }
                String ip = target.getIp();
                log("Connecting to " + ip + ":" + target.getPort());
                pending = new ConnectCallback() {
                    @Override public void onConnected(String id, String[] offered) {
                        TvClient.this.run(() -> {
                            if (mine != attempt) {
                                crcp.closeSession(id);
                                return;
                            }
                            host = ip;
                            services = Arrays.asList(offered == null ? new String[0] : offered);
                            session = id;
                            log("Connected. TV services: " + services);
                            publish(State.CONNECTED, ip);
                            fetchName(ip, id);
                        });
                    }
                    @Override public void onError(int error) {
                        TvClient.this.run(() -> {
                            if (mine == attempt) fail("Connect failed, error " + error);
                        });
                    }
                };
                crcp.setHeartBeatTimeout(13000);
                crcp.connect(ip, target.getPort(), pending);
                runLater(15000, () -> {
                    if (mine == attempt && session == null) fail("The TV did not answer");
                });
            } catch (Exception e) {
                log("Error: " + e);
                fail("Could not reach the TV");
            }
        });
    }

    private void fail(String reason) {
        attempt++;
        log(reason);
        publish(State.DISCONNECTED, reason);
    }

    private void fetchName(String ip, String id) {
        web(() -> {
            String name = TvApi.query(ip).optString("deviceName", "");
            if (!name.isEmpty() && id.equals(session)) publish(State.CONNECTED, name);
        });
    }

    /** Sends an Android key code in the same event format as the original app. */
    void sendKey(int keyCode) {
        run(() -> sendEventNow(0, 1000, keyCode));
    }

    /** Worker thread only. */
    void sendEventNow(int version, int type, int id) {
        String current = session;
        if (current == null) return;
        String json = "{\"mVersion\":" + version + ",\"mType\":" + type + ",\"mId\":" + id
                + (version == 0 ? ",\"mBody\":\"\"" : "") + "}";
        if (!sender.sendEvent(current, json)) log("Command " + id + " could not be sent");
    }

    void disconnect() {
        run(() -> {
            attempt++;
            closeCurrent();
            log("Disconnected");
            publish(State.DISCONNECTED, "Not connected");
        });
    }

    private void closeCurrent() {
        String id = session;
        if (id == null) return;
        try {
            share.stopNow();
            view.stopNow();
            cast.stopNow();
            mouse.stopNow();
        } catch (Throwable e) {
            log("Error while closing: " + e);
        }
        session = null;
        approval.reset();
        crcp.closeSession(id);
    }
}
