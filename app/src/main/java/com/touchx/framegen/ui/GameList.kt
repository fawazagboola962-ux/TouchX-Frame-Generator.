package com.touchx.framegen.ui

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import com.touchx.framegen.shizuku.ShizukuGateway

data class GameApp(val label: String, val packageName: String, val isGame: Boolean) {
    override fun toString(): String = label
}

object GameList {
    /** User-installed apps with a launcher icon, games first. Call off the main thread. */
    fun load(context: Context): List<GameApp> {
        val manager = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return manager.queryIntentActivities(intent, 0)
            .map { it.activityInfo.applicationInfo }
            .filter { it.flags and ApplicationInfo.FLAG_SYSTEM == 0 }
            .filter { it.packageName != context.packageName }
            .filter { it.packageName != ShizukuGateway.SHIZUKU_PACKAGE }
            .distinctBy { it.packageName }
            .map {
                GameApp(
                    manager.getApplicationLabel(it).toString(),
                    it.packageName,
                    it.category == ApplicationInfo.CATEGORY_GAME
                )
            }
            .sortedWith(compareByDescending<GameApp> { it.isGame }.thenBy { it.label.lowercase() })
    }
}
