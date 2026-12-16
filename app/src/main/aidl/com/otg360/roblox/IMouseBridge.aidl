package com.otg360.roblox;

interface IMouseBridge {
    void startMonitor(float centerX, float centerY, float maxRadius);
    void stopMonitor();
    void updateParams(float centerX, float centerY, float maxRadius);
    String getDebugStatus();
    void destroy();
}
