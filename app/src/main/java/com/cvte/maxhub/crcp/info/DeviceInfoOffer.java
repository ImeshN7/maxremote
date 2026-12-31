package com.cvte.maxhub.crcp.info;

import com.cvte.maxhub.crcp.Service;

public class DeviceInfoOffer extends Service {
    public DeviceInfoOffer() { super(new Object[0]); }
    @Override protected long createNativeInstance(Object[] args) { return createNativeInstance(); }
    @Override public String getId() { return getServiceId(); }
    private native long createNativeInstance();
    @Override protected native void releaseNativeInstance();
    public static native String getServiceId();
    public native DeviceInfo getDeviceInfo(String sessionId);
    public native String getProperty(String sessionId, String key);
    public native void setProperty(String key, String value);
}
