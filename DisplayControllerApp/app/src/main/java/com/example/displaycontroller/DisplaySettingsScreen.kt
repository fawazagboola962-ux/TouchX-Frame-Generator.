package com.example.displaycontroller

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Display
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

private const val PREFS = "display_controller"
private const val KEY_MODE = "refresh_mode"

class MainActivity : ComponentActivity() {
    private lateinit var shizuku: ShizukuGateway

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shizuku = ShizukuGateway(this)
        shizuku.start()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    DisplaySettingsScreen(activity = this, shizuku = shizuku)
                }
            }
        }
    }

    // The user may have just started Shizuku or changed its permission.
    override fun onResume() {
        super.onResume()
        shizuku.refresh()
    }

    override fun onDestroy() {
        shizuku.stop()
        super.onDestroy()
    }
}

enum class RefreshRateMode(val label: String, val subtitle: String, val hz: Float?) {
    ADAPTIVE("Adaptive", "Let Android choose", null),
    HZ_60("Standard (60 Hz)", "Best battery life", 60f),
    HZ_90("High (90 Hz)", "Balanced smoothness and battery", 90f),
    HZ_120("Maximum (120 Hz)", "Smoothest scrolling", 120f)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisplaySettingsScreen(activity: Activity, shizuku: ShizukuGateway) {
    val context = LocalContext.current
    val supportedRates = remember { getSupportedRefreshRates(activity) }
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    var selectedMode by remember {
        mutableStateOf(
            RefreshRateMode.entries.firstOrNull { it.name == prefs.getString(KEY_MODE, null) }
                ?: RefreshRateMode.ADAPTIVE
        )
    }
    var pointerSpeed by remember { mutableFloatStateOf(readPointerSpeed(context).toFloat()) }

    // Re-apply the saved choice to this window on launch and on change.
    LaunchedEffect(selectedMode) {
        applyToWindow(activity, selectedMode)
        prefs.edit().putString(KEY_MODE, selectedMode.name).apply()
    }

    Scaffold(
        topBar = { LargeTopAppBar(title = { Text("Display & Touch") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Selected: ${selectedMode.label}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Display supports: " +
                            supportedRates.joinToString(", ") { "${it.roundToInt()} Hz" },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            ShizukuCard(shizuku)

            SectionHeader(Icons.Default.Speed, "Refresh Rate")

            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    RefreshRateMode.entries.forEach { mode ->
                        val hz = mode.hz
                        val available = hz == null || supportedRates.any { abs(it - hz) < 5f }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = selectedMode == mode,
                                    enabled = available,
                                    onClick = { selectedMode = mode }
                                )
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedMode == mode,
                                enabled = available,
                                onClick = null
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(mode.label, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = if (available) mode.subtitle else "Not supported by display",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            val hz = selectedMode.hz
            PhoneWideCard(
                shizuku = shizuku,
                title = "Apply to the whole phone",
                note = "Your choice above affects this app only until you apply it here. " +
                    "Some manufacturers ignore this setting.",
                button = if (hz == null) "Reset phone to default" else "Apply ${hz.roundToInt()} Hz",
                command = refreshCommand(selectedMode),
                call = { if (hz == null) it.resetRefreshRate() else it.setRefreshRate(hz) }
            )

            SectionHeader(Icons.Default.TouchApp, "Touch")

            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Screen protector mode", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = "Apps can't switch this on. If your phone has it, look in Display " +
                            "settings (or search Settings for \"sensitivity\").",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { openDisplaySettings(context) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Open Display settings") }
                }
            }

            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Mouse / trackpad speed: ${pointerSpeed.roundToInt()}",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        text = "Range -7 to +7. This does not change finger touch response.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = pointerSpeed,
                        onValueChange = { pointerSpeed = it },
                        valueRange = -7f..7f,
                        steps = 13
                    )
                }
            }

            val speed = pointerSpeed.roundToInt()
            PhoneWideCard(
                shizuku = shizuku,
                title = "Set this pointer speed",
                note = "Applies to a connected mouse or trackpad.",
                button = "Apply speed $speed",
                command = "adb shell settings put system pointer_speed $speed",
                call = { it.setPointerSpeed(speed) }
            )

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionHeader(icon: ImageVector, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun ShizukuCard(shizuku: ShizukuGateway) {
    val status = shizuku.status
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Shizuku: ${status.label}", style = MaterialTheme.typography.titleSmall)
            Text(status.help, style = MaterialTheme.typography.bodySmall)
            if (status == ShizukuGateway.Status.NEEDS_PERMISSION) {
                Button(onClick = { shizuku.requestPermission() }) { Text("Allow Shizuku") }
            } else if (status == ShizukuGateway.Status.NOT_RUNNING ||
                status == ShizukuGateway.Status.UNSUPPORTED
            ) {
                Button(onClick = { shizuku.openShizuku() }) { Text("Open Shizuku") }
            }
        }
    }
}

/** A button when Shizuku is connected, otherwise the ADB command for a computer. */
@Composable
private fun PhoneWideCard(
    shizuku: ShizukuGateway,
    title: String,
    note: String,
    button: String,
    command: String,
    call: (IDisplayService) -> String
) {
    if (shizuku.status != ShizukuGateway.Status.READY) {
        CommandCard(title, "Without Shizuku, run this from a computer with USB debugging on.", command)
        return
    }
    // Keyed on the command so an old result disappears when the choice changes.
    var result by remember(command) { mutableStateOf("") }
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(note, style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = {
                    result = "Working..."
                    shizuku.run(call) { result = it }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(button) }
            if (result.isNotEmpty()) Text(result, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun CommandCard(title: String, note: String, command: String) {
    val context = LocalContext.current
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(note, style = MaterialTheme.typography.bodySmall)
            SelectionContainer {
                Text(
                    text = command,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace
                )
            }
            TextButton(onClick = { copyText(context, command) }) { Text("Copy command") }
        }
    }
}

private fun currentDisplay(activity: Activity): Display? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        activity.display
    } else {
        @Suppress("DEPRECATION")
        activity.windowManager.defaultDisplay
    }

/** Modes at the current resolution, so changing refresh rate never changes resolution. */
private fun modesAtCurrentResolution(activity: Activity): List<Display.Mode> {
    val display = currentDisplay(activity) ?: return emptyList()
    val current = display.mode
    return display.supportedModes.filter {
        it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight
    }
}

private fun getSupportedRefreshRates(activity: Activity): List<Float> =
    modesAtCurrentResolution(activity)
        .map { it.refreshRate }
        .distinctBy { it.roundToInt() }
        .sorted()
        .ifEmpty { listOf(60f) }

private fun applyToWindow(activity: Activity, mode: RefreshRateMode) {
    val params = activity.window.attributes
    val hz = mode.hz
    val match = hz?.let { target ->
        modesAtCurrentResolution(activity)
            .filter { abs(it.refreshRate - target) < 5f }
            .minByOrNull { abs(it.refreshRate - target) }
    }
    params.preferredDisplayModeId = match?.modeId ?: 0
    params.preferredRefreshRate = match?.refreshRate ?: 0f
    activity.window.attributes = params
}

private fun refreshCommand(mode: RefreshRateMode): String {
    val hz = mode.hz
    return if (hz == null) {
        "adb shell settings delete system min_refresh_rate\n" +
            "adb shell settings delete system peak_refresh_rate"
    } else {
        "adb shell settings put system min_refresh_rate $hz\n" +
            "adb shell settings put system peak_refresh_rate $hz"
    }
}

private fun readPointerSpeed(context: Context): Int =
    try {
        Settings.System.getInt(context.contentResolver, "pointer_speed", 0).coerceIn(-7, 7)
    } catch (_: Exception) {
        0
    }

private fun copyText(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("adb command", text))
    Toast.makeText(context, "Command copied", Toast.LENGTH_SHORT).show()
}

private fun openDisplaySettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS))
    } catch (_: Exception) {
        Toast.makeText(context, "Open Settings > Display manually", Toast.LENGTH_SHORT).show()
    }
}
