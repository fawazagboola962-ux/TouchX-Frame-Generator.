package com.touchx.fg2

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.touchx.fg2.interpolation.TestSurfaceActivity
import com.touchx.fg2.monitor.FpsMonitorService
import com.touchx.fg2.monitor.ThermalGuard
import com.touchx.fg2.shizuku.ShizukuHelper
import com.touchx.fg2.ui.TouchXTheme
import kotlinx.coroutines.delay
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {
    private var shizukuRunning by mutableStateOf(false)
    private var shizukuGranted by mutableStateOf(false)
    private var canOverlay by mutableStateOf(false)

    private val binderReceived = Shizuku.OnBinderReceivedListener { refreshShizuku() }
    private val binderDead = Shizuku.OnBinderDeadListener { refreshShizuku() }
    private val permissionResult =
        Shizuku.OnRequestPermissionResultListener { _, _ -> refreshShizuku() }

    private val projectionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            if (result.resultCode == RESULT_OK && data != null) {
                startForegroundService(Intent(this, FpsMonitorService::class.java)
                    .putExtra("resultCode", result.resultCode)
                    .putExtra("resultData", data))
            }
        }

    // Monitoring works even if notifications are denied
    private val notificationLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { askProjection() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Shizuku.addBinderReceivedListenerSticky(binderReceived)
        Shizuku.addBinderDeadListener(binderDead)
        Shizuku.addRequestPermissionResultListener(permissionResult)
        val thermal = ThermalGuard(this)
        setContent { TouchXTheme { Dashboard(thermal) } }
    }

    override fun onResume() {
        super.onResume()
        canOverlay = Settings.canDrawOverlays(this)
        refreshShizuku()
    }

    override fun onDestroy() {
        Shizuku.removeBinderReceivedListener(binderReceived)
        Shizuku.removeBinderDeadListener(binderDead)
        Shizuku.removeRequestPermissionResultListener(permissionResult)
        super.onDestroy()
    }

    private fun refreshShizuku() {
        ShizukuHelper.checkAvailability { running, granted ->
            shizukuRunning = running
            shizukuGranted = granted
        }
    }

    private fun startMonitor() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        else askProjection()
    }

    private fun askProjection() {
        val manager = getSystemService(MediaProjectionManager::class.java)
        projectionLauncher.launch(manager.createScreenCaptureIntent())
    }

    @Composable
    private fun Dashboard(thermal: ThermalGuard) {
        var label by remember { mutableStateOf(thermal.label()) }
        var headroom by remember { mutableFloatStateOf(-1f) }
        var hot by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            while (true) {
                label = thermal.label()
                headroom = thermal.headroom()
                hot = thermal.shouldThrottle()
                delay(2000)
            }
        }

        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("TOUCH X FG2", style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary)

                Section("Screen update rate") {
                    Text("%.0f FPS".format(FpsMonitorService.fps),
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.secondary)
                    Text("Frame time %.1f ms, jitter %.1f ms"
                        .format(FpsMonitorService.frameMs, FpsMonitorService.jitterMs))
                    Button(onClick = {
                        if (FpsMonitorService.running)
                            stopService(Intent(this@MainActivity, FpsMonitorService::class.java))
                        else startMonitor()
                    }) { Text(if (FpsMonitorService.running) "Stop monitor" else "Start monitor") }
                    if (!canOverlay) OutlinedButton(onClick = {
                        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")))
                    }) { Text("Allow floating counter") }
                }

                Section("Thermal") {
                    Text("Status: $label")
                    Text(if (headroom.isNaN() || headroom < 0f) "Headroom: not available"
                        else "Headroom: %.2f (1.00 = severe throttling)".format(headroom))
                    if (hot) Text("Device is running warm", color = MaterialTheme.colorScheme.primary)
                }

                Section("Shizuku") {
                    Text(when {
                        !shizukuRunning -> "Not running"
                        shizukuGranted -> "Connected"
                        else -> "Running, permission needed"
                    })
                    if (shizukuRunning && !shizukuGranted)
                        Button(onClick = { ShizukuHelper.requestPermission() }) { Text("Grant access") }
                }

                Button(onClick = {
                    startActivity(Intent(this@MainActivity, TestSurfaceActivity::class.java))
                }, modifier = Modifier.fillMaxWidth()) { Text("Interpolation testbench") }
            }
        }
    }

    @Composable
    private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                content()
            }
        }
    }
}
