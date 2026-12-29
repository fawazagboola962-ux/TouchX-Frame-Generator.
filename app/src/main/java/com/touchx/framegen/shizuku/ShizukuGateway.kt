package com.touchx.framegen.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.touchx.framegen.BuildConfig
import rikka.shizuku.Shizuku

/** All Shizuku handling. Call from the main thread. */
class ShizukuGateway(private val context: Context) {

    enum class Status(val label: String, val help: String) {
        NOT_INSTALLED("NOT INSTALLED", "Install the Shizuku app."),
        NOT_RUNNING("NOT RUNNING", "Open Shizuku and start it. It stops after every reboot."),
        UNSUPPORTED("TOO OLD", "Update the Shizuku app."),
        NEEDS_PERMISSION("NEEDS PERMISSION", "Tap ALLOW SHIZUKU on the SYSTEM tab."),
        READY("READY", "Shizuku is connected.")
    }

    var onChanged: (() -> Unit)? = null

    private val handler = Handler(Looper.getMainLooper())
    private val waiting = ArrayList<(ITouchXService?) -> Unit>()
    private var service: ITouchXService? = null

    private val args = Shizuku.UserServiceArgs(
        ComponentName(BuildConfig.APPLICATION_ID, TouchXUserService::class.java.name)
    )
        .daemon(true) // lets a short capture survive if Android closes TouchX while you play
        .processNameSuffix("frames")
        .debuggable(BuildConfig.DEBUG)
        .version(BuildConfig.VERSION_CODE)

    private val timeout = Runnable { deliver(null) }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder?) {
            service = if (binder != null && binder.pingBinder()) {
                ITouchXService.Stub.asInterface(binder)
            } else {
                null
            }
            deliver(service)
        }

        override fun onServiceDisconnected(name: ComponentName) {
            service = null
        }
    }

    private val received = Shizuku.OnBinderReceivedListener { onChanged?.invoke() }
    private val dead = Shizuku.OnBinderDeadListener {
        service = null
        onChanged?.invoke()
    }
    private val permission = Shizuku.OnRequestPermissionResultListener { _, _ -> onChanged?.invoke() }

    fun start() {
        Shizuku.addBinderReceivedListenerSticky(received)
        Shizuku.addBinderDeadListener(dead)
        Shizuku.addRequestPermissionResultListener(permission)
    }

    /** `keepService` leaves a running capture alive. */
    fun stop(keepService: Boolean) {
        Shizuku.removeBinderReceivedListener(received)
        Shizuku.removeBinderDeadListener(dead)
        Shizuku.removeRequestPermissionResultListener(permission)
        handler.removeCallbacks(timeout)
        waiting.clear()
        if (service != null) {
            try {
                Shizuku.unbindUserService(args, connection, !keepService)
            } catch (ignored: Exception) {
                // Shizuku stopped first; nothing to clean up.
            }
            service = null
        }
    }

    fun status(): Status = try {
        when {
            !Shizuku.pingBinder() -> if (isInstalled()) Status.NOT_RUNNING else Status.NOT_INSTALLED
            Shizuku.isPreV11() -> Status.UNSUPPORTED
            Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> Status.NEEDS_PERMISSION
            else -> Status.READY
        }
    } catch (e: Exception) {
        Status.NOT_RUNNING
    }

    fun requestPermission() {
        if (status() == Status.NEEDS_PERMISSION) Shizuku.requestPermission(REQUEST_CODE)
    }

    /** Gives the action the service, or null if it cannot be reached. */
    fun withService(action: (ITouchXService?) -> Unit) {
        if (status() != Status.READY) {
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

    private fun deliver(result: ITouchXService?) {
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

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val REQUEST_CODE = 41
    }
}
