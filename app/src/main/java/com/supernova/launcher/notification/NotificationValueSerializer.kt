package com.supernova.launcher.notification

import android.app.Notification
import android.app.Person as PlatformPerson
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Bundle
import android.os.Parcelable
import android.util.SparseArray
import androidx.core.app.Person as CompatPerson
import androidx.core.graphics.drawable.IconCompat
import org.json.JSONArray
import org.json.JSONObject

/** Converts notification extras and action metadata into JSON-safe values. */
internal object NotificationValueSerializer {
    fun bundleRecord(bundle: Bundle?): JSONObject {
        val result = JSONObject()
        if (bundle == null) return result
        bundle.keySet().forEach { key ->
            val value = runCatching { bundle.get(key) }.getOrNull()
            runCatching { result.put(key, valueRecord(value)) }
        }
        return result
    }

    private fun valueRecord(value: Any?): Any? {
        if (value == null) return JSONObject.NULL
        primitiveRecord(value)?.let { return it }
        platformRecord(value)?.let { return it }
        arrayRecord(value)?.let { return it }
        return fallbackRecord(value)
    }

    private fun primitiveRecord(value: Any): Any? = when (value) {
        is String -> value
        is CharSequence -> value.toString()
        is Boolean, is Int, is Long, is Double, is Float -> value
        is Byte, is Short -> (value as Number).toInt()
        is Uri -> value.toString()
        else -> null
    }

    private fun platformRecord(value: Any): Any? = when (value) {
        is Bundle -> bundleRecord(value)
        is PlatformPerson -> platformPersonRecord(value) ?: JSONObject.NULL
        is Icon -> iconRecord(value) ?: JSONObject.NULL
        is Bitmap -> bitmapRecord(value)
        else -> null
    }

    private fun arrayRecord(value: Any): Any? = when (value) {
        is IntArray -> JSONArray().also { array -> value.forEach { array.put(it) } }
        is LongArray -> JSONArray().also { array -> value.forEach { array.put(it) } }
        is BooleanArray -> JSONArray().also { array -> value.forEach { array.put(it) } }
        is ByteArray -> JSONArray().also { array -> value.forEach { array.put(it.toInt()) } }
        is ShortArray -> JSONArray().also { array -> value.forEach { array.put(it.toInt()) } }
        is FloatArray -> JSONArray().also { array -> value.forEach { array.put(it.toDouble()) } }
        is DoubleArray -> JSONArray().also { array -> value.forEach { array.put(it) } }
        is CharArray -> JSONArray().also { array -> value.forEach { array.put(it.toString()) } }
        is Array<*> -> JSONArray().also { array -> value.forEach { array.put(valueRecord(it)) } }
        is Iterable<*> -> JSONArray().also { array -> value.forEach { array.put(valueRecord(it)) } }
        is SparseArray<*> -> sparseArrayRecord(value)
        else -> null
    }

    private fun sparseArrayRecord(value: SparseArray<*>): JSONObject =
        JSONObject().also { result ->
            for (index in 0 until value.size()) {
                result.put(value.keyAt(index).toString(), valueRecord(value.valueAt(index)))
            }
        }

    private fun bitmapRecord(bitmap: Bitmap): JSONObject =
        JSONObject()
            .put("type", "Bitmap")
            .put("width", bitmap.width)
            .put("height", bitmap.height)

    private fun fallbackRecord(value: Any): JSONObject = when (value) {
        is Parcelable -> JSONObject().put("parcelableType", value.javaClass.name)
        else -> JSONObject()
            .put("valueType", value.javaClass.name)
            .put("value", value.toString())
    }

    fun compatPersonRecord(person: CompatPerson?): JSONObject? {
        if (person == null) return null
        return JSONObject()
            .put("name", person.name?.toString())
            .put("uri", person.uri)
            .put("key", person.key)
            .put("isBot", person.isBot)
            .put("isImportant", person.isImportant)
            .put("icon", compatIconRecord(person.icon))
    }

    private fun platformPersonRecord(person: PlatformPerson?): JSONObject? {
        if (person == null) return null
        return JSONObject()
            .put("name", person.name?.toString())
            .put("uri", person.uri)
            .put("key", person.key)
            .put("isBot", person.isBot)
            .put("isImportant", person.isImportant)
            .put("icon", iconRecord(person.icon))
    }

    private fun compatIconRecord(icon: IconCompat?): JSONObject? {
        if (icon == null) return null
        return JSONObject()
            .put("type", icon.type)
            .put("resourceId", icon.resId)
            .put("resourcePackage", icon.resPackage)
            .put("uri", icon.uri?.toString())
    }

    fun actionsRecord(actions: Array<Notification.Action>?): JSONArray =
        JSONArray().also { array ->
            actions.orEmpty().forEach { action ->
                array.put(actionRecord(action))
            }
        }

    private fun actionRecord(action: Notification.Action): JSONObject =
        JSONObject()
            .put("title", action.title?.toString())
            .put("semanticAction", action.semanticAction)
            .put("isContextual", action.isContextual)
            .put("allowGeneratedReplies", action.allowGeneratedReplies)
            .put("showsUserInterface", action.showsUserInterface)
            .put("remoteInputs", JSONArray().also { inputs ->
                action.remoteInputs.orEmpty().forEach { input ->
                    inputs.put(JSONObject()
                        .put("resultKey", input.resultKey)
                        .put("label", input.label?.toString())
                        .put("choices", input.choices?.let { choices ->
                            JSONArray().also { values ->
                                choices.forEach { values.put(it?.toString()) }
                            }
                        })
                        .put("allowFreeFormInput", input.allowFreeFormInput)
                        .put("allowedDataTypes", JSONArray().also { types ->
                            input.allowedDataTypes.orEmpty().forEach { types.put(it) }
                        }))
                }
            })

    fun iconRecord(icon: Icon?): JSONObject? {
        if (icon == null) return null
        return JSONObject()
            .put("type", icon.type)
            .put("resourceId", runCatching { icon.resId }.getOrNull())
            .put("resourcePackage", runCatching { icon.resPackage }.getOrNull())
            .put("uri", runCatching { icon.uri?.toString() }.getOrNull())
    }
}
