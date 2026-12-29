package com.touchx.framegen.ui

import android.app.AlertDialog
import android.content.Context
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.TextView
import com.touchx.framegen.MainActivity
import com.touchx.framegen.R
import com.touchx.framegen.shizuku.ITouchXService

/** Per-game render resolution, using Android 12's built-in downscaling. Fully reversible. */
class TunePage(private val activity: MainActivity, root: View) : Page {
    private val spinner: Spinner = root.findViewById(R.id.tune_apps)
    private val status: TextView = root.findViewById(R.id.tune_status)
    private val preferences = activity.getSharedPreferences("touchx", Context.MODE_PRIVATE)
    private val scaleButtons: List<Pair<Button, Int>> = listOf(
        root.findViewById<Button>(R.id.tune_90) to 90,
        root.findViewById<Button>(R.id.tune_80) to 80,
        root.findViewById<Button>(R.id.tune_70) to 70
    )
    private var scale = 80

    init {
        scaleButtons.forEach { (button, value) -> button.setOnClickListener { select(value) } }
        select(80)
        root.findViewById<Button>(R.id.tune_apply).setOnClickListener { confirm() }
        root.findViewById<Button>(R.id.tune_check).setOnClickListener { inspect() }
        root.findViewById<Button>(R.id.tune_restore).setOnClickListener {
            selected()?.let { restore(listOf(it.packageName)) }
        }
        root.findViewById<Button>(R.id.tune_restore_all).setOnClickListener {
            val packages = tuned().toList()
            if (packages.isEmpty()) status.text = "Nothing to restore." else restore(packages)
        }
    }

    override fun onAppsLoaded(apps: List<GameApp>) {
        val adapter = ArrayAdapter(activity, R.layout.item_spinner, apps)
        adapter.setDropDownViewResource(R.layout.item_spinner)
        spinner.adapter = adapter
    }

    private fun select(value: Int) {
        scale = value
        scaleButtons.forEach { (button, v) -> button.isSelected = v == value }
    }

    private fun selected(): GameApp? = spinner.selectedItem as? GameApp

    private fun tuned(): Set<String> = preferences.getStringSet(KEY_TUNED, null).orEmpty().toSet()

    private fun save(packages: Set<String>) {
        preferences.edit().putStringSet(KEY_TUNED, packages).apply()
    }

    private fun confirm() {
        val app = selected() ?: return
        AlertDialog.Builder(activity)
            .setTitle("Render ${app.label} at $scale%?")
            .setMessage(
                "The game will be closed. It may look softer, show layout glitches or ignore " +
                    "the setting. Use RESTORE to undo it, and restore before uninstalling TouchX."
            )
            .setPositiveButton("Apply") { _, _ -> apply(app, scale) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun apply(app: GameApp, percent: Int) {
        // Recorded first, so a half-finished change can still be restored.
        save(tuned() + app.packageName)
        runOnService { service ->
            val error = service.setDownscale(app.packageName, percent)
            if (error.isNotEmpty()) {
                service.resetDownscale(app.packageName)
                "Not applied. Your firmware answered:\n$error"
            } else {
                "Command accepted.\n" + describe(service, app.packageName) +
                    "\nReopen the game, then compare on the CAPTURE tab."
            }
        }
    }

    private fun restore(packages: List<String>) {
        runOnService { service ->
            val failed = ArrayList<String>()
            for (name in packages) {
                val error = service.resetDownscale(name)
                if (error.isEmpty()) save(tuned() - name) else failed.add("$name: $error")
            }
            if (failed.isEmpty()) {
                "Restored to normal resolution. Reopen the game."
            } else {
                "Restore failed:\n" + failed.joinToString("\n")
            }
        }
    }

    private fun inspect() {
        val app = selected() ?: return
        runOnService { service -> describe(service, app.packageName) }
    }

    private fun describe(service: ITouchXService, packageName: String): String =
        when (val state = service.getDownscaleState(packageName)) {
            "OFF" -> "Current setting: normal resolution."
            "UNKNOWN" -> "Android did not report the setting, so it cannot be verified."
            else -> "Android reports: $state% resolution requested."
        }

    private fun runOnService(work: (ITouchXService) -> String) {
        status.text = "Working..."
        activity.shizuku.withService { service ->
            if (service == null) {
                status.text = "Shizuku: " + activity.shizuku.status().help
                return@withService
            }
            activity.background({
                try {
                    work(service)
                } catch (e: Exception) {
                    "Failed: ${e.message}"
                }
            }) { status.text = it }
        }
    }

    private companion object {
        const val KEY_TUNED = "tuned_packages"
    }
}
