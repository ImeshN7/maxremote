package com.cvte.maxhub.aircode;

public class AirParseResult {
    private String mIp;
    private int mPort;
    public AirParseResult(String ip, int port) { mIp = ip; mPort = port; }
    public String getIp() { return mIp; }
    public int getPort() { return mPort; }
}
