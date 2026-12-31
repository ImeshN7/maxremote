package com.cvte.maxhub.crcp.info;

import android.os.Build;

/** Called by the native library to describe this phone to the TV. */
public class DeviceInfoProvider {
    public static String getArch() { return Build.CPU_ABI; }
    public static String getDeviceName() { return Build.MODEL; }
    public static String getOsName() { return "Android"; }
    public static String getOsVersion() { return String.valueOf(Build.VERSION.SDK_INT); }
    public static String getUserName() { return Build.MODEL; }
}
