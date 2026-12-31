package com.cvte.maxhub.aircode;

public class AirCodeManager {
    static { System.loadLibrary("crcp_bundle"); }

    public static native boolean checkPin(String code);
    public static native boolean checkQrcode(String content);
    public static native String generatePinCode(String ip, int a, int b);
    public static native String generateQrcodeContent(String a, String b, String c, int d, String e, String f);
    public static native boolean isFirstVersion(String version);
    public static native boolean isSecondVersion(String version);
    public static native AirParseResult parsePinCode(String code);
    public static native QrcodeContent parseQrcodeContent(String content);
}
