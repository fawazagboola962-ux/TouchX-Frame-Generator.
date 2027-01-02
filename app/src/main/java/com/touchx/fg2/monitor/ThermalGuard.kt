package com.touchx.fg2.monitor
import android.content.Context
import android.os.PowerManager
class ThermalGuard(c: Context) {
    private val pm = c.getSystemService(Context.POWER_SERVICE) as PowerManager
    fun status(): Int = pm.currentThermalStatus
    fun headroom(): Float = try { pm.getThermalHeadroom(10) } catch (e: Exception) { -1f }
    fun shouldThrottle(): Boolean {
        val h = headroom()
        return status() >= PowerManager.THERMAL_STATUS_MODERATE || h >= 0.7f
    }
    fun label(): String = when (status()) {
        PowerManager.THERMAL_STATUS_NONE -> "NORMAL"
        PowerManager.THERMAL_STATUS_LIGHT -> "LIGHT"
        PowerManager.THERMAL_STATUS_MODERATE -> "MODERATE"
        PowerManager.THERMAL_STATUS_SEVERE -> "SEVERE"
        PowerManager.THERMAL_STATUS_CRITICAL -> "CRITICAL"
        PowerManager.THERMAL_STATUS_EMERGENCY -> "EMERGENCY"
        PowerManager.THERMAL_STATUS_SHUTDOWN -> "SHUTDOWN"
        else -> "UNKNOWN"
    }
}
