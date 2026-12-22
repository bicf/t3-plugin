package com.bicf.t3plugin.toolWindow

import com.bicf.t3plugin.toolWindow.T3MediaPermission.MICROPHONE
import com.bicf.t3plugin.toolWindow.T3MediaPermission.NONE
import org.cef.callback.CefMediaAccessCallback.MediaPermissionFlags
import org.junit.Assert.assertEquals
import org.junit.Test

class T3MediaPermissionTest {

    private val origin = "http://127.0.0.1:3773"
    private val camera = MediaPermissionFlags.DEVICE_VIDEO_CAPTURE
    private val screen = MediaPermissionFlags.DESKTOP_AUDIO_CAPTURE or MediaPermissionFlags.DESKTOP_VIDEO_CAPTURE

    @Test
    fun `gives the microphone to the server origin`() {
        assertEquals(MICROPHONE, T3MediaPermission.granted(origin, "http://127.0.0.1:3773/", MICROPHONE))
        assertEquals(MICROPHONE, T3MediaPermission.granted(origin, "http://127.0.0.1:3773", MICROPHONE))
        assertEquals(MICROPHONE, T3MediaPermission.granted("https://t3.example.net", "https://t3.example.net:443/", MICROPHONE))
    }

    @Test
    fun `gives only the microphone when the page asks for more devices`() {
        assertEquals(MICROPHONE, T3MediaPermission.granted(origin, "$origin/", MICROPHONE or camera))
        assertEquals(NONE, T3MediaPermission.granted(origin, "$origin/", camera))
        assertEquals(NONE, T3MediaPermission.granted(origin, "$origin/", screen))
    }

    @Test
    fun `refuses other origins`() {
        assertEquals(NONE, T3MediaPermission.granted(origin, "http://127.0.0.1:3899/", MICROPHONE))
        assertEquals(NONE, T3MediaPermission.granted(origin, "https://127.0.0.1:3773/", MICROPHONE))
        assertEquals(NONE, T3MediaPermission.granted(origin, "http://localhost:3773/", MICROPHONE))
        assertEquals(NONE, T3MediaPermission.granted(origin, "https://example.com/", MICROPHONE))
        assertEquals(NONE, T3MediaPermission.granted(origin, "file:///tmp/page.html", MICROPHONE))
        assertEquals(NONE, T3MediaPermission.granted(origin, "not a url", MICROPHONE))
    }

    @Test
    fun `refuses every request before the panel knows the server origin`() {
        assertEquals(NONE, T3MediaPermission.granted(null, "$origin/", MICROPHONE))
        assertEquals(NONE, T3MediaPermission.granted(origin, null, MICROPHONE))
    }
}
