package com.bicf.t3plugin.toolWindow

import org.cef.callback.CefMediaAccessCallback.MediaPermissionFlags

/**
 * Decides which media devices a page in the panel may use. The dictation of T3 records the microphone.
 *
 * Rules:
 * - Only a page of the server origin gets a device. Before the panel knows the server origin, every request is refused.
 * - The page gets only the microphone (`DEVICE_AUDIO_CAPTURE`). The camera and the screen capture are refused.
 * - The IDE shows no prompt: the server origin is the T3 server that the plugin started or that the user paired with.
 *   Without a permission handler, CEF refuses every request and the dictation of T3 gets no microphone.
 */
internal object T3MediaPermission {

    const val NONE = MediaPermissionFlags.NONE
    const val MICROPHONE = MediaPermissionFlags.DEVICE_AUDIO_CAPTURE

    /** The devices to give to [requestingOrigin]: [MICROPHONE] or [NONE]. */
    fun granted(serverOrigin: String?, requestingOrigin: String?, requested: Int): Int {
        if (serverOrigin == null || requestingOrigin == null) return NONE
        if (!T3LinkPolicy.isServerOrigin(requestingOrigin, serverOrigin)) return NONE
        return requested and MICROPHONE
    }
}
