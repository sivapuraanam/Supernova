package com.supernova.launcher.notification

import android.app.Notification
import android.app.Person as PlatformPerson
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.SparseArray
import androidx.core.app.NotificationCompat
import androidx.core.app.Person as CompatPerson
import androidx.core.graphics.drawable.IconCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets

/**
 * Append-only, app-private notification observation log.
 *
 * All extraction and disk I/O run on one worker thread. Notification content
 * is intentionally never written to Logcat or transmitted off-device.
 */
internal object NotificationObservationRecorder {
    private const val DIRECTORY = "notification-study"
    private const val FILE_NAME = "notifications.jsonl"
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
                val directory = File(appContext.filesDir, DIRECTORY)
                if (!directory.exists() && !directory.mkdirs()) {
                    error("Unable to create notification study directory")
                }
                FileOutputStream(File(directory, FILE_NAME), true).use { stream ->
                    OutputStreamWriter(stream, StandardCharsets.UTF_8).use { writer ->
                        writer.append(record.toString())
                        writer.append('\n')
                    }
                }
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
            .put("schemaVersion", 1)
            .put("event", event)
            .put("capturedAt", System.currentTimeMillis())
            .put("packageName", sbn.packageName)
            .put("operationPackage", if (android.os.Build.VERSION.SDK_INT >= ANDROID_Q) sbn.opPkg else null)
            .put("key", sbn.key)
            .put("id", sbn.id)
            .put("tag", sbn.tag)
            .put("userId", sbn.user.identifier)
            .put("postTime", sbn.postTime)
            .put("groupKey", sbn.groupKey)
            .put("isGroup", sbn.isGroup)
            .put("isAppGroup", if (android.os.Build.VERSION.SDK_INT >= ANDROID_R) sbn.isAppGroup else false)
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
            .put("lockscreenVisibilityOverride", if (android.os.Build.VERSION.SDK_INT >= ANDROID_S) ranking.lockscreenVisibilityOverride else JSONObject.NULL)
            .put("suppressedVisualEffects", ranking.suppressedVisualEffects)
            .put("overrideGroupKey", ranking.overrideGroupKey)
            .put("channelId", ranking.channel?.id)
            .put("importanceExplanation", ranking.importanceExplanation?.toString())
            .put("isSuspended", ranking.isSuspended)
            .put("isConversation", if (android.os.Build.VERSION.SDK_INT >= ANDROID_S) ranking.isConversation else false)
            .put("canBubble", if (android.os.Build.VERSION.SDK_INT >= ANDROID_Q) ranking.canBubble() else false)
            .put("lastAudiblyAlertedMillis", if (android.os.Build.VERSION.SDK_INT >= ANDROID_Q) ranking.lastAudiblyAlertedMillis else JSONObject.NULL)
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
            .put("shortcutId", if (android.os.Build.VERSION.SDK_INT >= ANDROID_Q) notification.shortcutId else null)
            .put("bubbleMetadataPresent", if (android.os.Build.VERSION.SDK_INT >= ANDROID_Q) notification.bubbleMetadata != null else false)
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
            .put("user", NotificationValueSerializer.compatPersonRecord(style.user))
            .put("messages", messagesRecord(style.messages))
            .put("historicMessages", messagesRecord(style.historicMessages))
    }.getOrNull()

    private fun messagesRecord(messages: List<NotificationCompat.MessagingStyle.Message>): JSONArray =
        JSONArray().also { array ->
            messages.forEach { message ->
                array.put(JSONObject()
                    .put("text", message.text?.toString())
                    .put("timestamp", message.timestamp)
                    .put("person", NotificationValueSerializer.compatPersonRecord(message.person))
                    .put("dataMimeType", message.dataMimeType)
                    .put("dataUri", message.dataUri?.toString())
                    .put("extras", bundleRecord(message.extras)))
            }
        }

    private fun compatPersonRecord(person: CompatPerson?): JSONObject? {
        if (person == null) return null
        return JSONObject()
            .put("name", person.name?.toString())
            .put("uri", person.uri)
            .put("key", person.key)
            .put("isBot", person.isBot)
            .put("isImportant", person.isImportant)
            .put("icon", compatIconRecord(person.icon))
    }

    private fun actionsRecord(actions: Array<Notification.Action>?): JSONArray =
        NotificationValueSerializer.actionsRecord(actions)

    private fun bundleRecord(bundle: Bundle?): JSONObject =
        NotificationValueSerializer.bundleRecord(bundle)

}
