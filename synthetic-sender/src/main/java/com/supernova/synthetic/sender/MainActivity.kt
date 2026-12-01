package com.supernova.synthetic.sender

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * Standalone app used to generate invented notifications for Supernova's
 * cross-package notification-listener study.
 *
 * This app owns its notifications and channels under its own application UID.
 * All fixtures are synthetic and contain no personal data.
 */
class MainActivity : Activity() {

    private val notificationManager: NotificationManager
        get() = getSystemService(NotificationManager::class.java)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createChannels()
        showControls()
    }

    private fun showControls() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
        }

        content.addView(TextView(this).apply {
            text = "Synthetic notification study"
            textSize = 22f
            gravity = Gravity.CENTER
        })

        content.addView(TextView(this).apply {
            text = "Posts 19 invented notifications across three quiet channels. No personal content is used."
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 28)
        })

        content.addView(Button(this).apply {
            text = "Post 19 synthetic notifications"
            setOnClickListener { postOrRequestPermission() }
        })

        content.addView(Button(this).apply {
            text = "Clear synthetic notifications"
            setOnClickListener {
                notificationManager.cancelAll()
                Toast.makeText(this@MainActivity, "Synthetic notifications cleared", Toast.LENGTH_SHORT).show()
            }
        })

        setContentView(content)
    }

    private fun postOrRequestPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_POST_NOTIFICATIONS)
            return
        }
        postFixtures()
    }

    @Deprecated("Platform callback retained for compatibility with minSdk 28")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_POST_NOTIFICATIONS) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                postFixtures()
            } else {
                Toast.makeText(this, "Notification permission was not granted", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun createChannels() {
        notificationManager.createNotificationChannelGroup(
            NotificationChannelGroup(GROUP_ID, "Synthetic notification study")
        )
        notificationManager.createNotificationChannels(
            listOf(
                channel(
                    SHARED_LOW_CHANNEL,
                    "Synthetic shared low",
                    NotificationManager.IMPORTANCE_LOW,
                    showBadge = true,
                    visibility = Notification.VISIBILITY_PRIVATE
                ),
                channel(
                    MESSAGE_MIN_CHANNEL,
                    "Synthetic message minimum",
                    NotificationManager.IMPORTANCE_MIN,
                    showBadge = true,
                    visibility = Notification.VISIBILITY_PUBLIC
                ),
                channel(
                    BADGES_OFF_CHANNEL,
                    "Synthetic badges off",
                    NotificationManager.IMPORTANCE_LOW,
                    showBadge = false,
                    visibility = Notification.VISIBILITY_SECRET
                )
            )
        )
    }

    private fun channel(
        id: String,
        name: String,
        importance: Int,
        showBadge: Boolean,
        visibility: Int
    ) = NotificationChannel(id, name, importance).apply {
        group = GROUP_ID
        description = "Synthetic test channel; safe to delete after study"
        setShowBadge(showBadge)
        lockscreenVisibility = visibility
        setSound(null, null)
        enableVibration(false)
        enableLights(false)
    }

    private fun postFixtures() {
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
            Notification.CATEGORY_MESSAGE to MESSAGE_MIN_CHANNEL,
            Notification.CATEGORY_EMAIL to BADGES_OFF_CHANNEL
        )

        fixtures.forEachIndexed { index, (category, channelId) ->
            notificationManager.notify(
                FIRST_NOTIFICATION_ID + index,
                Notification.Builder(this, channelId)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle("Synthetic category: $category")
                    .setContentText("Controlled test fixture; no personal content")
                    .setCategory(category)
                    .setAutoCancel(false)
                    .build()
            )
        }
        Toast.makeText(this, "Posted ${fixtures.size} synthetic notifications", Toast.LENGTH_SHORT).show()
    }

    private companion object {
        const val REQUEST_POST_NOTIFICATIONS = 7300
        const val GROUP_ID = "synthetic-notification-study"
        const val SHARED_LOW_CHANNEL = "synthetic-study-shared-low"
        const val MESSAGE_MIN_CHANNEL = "synthetic-study-message-min"
        const val BADGES_OFF_CHANNEL = "synthetic-study-badges-off"
        const val FIRST_NOTIFICATION_ID = 7300
    }
}
