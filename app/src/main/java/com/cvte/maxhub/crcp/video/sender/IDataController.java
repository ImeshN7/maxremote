// Generated from the original app: signatures only, required by the native library.
package com.cvte.maxhub.crcp.video.sender;

public interface IDataController {
    public void beginConfguration();
    public void commitConfiguration();
    public void feedbackRecevierBufferCount(int a0);
    public void requestKeyFrame();
    public void setBitrate(int a0);
    public void setFramerate(int a0);
    public void setMaxOutputSize(int a0, int a1);
    public void setSender(com.cvte.maxhub.crcp.video.sender.DataSender a0);
    public void start();
    public void teardown();
}
