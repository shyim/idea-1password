package de.shyim.idea1password

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.ui.components.JBList
import de.shyim.idea1password.action.itemRenderer
import javax.swing.JLabel
import javax.swing.plaf.basic.BasicHTML

class ItemRendererTest : BasePlatformTestCase() {
    fun testAnItemTitleIsNeverRenderedAsHtml() {
        val title = "<html><img src='http://example.invalid/x.png'>"
        val renderer = itemRenderer(String::class.java) { it }

        val label = renderer.getListCellRendererComponent(JBList(title), title, 0, false, false) as JLabel

        assertEquals(title, label.text)
        assertNull(label.getClientProperty(BasicHTML.propertyKey))
    }
}
