package com.bicf.t3plugin.toolWindow

import com.bicf.t3plugin.server.T3Home
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.io.IOException
import java.nio.file.Files

/**
 * Gives the T3 pages in the IDE the "Working section" setting of the T3 desktop app (verified with T3 0.1.9).
 *
 * T3 keeps its client settings in 2 places: the desktop app in [T3Home.clientSettingsFile], a browser in
 * `localStorage` ([SETTINGS_KEY]). The IDE browser starts with the T3 default, "Working section" on. With the working
 * section on, T3 orders the active threads by time: a drag of a thread in the "Active" section changes nothing.
 *
 * Rules:
 * - Only with the local server, and only when the desktop file has a boolean [WORKING_SHELF].
 * - The last change wins: the script writes the desktop value into the page settings only when it differs from the
 *   value that the script wrote last ([MARKER_KEY]). A change in the T3 settings of the IDE stays until the desktop
 *   value changes.
 * - Only [WORKING_SHELF] changes. Page settings that are missing or not a JSON object become an object with only this
 *   key; T3 uses its defaults for the other keys.
 * - The script runs when the page starts to load, before T3 reads its settings. A page that is already loaded keeps
 *   its settings in memory until its next load.
 */
internal object T3DesktopSettings {

    const val SETTINGS_KEY = "t3code:client-settings:v1"
    const val MARKER_KEY = "t3plugin:desktop-working-shelf"
    const val WORKING_SHELF = "sidebarWorkingShelfEnabled"

    /** The "Working section" setting of the desktop app, or null without the file or a boolean value. Reads a file. */
    fun workingShelf(home: T3Home): Boolean? {
        val text = try {
            Files.readString(home.clientSettingsFile)
        } catch (e: IOException) {
            return null
        }
        return workingShelf(text)
    }

    /** The boolean [WORKING_SHELF] of the client settings [json], or null. */
    fun workingShelf(json: String?): Boolean? {
        val settings = json?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() } ?: return null
        val value = settings[WORKING_SHELF] as? JsonPrimitive ?: return null
        return if (value.isString) null else value.booleanOrNull
    }

    /** The script that gives the page settings the desktop value [workingShelf] (see the rules). */
    fun script(workingShelf: Boolean): String = """
        (function(){try{var s=window.localStorage,K='$SETTINGS_KEY',M='$MARKER_KEY',v=$workingShelf;
        if(s.getItem(M)===String(v))return;var o=null;try{o=JSON.parse(s.getItem(K));}catch(x){}
        if(!o||typeof o!=='object'||Array.isArray(o))o={};o.$WORKING_SHELF=v;
        s.setItem(K,JSON.stringify(o));s.setItem(M,String(v));}catch(x){}})();
    """.trimIndent()
}
