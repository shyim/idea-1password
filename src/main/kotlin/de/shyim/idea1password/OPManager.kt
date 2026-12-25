package de.shyim.idea1password

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.CapturingProcessHandler
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.SystemInfo
import de.shyim.idea1password.dict.VaultItem
import de.shyim.idea1password.dict.VaultItemField
import de.shyim.idea1password.dict.VaultListItem
import org.codehaus.jettison.json.JSONArray
import org.codehaus.jettison.json.JSONException
import org.codehaus.jettison.json.JSONObject
import java.io.File

object OPManager {
    internal var executable = "op"
    internal var timeoutMillis = 30_000

    fun preview(project: Project, srcFile: File): String {
        val commandLine = GeneralCommandLine(executable, "inject", "--in-file", srcFile.path)
        appendConfig(project, commandLine, false)

        return run(commandLine)
    }

    fun listItemsInVault(project: Project): List<VaultListItem> {
        val commandLine = GeneralCommandLine(executable, "item", "list", "--format", "json")
        appendConfig(project, commandLine)

        return parse(run(commandLine), ::toListItems)
    }

    private fun toListItems(output: String): List<VaultListItem> {
        val json = JSONArray(output)

        val list = mutableListOf<VaultListItem>()

        for (i in 0 until json.length()) {
            val item = json.getJSONObject(i)

            list.add(
                VaultListItem(
                    item.getString("id"),
                    item.getString("title"),
                    item.getJSONObject("vault").getString("name")
                )
            )
        }

        return list
    }

    fun getItem(project: Project, id: String): VaultItem {
        val commandLine = GeneralCommandLine(executable, "item", "get", id, "--format", "json")
        appendConfig(project, commandLine)

        return parse(run(commandLine), ::toItem)
    }

    private fun toItem(output: String): VaultItem {
        val json = JSONObject(output)
        val jsonFields = json.getJSONArray("fields")

        val referenced = (0 until jsonFields.length())
            .map { jsonFields.getJSONObject(it) }
            .filter { it.has("reference") }

        return VaultItem(json.getString("id"), json.getString("title"), toFields(referenced))
    }

    private fun toFields(jsonFields: List<JSONObject>): MutableList<VaultItemField> {
        val labels = jsonFields.map { it.optString("label").ifEmpty { it.getString("id") } }
        val names = jsonFields.zip(labels) { field, label -> qualify(field, label, labels) }

        val used = mutableSetOf<String>()

        return jsonFields.indices.map { i ->
            val field = jsonFields[i]
            val id = field.getString("id")
            var label = if (names.count { it == names[i] } > 1) "${labels[i]} ($id)" else names[i]
            // A field's own label can look like a qualified one.
            while (!used.add(label)) {
                label = "$label ($id)"
            }
            VaultItemField(label, field.getString("type"), field.getString("reference"))
        }.toMutableList()
    }

    private fun qualify(field: JSONObject, label: String, labels: List<String>): String {
        if (labels.count { it == label } == 1) {
            return label
        }
        val section = field.optJSONObject("section")?.optString("label").orEmpty()

        return "$label (${section.ifEmpty { field.getString("id") }})"
    }

    fun generatePassword(project: Project, title: String): String {
        val recipe = OnePasswordSettings.getInstance(project).getUsePasswordRecipe()
        val commandLine = GeneralCommandLine(
            executable, "item", "create", "--format", "json",
            "--category=login", "--generate-password=$recipe"
        )
        // `op` rejects a blank --title and picks a default title when the flag is absent.
        if (title.isNotBlank()) {
            commandLine.addParameter("--title=$title")
        }
        appendConfig(project, commandLine)

        // `op item create` parses a piped stdin as a JSON template, even an empty one.
        commandLine.withInput(File(if (SystemInfo.isWindows) "NUL" else "/dev/null"))

        return parse(run(commandLine), ::toPasswordReference)
    }

    private fun toPasswordReference(output: String): String {
        val jsonFields = JSONObject(output).getJSONArray("fields")

        for (i in 0 until jsonFields.length()) {
            val fieldItem = jsonFields.getJSONObject(i)

            if (fieldItem.getString("id") == "password") {
                return fieldItem.getString("reference")
            }
        }

        throw InvalidJSONResponseFromOP("Could not find reference in op command")
    }

    fun readPath(project: Project?, reference: String): String {
        val commandLine = GeneralCommandLine(executable, "read", "-n", reference)
        if (project != null) {
            appendConfig(project, commandLine, false)
        }
        return run(commandLine)
    }

    // The parser's message quotes the output, which can hold secrets: pass on neither it nor the exception.
    private fun <T> parse(output: String, read: (String) -> T): T =
        try {
            read(output)
        } catch (_: JSONException) {
            throw CommandExecutionFailed("Unreadable response from `op`")
        }

    private fun run(commandLine: GeneralCommandLine): String {
        val output = CapturingProcessHandler(commandLine).runProcess(timeoutMillis)

        if (output.isTimeout) {
            throw CommandExecutionFailed("`op` did not finish within $timeoutMillis ms")
        }
        if (output.exitCode != 0) {
            throw CommandExecutionFailed(output.stderr)
        }

        return output.stdout
    }

    private fun appendConfig(project: Project, cmd: GeneralCommandLine, addVault: Boolean = true) {
        val settings = OnePasswordSettings.getInstance(project)

        if (settings.getAccount().isNotEmpty()) {
            cmd.withEnvironment("OP_ACCOUNT", settings.getAccount())
        }

        if (addVault && settings.getVault().isNotEmpty()) {
            cmd.addParameter("--vault")
            cmd.addParameter(settings.getVault())
        }
    }
}

class CommandExecutionFailed(message: String) : Exception(message)
class InvalidJSONResponseFromOP(message: String) : Exception(message)
