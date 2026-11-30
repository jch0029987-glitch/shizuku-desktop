package com.jeremy.desktop;

interface IShellService {
    void destroy();
    String execShell(String command);
    void launchOnDisplay(int displayId, String packageName);
    void tapOnDisplay(int displayId, int x, int y);
    void swipeOnDisplay(int displayId, int x1, int y1, int x2, int y2, int durationMs);
    void textOnDisplay(int displayId, String text);
    void keyOnDisplay(int displayId, int keyCode);
}
