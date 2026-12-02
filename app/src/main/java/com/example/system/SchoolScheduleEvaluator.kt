package com.example.system

import java.util.Calendar
import java.util.Locale

data class ScheduleEvaluation(
    val isSchoolDayToday: Boolean,
    val isInsideSchoolHours: Boolean,
    val shouldAutoLockNow: Boolean,
    val minutesUntilEnd: Int,
    val formattedWindow: String
)

object SchoolScheduleEvaluator {
    private val dayLabels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    fun evaluate(
        schoolStartMinutes: Int,
        schoolEndMinutes: Int,
        schoolDaysMask: Int,
        autoLockDuringSchool: Boolean,
        parentalControlEnabled: Boolean,
        calendar: Calendar = Calendar.getInstance()
    ): ScheduleEvaluation {
        val dayBitIndex = when (calendar.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 0
            Calendar.TUESDAY -> 1
            Calendar.WEDNESDAY -> 2
            Calendar.THURSDAY -> 3
            Calendar.FRIDAY -> 4
            Calendar.SATURDAY -> 5
            Calendar.SUNDAY -> 6
            else -> 0
        }
        val isSchoolDay = (schoolDaysMask and (1 shl dayBitIndex)) != 0
        val nowMinutes = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)

        val insideWindow = if (schoolStartMinutes <= schoolEndMinutes) {
            nowMinutes in schoolStartMinutes until schoolEndMinutes
        } else {
            // Overnight window safeguard
            nowMinutes >= schoolStartMinutes || nowMinutes < schoolEndMinutes
        }

        val isInside = isSchoolDay && insideWindow
        val remaining = if (isInside) {
            if (schoolEndMinutes >= nowMinutes) schoolEndMinutes - nowMinutes
            else (1440 - nowMinutes) + schoolEndMinutes
        } else {
            0
        }

        val shouldLock = parentalControlEnabled && autoLockDuringSchool && isInside

        return ScheduleEvaluation(
            isSchoolDayToday = isSchoolDay,
            isInsideSchoolHours = isInside,
            shouldAutoLockNow = shouldLock,
            minutesUntilEnd = remaining,
            formattedWindow = "${formatMinutes(schoolStartMinutes)} – ${formatMinutes(schoolEndMinutes)}"
        )
    }

    fun formatMinutes(totalMinutes: Int): String {
        val clamped = totalMinutes.coerceIn(0, 1439)
        val hour24 = clamped / 60
        val minute = clamped % 60
        val amPm = if (hour24 < 12) "AM" else "PM"
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format(Locale.US, "%d:%02d %s", hour12, minute, amPm)
    }

    fun formatDaysMask(mask: Int): String {
        val selected = dayLabels.indices.filter { (mask and (1 shl it)) != 0 }.map { dayLabels[it] }
        return if (selected.isEmpty()) "No active days" else selected.joinToString(", ")
    }
}
