package com.supernova.launcher.notification

import android.app.Person as PlatformPerson
import androidx.core.app.Person as CompatPerson
import androidx.core.graphics.drawable.IconCompat
import org.json.JSONObject

/** Serializes person metadata exposed by notification messaging styles. */
internal object NotificationPersonSerializer {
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


    private fun compatIconRecord(icon: IconCompat?): JSONObject? {
        if (icon == null) return null
        return JSONObject()
            .put("type", icon.type)
            .put("resourceId", icon.resId)
            .put("resourcePackage", icon.resPackage)
            .put("uri", icon.uri?.toString())
    }
}
