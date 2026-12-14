package com.kmab.upstream.runtime.notify

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import com.kmab.upstream.engine.model.NotificationActionData
import com.kmab.upstream.engine.model.Occurrence
import com.kmab.upstream.engine.model.OccurrenceStatus
import com.kmab.upstream.engine.model.Reminder
import com.kmab.upstream.engine.model.ReminderColor
import com.kmab.upstream.engine.model.ResponseSpec
import com.kmab.upstream.engine.model.SlotEntry
import com.kmab.upstream.engine.registry.coreRegistry
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.time.Instant
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class NotificationFactoryTest {
    private lateinit var context: Context
    private lateinit var factory: NotificationFactory
    private val t0 = Instant.parse("2026-12-09T10:00:00Z")

    @Before
    fun setup() {
        context = RuntimeEnvironment.getApplication()
        Channels.ensureCreated(context)
        factory = NotificationFactory(context, coreRegistry(), use24Hour = true)
    }

    @Test
    fun channels_creates_all_five_channels_with_expected_importances() {
        val mgr = context.getSystemService(NotificationManager::class.java)
        val channels = mgr.notificationChannels.associateBy { it.id }
        assertEquals(
            setOf(Channels.REMINDERS, Channels.REMINDERS_QUIET, Channels.ALARMS, Channels.SOURCES, Channels.SYSTEM),
            channels.keys,
        )
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channels.getValue(Channels.REMINDERS).importance)
        assertEquals(NotificationManager.IMPORTANCE_LOW, channels.getValue(Channels.REMINDERS_QUIET).importance)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channels.getValue(Channels.ALARMS).importance)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, channels.getValue(Channels.SOURCES).importance)
        assertEquals(NotificationManager.IMPORTANCE_LOW, channels.getValue(Channels.SYSTEM).importance)
    }

    @Test
    fun builds_yes_no_notification_with_private_lockscreen_redaction() {
        val rem = Reminder(
            id = "r-meds",
            title = "Morning meds",
            notes = "After breakfast",
            icon = "pill",
            color = ReminderColor.ROSE,
            triggers = listOf(SlotEntry("core.calendar")),
            response = ResponseSpec(
                "core.yesNo",
                buildJsonObject { put("yesLabel", "Taken"); put("noLabel", "Skip") },
            ),
        )
        val occ = Occurrence("o1", rem.id, rem.title, "k0", 0, t0, t0, status = OccurrenceStatus.PENDING)
        val notif = factory.build(
            occ,
            rem,
            NotificationActionData(title = rem.title, body = "After breakfast"),
            alertAgain = true,
            todayMeasurableTotal = 0.0,
            now = t0,
            zone = ZoneOffset.UTC,
        )
        assertEquals(NotificationCompat.VISIBILITY_PRIVATE, notif.visibility)
        assertNotNull(notif.publicVersion)
        assertEquals("Taken", notif.actions[0].title.toString())
        assertEquals("Skip", notif.actions[1].title.toString())
    }

    @Test
    fun builds_measurable_notification_with_quick_answers_and_remote_input() {
        val rem = Reminder(
            id = "r-water",
            title = "Drink water",
            triggers = listOf(SlotEntry("core.interval")),
            response = ResponseSpec(
                "core.measurable",
                buildJsonObject {
                    put("unit", "glasses")
                    put("step", 1)
                    put("quickAnswers", buildJsonArray { add(JsonPrimitive(1)); add(JsonPrimitive(2)) })
                    put("target", buildJsonObject { put("value", 8); put("per", "day") })
                },
            ),
        )
        val occ = Occurrence("o2", rem.id, rem.title, "k0", 0, t0, t0, status = OccurrenceStatus.PENDING)
        val notif = factory.build(
            occ,
            rem,
            NotificationActionData(title = rem.title, body = "Time for water"),
            alertAgain = true,
            todayMeasurableTotal = 2.0,
            now = t0,
            zone = ZoneOffset.UTC,
        )
        assertEquals("2 of 8 glasses today", notif.extras.getString(Notification.EXTRA_TEXT))
        assertEquals(25, notif.extras.getInt(Notification.EXTRA_PROGRESS))
        assertEquals(3, notif.actions.size)
        assertEquals("+1", notif.actions[0].title.toString())
        assertEquals("+2", notif.actions[1].title.toString())
        assertEquals("Other…", notif.actions[2].title.toString())
        val ri: Array<RemoteInput>? = NotificationCompat.getAction(notif, 2)?.remoteInputs
        assertEquals(1, ri?.size)
    }

    @Test
    fun builds_active_duration_ongoing_notification_with_end_early() {
        val rem = Reminder(
            id = "r-workout",
            title = "Workout",
            triggers = listOf(SlotEntry("core.calendar")),
            response = ResponseSpec("core.yesNo"),
        )
        val occ = Occurrence(
            id = "o3",
            reminderId = rem.id,
            reminderTitle = rem.title,
            triggerKey = "k0",
            scheduledFor = t0,
            firedAt = t0,
            endsAt = t0.plusSeconds(45 * 60),
            status = OccurrenceStatus.ACTIVE,
        )
        val notif = factory.build(
            occ,
            rem,
            NotificationActionData(title = rem.title, body = "Started"),
            alertAgain = true,
            todayMeasurableTotal = 0.0,
            now = t0,
            zone = ZoneOffset.UTC,
        )
        assertTrue((notif.flags and Notification.FLAG_ONGOING_EVENT) != 0)
        assertTrue(notif.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertEquals(1, notif.actions.size)
        assertEquals("End early", notif.actions[0].title.toString())
    }

    @Test
    fun builds_source_info_channel_and_group_summary() {
        val rem = Reminder(
            id = "r-ai",
            title = "Claude limit reset",
            triggers = listOf(SlotEntry("core.signalTime")),
            response = null,
        )
        val occ = Occurrence("o4", rem.id, rem.title, "k0", 0, t0, t0, status = OccurrenceStatus.INFO)
        val action = NotificationActionData(title = rem.title, body = "100% available")
        assertEquals(Channels.SOURCES, Channels.channelFor(action, rem))
        val notif = factory.build(occ, rem, action, alertAgain = true, todayMeasurableTotal = 0.0, zone = ZoneOffset.UTC)
        assertEquals(Channels.SOURCES, notif.channelId)

        val summary = factory.buildGroupSummary(rem, 2)
        assertTrue((summary.flags and Notification.FLAG_GROUP_SUMMARY) != 0)
        assertEquals("Claude limit reset · 2 waiting", summary.extras.getString(Notification.EXTRA_TITLE))
    }
}
