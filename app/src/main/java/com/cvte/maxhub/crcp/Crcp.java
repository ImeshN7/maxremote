package com.cvte.maxhub.crcp;

import com.cvte.maxhub.common.NativeObject;
import java.util.LinkedList;

public class Crcp extends NativeObject {
    // No initializer: it is assigned during the super constructor.
    private LinkedList<Service> mServices;

    static { System.loadLibrary("crcp_bundle"); }

    public static void Load() { System.loadLibrary("crcp_bundle"); }

    public Crcp(String uuid) { super(new Object[]{uuid}); }

    @Override
    protected long createNativeInstance(Object[] args) {
        mServices = new LinkedList<>();
        return createNativeInstance((String) args[0]);
    }

    public void addService(Service service) {
        mServices.add(service);
        addServiceToNative(service);
    }

    private native long createNativeInstance(String uuid);
    private native void addServiceToNative(Service service);
    @Override protected native void releaseNativeInstance();

    public native boolean closeSession(String sessionId);
    public native void connect(String ip, int port, ConnectCallback callback);
    public native void disableHeartBeat();
    public native String[] getAllSessions();
    public native String[] getAvailableServices(String sessionId);
    public native String getIp(String sessionId);
    public native int getListenPort();
    public native void listen(AcceptCallback callback);
    public native boolean listen(String ip, int a, int b, AcceptCallback callback);
    public native void setAuthKey(String key);
    public native void setHeartBeatTimeout(int ms);
    public native void setListener(ICrcpListener listener);
    public native void setSupportedEncryptMethods(String[] methods);
}
