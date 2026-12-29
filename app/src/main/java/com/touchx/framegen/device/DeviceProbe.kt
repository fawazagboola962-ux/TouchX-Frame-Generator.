package com.touchx.framegen.device

import android.app.ActivityManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.PowerManager
import android.view.Display

/** Compatibility checks and display detection. Needs no special permission. */
object DeviceProbe {

    /** ok = null means information only. */
    data class Check(val name: String, val value: String, val ok: Boolean?)

    fun display(context: Context): Display? =
        context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)

    fun refreshHz(context: Context): Float = display(context)?.refreshRate ?: 60f

    fun supportedRates(context: Context): List<Int> =
        display(context)?.supportedModes
            ?.map { Math.round(it.refreshRate) }
            ?.distinct()
            ?.sorted()
            .orEmpty()

    fun displaySummary(context: Context): String {
        val mode = display(context)?.mode ?: return "Display information unavailable"
        val rates = supportedRates(context).joinToString(" / ")
        return "%d x %d at %.1f Hz\nSupported: %s Hz".format(
            mode.physicalWidth, mode.physicalHeight, mode.refreshRate, rates
        )
    }

    fun thermalLabel(context: Context): String {
        val power = context.getSystemService(PowerManager::class.java) ?: return "unknown"
        return when (power.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE -> "normal"
            PowerManager.THERMAL_STATUS_LIGHT -> "light"
            PowerManager.THERMAL_STATUS_MODERATE -> "moderate"
            PowerManager.THERMAL_STATUS_SEVERE -> "severe"
            else -> "critical"
        }
    }

    fun checks(context: Context): List<Check> {
        val activity = context.getSystemService(ActivityManager::class.java)
        val power = context.getSystemService(PowerManager::class.java)
        val memory = ActivityManager.MemoryInfo()
        activity?.getMemoryInfo(memory)
        val rates = supportedRates(context)
        val saver = power?.isPowerSaveMode == true
        val thermal = thermalLabel(context)

        return listOf(
            Check("Device", "${Build.MANUFACTURER} ${Build.MODEL}", null),
            Check("Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})", Build.VERSION.SDK_INT >= 31),
            Check("CPU type", Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown", null),
            Check("RAM", "%.1f GB total, %.1f GB free".format(memory.totalMem / GB, memory.availMem / GB), !memory.lowMemory),
            Check("Low-RAM (Go) device", if (activity?.isLowRamDevice == true) "yes, keep other apps closed" else "no", null),
            Check("Refresh rates", rates.joinToString(" / ") + " Hz", null),
            Check("High refresh rate", if ((rates.maxOrNull() ?: 60) > 60) "available" else "not available on this panel", null),
            Check("Battery saver", if (saver) "ON, turn off while gaming" else "off", !saver),
            Check("Thermal state", thermal, thermal == "normal" || thermal == "light"),
            Check("Frame generation in other games", "not possible from an app", false)
        )
    }

    private const val GB = 1024.0 * 1024.0 * 1024.0
}
