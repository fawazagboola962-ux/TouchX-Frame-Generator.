package com.example.displaycontroller;

// Everything the app can do with Shizuku permission. There is no "run any command" method.
// Each call returns an empty string on success, or the error.
interface IDisplayService {
    // Transaction code reserved by Shizuku for stopping the service.
    void destroy() = 16777114;

    String setRefreshRate(float hz) = 1;
    String resetRefreshRate() = 2;
    String setPointerSpeed(int speed) = 3;
}
