package com.bicf.t3plugin.toolWindow

import com.bicf.t3plugin.server.T3Home
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit

/**
 * Reads the sidebar settings of the desktop file, and runs the script of [T3DesktopSettings] in Node
 * (`src/test/resources/js/desktop-settings-harness.js`) with a fake `localStorage` and the desktop values of [DESKTOP].
 * Without `node` on the PATH, the script tests are skipped.
 */
class T3DesktopSettingsTest {

    @get:Rule
    val tmp = TemporaryFolder()

    companion object {
        /** A desktop file: 3 valid sidebar keys, 1 sidebar key with a wrong type, 1 key that is not a sidebar key. */
        private const val DESKTOP = """{"chatWidth":900,"sidebarProjectGroupingOverrides":{"env:/a":"separate"},""" +
            """"sidebarProjectSortOrder":7,"sidebarThreadSortOrder":"updated_at","sidebarWorkingShelfEnabled":false}"""

        /** The valid sidebar keys of [DESKTOP], in the order of [T3DesktopSettings.SIDEBAR_KEYS]. */
        private const val SIDEBAR = """{"sidebarWorkingShelfEnabled":false,"sidebarThreadSortOrder":"updated_at",""" +
            """"sidebarProjectGroupingOverrides":{"env:/a":"separate"}}"""

        private var results: Map<String, String>? = null

        @BeforeClass
        @JvmStatic
        fun runHarness() {
            if (!nodeAvailable()) return
            val dir = Files.createTempDirectory("t3-desktop-settings").toFile()
            try {
                val settings = T3DesktopSettings.sidebarSettings(DESKTOP)!!
                val script = File(dir, "script.js").apply { writeText(T3DesktopSettings.script(settings)) }
                val harness = File(dir, "harness.js").apply {
                    writeText(T3DesktopSettingsTest::class.java.getResource("/js/desktop-settings-harness.js")!!.readText())
                }
                val log = File(dir, "output.txt")
                val process = ProcessBuilder("node", harness.path, script.path)
                    .redirectErrorStream(true).redirectOutput(log).start()
                if (!process.waitFor(30, TimeUnit.SECONDS)) {
                    process.destroyForcibly()
                    error("The harness did not end in 30 s.")
                }
                val output = log.readText()
                check(process.exitValue() == 0) { "The harness failed: $output" }
                results = output.lines().filter { '=' in it }
                    .associate { it.substringBefore('=') to it.substringAfter('=') }
            } finally {
                dir.deleteRecursively()
            }
        }

        private fun nodeAvailable(): Boolean = try {
            val p = ProcessBuilder("node", "--version").redirectErrorStream(true).start()
            p.waitFor(10, TimeUnit.SECONDS) && p.exitValue() == 0
        } catch (e: Exception) {
            false
        }
    }

    private fun result(name: String): String? {
        assumeTrue("Node is not on the PATH.", results != null)
        return results!![name]
    }

    @Test
    fun `reads the sidebar keys with the expected type and ignores the other keys`() {
        assertEquals(SIDEBAR, T3DesktopSettings.sidebarSettings(DESKTOP).toString())
        assertEquals(
            """{"sidebarProjectSortOrder":"manual","sidebarProjectGroupingMode":"separate"}""",
            T3DesktopSettings.sidebarSettings(
                """{"sidebarProjectGroupingMode":"separate","sidebarProjectSortOrder":"manual"}""",
            ).toString(),
        )
    }

    @Test
    fun `a missing, wrong-type or broken setting gives no value`() {
        assertNull(T3DesktopSettings.sidebarSettings(null as String?))
        assertNull(T3DesktopSettings.sidebarSettings("{}"))
        assertNull(T3DesktopSettings.sidebarSettings("""{"chatWidth":900}"""))
        assertNull(T3DesktopSettings.sidebarSettings("""{"sidebarWorkingShelfEnabled":"false"}"""))
        assertNull(T3DesktopSettings.sidebarSettings("""{"sidebarWorkingShelfEnabled":null}"""))
        assertNull(T3DesktopSettings.sidebarSettings("""{"sidebarWorkingShelfEnabled":1}"""))
        assertNull(T3DesktopSettings.sidebarSettings("""{"sidebarThreadSortOrder":true}"""))
        assertNull(T3DesktopSettings.sidebarSettings("""{"sidebarProjectGroupingOverrides":{"env:/a":1}}"""))
        assertNull(T3DesktopSettings.sidebarSettings("""{"sidebarProjectGroupingOverrides":["separate"]}"""))
        assertNull(T3DesktopSettings.sidebarSettings("[false]"))
        assertNull(T3DesktopSettings.sidebarSettings("{not json"))
    }

    @Test
    fun `reads the client settings file of the T3 home`() {
        val home = T3Home(tmp.root.toPath())
        assertNull(T3DesktopSettings.sidebarSettings(home))
        Files.createDirectories(home.clientSettingsFile.parent)
        Files.writeString(home.clientSettingsFile, DESKTOP)
        assertEquals(tmp.root.toPath().resolve("userdata/client-settings.json"), home.clientSettingsFile)
        assertEquals(SIDEBAR, T3DesktopSettings.sidebarSettings(home).toString())
    }

    @Test
    fun `the first run gives the page the desktop values and keeps the other settings`() {
        assertEquals("""[false,"updated_at",{"env:/a":"separate"},900,true]""", result("firstRun"))
    }

    @Test
    fun `a change in the IDE stays while the desktop value is the same`() {
        assertEquals("""[true,"created_at",0]""", result("sameDesktopValues"))
    }

    @Test
    fun `a new desktop value replaces the page value of its key once`() {
        assertEquals("""[true,"updated_at",true]""", result("changedDesktopValue"))
        assertEquals("0", result("secondRun"))
    }

    @Test
    fun `the marker of plugin 0_3_6 keeps the working section change of the IDE`() {
        assertEquals("""[true,"updated_at",{"env:/a":"separate"},null,true]""", result("legacyMarker"))
    }

    @Test
    fun `missing or invalid page settings become an object with only the desktop values`() {
        val only = JsonPrimitive(SIDEBAR).toString()
        assertEquals(only, result("missing"))
        assertEquals(only, result("broken"))
        assertEquals(only, result("array"))
        assertEquals(only, result("nullValue"))
        assertEquals(only, result("brokenMarker"))
    }

    @Test
    fun `a storage that throws gives no error`() {
        assertEquals("null", result("throwingStorage"))
    }
}
