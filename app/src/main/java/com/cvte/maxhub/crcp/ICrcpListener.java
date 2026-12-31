package com.cvte.maxhub.crcp;

public interface ICrcpListener {
    void onDisconnected(String sessionId);
    void onError(String sessionId, int code);
}
