package com.cvte.maxhub.crcp.notify.receiver;

import com.cvte.maxhub.crcp.Service;

public class EventNotifyReceiver extends Service {
    public EventNotifyReceiver() { super(new Object[0]); }
    @Override protected long createNativeInstance(Object[] args) { return createNativeInstance(); }
    @Override public String getId() { return getServiceId(); }
    private native long createNativeInstance();
    @Override protected native void releaseNativeInstance();
    public static native String getServiceId();
    public native void setListener(EventNotifyListener listener);
}
