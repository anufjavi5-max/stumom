package com.example.system

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings

data class UsageDistractionSummary(
    val hasPermission: Boolean,
    val otherAppsOpenedCount: Int,
    val recentPackageNames: List<String>
)

object UsageStatsHelper {
    fun hasUsageAccessPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun openUsageAccessSettings(context: Context) {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun queryRecentDistractions(
        context: Context,
        windowMinutes: Long = 120L
    ): UsageDistractionSummary {
        if (!hasUsageAccessPermission(context)) {
            return UsageDistractionSummary(
                hasPermission = false,
                otherAppsOpenedCount = 0,
                recentPackageNames = emptyList()
            )
        }
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return UsageDistractionSummary(true, 0, emptyList())

        val endTime = System.currentTimeMillis()
        val startTime = endTime - (windowMinutes * 60_000L)
        val events = manager.queryEvents(startTime, endTime)
        val event = UsageEvents.Event()
        val packages = linkedSetOf<String>()
        var switchCount = 0

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                val pkg = event.packageName
                if (!pkg.isNullOrBlank() && pkg != context.packageName && !pkg.contains("launcher")) {
                    switchCount++
                    packages.add(pkg.substringAfterLast('.'))
                }
            }
        }

        return UsageDistractionSummary(
            hasPermission = true,
            otherAppsOpenedCount = switchCount,
            recentPackageNames = packages.take(5)
        )
    }
}
