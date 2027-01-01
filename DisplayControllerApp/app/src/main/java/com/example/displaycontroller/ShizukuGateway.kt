package com.example.displaycontroller

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import rikka.shizuku.Shizuku
import kotlin.concurrent.thread

/** All Shizuku handling. Call from the main thread. */
class ShizukuGateway(private val context: Context) {

    enum class Status(val label: String, val help: String) {
        NOT_INSTALLED("Not installed", "Install the Shizuku app to change settings without a computer."),
        NOT_RUNNING("Not running", "Open Shizuku and start it. It stops after every reboot."),
        UNSUPPORTED("Too old", "Update the Shizuku app."),
        NEEDS_PERMISSION("Needs permission", "Allow this app to use Shizuku."),
        READY("Connected", "You can change phone-wide settings here.")
    }

    var status by mutableStateOf(Status.NOT_RUNNING)
        private set

    private val handler = Handler(Looper.getMainLooper())
    private val waiting = ArrayList<(IDisplayService?) -> Unit>()
    private var service: IDisplayService? = null

    private val args = Shizuku.UserServiceArgs(
        ComponentName(BuildConfig.APPLICATION_ID, DisplayUserService::class.java.name)
    )
        .daemon(false)
        .processNameSuffix("display")
        .debuggable(BuildConfig.DEBUG)
        .version(BuildConfig.VERSION_CODE)

    private val timeout = Runnable { deliver(null) }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder?) {
            service = if (binder != null && binder.pingBinder()) {
                IDisplayService.Stub.asInterface(binder)
            } else {
                null
            }
            deliver(service)
        }

        override fun onServiceDisconnected(name: ComponentName) {
            service = null
        }
    }

    private val received = Shizuku.OnBinderReceivedListener { refresh() }
    private val dead = Shizuku.OnBinderDeadListener {
        service = null
        refresh()
    }
    private val permission = Shizuku.OnRequestPermissionResultListener { _, _ -> refresh() }

    fun start() {
        Shizuku.addBinderReceivedListenerSticky(received)
        Shizuku.addBinderDeadListener(dead)
        Shizuku.addRequestPermissionResultListener(permission)
        refresh()
    }

    fun stop() {
        Shizuku.removeBinderReceivedListener(received)
        Shizuku.removeBinderDeadListener(dead)
        Shizuku.removeRequestPermissionResultListener(permission)
        handler.removeCallbacks(timeout)
        waiting.clear()
        if (service != null) {
            try {
                Shizuku.unbindUserService(args, connection, true)
            } catch (ignored: Exception) {
                // Shizuku stopped first; nothing to clean up.
            }
            service = null
        }
    }

    fun refresh() {
        status = try {
            when {
                !Shizuku.pingBinder() -> if (isInstalled()) Status.NOT_RUNNING else Status.NOT_INSTALLED
                Shizuku.isPreV11() -> Status.UNSUPPORTED
                Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> Status.NEEDS_PERMISSION
                else -> Status.READY
            }
        } catch (e: Exception) {
            Status.NOT_RUNNING
        }
    }

    fun requestPermission() {
        refresh()
        if (status == Status.NEEDS_PERMISSION) Shizuku.requestPermission(REQUEST_CODE)
    }

    fun openShizuku() {
        context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
            ?.let { context.startActivity(it) }
    }

    /** Runs one service call off the main thread and reports a message for the user. */
    fun run(call: (IDisplayService) -> String, done: (String) -> Unit) {
        withService { remote ->
            if (remote == null) {
                done("Could not reach Shizuku.")
            } else {
                thread {
                    val error = try {
                        call(remote)
                    } catch (e: Exception) {
                        e.message ?: e.javaClass.simpleName
                    }
                    handler.post {
                        done(if (error.isEmpty()) "Done." else "Failed: $error")
                    }
                }
            }
        }
    }

    private fun withService(action: (IDisplayService?) -> Unit) {
        refresh()
        if (status != Status.READY) {
            action(null)
            return
        }
        val current = service
        if (current != null && current.asBinder().pingBinder()) {
            action(current)
            return
        }
        waiting.add(action)
        if (waiting.size > 1) return
        try {
            handler.postDelayed(timeout, 10_000L)
            Shizuku.bindUserService(args, connection)
        } catch (e: Exception) {
            deliver(null)
        }
    }

    private fun deliver(result: IDisplayService?) {
        handler.removeCallbacks(timeout)
        val actions = ArrayList(waiting)
        waiting.clear()
        actions.forEach { it(result) }
    }

    private fun isInstalled(): Boolean = try {
        context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    private companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        const val REQUEST_CODE = 41
    }
}
