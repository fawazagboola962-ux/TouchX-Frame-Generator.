package com.touchx.fg2.shizuku
import android.content.pm.PackageManager
import android.util.Log
import rikka.shizuku.Shizuku
object ShizukuHelper {
    private const val TAG = "ShizukuHelper"
    fun checkAvailability(cb: (Boolean, Boolean) -> Unit) {
        val available = try { Shizuku.pingBinder() }
            catch (e: Exception) { Log.w(TAG, "ping: ${e.message}"); false }
        if (!available) { cb(false, false); return }
        val auth = try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (e: Exception) { Log.w(TAG, "perm: ${e.message}"); false }
        cb(available, auth)
    }
    fun requestPermission(code: Int = 1001) {
        try {
            if (!Shizuku.shouldShowRequestPermissionRationale())
                Shizuku.requestPermission(code)
        } catch (e: Exception) { Log.w(TAG, "req: ${e.message}") }
    }
}
