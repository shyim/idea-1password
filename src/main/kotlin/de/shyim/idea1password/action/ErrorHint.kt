package de.shyim.idea1password.action

import com.intellij.openapi.util.text.StringUtil

// The hint renders its text as HTML, and `op` errors can quote vault content.
internal fun errorHintText(message: String): String = StringUtil.escapeXmlEntities(message)
