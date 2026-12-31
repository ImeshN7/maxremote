package com.cvte.maxhub.crcp.notify.receiver;

public interface EventNotifyListener {
    void onRecvEvent(String sessionId, String json);
}
