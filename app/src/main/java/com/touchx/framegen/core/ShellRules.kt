package com.touchx.framegen.core

/** Input checks and output parsing for the privileged service. */
object ShellRules {
    val SCALES: List<Int> = listOf(90, 80, 70)

    private val PACKAGE = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")
    private val CHANGE_NAME = Regex("name=(DOWNSCALED|DOWNSCALE_\\d+);")
    private val OVERRIDES = Regex("packageOverrides=\\{([^}]*)\\}")

    fun isValidPackage(name: String): Boolean = name.length <= 255 && PACKAGE.matches(name)

    fun layerBelongsTo(layer: String, packageName: String): Boolean =
        Regex("(^|[^A-Za-z0-9_.])" + Regex.escape(packageName) + "($|[^A-Za-z0-9_.])")
            .containsMatchIn(layer)

    /** Returns "90", "80", "70", "OFF" or "UNKNOWN" from `dumpsys platform_compat`. */
    fun downscaleState(dump: String, packageName: String): String {
        var sawGate = false
        var gateOn = false
        var scale = 0
        for (line in dump.lineSequence()) {
            val name = CHANGE_NAME.find(line)?.groupValues?.get(1) ?: continue
            val entries = OVERRIDES.find(line)?.groupValues?.get(1)?.split(',').orEmpty()
            val on = entries.any { it.trim() == "$packageName=true" }
            if (name == "DOWNSCALED") {
                sawGate = true
                gateOn = on
            } else if (on) {
                scale = maxOf(scale, name.removePrefix("DOWNSCALE_").toInt())
            }
        }
        return when {
            !sawGate -> "UNKNOWN"
            gateOn && scale > 0 -> scale.toString()
            else -> "OFF"
        }
    }
}
