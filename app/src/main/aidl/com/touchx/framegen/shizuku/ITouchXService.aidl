package com.touchx.framegen.shizuku;

// The complete list of things TouchX can do with shell permission.
// There is deliberately no "run any command" method.
interface ITouchXService {
    // Transaction code reserved by Shizuku for stopping the service.
    void destroy() = 16777114;

    void startCapture(String packageName, int delaySeconds, int durationSeconds) = 1;
    void cancelCapture() = 2;
    String getCaptureState() = 3;
    String getCaptureError() = 4;
    String getCaptureLayer() = 5;
    String getCapturePackage() = 6;
    long[] getFrameIntervalsNanos() = 7;

    String setDownscale(String packageName, int percent) = 8;
    String resetDownscale(String packageName) = 9;
    String getDownscaleState(String packageName) = 10;
}
