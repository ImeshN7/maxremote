package com.cvte.maxhub.crcp;

public interface ConnectCallback {
    void onConnected(String sessionId, String[] services);
    void onError(int code);
}
