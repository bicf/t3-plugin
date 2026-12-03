package com.bicf.t3plugin.toolWindow

import com.bicf.t3plugin.server.T3Home
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.io.IOException
import java.nio.file.Files

/**
 * Gives the T3 pages in the IDE the sidebar settings of the T3 desktop app ([SIDEBAR_KEYS], verified with T3 0.1.9).
 *
 * T3 keeps its client settings in 2 places: the desktop app in [T3Home.clientSettingsFile], a browser in
 * `localStorage` ([SETTINGS_KEY]). The IDE browser starts with the T3 defaults. Example: with the default "Working
 * section" on, T3 orders the active threads by time, and a drag of a thread in the "Active" section changes nothing.
 *
 * Rules:
 * - Only with the local server, and only the [SIDEBAR_KEYS] that the desktop file has with the expected JSON type.
 * - The last change wins, for each key: the script writes the desktop value of a key into the page settings only when
 *   it differs from the value that the script wrote last ([MARKER_KEY]). A change in the T3 settings of the IDE stays
 *   until the desktop value of that key changes.
 * - The script changes only the keys with a new desktop value. Page settings that are missing or not a JSON object
 *   become an object with only these keys; T3 uses its defaults for the other keys.
 * - Plugin 0.3.6 wrote only the "Working section" value, with the marker [LEGACY_MARKER_KEY]: the script reads it when
 *   [MARKER_KEY] is missing, and removes it when it writes [MARKER_KEY].
 * - The script runs when the page starts to load, before T3 reads its settings. A page that is already loaded keeps
 *   its settings in memory until its next load.
 */
internal object T3DesktopSettings {

    const val SETTINGS_KEY = "t3code:client-settings:v1"
    const val MARKER_KEY = "t3plugin:desktop-settings"
    const val LEGACY_MARKER_KEY = "t3plugin:desktop-working-shelf"
    const val WORKING_SHELF = "sidebarWorkingShelfEnabled"

    /** The sidebar settings that the pages get from the desktop app, with a check of their JSON type. */
    val SIDEBAR_KEYS: Map<String, (JsonElement) -> Boolean> = linkedMapOf(
        WORKING_SHELF to { it is JsonPrimitive && !it.isString && it.booleanOrNull != null },
        "sidebarThreadSortOrder" to ::isString,
        "sidebarProjectSortOrder" to ::isString,
        "sidebarProjectGroupingMode" to ::isString,
        "sidebarProjectGroupingOverrides" to { it is JsonObject && it.values.all(::isString) },
    )

    private fun isString(value: JsonElement) = value is JsonPrimitive && value.isString

    /** The sidebar settings of the desktop app, or null without the file or a valid [SIDEBAR_KEYS] value. Reads a file. */
    fun sidebarSettings(home: T3Home): JsonObject? {
        val text = try {
            Files.readString(home.clientSettingsFile)
        } catch (e: IOException) {
            return null
        }
        return sidebarSettings(text)
    }

    /** The [SIDEBAR_KEYS] of the client settings [json] that have the expected JSON type, or null when there is none. */
    fun sidebarSettings(json: String?): JsonObject? {
        val settings = json?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() } ?: return null
        val values = SIDEBAR_KEYS.mapNotNull { (key, valid) -> settings[key]?.takeIf(valid)?.let { key to it } }.toMap()
        return values.takeIf { it.isNotEmpty() }?.let(::JsonObject)
    }

    /** The script that gives the page settings the desktop values [settings] (see the rules). */
    fun script(settings: JsonObject): String = """
        (function(){try{var s=window.localStorage,K='$SETTINGS_KEY',M='$MARKER_KEY',L='$LEGACY_MARKER_KEY',d=$settings;
        var m=null;try{m=JSON.parse(s.getItem(M));}catch(x){}
        if(!m||typeof m!=='object'||Array.isArray(m)){m={};var l=s.getItem(L);if(l==='true'||l==='false')m.$WORKING_SHELF=l;}
        var c=Object.keys(d).filter(function(k){return m[k]!==JSON.stringify(d[k]);});if(!c.length)return;
        var o=null;try{o=JSON.parse(s.getItem(K));}catch(x){}
        if(!o||typeof o!=='object'||Array.isArray(o))o={};
        c.forEach(function(k){o[k]=d[k];m[k]=JSON.stringify(d[k]);});
        s.setItem(K,JSON.stringify(o));s.setItem(M,JSON.stringify(m));s.removeItem(L);}catch(x){}})();
    """.trimIndent()
}
