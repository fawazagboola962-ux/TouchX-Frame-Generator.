package com.touchx.framegen.ui

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.TextView
import com.touchx.framegen.MainActivity
import com.touchx.framegen.R
import com.touchx.framegen.core.FrameAnalyzer
import com.touchx.framegen.device.DeviceProbe
import com.touchx.framegen.shizuku.ITouchXService
import com.touchx.framegen.shizuku.TouchXUserService

/** Records real frame timing of a game through Shizuku. */
class CapturePage(private val activity: MainActivity, root: View) : Page {
    private val spinner: Spinner = root.findViewById(R.id.capture_apps)
    private val status: TextView = root.findViewById(R.id.capture_status)
    private val report: TextView = root.findViewById(R.id.capture_report)
    private val graph: FrameGraphView = root.findViewById(R.id.capture_graph)
    private val handler = Handler(Looper.getMainLooper())
    private val preferences = activity.getSharedPreferences("touchx", Context.MODE_PRIVATE)
    private val poll = Runnable { check() }
    private var visible = false

    var active: Boolean
        get() = preferences.getBoolean(KEY_ACTIVE, false)
        private set(value) {
            preferences.edit().putBoolean(KEY_ACTIVE, value).apply()
        }

    init {
        root.findViewById<Button>(R.id.capture_30).setOnClickListener { begin(30) }
        root.findViewById<Button>(R.id.capture_60).setOnClickListener { begin(60) }
        root.findViewById<Button>(R.id.capture_cancel).setOnClickListener { cancel() }
    }

    override fun onAppsLoaded(apps: List<GameApp>) {
        val adapter = ArrayAdapter(activity, R.layout.item_spinner, apps)
        adapter.setDropDownViewResource(R.layout.item_spinner)
        spinner.adapter = adapter
    }

    override fun onShow() {
        visible = true
        if (active) check()
    }

    override fun onHide() {
        visible = false
        handler.removeCallbacks(poll)
    }

    override fun onShizukuChanged() {
        if (visible && active) check()
    }

    private fun begin(seconds: Int) {
        val app = spinner.selectedItem as? GameApp
        if (app == null) {
            status.text = "No installed game or app found."
            return
        }
        val launch = activity.packageManager.getLaunchIntentForPackage(app.packageName)
        if (launch == null) {
            status.text = "Cannot open ${app.label}."
            return
        }
        status.text = "Connecting to Shizuku..."
        activity.shizuku.withService { service ->
            if (service == null) {
                status.text = "Shizuku: " + activity.shizuku.status().help
                return@withService
            }
            try {
                service.startCapture(app.packageName, DELAY_SECONDS, seconds)
                active = true
                report.text = ""
                graph.setData(DoubleArray(0), 60f)
                status.text = "Recording starts in $DELAY_SECONDS s. Get into live gameplay."
                activity.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
                status.text = "Could not start: ${e.message}"
            }
        }
    }

    private fun cancel() {
        if (!active) return
        activity.shizuku.withService { service ->
            try {
                service?.cancelCapture()
            } catch (ignored: Exception) {
                // The service is already gone.
            }
            active = false
            handler.removeCallbacks(poll)
            status.text = "Capture cancelled."
        }
    }

    private fun check() {
        handler.removeCallbacks(poll)
        activity.shizuku.withService { service ->
            if (service == null) {
                status.text = "Waiting for Shizuku: " + activity.shizuku.status().help
            } else {
                try {
                    read(service)
                } catch (e: Exception) {
                    active = false
                    status.text = "Capture lost: ${e.message}"
                }
            }
        }
    }

    private fun read(service: ITouchXService) {
        when (service.captureState) {
            TouchXUserService.WAITING, TouchXUserService.RECORDING -> {
                status.text = "Capture in progress. Return to the game."
                if (visible) handler.postDelayed(poll, 1000L)
            }
            TouchXUserService.DONE -> {
                active = false
                val hz = DeviceProbe.refreshHz(activity)
                val intervals = service.frameIntervalsNanos.map { it / 1_000_000.0 }.toDoubleArray()
                val stats = FrameAnalyzer.analyze(intervals, hz)
                graph.setData(intervals, hz)
                status.text = "${service.capturePackage}\nLayer: ${service.captureLayer}"
                report.text = if (stats == null) {
                    "Too few frames. Keep the game on screen for the whole capture."
                } else {
                    stats.report() + "\n\n" + stats.advice()
                }
            }
            TouchXUserService.FAILED -> {
                active = false
                status.text = service.captureError
            }
            else -> {
                active = false
                status.text = "The previous capture was lost. Please record again."
            }
        }
    }

    private companion object {
        const val KEY_ACTIVE = "capture_active"
        const val DELAY_SECONDS = 15
    }
}
