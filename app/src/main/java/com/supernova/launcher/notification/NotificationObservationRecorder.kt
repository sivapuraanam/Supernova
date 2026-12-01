package com.supernova.launcher.notification

import android.app.Notification
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets

/**
 * Append-only notification observation log for development study.
 *
 * On Android 10+, records are written to the shared Downloads/Supernova
 * directory through MediaStore. On Android 9, the app-specific external
 * Documents directory is used because shared Downloads requires a legacy
 * storage permission. All extraction and disk I/O run on one worker thread.
 * Notification content is intentionally never written to Logcat or
 * transmitted off-device.
 */
internal object NotificationObservationRecorder {
    private const val FILE_NAME = "notifications.jsonl"
    private const val RELATIVE_DIRECTORY = "${Environment.DIRECTORY_DOWNLOADS}/Supernova/"
    private const val MIME_TYPE = "application/x-ndjson"
    private const val SCHEMA_VERSION = 1
    private const val ANDROID_Q = 29
    private const val ANDROID_R = 30
    private const val ANDROID_S = 31

    private val worker by lazy {
        android.os.HandlerThread("notification-observation").apply { start() }
    }
    private val handler by lazy { android.os.Handler(worker.looper) }

    fun record(
        context: Context,
        sbn: StatusBarNotification,
        event: String,
        removalReason: Int? = null,
        rankingMap: NotificationListenerService.RankingMap? = null
    ) {
        val appContext = context.applicationContext
        handler.post {
            runCatching {
                val record = notificationRecord(sbn, event, removalReason, rankingMap)
                appendRecord(appContext, record)
            }
        }
    }

    private fun appendRecord(context: Context, record: JSONObject) {
        if (Build.VERSION.SDK_INT >= ANDROID_Q) {
            appendToDownloads(context, record)
        } else {
            appendToExternalAppDirectory(context, record)
        }
    }

    private fun appendToDownloads(context: Context, record: JSONObject) {
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val projection = arrayOf(MediaStore.Downloads._ID)
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?"
        val selectionArgs = arrayOf(FILE_NAME, RELATIVE_DIRECTORY)

        val existingUri: Uri? = resolver.query(
            collection,
            projection,
            selection,
            selectionArgs,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                ContentUris.withAppendedId(collection, cursor.getLong(0))
            } else {
                null
            }
        }

        val fileUri = existingUri ?: resolver.insert(
            collection,
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, FILE_NAME)
                put(MediaStore.MediaColumns.MIME_TYPE, MIME_TYPE)
                put(MediaStore.MediaColumns.RELATIVE_PATH, RELATIVE_DIRECTORY)
            }
        ) ?: error("Unable to create notification study file in Downloads")

        resolver.openOutputStream(fileUri, "wa")?.bufferedWriter(StandardCharsets.UTF_8)?.use { writer ->
            writer.append(record.toString())
            writer.append('\\n')
        } ?: error("Unable to open notification study file in Downloads")
    }

    @Suppress("DEPRECATION")
    private fun appendToExternalAppDirectory(context: Context, record: JSONObject) {
        val directory = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: error("External storage unavailable"),
            "Supernova"
        )
        if (!directory.exists() && !directory.mkdirs()) {
            error("Unable to create notification study directory")
        }
        FileOutputStream(File(directory, FILE_NAME), true).use { stream ->
            OutputStreamWriter(stream, StandardCharsets.UTF_8).use { writer ->
                writer.append(record.toString())
                writer.append('\\n')
            }
        }
    }

    private fun notificationRecord(
        sbn: StatusBarNotification,
        event: String,
        removalReason: Int?,
        rankingMap: NotificationListenerService.RankingMap?
    ): JSONObject {
        val notification = sbn.notification
        val result = JSONObject()
            .put("schemaVersion", SCHEMA_VERSION)
            .put("event", event)
            .put("capturedAt", System.currentTimeMillis())
            .put("packageName", sbn.packageName)
            .put("operationPackage", if (Build.VERSION.SDK_INT >= ANDROID_Q) sbn.opPkg else null)
            .put("key", sbn.key)
            .put("id", sbn.id)
            .put("tag", sbn.tag)
            .put("userId", notificationUserId(sbn))
            .put("postTime", sbn.postTime)
            .put("groupKey", sbn.groupKey)
            .put("isGroup", sbn.isGroup)
            .put("isAppGroup", if (Build.VERSION.SDK_INT >= ANDROID_R) sbn.isAppGroup else false)
            .put("overrideGroupKey", sbn.overrideGroupKey)
            .put("isGroupSummary", (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0)
            .put("isClearable", sbn.isClearable)
            .put("isOngoing", sbn.isOngoing)
            .put("notification", notificationRecord(notification))

        if (removalReason != null) {
            result.put("removalReason", removalReason)
        }
        rankingRecord(sbn, rankingMap)?.let { result.put("ranking", it) }
        return result
    }

    /**
     * StatusBarNotification exposes the numeric user ID through this legacy
     * API. UserHandle intentionally does not expose its numeric identifier
     * through the public SDK.
     */
    @Suppress("DEPRECATION")
    private fun notificationUserId(sbn: StatusBarNotification): Int = sbn.userId

    private fun rankingRecord(
        sbn: StatusBarNotification,
        rankingMap: NotificationListenerService.RankingMap?
    ): JSONObject? {
        val ranking = NotificationListenerService.Ranking()
        if (rankingMap?.getRanking(sbn.key, ranking) != true) return null
        return JSONObject()
            .put("rank", ranking.rank)
            .put("importance", ranking.importance)
            .put("canShowBadge", ranking.canShowBadge())
            .put("isAmbient", ranking.isAmbient)
            .put("matchesInterruptionFilter", ranking.matchesInterruptionFilter())
            .put(
                "lockscreenVisibilityOverride",
                if (Build.VERSION.SDK_INT >= ANDROID_S) {
                    ranking.lockscreenVisibilityOverride
                } else {
                    JSONObject.NULL
                }
            )
            .put("suppressedVisualEffects", ranking.suppressedVisualEffects)
            .put("overrideGroupKey", ranking.overrideGroupKey)
            .put("channelId", ranking.channel?.id)
            .put("importanceExplanation", ranking.importanceExplanation?.toString())
            .put("isSuspended", ranking.isSuspended)
            .put("isConversation", if (Build.VERSION.SDK_INT >= ANDROID_S) ranking.isConversation else false)
            .put("canBubble", if (Build.VERSION.SDK_INT >= ANDROID_Q) ranking.canBubble() else false)
            .put(
                "lastAudiblyAlertedMillis",
                if (Build.VERSION.SDK_INT >= ANDROID_Q) ranking.lastAudiblyAlertedMillis else JSONObject.NULL
            )
    }

    private fun notificationRecord(notification: Notification): JSONObject {
        val result = JSONObject()
            .put("when", notification.`when`)
            .put("flags", notification.flags)
            .put("defaults", notification.defaults)
            .put("number", notification.number)
            .put("priority", notification.priority)
            .put("visibility", notification.visibility)
            .put("category", notification.category)
            .put("channelId", notification.channelId)
            .put("color", notification.color)
            .put("tickerText", notification.tickerText?.toString())
            .put("timeoutAfter", notification.timeoutAfter)
            .put("shortcutId", if (Build.VERSION.SDK_INT >= ANDROID_Q) notification.shortcutId else null)
            .put(
                "bubbleMetadataPresent",
                Build.VERSION.SDK_INT >= ANDROID_Q && notification.bubbleMetadata != null
            )
            .put("contentIntentPresent", notification.contentIntent != null)
            .put("deleteIntentPresent", notification.deleteIntent != null)
            .put("fullScreenIntentPresent", notification.fullScreenIntent != null)
            .put("smallIcon", NotificationValueSerializer.iconRecord(notification.smallIcon))
            .put("largeIcon", NotificationValueSerializer.iconRecord(notification.getLargeIcon()))
            .put("extras", bundleRecord(notification.extras))
            .put("actions", actionsRecord(notification.actions))
        notification.sound?.let { result.put("sound", it.toString()) }
        notification.vibrate?.let { pattern ->
            result.put("vibrate", JSONArray().also { array -> pattern.forEach { array.put(it) } })
        }
        notification.publicVersion?.let {
            result.put("publicVersion", JSONObject()
                .put("category", it.category)
                .put("extras", bundleRecord(it.extras)))
        }
        messagingStyleRecord(notification)?.let { result.put("messagingStyle", it) }
        return result
    }

    private fun messagingStyleRecord(notification: Notification): JSONObject? = runCatching {
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
            ?: return null
        JSONObject()
            .put("conversationTitle", style.conversationTitle?.toString())
            .put("isGroupConversation", style.isGroupConversation)
            .put("user", NotificationPersonSerializer.compatPersonRecord(style.user))
            .put("messages", messagesRecord(style.messages))
            .put("historicMessages", messagesRecord(style.historicMessages))
    }.getOrNull()

    private fun messagesRecord(messages: List<NotificationCompat.MessagingStyle.Message>): JSONArray =
        JSONArray().also { array ->
            messages.forEach { message ->
                array.put(JSONObject()
                    .put("text", message.text?.toString())
                    .put("timestamp", message.timestamp)
                    .put("person", NotificationPersonSerializer.compatPersonRecord(message.person))
                    .put("dataMimeType", message.dataMimeType)
                    .put("dataUri", message.dataUri?.toString())
                    .put("extras", bundleRecord(message.extras)))
            }
        }

    private fun actionsRecord(actions: Array<Notification.Action>?): JSONArray =
        NotificationValueSerializer.actionsRecord(actions)

    private fun bundleRecord(bundle: Bundle?): JSONObject =
        NotificationValueSerializer.bundleRecord(bundle)
}
