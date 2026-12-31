// Generated from the original app: signatures only, required by the native library.
package com.cvte.maxhub.crcp.audit.client;

public interface IAuditClientListener {
    public void onLocked(java.lang.String a0, boolean a1);
    public void onRequestAllowed(java.lang.String a0);
    public void onRequestDenied(java.lang.String a0);
    public void onUnlocked(java.lang.String a0, boolean a1);
}
