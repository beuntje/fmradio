package com.beuntje.fmradio

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

data class AppInfo(val label: String, val packageName: String)

object AppScanner {
    private val keywords = listOf("radio", "fm", "tuner", "car", "bt", "media", "key")

    fun scan(context: Context): List<AppInfo> {
        val pm = context.packageManager
        val launchable = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName }
            .toSet()

        return pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .mapNotNull { ai ->
                val label = try {
                    pm.getApplicationLabel(ai).toString()
                } catch (e: Exception) {
                    ai.packageName
                }
                val text = (label + " " + ai.packageName).lowercase()
                if (ai.packageName in launchable || keywords.any { text.contains(it) }) {
                    AppInfo(label, ai.packageName)
                } else null
            }
            .sortedBy { it.label.lowercase() }
    }
}
