package com.kmab.upstream.runtime.notify

object NotificationIds {
    const val WAKE_ALARM_REQUEST_CODE = 1

    fun forOccurrence(occurrenceId: String): Int =
        1_000 + ((occurrenceId.hashCode() and 0x7FFFFFFF) % 1_000_000)

    fun groupSummaryForReminder(reminderId: String): Int =
        500 + ((reminderId.hashCode() and 0x7FFFFFFF) % 400)

    fun groupKeyForReminder(reminderId: String): String =
        "upstream.rem.$reminderId"
}
