package de.shyim.idea1password

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.io.File

/** Pins the current behaviour of each `op` call, including known defects, against a fake `op`. */
class OPManagerTest : BasePlatformTestCase() {
    private lateinit var dir: File
    private val inheritedAccount = System.getenv("OP_ACCOUNT") ?: "<unset>"

    override fun setUp() {
        super.setUp()
        dir = kotlin.io.path.createTempDirectory("fake-op").toFile()
        val fake = File("src/test/testData/fake-op/op").copyTo(dir.resolve("op"))
        fake.setExecutable(true)
        OPManager.executable = fake.path
        configure(account = "")
    }

    override fun tearDown() {
        try {
            OPManager.executable = "op"
            configure(account = "", vault = "Private", recipe = "letters,digits,symbols,32")
            dir.deleteRecursively()
        } finally {
            super.tearDown()
        }
    }

    // Known defect: the file goes to stdin and `--in-file` gets no path.
    fun testPreviewPassesTheFileOnStdinOnly() {
        assertEquals("resolved", OPManager.preview(project, source()))

        assertCall("ARGV: [inject] [--in-file]", inheritedAccount, "A=op://v/i/f\n")
    }

    fun testPreviewSendsTheAccount() {
        configure(account = "work")

        OPManager.preview(project, source())

        assertCall("ARGV: [inject] [--in-file]", "work", "A=op://v/i/f\n")
    }

    fun testListItemsReadsTheConfiguredVault() {
        val items = OPManager.listItemsInVault(project)

        assertEquals(listOf("i1/db/Private"), items.map { "${it.id}/${it.title}/${it.vaultName}" })
        assertCall("ARGV: [item] [list] [--format] [json] [--vault] [Team]", inheritedAccount)
    }

    fun testListItemsSendsTheAccount() {
        configure(account = "work")

        OPManager.listItemsInVault(project)

        assertCall("ARGV: [item] [list] [--format] [json] [--vault] [Team]", "work")
    }

    fun testGetItemReturnsFieldReferences() {
        val item = OPManager.getItem(project, "i1")

        assertEquals("i1/db", "${item.id}/${item.title}")
        val fields = item.fields.map { "${it.label} ${it.type} ${it.reference}" }
        assertEquals(listOf("password CONCEALED op://Private/db/password"), fields)
        assertCall("ARGV: [item] [get] [i1] [--format] [json] [--vault] [Team]", inheritedAccount)
    }

    fun testGetItemSendsTheAccount() {
        configure(account = "work")

        OPManager.getItem(project, "i1")

        assertCall("ARGV: [item] [get] [i1] [--format] [json] [--vault] [Team]", "work")
    }

    fun testGeneratePasswordPipesTheTemplate() {
        assertEquals("op://Private/db/password", OPManager.generatePassword(project, "DB prod"))

        assertCall("ARGV: [item] [create] [--format] [json] [--vault] [Team]", inheritedAccount, TEMPLATE)
    }

    fun testGeneratePasswordSendsTheAccount() {
        configure(account = "work")

        OPManager.generatePassword(project, "DB prod")

        assertCall("ARGV: [item] [create] [--format] [json] [--vault] [Team]", "work", TEMPLATE)
    }

    // Known defect: `readPath` applies the settings after the process has run.
    fun testReadPathIgnoresTheAccount() {
        configure(account = "work")

        assertEquals("secret-value", OPManager.readPath(project, "op://v/i/f"))

        assertCall("ARGV: [read] [-n] [op://v/i/f]", inheritedAccount)
    }

    fun testEveryCallReportsStderrOnFailure() {
        dir.resolve("fail").createNewFile()
        val source = source()
        val calls = listOf<() -> Any>(
            { OPManager.preview(project, source) },
            { OPManager.listItemsInVault(project) },
            { OPManager.getItem(project, "i1") },
            { OPManager.generatePassword(project, "DB prod") },
            { OPManager.readPath(project, "op://v/i/f") },
        )

        for (call in calls) {
            val error = runCatching { call() }.exceptionOrNull()
            assertTrue(error is CommandExecutionFailed)
            assertEquals("fake failure\n", error?.message)
        }
    }

    // Non-default values prove that the settings reach the command.
    private fun configure(account: String, vault: String = "Team", recipe: String = "letters,digits,20") {
        val settings = OnePasswordSettings.getInstance(project)
        settings.setAccount(account)
        settings.setVault(vault)
        settings.setUsePasswordRecipe(recipe)
    }

    private fun source() = dir.resolve("config.env").apply { writeText("A=op://v/i/f\n") }

    private fun assertCall(argv: String, account: String, stdin: String = "") {
        val expected = "$argv\nOP_ACCOUNT=$account\nSTDIN:$stdin\n"
        assertEquals(expected, dir.resolve("calls.log").readText())
    }

    private companion object {
        const val TEMPLATE =
            """{"title":"DB prod","category":"LOGIN","generatePassword":"letters,digits,20"}"""
    }
}
