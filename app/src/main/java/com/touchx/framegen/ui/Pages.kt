package com.touchx.framegen.ui

import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.touchx.framegen.MainActivity
import com.touchx.framegen.R
import com.touchx.framegen.core.FrameAnalyzer
import com.touchx.framegen.device.DeviceProbe
import com.touchx.framegen.device.FrameSampler
import com.touchx.framegen.shizuku.ShizukuGateway

/** One tab. */
interface Page {
    fun onShow() {}
    fun onHide() {}
    fun onShizukuChanged() {}
    fun onAppsLoaded(apps: List<GameApp>) {}
}

class MonitorPage(private val activity: MainActivity, root: View) : Page {
    private val gauge: GaugeView = root.findViewById(R.id.gauge)
    private val graph: FrameGraphView = root.findViewById(R.id.monitor_graph)
    private val displayText: TextView = root.findViewById(R.id.monitor_display)
    private val statsText: TextView = root.findViewById(R.id.monitor_stats)
    private val sampler = FrameSampler { update(it) }

    override fun onShow() {
        sampler.start()
    }

    override fun onHide() {
        sampler.stop()
    }

    private fun update(intervals: DoubleArray) {
        val hz = DeviceProbe.refreshHz(activity)
        displayText.text = DeviceProbe.displaySummary(activity) +
            "\nThermal: " + DeviceProbe.thermalLabel(activity)
        graph.setData(intervals, hz)
        val stats = FrameAnalyzer.analyze(intervals, hz)
        if (stats == null) {
            statsText.text = "Collecting frames..."
            return
        }
        gauge.setValue(stats.averageFps, hz.toDouble())
        statsText.text = stats.report()
    }
}

class LabPage(root: View) : Page {
    private val lab: FrameLabView = root.findViewById(R.id.lab_view)
    private val buttons: List<Pair<Button, Int>> = listOf(
        root.findViewById<Button>(R.id.lab_15) to 15,
        root.findViewById<Button>(R.id.lab_20) to 20,
        root.findViewById<Button>(R.id.lab_30) to 30
    )

    init {
        buttons.forEach { (button, hz) -> button.setOnClickListener { select(hz) } }
        select(20)
    }

    private fun select(hz: Int) {
        lab.sourceHz = hz
        buttons.forEach { (button, value) -> button.isSelected = value == hz }
    }

    override fun onShow() {
        lab.start()
    }

    override fun onHide() {
        lab.stop()
    }
}

class SystemPage(private val activity: MainActivity, root: View) : Page {
    private val list: LinearLayout = root.findViewById(R.id.system_list)
    private val allow: Button = root.findViewById(R.id.system_allow)

    init {
        allow.setOnClickListener { activity.shizuku.requestPermission() }
        root.findViewById<Button>(R.id.system_refresh).setOnClickListener { render() }
    }

    override fun onShow() {
        render()
    }

    override fun onShizukuChanged() {
        render()
    }

    private fun render() {
        val status = activity.shizuku.status()
        allow.isEnabled = status == ShizukuGateway.Status.NEEDS_PERMISSION
        val checks = DeviceProbe.checks(activity) + DeviceProbe.Check(
            "Shizuku",
            status.label + ". " + status.help,
            status == ShizukuGateway.Status.READY
        )
        list.removeAllViews()
        for (check in checks) {
            val mark = when (check.ok) {
                true -> "[OK]"
                false -> "[!]"
                null -> "[i]"
            }
            val line = TextView(activity)
            line.text = "$mark ${check.name}\n${check.value}"
            line.setTextColor(if (check.ok == false) 0xFFFF6B7D.toInt() else 0xFFD6DAE5.toInt())
            line.setPadding(0, 8, 0, 8)
            list.addView(line)
        }
    }
}
