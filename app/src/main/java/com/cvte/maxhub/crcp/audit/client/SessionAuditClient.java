package com.cvte.maxhub.crcp.audit.client;

import com.cvte.maxhub.crcp.Service;

/** Lets the TV approve or refuse a share request. */
public class SessionAuditClient extends Service {
    public SessionAuditClient() { super(new Object[0]); }

    @Override public String getId() { return getServiceId(); }

    @Override protected native long createNativeInstance(Object[] args);
    @Override protected native void releaseNativeInstance();
    public static native String getServiceId();
    public native void setListener(IAuditClientListener listener);
    public native boolean supportSessionAudit(String sessionId);
    public native boolean applyForShare(String sessionId);
    public native boolean lock(String sessionId);
    public native boolean unlock(String sessionId);
}
