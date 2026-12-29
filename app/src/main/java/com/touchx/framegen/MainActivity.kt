package com.touchx.framegen

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import com.touchx.framegen.shizuku.ShizukuGateway
import com.touchx.framegen.ui.CapturePage
import com.touchx.framegen.ui.GameList
import com.touchx.framegen.ui.LabPage
import com.touchx.framegen.ui.MonitorPage
import com.touchx.framegen.ui.Page
import com.touchx.framegen.ui.SystemPage
import com.touchx.framegen.ui.TunePage
import java.util.concurrent.Executors

class MainActivity : Activity() {

    lateinit var shizuku: ShizukuGateway
        private set

    private class Tab(val button: Button, val view: View, val page: Page)

    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var header: TextView
    private lateinit var tabs: List<Tab>
    private lateinit var capture: CapturePage
    private var current = 0
    private var resumed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        header = findViewById(R.id.header_status)
        shizuku = ShizukuGateway(applicationContext)

        val monitorView = findViewById<View>(R.id.page_monitor)
        val captureView = findViewById<View>(R.id.page_capture)
        val tuneView = findViewById<View>(R.id.page_tune)
        val labView = findViewById<View>(R.id.page_lab)
        val systemView = findViewById<View>(R.id.page_system)
        capture = CapturePage(this, captureView)

        tabs = listOf(
            Tab(findViewById(R.id.tab_monitor), monitorView, MonitorPage(this, monitorView)),
            Tab(findViewById(R.id.tab_capture), captureView, capture),
            Tab(findViewById(R.id.tab_tune), tuneView, TunePage(this, tuneView)),
            Tab(findViewById(R.id.tab_lab), labView, LabPage(labView)),
            Tab(findViewById(R.id.tab_system), systemView, SystemPage(this, systemView))
        )
        tabs.forEachIndexed { index, tab -> tab.button.setOnClickListener { show(index) } }

        shizuku.onChanged = {
            updateHeader()
            tabs.forEach { it.page.onShizukuChanged() }
        }
        shizuku.start()

        background({ GameList.load(applicationContext) }) { apps ->
            tabs.forEach { it.page.onAppsLoaded(apps) }
        }

        current = savedInstanceState?.getInt(KEY_TAB) ?: if (capture.active) 1 else 0
        show(current)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        updateHeader()
        tabs[current].page.onShow()
    }

    override fun onPause() {
        // Nothing keeps drawing or polling once TouchX is off screen.
        resumed = false
        tabs[current].page.onHide()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_TAB, current)
    }

    override fun onDestroy() {
        shizuku.stop(keepService = capture.active)
        executor.shutdown()
        super.onDestroy()
    }

    /** Runs slow work off the main thread and returns the result on it. */
    fun <T> background(work: () -> T, done: (T) -> Unit) {
        executor.execute {
            val result = runCatching(work)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                result.onSuccess(done).onFailure { header.text = "Error: ${it.message}" }
            }
        }
    }

    private fun show(index: Int) {
        if (resumed && index != current) tabs[current].page.onHide()
        val changed = index != current
        current = index
        tabs.forEachIndexed { i, tab ->
            tab.view.visibility = if (i == index) View.VISIBLE else View.GONE
            tab.button.isSelected = i == index
        }
        if (resumed && changed) tabs[index].page.onShow()
    }

    private fun updateHeader() {
        header.text = "SHIZUKU: " + shizuku.status().label
    }

    private companion object {
        const val KEY_TAB = "tab"
    }
}
