package com.supernova.launcher

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Posts controlled, invented notifications from the instrumentation APK.
 *
 * The test context is intentional: notifications belong to the test APK,
 * not Supernova, so Supernova's NotificationListenerService observes them
 * as notifications from a separate package.
 *
 * The channels are deliberately non-interruptive. Notifications are left
 * active briefly so the listener can record both post and removal events,
 * then this test package's notifications are cancelled.
 */
@RunWith(AndroidJUnit4::class)
class SyntheticNotificationTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.context
    private val manager: NotificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @Test
    fun postsCategoryAndChannelMatrix() {
        grantPostNotificationsPermission()
        assertTrue("synthetic test package cannot post notifications", manager.areNotificationsEnabled())

        manager.createNotificationChannelGroup(
            NotificationChannelGroup(GROUP_ID, "Synthetic notification study")
        )
        manager.createNotificationChannels(
            listOf(
                channel(
                    id = SHARED_LOW_CHANNEL,
                    name = "Synthetic shared low",
                    importance = NotificationManager.IMPORTANCE_LOW,
                    showBadge = true,
                    lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                ),
                channel(
                    id = MESSAGE_MIN_CHANNEL,
                    name = "Synthetic message minimum",
                    importance = NotificationManager.IMPORTANCE_MIN,
                    showBadge = true,
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                ),
                channel(
                    id = BADGES_OFF_CHANNEL,
                    name = "Synthetic badges off",
                    importance = NotificationManager.IMPORTANCE_LOW,
                    showBadge = false,
                    lockscreenVisibility = Notification.VISIBILITY_SECRET
                )
            )
        )

        val fixtures = listOf(
            Notification.CATEGORY_MESSAGE to SHARED_LOW_CHANNEL,
            Notification.CATEGORY_EMAIL to SHARED_LOW_CHANNEL,
            Notification.CATEGORY_CALL to SHARED_LOW_CHANNEL,
            Notification.CATEGORY_MISSED_CALL to SHARED_LOW_CHANNEL,
            Notification.CATEGORY_ALARM to SHARED_LOW_CHANNEL,
            Notification.CATEGORY_EVENT to SHARED_LOW_CHANNEL,
            Notification.CATEGORY_REMINDER to SHARED_LOW_CHANNEL,
            Notification.CATEGORY_PROGRESS to SHARED_LOW_CHANNEL,
            Notification.CATEGORY_SERVICE to SHARED_LOW_CHANNEL,
            Notification.CATEGORY_SOCIAL to SHARED_LOW_CHANNEL,
            Notification.CATEGORY_STATUS to SHARED_LOW_CHANNEL,
            Notification.CATEGORY_NAVIGATION to SHARED_LOW_CHANNEL,
            Notification.CATEGORY_TRANSPORT to SHARED_LOW_CHANNEL,
            Notification.CATEGORY_ERROR to SHARED_LOW_CHANNEL,
            Notification.CATEGORY_PROMO to SHARED_LOW_CHANNEL,
            Notification.CATEGORY_RECOMMENDATION to SHARED_LOW_CHANNEL,
            Notification.CATEGORY_SYSTEM to SHARED_LOW_CHANNEL,
            // Same semantic category, different channel.
            Notification.CATEGORY_MESSAGE to MESSAGE_MIN_CHANNEL,
            // Same semantic category, badge-disabled and secret channel.
            Notification.CATEGORY_EMAIL to BADGES_OFF_CHANNEL
        )

        try {
            fixtures.forEachIndexed { index, (category, channelId) ->
                manager.notify(
                    FIRST_NOTIFICATION_ID + index,
                    Notification.Builder(context, channelId)
                        .setSmallIcon(android.R.drawable.ic_dialog_info)
                        .setContentTitle("Synthetic category: $category")
                        .setContentText("Controlled test fixture; no personal content")
                        .setCategory(category)
                        .setAutoCancel(false)
                        .build()
                )
            }

            val activeIds = manager.activeNotifications.map { it.id }.toSet()
            assertEquals(fixtures.size, activeIds.size)
            assertTrue((FIRST_NOTIFICATION_ID until FIRST_NOTIFICATION_ID + fixtures.size).all(activeIds::contains))

            // Give the listener time to receive and persist posted callbacks.
            Thread.sleep(2_000)
        } finally {
            manager.cancelAll()
            // Allow removal callbacks and the recorder's worker to finish.
            Thread.sleep(750)
        }
    }

    private fun channel(
        id: String,
        name: String,
        importance: Int,
        showBadge: Boolean,
        lockscreenVisibility: Int
    ): NotificationChannel =
        NotificationChannel(id, name, importance).apply {
            group = GROUP_ID
            description = "Synthetic test channel; safe to delete after study"
            setShowBadge(showBadge)
            setLockscreenVisibility(lockscreenVisibility)
            // Keep the test quiet regardless of device defaults.
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
        }

    private fun grantPostNotificationsPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(
                context.packageName,
                Manifest.permission.POST_NOTIFICATIONS
            )
        }
    }

    private companion object {
        const val GROUP_ID = "synthetic-notification-study"
        const val SHARED_LOW_CHANNEL = "synthetic-study-shared-low"
        const val MESSAGE_MIN_CHANNEL = "synthetic-study-message-min"
        const val BADGES_OFF_CHANNEL = "synthetic-study-badges-off"
        const val FIRST_NOTIFICATION_ID = 7300
    }
}
