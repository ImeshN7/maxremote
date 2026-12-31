package com.cvte.maxhub.crcp.notify.sender;

import com.cvte.maxhub.crcp.Service;

public class EventNotifySender extends Service {
    public EventNotifySender() { super(new Object[0]); }
    @Override protected long createNativeInstance(Object[] args) { return createNativeInstance(); }
    @Override public String getId() { return getServiceId(); }
    private native long createNativeInstance();
    @Override protected native void releaseNativeInstance();
    public static native String getServiceId();
    public native boolean sendEvent(String sessionId, String json);
}
