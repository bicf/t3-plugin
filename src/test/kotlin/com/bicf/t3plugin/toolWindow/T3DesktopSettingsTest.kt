package com.bicf.t3plugin.toolWindow

import com.bicf.t3plugin.server.T3Home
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
 * Reads the "Working section" setting of the desktop file, and runs the script of [T3DesktopSettings] in Node
 * (`src/test/resources/js/desktop-settings-harness.js`) with a fake `localStorage` and the desktop value `false`.
 * Without `node` on the PATH, the script tests are skipped.
 */
class T3DesktopSettingsTest {

    @get:Rule
    val tmp = TemporaryFolder()

    companion object {
        private var results: Map<String, String>? = null

        @BeforeClass
        @JvmStatic
        fun runHarness() {
            if (!nodeAvailable()) return
            val dir = Files.createTempDirectory("t3-desktop-settings").toFile()
            try {
                val script = File(dir, "script.js").apply { writeText(T3DesktopSettings.script(false)) }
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
    fun `reads a boolean working section setting`() {
        assertEquals(false, T3DesktopSettings.workingShelf("""{"sidebarWorkingShelfEnabled":false,"chatWidth":900}"""))
        assertEquals(true, T3DesktopSettings.workingShelf("""{"sidebarWorkingShelfEnabled":true}"""))
    }

    @Test
    fun `a missing, non-boolean or broken setting gives no value`() {
        assertNull(T3DesktopSettings.workingShelf(null as String?))
        assertNull(T3DesktopSettings.workingShelf("{}"))
        assertNull(T3DesktopSettings.workingShelf("""{"sidebarWorkingShelfEnabled":"false"}"""))
        assertNull(T3DesktopSettings.workingShelf("""{"sidebarWorkingShelfEnabled":null}"""))
        assertNull(T3DesktopSettings.workingShelf("""{"sidebarWorkingShelfEnabled":{}}"""))
        assertNull(T3DesktopSettings.workingShelf("[false]"))
        assertNull(T3DesktopSettings.workingShelf("{not json"))
    }

    @Test
    fun `reads the client settings file of the T3 home`() {
        val home = T3Home(tmp.root.toPath())
        assertNull(T3DesktopSettings.workingShelf(home))
        Files.createDirectories(home.clientSettingsFile.parent)
        Files.writeString(home.clientSettingsFile, """{"sidebarWorkingShelfEnabled":false}""")
        assertEquals(tmp.root.toPath().resolve("userdata/client-settings.json"), home.clientSettingsFile)
        assertEquals(false, T3DesktopSettings.workingShelf(home))
    }

    @Test
    fun `the first run gives the page the desktop value and keeps the other settings`() {
        assertEquals("""[false,900,"false"]""", result("firstRun"))
    }

    @Test
    fun `a change in the IDE stays while the desktop value is the same`() {
        assertEquals("""[true,0]""", result("sameDesktopValue"))
    }

    @Test
    fun `a new desktop value replaces the page value once`() {
        assertEquals("""[false,"false"]""", result("changedDesktopValue"))
        assertEquals("0", result("secondRun"))
    }

    @Test
    fun `missing or invalid page settings become an object with only the desktop value`() {
        val only = "\"{\\\"sidebarWorkingShelfEnabled\\\":false}\""
        assertEquals(only, result("missing"))
        assertEquals(only, result("broken"))
        assertEquals(only, result("array"))
        assertEquals(only, result("nullValue"))
    }

    @Test
    fun `a storage that throws gives no error`() {
        assertEquals("null", result("throwingStorage"))
    }
}
