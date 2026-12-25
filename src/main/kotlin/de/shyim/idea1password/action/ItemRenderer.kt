package de.shyim.idea1password.action

import com.intellij.ui.components.JBList
import java.awt.Component
import javax.swing.JLabel
import javax.swing.JList

/** Renders values of [type] with [text]. Other values keep the default label. */
internal fun <T : Any> itemRenderer(type: Class<T>, text: (T) -> String) = object : JBList.StripedListCellRenderer() {
    // Vault content is not trusted: without this, Swing renders text that starts with `<html>` as HTML.
    init {
        putClientProperty("html.disable", true)
    }

    override fun getListCellRendererComponent(
        list: JList<*>?,
        value: Any?,
        index: Int,
        isSelected: Boolean,
        cellHasFocus: Boolean
    ): Component {
        val renderer = super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus)

        if (renderer is JLabel && type.isInstance(value)) {
            renderer.text = text(type.cast(value))
        }

        return renderer
    }
}
