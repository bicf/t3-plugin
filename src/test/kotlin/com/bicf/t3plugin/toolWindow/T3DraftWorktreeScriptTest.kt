package com.bicf.t3plugin.toolWindow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit

/**
 * Runs the script of [T3DraftWorktree] in Node (`src/test/resources/js/draft-worktree-harness.js`) with a fake
 * `localStorage`: the draft `d%3A1` gets the worktree `/wt/feature` on the branch `feature`.
 * Without `node` on the PATH, the tests are skipped.
 */
class T3DraftWorktreeScriptTest {

    companion object {
        private lateinit var results: Map<String, String>

        @BeforeClass
        @JvmStatic
        fun runHarness() {
            assumeTrue("Node is not on the PATH.", nodeAvailable())
            val dir = Files.createTempDirectory("t3-draft-worktree").toFile()
            try {
                val script = File(dir, "script.js").apply { writeText(T3DraftWorktree.script("d%3A1", "/wt/feature", "feature")) }
                val harness = File(dir, "harness.js").apply {
                    writeText(T3DraftWorktreeScriptTest::class.java.getResource("/js/draft-worktree-harness.js")!!.readText())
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

    @Test
    fun `a draft without a worktree gets the worktree and the page reloads once`() {
        assertEquals("""["/wt/feature","feature","worktree"]""", results["writtenDraft"])
        assertEquals("""["p1","t-1"]""", results["writtenOther"])
        assertEquals("1", results["writtenReloads"])
    }

    @Test
    fun `the draft gets the worktree again after the beforeunload write of T3`() {
        assertEquals("""["/wt/feature","feature","worktree"]""", results["afterUnload"])
    }

    @Test
    fun `the draft matches by an environment-prefixed key or by its thread id`() {
        assertEquals("""["/wt/feature",1]""", results["prefixedKey"])
        assertEquals("""["/wt/feature",1]""", results["byThreadId"])
    }

    @Test
    fun `a draft with a worktree or a draft that became a thread stays as it is`() {
        assertEquals("""["/wt/other",0]""", results["otherWorktree"])
        assertEquals("""[null,0]""", results["promoted"])
        assertEquals("""["/wt/feature",0]""", results["alreadySet"])
    }

    @Test
    fun `missing drafts, another draft and a broken value change nothing`() {
        assertEquals("""[null,0]""", results["noDrafts"])
        assertEquals("""[null,0]""", results["otherDraft"])
        assertEquals("""["{not json",0]""", results["broken"])
    }

    @Test
    fun `the script escapes its values`() {
        val script = T3DraftWorktree.script("d1", "/wt/it's \"x\"", null)
        assertTrue(script.contains("""p="/wt/it's \"x\"",b=null"""))
    }
}
