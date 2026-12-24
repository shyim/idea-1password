package de.shyim.idea1password

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.CapturingProcessHandler
import com.intellij.openapi.project.Project
import de.shyim.idea1password.dict.VaultItem
import de.shyim.idea1password.dict.VaultItemField
import de.shyim.idea1password.dict.VaultListItem
import org.codehaus.jettison.json.JSONArray
import org.codehaus.jettison.json.JSONObject
import java.io.File

object OPManager {
    internal var executable = "op"

    fun preview(project: Project, srcFile: File): String {
        val commandLine = GeneralCommandLine(executable, "inject", "--in-file", srcFile.path)
        appendConfig(project, commandLine, false)

        val handler = CapturingProcessHandler(commandLine).runProcess(30000)

        if (handler.exitCode != 0) {
            throw CommandExecutionFailed(handler.stderr)
        }

        return handler.stdout
    }

    fun listItemsInVault(project: Project): List<VaultListItem> {
        val commandLine = GeneralCommandLine(executable, "item", "list", "--format", "json")
        appendConfig(project, commandLine)

        val handler = CapturingProcessHandler(commandLine).runProcess(30000)

        if (handler.exitCode != 0) {
            throw CommandExecutionFailed(handler.stderr)
        }

        val json = JSONArray(handler.stdout)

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
        val handler = CapturingProcessHandler(commandLine).runProcess(30000)

        if (handler.exitCode != 0) {
            throw CommandExecutionFailed(handler.stderr)
        }

        val json = JSONObject(handler.stdout)
        val jsonFields = json.getJSONArray("fields")

        val referenced = (0 until jsonFields.length())
            .map { jsonFields.getJSONObject(it) }
            .filter { it.has("reference") }

        return VaultItem(json.getString("id"), json.getString("title"), toFields(referenced))
    }

    private fun toFields(jsonFields: List<JSONObject>): MutableList<VaultItemField> {
        val labels = jsonFields.map { it.optString("label").ifEmpty { it.getString("id") } }
        val names = jsonFields.zip(labels) { field, label -> qualify(field, label, labels) }

        return jsonFields.indices.map { i ->
            val field = jsonFields[i]
            val repeated = names.count { it == names[i] } > 1
            val label = if (repeated) "${labels[i]} (${field.getString("id")})" else names[i]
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

        val process = CapturingProcessHandler(commandLine)
        // `op item create` reads a piped stdin until it closes.
        process.processInput.close()
        val handler = process.runProcess(30000)

        if (handler.exitCode != 0) {
            throw CommandExecutionFailed(handler.stderr)
        }

        val json = JSONObject(handler.stdout)

        val jsonFields = json.getJSONArray("fields")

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
        val handler = CapturingProcessHandler(commandLine).runProcess(30000)

        if (handler.exitCode != 0) {
            throw CommandExecutionFailed(handler.stderr)
        }
        return handler.stdout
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
