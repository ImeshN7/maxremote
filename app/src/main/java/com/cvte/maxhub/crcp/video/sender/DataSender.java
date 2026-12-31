// Generated from the original app: signatures only, required by the native library.
package com.cvte.maxhub.crcp.video.sender;

public class DataSender {
    private long instance;
    private boolean is_start;
    public DataSender() { }
    public native boolean sendData(byte[] a0, int a1, int a2, long a3);
}
