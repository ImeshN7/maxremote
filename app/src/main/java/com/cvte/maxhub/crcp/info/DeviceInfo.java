package com.cvte.maxhub.crcp.info;

import java.nio.charset.StandardCharsets;

public class DeviceInfo {
    private String mArch;
    private String mDeviceName;
    private String mOsName;
    private String mOsVersion;
    private String mUserName;

    public String getArch() { return mArch; }
    public String getDeviceName() { return mDeviceName; }
    public String getOsName() { return mOsName; }
    public String getOsVersion() { return mOsVersion; }
    public String getUserName() { return mUserName; }
    public void setArch(String v) { mArch = v; }
    public void setDeviceName(byte[] v) { mDeviceName = new String(v, StandardCharsets.UTF_8); }
    public void setOsName(String v) { mOsName = v; }
    public void setOsVersion(String v) { mOsVersion = v; }
    public void setUserName(byte[] v) { mUserName = new String(v, StandardCharsets.UTF_8); }
}
