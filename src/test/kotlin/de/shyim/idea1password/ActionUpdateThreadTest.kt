package de.shyim.idea1password

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import de.shyim.idea1password.action.GeneratePasswordAction
import de.shyim.idea1password.action.GetFromOnePasswordAction
import de.shyim.idea1password.action.PreviewFileAction

class ActionUpdateThreadTest : BasePlatformTestCase() {
    fun testEveryActionUpdatesInTheBackground() {
        val actions = listOf(PreviewFileAction(), GetFromOnePasswordAction(), GeneratePasswordAction())

        for (action in actions) {
            assertEquals(action.javaClass.simpleName, ActionUpdateThread.BGT, action.actionUpdateThread)
        }
    }
}
