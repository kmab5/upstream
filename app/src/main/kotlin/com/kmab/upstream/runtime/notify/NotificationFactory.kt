package com.kmab.upstream.runtime.notify

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.kmab.upstream.MainActivity
import com.kmab.upstream.R
import com.kmab.upstream.engine.kinds.MeasurableConfig
import com.kmab.upstream.engine.kinds.YesNoConfig
import com.kmab.upstream.engine.model.NotificationActionData
import com.kmab.upstream.engine.model.Occurrence
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.engine.registry.ParseResult
import com.kmab.upstream.engine.registry.Registry
import com.kmab.upstream.engine.registry.ResponseHandler
import com.kmab.upstream.runtime.receivers.AnswerReceiver
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class NotificationFactory(
    private val context: Context,
    private val registry: Registry,
    private val use24Hour: Boolean = true,
) {
    private val fmt24 = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
    private val fmt12 = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    fun build(
        occurrence: Occurrence,
        reminder: Reminder,
        action: NotificationActionData,
        alertAgain: Boolean,
        todayMeasurableTotal: Double,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Notification {
        val channelId = Channels.channelFor(action, reminder)
        val groupKey = NotificationIds.groupKeyForReminder(reminder.id)
        val publicVersion = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_upstream)
            .setContentTitle("Reminder")
            .setContentText("Tap to open upstream")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_upstream)
            .setContentTitle(reminder.title)
            .setContentIntent(openAppIntent(occurrence.id))
            .setGroup(groupKey)
            .setOnlyAlertOnce(!alertAgain)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setCategory(
                if (action.style == "alarm") NotificationCompat.CATEGORY_ALARM
                else NotificationCompat.CATEGORY_REMINDER,
            )

        val resp = reminder.response
        when {
            occurrence.status == OccurrenceStatus.ACTIVE && occurrence.endsAt != null -> {
                val mins = Duration.between(now, occurrence.endsAt).toMinutes().coerceAtLeast(1L)
                val endsAtText = formatClock(occurrence.endsAt!!, zone)
                builder
                    .setContentText("$mins min · ends $endsAtText")
                    .setOngoing(true)
                    .setAutoCancel(false)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true)
                    .setWhen(occurrence.endsAt!!.toEpochMilli())
                    .addAction(
                        0,
                        "End early",
                        actionIntent(AnswerReceiver.ACTION_END_EARLY, occurrence.id, 10),
                    )
            }
            resp?.kind == "core.measurable" -> {
                @Suppress("UNCHECKED_CAST")
                val mh = registry.get(resp.kind) as? ResponseHandler<MeasurableConfig>
                val cfg = mh?.let { (it.parse(resp.config, resp.configVersion) as? ParseResult.Ok)?.value }
                    ?: MeasurableConfig()
                val totalStr = formatNum(todayMeasurableTotal)
                val targetVal = cfg.target?.value
                val unit = cfg.unit.trim()
                val contentText = if (targetVal != null && targetVal > 0.0) {
                    "$totalStr of ${formatNum(targetVal)} $unit today".trim()
                } else {
                    "$totalStr $unit today".trim()
                }
                builder
                    .setContentText(contentText)
                    .setAutoCancel(false)
                if (targetVal != null && targetVal > 0.0) {
                    val pct = ((todayMeasurableTotal / targetVal) * 100.0).toInt().coerceIn(0, 100)
                    builder.setProgress(100, pct, false)
                }
                val quick = if (cfg.quickAnswers.isNotEmpty()) cfg.quickAnswers else listOf(cfg.step)
                quick.take(2).forEachIndexed { idx, amt ->
                    val label = "+${formatNum(amt)}"
                    val pi = measureIntent(occurrence.id, amt, idx + 1)
                    builder.addAction(0, label, pi)
                }
                val remoteInputLabel = if (unit.isNotEmpty()) "Amount ($unit)" else "Amount"
                val remoteInput = RemoteInput.Builder(AnswerReceiver.KEY_INLINE_AMOUNT)
                    .setLabel(remoteInputLabel)
                    .build()
                val inlinePi = actionIntent(
                    action = AnswerReceiver.ACTION_MEASURE_INLINE,
                    occurrenceId = occurrence.id,
                    salt = 9,
                    mutable = true,
                )
                builder.addAction(
                    NotificationCompat.Action.Builder(0, "Other…", inlinePi)
                        .addRemoteInput(remoteInput)
                        .build()
                )
            }
            resp != null -> {
                @Suppress("UNCHECKED_CAST")
                val yh = registry.get("core.yesNo") as? ResponseHandler<YesNoConfig>
                val cfg = if (resp.kind == "core.yesNo" && yh != null) {
                    (yh.parse(resp.config, resp.configVersion) as? ParseResult.Ok)?.value ?: YesNoConfig()
                } else YesNoConfig()
                val body = when {
                    alertAgain && action.body.isNotBlank() -> action.body
                    !reminder.notes.isNullOrBlank() -> reminder.notes!!
                    else -> action.body
                }
                builder
                    .setContentText(body)
                    .setAutoCancel(false)
                    .addAction(0, cfg.yesLabel, actionIntent(AnswerReceiver.ACTION_YES, occurrence.id, 1))
                    .addAction(0, cfg.noLabel, actionIntent(AnswerReceiver.ACTION_SKIP, occurrence.id, 2))
            }
            else -> {
                builder
                    .setContentText(action.body)
                    .setAutoCancel(true)
            }
        }

        return builder.build()
    }

    fun buildGroupSummary(reminder: Reminder, pendingCount: Int): Notification {
        val groupKey = NotificationIds.groupKeyForReminder(reminder.id)
        return NotificationCompat.Builder(context, Channels.REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_upstream)
            .setContentTitle("${reminder.title} · $pendingCount waiting")
            .setContentText("Tap to review in upstream")
            .setGroup(groupKey)
            .setGroupSummary(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent(reminder.id))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
    }

    fun buildConfirmation(title: String, confirmationText: String): Notification {
        return NotificationCompat.Builder(context, Channels.REMINDERS_QUIET)
            .setSmallIcon(R.drawable.ic_stat_upstream)
            .setContentTitle(title)
            .setContentText(confirmationText)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setTimeoutAfter(4_000L)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
    }

    private fun openAppIntent(tag: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AnswerReceiver.EXTRA_OCCURRENCE_ID, tag)
        }
        return PendingIntent.getActivity(
            context,
            NotificationIds.forOccurrence(tag),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun actionIntent(
        action: String,
        occurrenceId: String,
        salt: Int,
        mutable: Boolean = false,
    ): PendingIntent {
        val intent = Intent(context, AnswerReceiver::class.java).apply {
            this.action = action
            putExtra(AnswerReceiver.EXTRA_OCCURRENCE_ID, occurrenceId)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE)
        return PendingIntent.getBroadcast(
            context,
            NotificationIds.forOccurrence(occurrenceId) * 31 + salt,
            intent,
            flags,
        )
    }

    private fun measureIntent(occurrenceId: String, amount: Double, salt: Int): PendingIntent {
        val intent = Intent(context, AnswerReceiver::class.java).apply {
            this.action = AnswerReceiver.ACTION_MEASURE
            putExtra(AnswerReceiver.EXTRA_OCCURRENCE_ID, occurrenceId)
            putExtra(AnswerReceiver.EXTRA_AMOUNT, amount)
        }
        return PendingIntent.getBroadcast(
            context,
            NotificationIds.forOccurrence(occurrenceId) * 31 + salt,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun formatClock(instant: Instant, zone: ZoneId): String {
        val z = instant.atZone(zone)
        return (if (use24Hour) fmt24 else fmt12).format(z)
    }

    private fun formatNum(v: Double): String =
        if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
}
