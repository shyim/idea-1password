package de.shyim.idea1password

import com.intellij.openapi.actionSystem.impl.SimpleDataContext
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ReadAction
import com.intellij.openapi.util.Computable
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.concurrency.AppExecutorUtil
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.atomic.AtomicInteger

/** Checks the value and the error of [OnePasswordMacro.expand] inside a read action. */
class OnePasswordMacroTest : BasePlatformTestCase() {
    private lateinit var dir: File

    override fun setUp() {
        super.setUp()
        dir = kotlin.io.path.createTempDirectory("fake-op").toFile()
        val fake = File("src/test/testData/fake-op/op").copyTo(dir.resolve("op"))
        fake.setExecutable(true)
        OPManager.executable = fake.path
    }

    override fun tearDown() {
        try {
            OPManager.executable = "op"
            OnePasswordSettings.getInstance(project).loadState(OnePasswordState())
            dir.deleteRecursively()
        } finally {
            super.tearDown()
        }
    }

    fun testExpandsInsideAReadAction() {
        assertEquals("secret-value", expandInReadAction().getOrThrow())
    }

    fun testReportsTheErrorOfOp() {
        dir.resolve("fail").createNewFile()

        val failure = expandInReadAction().exceptionOrNull()

        assertEquals(CommandExecutionFailed::class.java, failure?.javaClass)
        assertEquals("fake failure\n", failure?.message)
    }

    fun testReadsOutsideTheReadAction() {
        var readAccess: Boolean? = null
        val macro = OnePasswordMacro { _, _ ->
            readAccess = ApplicationManager.getApplication().isReadAccessAllowed
            "value"
        }

        assertEquals("value", expandInReadAction(macro).getOrThrow())

        assertEquals(false, readAccess)
    }

    fun testSendsTheReferenceAndTheAccount() {
        OnePasswordSettings.getInstance(project).loadState(OnePasswordState().apply { account = "work" })

        assertEquals("secret-value", expandInReadAction().getOrThrow())

        assertEquals(
            "ARGV: [read] [-n] [op://v/i/f]\nOP_ACCOUNT=work\nSTDIN:\n",
            dir.resolve("calls.log").readText(),
        )
    }

    fun testReadsOnceWhenAWriteActionWaits() {
        val reads = AtomicInteger()
        val macro = macroWithAWaitingWrite(reads)
        val expand = Callable { macro.expand(SimpleDataContext.getProjectContext(project), "op://v/i/f") }

        val value = ReadAction.nonBlocking(expand).submit(AppExecutorUtil.getAppExecutorService())

        assertEquals("value", PlatformTestUtil.waitForFuture(value, 10_000))
        assertEquals(1, reads.get())
    }

    private fun macroWithAWaitingWrite(reads: AtomicInteger) = OnePasswordMacro { _, _ ->
        if (reads.incrementAndGet() == 1) {
            val application = ApplicationManager.getApplication()
            application.invokeLater { application.runWriteAction {} }
            // Keeps the first read running while the write action waits for the read lock.
            Thread.sleep(1000)
        }
        "value"
    }

    private fun expandInReadAction(macro: OnePasswordMacro = OnePasswordMacro()): Result<String?> {
        val application = ApplicationManager.getApplication()
        val expand = Computable {
            macro.expand(SimpleDataContext.getProjectContext(project), "op://v/i/f")
        }
        // The platform logs an exception that leaves a pooled thread, so it travels as a value.
        return application.executeOnPooledThread<Result<String?>> {
            runCatching { application.runReadAction(expand) }
        }.get()
    }
}
