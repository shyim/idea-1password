package de.shyim.idea1password

import com.intellij.codeInsight.hint.HintUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.util.ui.UIUtil
import de.shyim.idea1password.action.errorHintText
import javax.swing.JEditorPane

class ErrorHintTest : BasePlatformTestCase() {
    fun testMarkupInAnErrorIsShownAsText() {
        val message = """"<a href='http://example.invalid'>item</a>" isn't an item & <img src=x>"""

        assertEquals(message, shownText(message))
    }

    fun testAnHtmlDocumentAsAnErrorIsShownAsText() {
        val message = "<html><body><b>bold</b></body></html>"

        assertEquals(message, shownText(message))
    }

    fun testEachLineOfAnErrorStaysOnItsOwnLine() {
        assertEquals("first line\nsecond line", shownText("first line\nsecond line\n"))
    }

    private fun shownText(message: String): String {
        val label = HintUtil.createErrorLabel(errorHintText(message))
        val pane = UIUtil.findComponentOfType(label, JEditorPane::class.java)!!
        // The platform adds zero-width spaces as line-wrap points.
        return pane.document.getText(0, pane.document.length).replace("\u200B", "").trim()
    }
}
