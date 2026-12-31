package lk.imesh.maxremote;

import com.cvte.maxhub.crcp.Crcp;
import com.cvte.maxhub.crcp.audit.client.IAuditClientListener;
import com.cvte.maxhub.crcp.audit.client.SessionAuditClient;

/** Some TVs ask someone to approve a share first. Used on the worker thread only. */
final class Approval {
    private final TvClient client;
    private SessionAuditClient audit;
    private IAuditClientListener listener;
    private Runnable allowed;
    private Runnable denied;
    private String lockedSession;

    Approval(TvClient client) { this.client = client; }

    void register(Crcp crcp) {
        audit = new SessionAuditClient();
        crcp.addService(audit);
        listener = new IAuditClientListener() {
            @Override public void onRequestAllowed(String id) { answer(true); }
            @Override public void onRequestDenied(String id) { answer(false); }
            @Override public void onLocked(String id, boolean ok) { }
            @Override public void onUnlocked(String id, boolean ok) { }
        };
        audit.setListener(listener);
    }

    private void answer(boolean yes) {
        client.run(() -> {
            Runnable next = yes ? allowed : denied;
            cancel();
            if (next != null) next.run();
        });
    }

    boolean needed(String session) { return audit.supportSessionAudit(session); }

    /** Only the newest request gets an answer. */
    void ask(String session, Runnable onAllowed, Runnable onDenied) {
        allowed = onAllowed;
        denied = onDenied;
        audit.applyForShare(session);
    }

    void cancel() {
        allowed = null;
        denied = null;
    }

    /** Tells the TV that screen sharing is running. */
    void lock(String session) {
        if (!audit.supportSessionAudit(session)) return;
        audit.lock(session);
        lockedSession = session;
    }

    void unlock() {
        if (lockedSession != null && lockedSession.equals(client.session())) audit.unlock(lockedSession);
        lockedSession = null;
    }

    void reset() {
        cancel();
        lockedSession = null;
    }
}
